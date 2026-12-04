package com.bykmandriver.glorytech

import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity: FlutterFragmentActivity() {
    private var resumed = false

    override fun onResume() { super.onResume(); resumed = true }
    override fun onPause() { resumed = false; super.onPause() }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "bykman/overlay")
            .setMethodCallHandler { call, result ->
                try {
                    when (call.method) {
                        "status" -> {
                            if (!Settings.canDrawOverlays(this)) {
                                stopService(Intent(this, ByKmanOverlayService::class.java))
                            }
                            result.success(mapOf(
                            "running" to ByKmanOverlayService.running,
                            "permission" to Settings.canDrawOverlays(this),
                            "error" to ByKmanOverlayService.lastError))
                        }
                        "permission" -> {
                            if (!resumed) throw IllegalStateException("Open settings while the app is visible")
                            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")))
                            result.success(null)
                        }
                        "enable" -> {
                            if (!resumed || !Settings.canDrawOverlays(this)) {
                                throw IllegalStateException("Display-over-apps permission is required while the app is visible")
                            }
                            if (Build.VERSION.SDK_INT >= 33 &&
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 64024)
                                result.error("NOTIFICATIONS_REQUIRED", "Allow notifications, then turn the floating button on again.", null)
                            } else if (!getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled() ||
                                 (Build.VERSION.SDK_INT >= 26 && getSystemService(android.app.NotificationManager::class.java)
                                     .getNotificationChannel(ByKmanOverlayService.CHANNEL)?.importance == android.app.NotificationManager.IMPORTANCE_NONE)) {
                                val settings = if (Build.VERSION.SDK_INT >= 26) {
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                                } else {
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                                }
                                startActivity(settings)
                                result.error("NOTIFICATIONS_REQUIRED", "Enable notifications, then turn the floating button on again.", null)
                            } else {
                                ByKmanOverlayService.lastError = null
                                val intent = Intent(this, ByKmanOverlayService::class.java)
                                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
                                result.success(null)
                            }
                        }
                        "disable" -> {
                            stopService(Intent(this, ByKmanOverlayService::class.java))
                            ByKmanOverlayService.lastError = null
                            result.success(null)
                        }
                        else -> result.notImplemented()
                    }
                } catch (_: RuntimeException) {
                    result.error("OVERLAY_UNAVAILABLE", "Could not change the floating button. Check Android permissions and try again while the app is visible.", null)
                }
            }
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "drivemond/native_navigation")
            .setMethodCallHandler { call, result ->
                if (call.method != "startNavigation") {
                    result.notImplemented()
                    return@setMethodCallHandler
                }
                val lat = call.argument<Number>("latitude")?.toDouble()
                val lng = call.argument<Number>("longitude")?.toDouble()
                if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite() ||
                    lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                    result.error("INVALID_DESTINATION", "Trip coordinates are invalid.", null)
                    return@setMethodCallHandler
                }
                try {
                    startActivity(Intent(this, DriverNavigationActivity::class.java)
                        .putExtra("latitude", lat).putExtra("longitude", lng))
                    // Launch acknowledgement only; SDK/route errors are displayed in the Activity.
                    result.success(null)
                } catch (e: Exception) {
                    result.error("NAVIGATION_UNAVAILABLE", "Could not open Android navigation.", null)
                }
            }
    }
}
