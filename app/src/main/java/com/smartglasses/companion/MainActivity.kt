package com.smartglasses.companion

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.smartglasses.companion.glasses.WearablesInit
import com.smartglasses.companion.session.SessionViewModel
import com.smartglasses.companion.ui.navigation.AppNav
import com.smartglasses.companion.ui.theme.GlassesTheme
import kotlinx.coroutines.launch

private const val TAG = "MainActivity"

class MainActivity : ComponentActivity() {
    private val viewModel: SessionViewModel by viewModels()

    private val androidPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val ready = grants.values.all { it }
            if (ready) {
                WearablesInit.initialize(this)
            }
            viewModel.refreshMicStatus()
        }

    private val wearablePermissionLauncher =
        registerForActivityResult(Wearables.RequestPermissionContract()) { result ->
            Log.d(TAG, "Wearable permission result: $result")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestAndroidPermissionsIfNeeded()
        setContent {
            GlassesTheme {
                AppNav(
                    viewModel = viewModel,
                    onRequestWearableCamera = {
                        lifecycleScope.launch {
                            WearablesInit.initialize(this@MainActivity)
                            wearablePermissionLauncher.launch(Permission.CAMERA)
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshMicStatus()
    }

    private fun requestAndroidPermissionsIfNeeded() {
        val needed =
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
            )
        val missing =
            needed.filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
        if (missing.isEmpty()) {
            WearablesInit.initialize(this)
        } else {
            androidPermissionLauncher.launch(missing.toTypedArray())
        }
    }
}
