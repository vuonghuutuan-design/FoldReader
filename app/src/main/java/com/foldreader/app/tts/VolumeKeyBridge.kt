package com.foldreader.app.tts

/**
 * Lightweight bridge allowing [com.foldreader.app.MainActivity] to forward Volume Up/Down presses
 * to the active reader screen for page turns (automatically bypassed when TTS is speaking).
 */
object VolumeKeyBridge {
    @Volatile
    var isTtsSpeaking: Boolean = false

    @Volatile
    var onVolumeKey: ((isNext: Boolean) -> Boolean)? = null
}
