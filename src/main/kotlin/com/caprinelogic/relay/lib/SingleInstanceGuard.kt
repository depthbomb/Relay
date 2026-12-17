package com.caprinelogic.relay.lib

import com.caprinelogic.relay.APP_MUTEX_NAME
import com.caprinelogic.relay.APP_WAKE_EVENT_NAME
import com.sun.jna.platform.win32.*
import com.sun.jna.platform.win32.WinNT.HANDLE
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ensures only a single instance of Relay runs per user session and forwards
 * subsequent launches to a wake callback so the existing window can be shown.
 */
class SingleInstanceGuard private constructor(
    private val mutex: HANDLE,
    private val wakeEvent: HANDLE?,
    private val onSecondInstance: () -> Unit,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    private val watcherThread: Thread? = wakeEvent?.let { event ->
        Thread({
            val kernel32 = Kernel32.INSTANCE
            while (!closed.get()) {
                val result = kernel32.WaitForSingleObject(event, WinBase.INFINITE)
                if (closed.get() || result != WinBase.WAIT_OBJECT_0) {
                    break
                }

                onSecondInstance()
            }
        }, "relay-single-instance-wake").apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) {
            return
        }

        val kernel32 = Kernel32.INSTANCE
        if (wakeEvent != null) {
            kernel32.SetEvent(wakeEvent)
            watcherThread?.join(1_000)
            kernel32.CloseHandle(wakeEvent)
        }

        kernel32.CloseHandle(mutex)
    }

    companion object {
        private const val EVENT_MODIFY_STATE = 0x0002

        /**
         * Attempts to claim the single-instance mutex.
         * Returns null if another instance is already running (after signaling it to wake).
         */
        fun tryAcquire(onSecondInstance: () -> Unit): SingleInstanceGuard? {
            WindowsClipboard.requireWindows()

            val kernel32 = Kernel32.INSTANCE
            val mutex = kernel32.CreateMutex(null, false, APP_MUTEX_NAME) ?: return null

            if (kernel32.GetLastError() == WinError.ERROR_ALREADY_EXISTS) {
                signalExistingInstance(kernel32)
                kernel32.CloseHandle(mutex)
                return null
            }

            val wakeEvent = kernel32.CreateEvent(null, false, false, APP_WAKE_EVENT_NAME)
            return SingleInstanceGuard(mutex, wakeEvent, onSecondInstance)
        }

        private fun signalExistingInstance(kernel32: Kernel32) {
            val event = kernel32.OpenEvent(EVENT_MODIFY_STATE, false, APP_WAKE_EVENT_NAME) ?: return
            try {
                kernel32.SetEvent(event)
            } finally {
                kernel32.CloseHandle(event)
            }
        }
    }
}
