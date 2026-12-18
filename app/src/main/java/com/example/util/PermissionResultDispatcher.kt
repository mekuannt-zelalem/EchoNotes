package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import java.util.concurrent.ConcurrentHashMap

/**
 * Routes runtime-permission results back to Compose callbacks.
 *
 * The Activity Result API generates request codes wider than 16 bits, which
 * FragmentActivity rejects ("Can only use lower 16 bits for requestCode").
 * EchoNotes needs FragmentActivity for BiometricPrompt, so microphone permission
 * is requested with a fixed, valid request code instead.
 */
object PermissionResultDispatcher {

    const val RECORD_AUDIO_REQUEST_CODE = 1001

    private val handlers = ConcurrentHashMap<Int, (Boolean) -> Unit>()

    fun register(requestCode: Int, handler: (Boolean) -> Unit) {
        handlers[requestCode] = handler
    }

    fun unregister(requestCode: Int) {
        handlers.remove(requestCode)
    }

    fun dispatch(requestCode: Int, granted: Boolean) {
        handlers.remove(requestCode)?.invoke(granted)
    }
}

/** Unwraps the Activity from a (possibly themed) Compose context. */
fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
