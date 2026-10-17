package com.guardvarx.app.transport

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.guardvarx.app.data.Perm

/**
 * Phase 2 Android runtime permissions helper.
 * Maps GuardVarX permission keys ("nearby", "mic", "camera", "location", "notif")
 * to actual Android Manifest runtime permissions.
 */
object PermissionsHelper {

    fun getManifestPermissions(key: String): List<String> {
        return when (key) {
            "nearby" -> {
                val list = mutableListOf<String>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    list.add(Manifest.permission.BLUETOOTH_SCAN)
                    list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
                    list.add(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    list.add(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    list.add(Manifest.permission.NEARBY_WIFI_DEVICES)
                }
                list
            }
            "mic" -> listOf(Manifest.permission.RECORD_AUDIO)
            "camera" -> listOf(Manifest.permission.CAMERA)
            "location" -> listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            "notif" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    emptyList()
                }
            }
            else -> emptyList()
        }
    }

    fun getAllRequiredPermissions(): List<String> {
        val keys = listOf("nearby", "mic", "camera", "location", "notif")
        return keys.flatMap { getManifestPermissions(it) }.distinct()
    }

    fun checkPermission(context: Context, key: String): Perm {
        val perms = getManifestPermissions(key)
        if (perms.isEmpty()) return Perm.Granted

        val allGranted = perms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        return if (allGranted) Perm.Granted else Perm.Denied
    }

    fun syncAll(context: Context, map: MutableMap<String, Perm>) {
        listOf("nearby", "mic", "camera", "location", "notif").forEach { key ->
            map[key] = checkPermission(context, key)
        }
    }
}
