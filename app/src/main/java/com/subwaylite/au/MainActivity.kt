package com.subwaylite.au

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.subwaylite.au.data.PreferencesStore
import com.subwaylite.au.data.RemoteRepository
import com.subwaylite.au.data.RouteEngine
import com.subwaylite.au.data.SubwayDatabase
import com.subwaylite.au.ui.SubwayApp

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = SubwayDatabase(this)
        val routeEngine = RouteEngine(db)
        val remote = RemoteRepository(this)
        val prefs = PreferencesStore(this)
        val initialTab = intent?.getStringExtra("target_tab")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        setContent {
            SubwayApp(
                db = db,
                routeEngine = routeEngine,
                remote = remote,
                prefs = prefs,
                initialTab = initialTab,
                onRequestLocationPermission = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            )
        }
    }
}
