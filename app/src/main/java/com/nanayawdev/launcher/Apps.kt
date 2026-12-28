package com.nanayawdev.launcher

import android.app.Application
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.text.Collator
import java.text.Normalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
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
    val glyph: Int,
    val removable: Boolean,
) {
    val plainName = plain(name)
}

const val HOME_SLOTS = 8

/** The phone's apps, the ones on the home screen, and the colours. */
class Apps(private val context: Context) {
    private val service = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val saved = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private val scope: CoroutineScope = MainScope()
    private var loading: Job? = null

    var all by mutableStateOf(emptyList<InstalledApp>())
        private set
    var favourites by mutableStateOf(saved.getString("favourites", null)?.lines()?.filter(String::isNotEmpty))
        private set
    var dark by mutableStateOf(saved.getBoolean("dark", true))
        private set

    init {
        service.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageAdded(name: String, user: UserHandle) = reload()
            override fun onPackageChanged(name: String, user: UserHandle) = reload()
            override fun onPackageRemoved(name: String, user: UserHandle) = reload()
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload()
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload()
            override fun onPackagesSuspended(names: Array<String>, user: UserHandle) = reload()
            override fun onPackagesUnsuspended(names: Array<String>, user: UserHandle) = reload()
        })
        all = remembered()
        reload()
    }

    /** Last time's list, so the home screen is there at once. Reading it afresh takes seconds. */
    private fun remembered() = saved.getString("apps", null).orEmpty().lines().mapNotNull { line ->
        val (key, removable, name) = line.split('\t', limit = 3).takeIf { it.size == 3 } ?: return@mapNotNull null
        val component = ComponentName.unflattenFromString(key.substringBefore('#')) ?: return@mapNotNull null
        val user = users.getUserForSerialNumber(key.substringAfter('#').toLongOrNull() ?: 0) ?: return@mapNotNull null
        InstalledApp(key, name, component, user, glyphFor(component.packageName), removable == "1")
    }

    private fun remember(apps: List<InstalledApp>) = saved.edit {
        putString("apps", apps.joinToString("\n") { "${it.key}\t${if (it.removable) 1 else 0}\t${it.name}" })
    }

    private fun reload() {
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
                        key, info.label.toString().replace(spaces, " ").trim(), component, info.user, glyphFor(component.packageName),
                        removable = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0,
                    )
                }.sortedWith { a, b -> order.compare(a.name, b.name) }
            }
            remember(all)
            if (favourites == null) saveFavourites(firstFavourites())
        }
    }

    private fun keyOf(info: LauncherActivityInfo) =
        "${info.componentName.flattenToString()}#${users.getSerialNumberForUser(info.user)}"

    /** Two rows of the usual ones, from whatever the phone has. */
    private fun firstFavourites(): List<String> {
        fun opens(intent: Intent) = intent.resolveActivity(context.packageManager)?.packageName
        fun pick(vararg packages: String?) = packages.toList().distinct()
            .mapNotNull { name -> all.find { it.component.packageName == name }?.key }.take(HOME_SLOTS / 2)
        return pick(
            "com.whatsapp", opens(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            "com.google.android.youtube", "com.facebook.katana", "com.instagram.android", "com.google.android.apps.maps", "com.android.settings",
        ) + pick(
            opens(Intent(Intent.ACTION_DIAL)), Telephony.Sms.getDefaultSmsPackage(context),
            if (all.any { it.component.packageName == "com.sec.android.gallery3d" }) "com.sec.android.gallery3d" else "com.google.android.apps.photos",
            opens(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
        )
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

private val spaces = Regex("\\s+")
private val marks = Regex("\\p{Mn}+")

fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()
