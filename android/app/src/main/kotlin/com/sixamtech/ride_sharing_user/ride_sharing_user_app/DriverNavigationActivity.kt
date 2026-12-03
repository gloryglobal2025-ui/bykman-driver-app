package com.bykmandriver.glorytech

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import com.google.android.gms.maps.GoogleMap
import com.google.android.libraries.navigation.AudioGuidanceSettings
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationView
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.Waypoint
import java.util.Locale

/** Navigation owns no trip state: exit returns to the existing Flutter trip screen. */
class DriverNavigationActivity : Activity() {
    private var navView: NavigationView? = null
    private var navigator: Navigator? = null
    private var muted = false
    private var initializing = false
    private var closing = false
    private lateinit var muteButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        muted = savedInstanceState?.getBoolean("muted") ?: false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        layout.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        val controls = LinearLayout(this)
        controls.addView(Button(this).apply {
            text = "Return to trip"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        muteButton = Button(this).apply {
            text = if (muted) "Unmute voice" else "Mute voice"
            isEnabled = false
            setOnClickListener {
                muted = !muted
                applyAudio()
                text = if (muted) "Unmute voice" else "Mute voice"
            }
        }
        controls.addView(muteButton, LinearLayout.LayoutParams(0, -2, 1f))
        layout.addView(controls)
        setContentView(layout)
        val lat = intent.getDoubleExtra("latitude", Double.NaN)
        val lng = intent.getDoubleExtra("longitude", Double.NaN)
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            fail("Trip coordinates are missing or invalid.")
            return
        }
        // Google documents voice language as device-controlled, not a Navigator setting.
        if (Locale.getDefault().language != "en") {
            fail("English spoken navigation requires the device language to be English. Change it in Android Settings, then reopen navigation.")
            return
        }
        val metadata = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData
        val key = metadata?.getString("com.google.android.geo.API_KEY")
        if (key.isNullOrBlank() || key == "YOUR_MAP_KEY_HERE" || key == "DEFAULT_API_KEY") {
            fail("Navigation is not configured. The app administrator must supply an Android-restricted Google Navigation SDK key.")
            return
        }
        navView = NavigationView(this).also {
            layout.addView(it, LinearLayout.LayoutParams(-1, 0, 1f))
            it.onCreate(savedInstanceState?.getBundle("navigationView"))
        }
    }

    override fun onResume() {
        super.onResume()
        navView?.onResume()
        if (navView == null || closing || initializing || navigator != null) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION), 731)
        } else {
            initializeNavigator()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 731 || closing) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            initializeNavigator()
        } else {
            fail("Precise location permission is required. Enable it in Android app settings and try again.")
        }
    }

    private fun initializeNavigator() {
        if (initializing || closing || navigator != null) return
        initializing = true
        try {
            NavigationApi.getNavigator(this, object : NavigationApi.NavigatorListener {
                override fun onNavigatorReady(value: Navigator) {
                    runOnUiThread {
                        initializing = false
                        if (closing || isFinishing || isDestroyed) {
                            value.stopGuidance()
                            value.clearDestinations()
                            value.cleanup()
                            return@runOnUiThread
                        }
                        navigator = value
                        value.setTaskRemovedBehavior(Navigator.TaskRemovedBehavior.QUIT_SERVICE)
                        navView?.setNavigationUiEnabled(true)
                        navView?.getMapAsync { map ->
                            if (!closing) map.followMyLocation(GoogleMap.CameraPerspective.TILTED)
                        }
                        try {
                            val waypoint = Waypoint.builder()
                                .setLatLng(intent.getDoubleExtra("latitude", Double.NaN),
                                    intent.getDoubleExtra("longitude", Double.NaN))
                                .setTitle("Trip stop").build()
                            value.setDestination(waypoint, RoutingOptions()
                                .travelMode(RoutingOptions.TravelMode.DRIVING)
                                .locationTimeoutMs(30000))
                                .setOnResultListener { status ->
                                    runOnUiThread {
                                        if (closing || isFinishing || isDestroyed) return@runOnUiThread
                                        if (status == Navigator.RouteStatus.OK) {
                                            applyAudio()
                                            muteButton.isEnabled = true
                                            value.startGuidance()
                                        } else {
                                            fail("Could not calculate a route: $status. Check connectivity and GPS, then reopen navigation.")
                                        }
                                    }
                                }
                        } catch (e: Exception) {
                            fail("Could not start navigation. Check the destination and Navigation SDK configuration.")
                        }
                    }
                }

                override fun onError(errorCode: Int) {
                    runOnUiThread {
                        initializing = false
                        val message = when (errorCode) {
                            NavigationApi.ErrorCode.NOT_AUTHORIZED ->
                                "Navigation key is not authorized. Ask the administrator to check Navigation SDK access, billing, package name and signing-certificate restrictions."
                            NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED ->
                                "Google Navigation terms were not accepted. Reopen navigation to try again."
                            NavigationApi.ErrorCode.NETWORK_ERROR ->
                                "Navigation initialization failed. Check internet connectivity and try again."
                            NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING ->
                                "Precise location permission is required for navigation."
                            else -> "Navigation is unavailable (SDK error $errorCode). Check Google Play services and configuration."
                        }
                        fail(message)
                    }
                }
            })
        } catch (e: Exception) {
            initializing = false
            fail("Navigation SDK could not initialize. Check Google Play services and app configuration.")
        }
    }

    private fun applyAudio() {
        navigator?.setAudioGuidanceSettings(AudioGuidanceSettings.builder()
            .setGuidanceMode(if (muted) AudioGuidanceSettings.GuidanceMode.SILENT
                else AudioGuidanceSettings.GuidanceMode.VOICE_ALERTS_AND_GUIDANCE)
            .setBluetoothAudioEnabled(true).build())
    }

    private fun stopNavigation() {
        navigator?.let {
            it.stopGuidance()
            it.clearDestinations()
            it.cleanup()
        }
        navigator = null
    }

    private fun fail(message: String) {
        if (closing || isFinishing || isDestroyed) return
        closing = true
        stopNavigation()
        AlertDialog.Builder(this).setTitle("Navigation unavailable").setMessage(message)
            .setPositiveButton("Return to trip") { _, _ -> finish() }
            .setOnCancelListener { finish() }.show()
    }

    override fun finish() {
        closing = true
        stopNavigation()
        super.finish()
    }

    override fun onStart() { super.onStart(); navView?.onStart() }
    override fun onPause() { navView?.onPause(); super.onPause() }
    override fun onStop() { navView?.onStop(); super.onStop() }
    override fun onDestroy() {
        closing = true
        stopNavigation()
        navView?.onDestroy()
        navView = null
        super.onDestroy()
    }
    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        navView?.onConfigurationChanged(config)
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("muted", muted)
        val viewState = Bundle()
        navView?.onSaveInstanceState(viewState)
        outState.putBundle("navigationView", viewState)
    }
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        navView?.onTrimMemory(level)
    }
}
