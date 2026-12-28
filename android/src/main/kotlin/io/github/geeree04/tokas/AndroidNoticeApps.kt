package io.github.geeree04.tokas

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import io.github.geeree04.tokas.screens.notices.InstalledApp
import io.github.geeree04.tokas.screens.notices.NoticeApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidNoticeApps(private val context: Context) : NoticeApps {

    override var allowed by mutableStateOf(isAllowed())
        private set

    /** It is allowed in the settings of the phone, so look again after coming back. */
    fun lookAgain() {
        allowed = isAllowed()
    }

    override fun askToAllow() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val service = ComponentName(context, NoticeService::class.java)
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, service.flattenToString(),
            )
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        context.startActivity(intent)
    }

    /** Only apps with an icon in the app list, and not ToKas itself. */
    override suspend fun installed(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val icons = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(icons, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { InstalledApp(it, context.appName(it)) }
    }

    private fun isAllowed() =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
}

/** The name under its icon, or the package name when the app is gone. */
internal fun Context.appName(id: String): String = try {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(id, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    id
}
