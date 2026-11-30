package com.example.ymediaplayer.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicLong

/**
 * Centralized toast & popup dispatcher that immediately replaces any active toast
 * instead of piling rapid taps into Android's sequential NotificationManagerService queue.
 *
 * When a user taps rapidly 5–6 times, older pending toasts are cancelled so only the latest
 * tap's message and duration take effect immediately, with zero delayed catch-up popups.
 */
object AppToast {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val latestRequestSeq = AtomicLong(0L)

    @Volatile
    private var activeToastRef: WeakReference<Toast>? = null

    fun show(
        context: Context,
        message: CharSequence,
        duration: Int = Toast.LENGTH_SHORT
    ) {
        if (message.isBlank()) return
        val appCtx = context.applicationContext ?: context
        val requestSeq = latestRequestSeq.incrementAndGet()

        val displayNow = Runnable {
            // Skip stale background-posted requests if a newer tap already arrived.
            if (requestSeq != latestRequestSeq.get()) return@Runnable
            activeToastRef?.get()?.cancel()
            val toast = Toast.makeText(appCtx, message, duration)
            activeToastRef = WeakReference(toast)
            toast.show()
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            displayNow.run()
        } else {
            mainHandler.post(displayNow)
        }
    }

    fun showLong(context: Context, message: CharSequence) {
        show(context, message, Toast.LENGTH_LONG)
    }

    fun cancelCurrent() {
        latestRequestSeq.incrementAndGet()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            activeToastRef?.get()?.cancel()
            activeToastRef = null
        } else {
            mainHandler.post {
                activeToastRef?.get()?.cancel()
                activeToastRef = null
            }
        }
    }
}

/**
 * Immediately replaces any active Compose Snackbar instead of waiting behind prior queued snackbars.
 */
suspend fun SnackbarHostState.showImmediate(
    message: String,
    actionLabel: String? = null,
    withDismissAction: Boolean = false,
    duration: SnackbarDuration = SnackbarDuration.Short
): SnackbarResult {
    currentSnackbarData?.dismiss()
    return showSnackbar(
        message = message,
        actionLabel = actionLabel,
        withDismissAction = withDismissAction,
        duration = duration
    )
}
