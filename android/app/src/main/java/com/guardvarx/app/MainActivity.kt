package com.guardvarx.app

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.guardvarx.app.core.GuardVarXTheme
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.transport.GuardService
import com.guardvarx.app.transport.NotificationHelper
import com.guardvarx.app.transport.PermissionsHelper

class MainActivity : ComponentActivity() {
    private val store: GvStore by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        PermissionsHelper.syncAll(this, store.perms)
        store.retryHardwareTransports()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store.attachContext(this)

        // Initialize Android system notification channels
        NotificationHelper.createChannels(this)

        // Start Foreground Service so offline mesh & BLE listeners stay alive when app is closed/in background
        GuardService.start(this)

        // Handle notification launch intents (incoming request or accepted connection)
        handleNotificationIntent(intent)

        checkAndRequestSystemPermissions()

        setContent {
            GuardVarXTheme {
                GuardVarXApp(store)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        intent ?: return
        val overlay = intent.getStringExtra("extra_overlay")
        val screen = intent.getStringExtra("extra_screen")
        val peerId = intent.getStringExtra("extra_peer_id") ?: ""

        if (!overlay.isNullOrBlank()) {
            store.open(overlay, mapOf("id" to peerId))
        } else if (!screen.isNullOrBlank()) {
            store.go(screen, mapOf("id" to peerId))
        }
    }

    private fun checkAndRequestSystemPermissions() {
        val needed = PermissionsHelper.getAllRequiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    override fun onResume() {
        super.onResume()
        store.isAppForeground = true
        PermissionsHelper.syncAll(this, store.perms)
        store.syncHardwareStates(this)
        store.retryHardwareTransports()
    }

    override fun onPause() {
        super.onPause()
        store.isAppForeground = false
        store.persist()
    }

    override fun onStop() {
        super.onStop()
        store.isAppForeground = false
        store.persist()
    }

    override fun onDestroy() {
        super.onDestroy()
        store.isAppForeground = false
        store.persist()
    }
}
