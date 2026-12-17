package com.caprinelogic.relay.lib

import com.caprinelogic.relay.win32.User32Ex
import com.sun.jna.platform.win32.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Listens for Windows clipboard changes on a dedicated thread.
 *
 * Callbacks run on that thread. Close this listener when it is no longer needed.
 */
class WindowsClipboardListener private constructor(
    private val onTextChanged: (String?) -> Unit,
    private val onError: (Throwable) -> Unit,
) : AutoCloseable {
    private val started = CompletableFuture<Unit>()
    private val closed = AtomicBoolean(false)
    private val className = "WindowsClipboardListener-${System.identityHashCode(this)}"
    private val thread = Thread(::runMessageLoop, "windows-clipboard-listener").apply {
        isDaemon = true
    }

    private lateinit var window: WinDef.HWND
    private var windowProcedure: WinUser.WindowProc? = null
    private var windowClass: WinUser.WNDCLASSEX? = null

    init {
        WindowsClipboard.requireWindows()
        thread.start()
        started.get()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) {
            return
        }

        if (::window.isInitialized) {
            User32Ex.INSTANCE.PostMessage(window, WM_CLOSE, WinDef.WPARAM(), WinDef.LPARAM())
        }

        if (Thread.currentThread() !== thread) {
            thread.join()
        }
    }

    private fun runMessageLoop() {
        var classRegistered = false
        var listenerRegistered = false
        var windowDestroyed = false

        try {
            val user32 = User32Ex.INSTANCE
            val module = Kernel32.INSTANCE.GetModuleHandle(null)
                ?: throw IllegalStateException("GetModuleHandle failed")

            val proc = WinUser.WindowProc { hwnd, message, wParam, lParam ->
                when (message) {
                    WM_CLIPBOARDUPDATE -> {
                        try {
                            onTextChanged(WindowsClipboard.readText())
                        } catch (error: Throwable) {
                            reportError(error)
                        }
                        WinDef.LRESULT(0)
                    }

                    WM_CLOSE -> {
                        user32.DestroyWindow(hwnd)
                        WinDef.LRESULT(0)
                    }

                    WM_DESTROY -> {
                        if (listenerRegistered) {
                            user32.RemoveClipboardFormatListener(hwnd)
                            listenerRegistered = false
                        }
                        windowDestroyed = true
                        user32.PostQuitMessage(0)
                        WinDef.LRESULT(0)
                    }

                    else -> user32.DefWindowProc(hwnd, message, wParam, lParam)
                }
            }

            windowProcedure = proc

            val wndClass = WinUser.WNDCLASSEX().apply {
                cbSize = size()
                lpfnWndProc = proc
                hInstance = module
                lpszClassName = className
            }
            windowClass = wndClass

            if (user32.RegisterClassEx(wndClass).toInt() == 0) {
                throw IllegalStateException("RegisterClassEx failed")
            }

            classRegistered = true

            window = user32.CreateWindowEx(
                0,
                className,
                "",
                0,
                0,
                0,
                0,
                0,
                null,
                null,
                module,
                null
            ) ?: throw IllegalStateException("CreateWindowEx failed (Win32 error ${Kernel32.INSTANCE.GetLastError()})")

            if (!user32.AddClipboardFormatListener(window)) {
                throw IllegalStateException("AddClipboardFormatListener failed (Win32 error ${Kernel32.INSTANCE.GetLastError()})")
            }

            listenerRegistered = true

            started.complete(Unit)

            val message = WinUser.MSG()
            while (true) {
                val result = user32.GetMessage(message, null, 0, 0)
                if (result == 0) {
                    break
                }

                if (result < 0) {
                    throw IllegalStateException(
                        "GetMessage failed (Win32 error ${Kernel32.INSTANCE.GetLastError()})"
                    )
                }

                user32.TranslateMessage(message)
                user32.DispatchMessage(message)
            }
        } catch (error: Throwable) {
            started.completeExceptionally(error)
            reportError(error)
        } finally {
            if (::window.isInitialized && !windowDestroyed) {
                if (listenerRegistered) {
                    User32Ex.INSTANCE.RemoveClipboardFormatListener(window)
                }

                User32Ex.INSTANCE.DestroyWindow(window)
            }

            if (classRegistered) {
                User32Ex.INSTANCE.UnregisterClass(
                    className,
                    Kernel32.INSTANCE.GetModuleHandle(null)
                )
            }

            windowProcedure = null
            windowClass = null
        }
    }

    private fun reportError(error: Throwable) {
        onError(error)
        thread.uncaughtExceptionHandler?.uncaughtException(thread, error)
    }

    companion object {
        private const val WM_CLOSE = 0x0010
        private const val WM_DESTROY = 0x0002
        private const val WM_CLIPBOARDUPDATE = 0x031D

        /** Starts listening and returns once the native listener is ready. */
        fun start(
            onTextChanged: (String?) -> Unit,
            onError: (Throwable) -> Unit = {},
        ): WindowsClipboardListener {
            return WindowsClipboardListener(onTextChanged, onError)
        }
    }
}
