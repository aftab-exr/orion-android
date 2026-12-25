package com.aaftab.orion

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import android.text.format.DateFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Date

class AndroidDevice(private val activity: Activity) : Device {
    override val phone = AndroidPhone(activity)
    override fun unlocked() = activity.hasWindowFocus() &&
        activity.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false

    override fun time(): String = DateFormat.getTimeFormat(activity).format(Date())
    override fun date(): String = DateFormat.getLongDateFormat(activity).format(Date())
    override fun battery(): String? {
        val percent = activity.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: return null
        return if (percent in 0..100) NumberFormat.getPercentInstance().format(percent / 100.0) else null
    }

    private fun launcher() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    @Suppress("DEPRECATION") // API 31-compatible overload
    override suspend fun apps() = withContext(Dispatchers.IO) {
        val pm = activity.packageManager
        pm.queryIntentActivities(launcher(), 0).mapNotNull { result ->
            val info = result.activityInfo
            if (!info.exported || !info.enabled || info.packageName == activity.packageName) null
            else App(result.loadLabel(pm).toString(), info.packageName, info.name)
        }.sortedBy { it.label }
    }

    override fun launch(app: App) = start(launcher()
        .setComponent(ComponentName(app.packageName, app.activity))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))

    override fun browse(url: String): Boolean {
        val uri = android.net.Uri.parse(url)
        if (uri.scheme != "https" || uri.authority !in setOf(
                "en.wikipedia.org", "hi.wikipedia.org", "ur.wikipedia.org")) return false
        return start(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
    }

    override fun search(topic: Topic): Boolean =
        start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, topic.text)) ||
            browse(topic.search)

    override fun settings(radio: Radio): Boolean {
        val actions = when (radio) {
            Radio.WIFI -> listOf(Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS)
            Radio.BLUETOOTH -> listOf(Settings.ACTION_BLUETOOTH_SETTINGS)
            Radio.AIRPLANE -> listOf(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
        }
        return actions.any { start(Intent(it)) }
    }

    private fun start(intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
