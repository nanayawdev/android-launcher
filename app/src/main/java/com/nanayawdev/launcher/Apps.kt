package com.nanayawdev.launcher

import android.app.Application
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import java.text.Collator
import java.text.Normalizer
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherApp : Application() {
    val apps by lazy { Apps(this) }
}

@Immutable
data class InstalledApp(
    val key: String,
    val name: String,
    val component: ComponentName,
    val user: UserHandle,
    val glyph: Int?,
    val removable: Boolean,
) {
    val plainName = plain(name)
}

/** An app's own icon. A flat one takes the colour of the theme. */
@Immutable
class OwnIcon(val image: ImageBitmap, val flat: Boolean)

const val HOME_SLOTS = 8

/** The phone's apps, the ones on the home screen, and the colours. */
class Apps(private val context: Context) {
    private val service = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val saved = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private val scope: CoroutineScope = MainScope()
    private val iconSize = (52 * context.resources.displayMetrics.density).roundToInt()
    private var loading: Job? = null

    var all by mutableStateOf(emptyList<InstalledApp>())
        private set
    var favourites by mutableStateOf(saved.getString("favourites", null)?.lines()?.filter(String::isNotEmpty))
        private set
    var dark by mutableStateOf(saved.getBoolean("dark", true))
        private set
    val icons = mutableStateMapOf<String, OwnIcon>()

    init {
        service.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageAdded(name: String, user: UserHandle) = reload(name)
            override fun onPackageChanged(name: String, user: UserHandle) = reload(name)
            override fun onPackageRemoved(name: String, user: UserHandle) = reload(name)
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload(*names)
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload(*names)
            override fun onPackagesSuspended(names: Array<String>, user: UserHandle) = reload(*names)
            override fun onPackagesUnsuspended(names: Array<String>, user: UserHandle) = reload(*names)
        })
        reload()
    }

    private fun reload(vararg changed: String) {
        icons.keys.filter { it.substringBefore('/') in changed }.forEach(icons::remove)
        loading?.cancel()
        loading = scope.launch {
            val infos = withContext(Dispatchers.IO) {
                users.userProfiles.flatMap { service.getActivityList(null, it) }
                    .filter { it.componentName.packageName != context.packageName }
                    .associateBy(::keyOf)
            }
            all = withContext(Dispatchers.Default) {
                val order = Collator.getInstance()
                infos.map { (key, info) ->
                    val component = info.componentName
                    InstalledApp(
                        key, info.label.toString().trim(), component, info.user, glyphFor(component.packageName),
                        removable = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0,
                    )
                }.sortedWith { a, b -> order.compare(a.name, b.name) }
            }
            if (favourites == null) saveFavourites(firstFavourites())
            for (app in all) {
                if (app.glyph != null || app.key in icons) continue
                val info = infos.getValue(app.key)
                val icon = withContext(Dispatchers.IO) { runCatching { draw(info.getIcon(0)) }.getOrNull() }
                ensureActive()
                if (icon != null) icons[app.key] = icon
            }
        }
    }

    private fun keyOf(info: LauncherActivityInfo) =
        "${info.componentName.flattenToString()}#${users.getSerialNumberForUser(info.user)}"

    /** Fills our own square, so every icon ends up the same shape. */
    private fun draw(icon: Drawable): OwnIcon {
        val bitmap = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (icon !is AdaptiveIconDrawable) {
            val edge = iconSize / 8
            icon.setBounds(edge, edge, iconSize - edge, iconSize - edge)
            icon.draw(canvas)
            return OwnIcon(bitmap.asImageBitmap(), flat = false)
        }
        val flat = if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null
        // Android draws these layers half as big again as the part that shows.
        val spill = iconSize / 4
        for (layer in if (flat != null) listOf(flat) else listOfNotNull(icon.background, icon.foreground)) {
            layer.setBounds(-spill, -spill, iconSize + spill, iconSize + spill)
            layer.draw(canvas)
        }
        return OwnIcon(bitmap.asImageBitmap(), flat != null)
    }

    /** Phone, messages, WhatsApp, camera and the browser, whichever there are. */
    private fun firstFavourites(): List<String> {
        fun opens(intent: Intent) = intent.resolveActivity(context.packageManager)?.packageName
        return listOfNotNull(
            opens(Intent(Intent.ACTION_DIAL)),
            Telephony.Sms.getDefaultSmsPackage(context),
            "com.whatsapp",
            opens(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            opens(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
        ).distinct().mapNotNull { name -> all.find { it.component.packageName == name }?.key }.take(4)
    }

    private fun saveFavourites(keys: List<String>) {
        favourites = keys
        saved.edit { putString("favourites", keys.joinToString("\n")) }
    }

    fun onHome(): List<InstalledApp> {
        val byKey = all.associateBy(InstalledApp::key)
        return favourites.orEmpty().mapNotNull(byKey::get)
    }

    /** False when the home screen has no room left. */
    fun toggleFavourite(app: InstalledApp): Boolean {
        val now = favourites.orEmpty()
        if (app.key in now) {
            saveFavourites(now - app.key)
            return true
        }
        if (onHome().size >= HOME_SLOTS) return false
        saveFavourites(now + app.key)
        return true
    }

    fun switchColours() {
        dark = !dark
        saved.edit { putBoolean("dark", dark) }
    }

    fun open(app: InstalledApp) = runCatching { service.startMainActivity(app.component, app.user, null, null) }.isSuccess

    fun showInfo(app: InstalledApp) = runCatching { service.startAppDetailsActivity(app.component, app.user, null, null) }.isSuccess

    fun isHomeApp() = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
}

private val marks = Regex("\\p{Mn}+")

fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()

/** Names that start with the words come first, then words inside a name, then any match. */
fun search(apps: List<InstalledApp>, words: String): List<InstalledApp> {
    val query = plain(words.trim())
    if (query.isEmpty()) return apps
    return apps.mapNotNull { app ->
        val rank = when {
            app.plainName.startsWith(query) -> 0
            app.plainName.contains(" $query") -> 1
            app.plainName.contains(query) -> 2
            else -> return@mapNotNull null
        }
        rank to app
    }.sortedBy { it.first }.map { it.second }
}
