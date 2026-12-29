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
import androidx.compose.runtime.derivedStateOf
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
    val lock = LockScreen(context, saved, this)

    var all by mutableStateOf(emptyList<InstalledApp>())
        private set
    var favourites by mutableStateOf(saved.getString("favourites", null)?.lines()?.filter(String::isNotEmpty))
        private set
    /** The usual apps for the home screen on this phone, best first. */
    var usual by mutableStateOf(emptyList<String>())
        private set
    val home by derivedStateOf { places() }
    var dark by mutableStateOf(saved.getBoolean("dark", true))
        private set
    var ours by mutableStateOf(Ours.entries.find { it.name == saved.getString("ours", null) } ?: Ours.Fold)
        private set
    var clock by mutableStateOf(ClockStyle.entries.find { it.name == saved.getString("clock", null) } ?: ClockStyle.Dots)
        private set
    var icons by mutableStateOf(IconStyle.entries.find { it.name == saved.getString("icons", null) } ?: IconStyle.Plain)
        private set
    /** How all the apps are laid out, and whether their icons are coloured there. */
    var layout by mutableStateOf(Layout.entries.find { it.name == saved.getString("layout", null) } ?: Layout.Scrubber)
        private set
    var coloured by mutableStateOf(saved.getBoolean("coloured", icons == IconStyle.Spots))
        private set
    val paints by derivedStateOf { if (coloured) paintsFor(all, home) else null }
    /** Whether they chose a picture of their own, and the picture once it's been read. */
    var own by mutableStateOf(saved.getBoolean("own", false))
        private set
    var picture by mutableStateOf<OwnPicture?>(null)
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
        if (own) scope.launch { readPicture(context)?.let { picture = it } ?: useOurs(ours) }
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
            usual = withContext(Dispatchers.Default) { usualOf(all) }
        }
    }

    private fun keyOf(info: LauncherActivityInfo) =
        "${info.componentName.flattenToString()}#${users.getSerialNumberForUser(info.user)}"

    /** Two rows of the usual ones, from whatever the phone has. A place whose app is missing goes to the next best one. */
    private fun usualOf(all: List<InstalledApp>): List<String> {
        val manager = context.packageManager
        // The default comes first. With two cameras and no default, Android names its own chooser, so the phone's own app is next.
        fun opens(intent: Intent) = listOfNotNull(intent.resolveActivity(manager)?.packageName) +
            manager.queryIntentActivities(intent, 0).map { it.activityInfo }
                .sortedByDescending { it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }.map { it.packageName }

        val taken = LinkedHashSet<String>()
        fun find(name: String) = all.find { it.component.packageName == name && it.key !in taken }?.key
        fun row(vararg places: List<String>) = places.mapNotNull { names -> names.firstNotNullOfOrNull(::find)?.also(taken::add) }

        val bottom = row(
            opens(Intent(Intent.ACTION_DIAL)),
            listOfNotNull(Telephony.Sms.getDefaultSmsPackage(context)) + opens(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))),
            listOf("com.sec.android.gallery3d", "com.google.android.apps.photos") +
                opens(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)),
            opens(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) + opens(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
        )
        val top = row(
            listOf("com.whatsapp", "com.whatsapp.w4b"), opens(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            listOf("com.google.android.youtube"), listOf("com.facebook.katana", "com.facebook.lite"),
        )
        val spare = listOf("com.instagram.android", "com.google.android.apps.maps", "com.android.settings", "com.android.vending")
            .mapNotNull(::find) + all.map(InstalledApp::key)
        val extra = spare.distinct().filter { it !in taken }.take(HOME_SLOTS - taken.size)
        return top + extra + bottom
    }

    /** Always all the places: one whose app is gone is lent to the next best app until it's back. */
    private fun places(): List<InstalledApp> {
        val byKey = all.associateBy(InstalledApp::key)
        val wanted = favourites ?: usual
        val spare = if (usual.isEmpty()) emptyList() else (usual + all.map(InstalledApp::key)).distinct().filter { it in byKey && it !in wanted }
        val next = spare.iterator()
        return List(HOME_SLOTS) { place -> byKey[wanted.getOrNull(place)] ?: if (next.hasNext()) byKey[next.next()] else null }.filterNotNull()
    }

    fun putOnHome(keys: List<String>) {
        favourites = keys
        saved.edit { putString("favourites", keys.joinToString("\n")) }
    }

    /** A theme brings its own wallpaper and colours. */
    fun useTheme(theme: Theme) {
        useClock(theme.clock)
        useIcons(theme.icons)
        dark = theme.dark
        saved.edit { putBoolean("dark", dark) }
        useOurs(theme.wallpaper)
    }

    fun isUsing(theme: Theme) = clock == theme.clock && icons == theme.icons && dark == theme.dark && !own && ours == theme.wallpaper

    fun useClock(style: ClockStyle) {
        clock = style
        saved.edit { putString("clock", style.name) }
    }

    /** All the apps follow the home screen, until that's changed on its own. */
    fun useIcons(style: IconStyle) {
        icons = style
        saved.edit { putString("icons", style.name) }
        useColoured(style == IconStyle.Spots)
    }

    fun useLayout(style: Layout) {
        layout = style
        saved.edit { putString("layout", style.name) }
    }

    fun useColoured(on: Boolean) {
        coloured = on
        saved.edit { putBoolean("coloured", on) }
    }

    fun useOurs(wallpaper: Ours) {
        ours = wallpaper
        own = false
        picture = null
        saved.edit { putBoolean("own", false).putString("ours", wallpaper.name) }
        forgetPicture(context)
        lock.refresh()
    }

    /** False when the picture can't be used. */
    suspend fun usePicture(from: Uri, wide: Int, tall: Int): Boolean {
        if (!keepPicture(context, from, wide, tall)) return false
        picture = readPicture(context) ?: return false
        own = true
        saved.edit { putBoolean("own", true) }
        lock.refresh()
        return true
    }

    fun switchColours() {
        dark = !dark
        saved.edit { putBoolean("dark", dark) }
        lock.refresh()
    }

    fun open(app: InstalledApp) = runCatching { service.startMainActivity(app.component, app.user, null, null) }.isSuccess

    fun showInfo(app: InstalledApp) = runCatching { service.startAppDetailsActivity(app.component, app.user, null, null) }.isSuccess

    fun isHomeApp() = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
}

private val spaces = Regex("\\s+")
private val marks = Regex("\\p{Mn}+")

fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()
