package com.foldreader.app

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.ScreenOrientationLock
import com.foldreader.app.foldable.FoldableStateObserver
import com.foldreader.app.tts.VolumeKeyBridge
import com.foldreader.app.ui.navigation.FoldReaderNav
import com.foldreader.app.ui.theme.FoldReaderTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var incomingFileUri by mutableStateOf<Uri?>(null)
    private var volumeKeysEnabled: Boolean = false
    private var autoCloseMinutes: Int = 10
    private var autoCloseJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingFileUri = extractViewUri(intent)

        val app = application as FoldReaderApp
        val foldStateFlow = FoldableStateObserver.observe(this)

        setContent {
            val foldState by foldStateFlow.collectAsStateWithLifecycle(initialValue = FoldState())
            val preferences by app.preferencesStore.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = ReadingPreferences())

            LaunchedEffect(preferences.volumeKeysTurnPage, preferences.autoCloseBackgroundMinutes) {
                volumeKeysEnabled = preferences.volumeKeysTurnPage
                autoCloseMinutes = preferences.autoCloseBackgroundMinutes
            }

            LaunchedEffect(preferences.orientationLock) {
                requestedOrientation = when (preferences.orientationLock) {
                    ScreenOrientationLock.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    ScreenOrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    ScreenOrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }

            LaunchedEffect(preferences.brightnessOverride) {
                val lp = window.attributes
                lp.screenBrightness = if (preferences.brightnessOverride < 0f) {
                    WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                } else {
                    preferences.brightnessOverride.coerceIn(0.02f, 1f)
                }
                window.attributes = lp
            }

            LaunchedEffect(preferences.theme) {
                val isDark = preferences.theme.isDark
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            FoldReaderTheme(readerTheme = preferences.theme) {
                FoldReaderNav(
                    repository = app.bookRepository,
                    preferencesStore = app.preferencesStore,
                    preferences = preferences,
                    foldState = foldState,
                    incomingFileUri = incomingFileUri,
                    onIncomingFileHandled = { incomingFileUri = null }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        autoCloseJob?.cancel()
        autoCloseJob = null
    }

    override fun onStop() {
        super.onStop()
        autoCloseJob?.cancel()
        val mins = autoCloseMinutes
        if (mins > 0 && !VolumeKeyBridge.isTtsSpeaking) {
            autoCloseJob = lifecycleScope.launch {
                delay(mins * 60_000L)
                if (!VolumeKeyBridge.isTtsSpeaking) {
                    finishAndRemoveTask()
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (volumeKeysEnabled && !VolumeKeyBridge.isTtsSpeaking) {
            val handler = VolumeKeyBridge.onVolumeKey
            if (handler != null) {
                when (keyCode) {
                    KeyEvent.KEYCODE_VOLUME_DOWN -> if (handler(true)) return true
                    KeyEvent.KEYCODE_VOLUME_UP -> if (handler(false)) return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractViewUri(intent)?.let { incomingFileUri = it }
    }

    private fun extractViewUri(intent: Intent?): Uri? {
        return if (intent?.action == Intent.ACTION_VIEW) intent.data else null
    }
}
