package com.caprinelogic.relay.lib

import com.caprinelogic.relay.win32.Kernel32Ex
import com.caprinelogic.relay.win32.User32Ex
import com.sun.jna.platform.win32.*
import com.sun.jna.platform.win32.BaseTSD.SIZE_T
import java.nio.charset.StandardCharsets

object WindowsClipboard {
    private const val CF_UNICODETEXT = 13
    private const val GMEM_MOVEABLE = 0x0002
    private const val OPEN_CLIPBOARD_MAX_ATTEMPTS = 5
    private const val OPEN_CLIPBOARD_RETRY_DELAY_MS = 15L

    fun readText(): String? {
        requireWindows()

        val user32 = User32Ex.INSTANCE
        val kernel32 = Kernel32Ex.INSTANCE

        return withClipboard(owner = null) {
            if (!user32.IsClipboardFormatAvailable(CF_UNICODETEXT)) {
                return@withClipboard null
            }

            val memory = user32.GetClipboardData(CF_UNICODETEXT) ?: throw win32Error("GetClipboardData")
            val pointer = kernel32.GlobalLock(memory) ?: throw win32Error("GlobalLock")

            try {
                pointer.getWideString(0)
            } finally {
                kernel32.GlobalUnlock(memory)
            }
        }
    }

    fun writeText(text: String, owner: WinDef.HWND? = null) {
        requireWindows()

        val user32 = User32Ex.INSTANCE
        val kernel32 = Kernel32Ex.INSTANCE
        val bytes = (text + '\u0000').toByteArray(StandardCharsets.UTF_16LE)
        val memory = kernel32.GlobalAlloc(GMEM_MOVEABLE, SIZE_T(bytes.size.toLong()))
            ?: throw win32Error("GlobalAlloc")

        var transferred = false

        try {
            val pointer = kernel32.GlobalLock(memory) ?: throw win32Error("GlobalLock")
            try {
                pointer.write(0, bytes, 0, bytes.size)
            } finally {
                kernel32.GlobalUnlock(memory)
            }

            withClipboard(owner) {
                if (!user32.EmptyClipboard()) {
                    throw win32Error("EmptyClipboard")
                }

                if (user32.SetClipboardData(CF_UNICODETEXT, memory) == null) {
                    throw win32Error("SetClipboardData")
                }

                // Windows now owns the allocated memory.
                transferred = true
            }
        } finally {
            if (!transferred) {
                kernel32.GlobalFree(memory)
            }
        }
    }

    fun listen(
        onError: (Throwable) -> Unit = {},
        onTextChanged: (String?) -> Unit,
    ): WindowsClipboardListener {
        return WindowsClipboardListener.start(onTextChanged, onError)
    }

    internal fun requireWindows() {
        check(System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
            "WindowsClipboard is only supported on Windows."
        }
    }

    private inline fun <T> withClipboard(owner: WinDef.HWND?, block: () -> T): T {
        val user32 = User32Ex.INSTANCE
        openClipboardWithRetry(user32, owner)

        return try {
            block()
        } finally {
            user32.CloseClipboard()
        }
    }

    private fun openClipboardWithRetry(user32: User32Ex, owner: WinDef.HWND?) {
        var lastError = 0
        repeat(OPEN_CLIPBOARD_MAX_ATTEMPTS) { attempt ->
            if (user32.OpenClipboard(owner)) {
                return
            }

            lastError = Kernel32.INSTANCE.GetLastError()
            if (lastError != WinError.ERROR_ACCESS_DENIED || attempt == OPEN_CLIPBOARD_MAX_ATTEMPTS - 1) {
                throw IllegalStateException("OpenClipboard failed (Win32 error $lastError)")
            }

            Thread.sleep(OPEN_CLIPBOARD_RETRY_DELAY_MS)
        }

        throw IllegalStateException("OpenClipboard failed (Win32 error $lastError)")
    }

    private fun win32Error(operation: String): IllegalStateException {
        val error = Kernel32.INSTANCE.GetLastError()
        return IllegalStateException("$operation failed (Win32 error $error)")
    }
}
