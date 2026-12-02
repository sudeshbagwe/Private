package com.internal.appprivacy

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream

class MainActivity : FlutterActivity() {

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "app_privacy/native")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getApps" -> result.success(apps())
                    "getIcon" -> result.success(icon(call.arguments as String))
                    "getState" -> result.success(
                        mapOf(
                            "protected" to Prefs.protectedApps(this).toList(),
                            "blur" to Prefs.blur(this),
                            "paused" to Prefs.paused(this),
                            "serviceOn" to serviceOn()
                        )
                    )
                    "isServiceOn" -> result.success(serviceOn())
                    "setProtected" -> {
                        val list = (call.arguments as List<*>).map { it.toString() }.toSet()
                        Prefs.setProtected(this, list)
                        PrivacyService.instance?.refresh()
                        result.success(null)
                    }
                    "setBlur" -> {
                        Prefs.setBlur(this, (call.arguments as Number).toInt())
                        PrivacyService.instance?.refresh()
                        result.success(null)
                    }
                    "setPaused" -> {
                        Prefs.setPaused(this, call.arguments as Boolean)
                        PrivacyService.instance?.refresh()
                        result.success(null)
                    }
                    "openAccessibilitySettings" -> {
                        startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        result.success(null)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    /** Apps that have a launcher icon (the ones a person actually opens). */
    private fun apps(): List<Map<String, String>> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
            .map { mapOf("package" to it.first, "label" to it.second) }
    }

    private fun icon(pkg: String): ByteArray? = try {
        val d = packageManager.getApplicationIcon(pkg)
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    private fun serviceOn(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.startsWith("$packageName/") && it.endsWith("PrivacyService") }
    }
}
