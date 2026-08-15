package com.smartglasses.companion.glasses

import android.app.Activity
import android.content.Context
import android.util.Log
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.WearablesError

private const val TAG = "WearablesInit"

object WearablesInit {
    @Volatile
    var initialized: Boolean = false
        private set

    fun initialize(context: Context): Boolean {
        if (initialized) return true
        return try {
            var ok = true
            Wearables.initialize(context.applicationContext).onFailure { error, _ ->
                if (error != WearablesError.ALREADY_INITIALIZED) {
                    Log.e(TAG, "Wearables.initialize failed: ${error.description}")
                    ok = false
                }
            }
            initialized = ok
            if (ok) {
                Log.d(TAG, "Wearables SDK initialized")
            }
            ok
        } catch (e: Exception) {
            Log.e(TAG, "Wearables.initialize threw", e)
            false
        }
    }

    fun startRegistration(activity: Activity) {
        Wearables.startRegistration(activity)
    }

    fun startUnregistration(activity: Activity) {
        Wearables.startUnregistration(activity)
    }

    suspend fun cameraPermissionGranted(): Boolean {
        return try {
            var granted = false
            Wearables.checkPermissionStatus(Permission.CAMERA)
                .onSuccess { granted = it == PermissionStatus.Granted }
                .onFailure { error, _ -> Log.w(TAG, "checkPermissionStatus: ${error.description}") }
            granted
        } catch (e: Exception) {
            Log.w(TAG, "checkPermissionStatus: ${e.message}")
            false
        }
    }
}
