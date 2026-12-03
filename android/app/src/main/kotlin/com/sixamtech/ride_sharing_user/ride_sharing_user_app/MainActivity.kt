package com.bykmandriver.glorytech

import android.content.Intent
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity: FlutterFragmentActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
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
