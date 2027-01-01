package com.minimallauncher

import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val launcher: Launcher by viewModels()
    private var isDefault by mutableStateOf(false)

    private val askRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { checkDefault() }

    private val clock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = launcher.tick()
    }
    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = launcher.reloadApps()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packages, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent { Root(launcher, isDefault, ::askToBeDefault) }
    }

    override fun onStart() {
        super.onStart()
        val ticks = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, clock, ticks, ContextCompat.RECEIVER_NOT_EXPORTED)
        launcher.tick()
        launcher.checkForUpdate()
    }

    override fun onResume() {
        super.onResume()
        checkDefault()
    }

    override fun onStop() {
        unregisterReceiver(clock)
        launcher.closeGate() // Leaving cancels a wait, so an app never opens by itself later.
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(packages)
        super.onDestroy()
    }

    /** The Home button while the launcher is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) launcher.goHome()
    }

    private fun checkDefault() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        isDefault = packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == packageName
    }

    private fun askToBeDefault() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                val asked = runCatching { askRole.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                if (asked.isSuccess) return
            }
        }
        launcher.start(Intent(Settings.ACTION_HOME_SETTINGS), "Choose the home app in your phone's Settings")
    }
}
