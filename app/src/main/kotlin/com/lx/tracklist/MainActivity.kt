package com.lx.tracklist

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.lx.tracklist.ui.navigation.AppNavigation
import com.lx.tracklist.ui.theme.AppThemeBackgroundContainer
import com.lx.tracklist.ui.theme.LXTrackListTheme

import android.content.Intent
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.lx.tracklist.data.backup.AutoBackupManager
import com.lx.tracklist.data.remote.mal.MalAuthManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val AUTO_BACKUP_CHECK_INTERVAL_MS = 15L * 60L * 1000L

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleMalAuthIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Automatic backups: check when the app opens or returns to the foreground, then every 15 minutes
        // while it stays open, so a new interval (e.g. a new day) is picked up without reopening the app.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    AutoBackupManager.checkAndRun(applicationContext)
                    delay(AUTO_BACKUP_CHECK_INTERVAL_MS)
                }
            }
        }

        setContent {
            LXTrackListTheme {
                AppThemeBackgroundContainer {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = androidx.compose.ui.graphics.Color.Transparent
                    ) {
                        AppNavigation()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleMalAuthIntent(intent)
    }

    private fun handleMalAuthIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "lxtracklist" && uri.host == "mal-oauth") {
            intent.data = null // Clear so re-creations or config changes don't re-process the code

            val error = uri.getQueryParameter("error")
            if (!error.isNullOrBlank()) {
                val description = uri.getQueryParameter("error_description") ?: error
                val store = com.lx.tracklist.data.remote.mal.MalTokenStore(this)
                val userId = store.pendingAuthUserId
                store.pendingCodeVerifier = null
                MalAuthManager.authEvents.tryEmit(
                    com.lx.tracklist.data.remote.mal.MalAuthResult(
                        profileId = userId,
                        success = false,
                        errorMessage = "MAL authorization canceled: $description"
                    )
                )
                Toast.makeText(
                    this@MainActivity,
                    "MAL authorization canceled: $description",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            val code = uri.getQueryParameter("code")
            if (!code.isNullOrBlank()) {
                lifecycleScope.launch {
                    val result = MalAuthManager.handleAuthCallback(this@MainActivity, code)
                    result.onSuccess { (username, profileId) ->
                        val profileName = try {
                            LXApplication.instance.repository.getAllUsersSync().firstOrNull { it.id == profileId }?.name ?: "Profile"
                        } catch (_: Exception) {
                            "Profile"
                        }
                        Toast.makeText(
                            this@MainActivity,
                            "Connected to MyAnimeList as @$username for profile \"$profileName\"!",
                            Toast.LENGTH_LONG
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            "MyAnimeList connection failed: ${err.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }
}
