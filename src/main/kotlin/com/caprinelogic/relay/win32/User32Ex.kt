package com.caprinelogic.relay.win32

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.win32.W32APIOptions

interface User32Ex : User32 {
    @Suppress("FunctionName") fun OpenClipboard(hwnd: HWND?): Boolean
    @Suppress("FunctionName") fun CloseClipboard(): Boolean
    @Suppress("FunctionName") fun EmptyClipboard(): Boolean

    @Suppress("FunctionName") fun IsClipboardFormatAvailable(format: Int): Boolean
    @Suppress("FunctionName") fun GetClipboardData(format: Int): Pointer?
    @Suppress("FunctionName") fun SetClipboardData(format: Int, memory: Pointer): Pointer?

    @Suppress("FunctionName") fun AddClipboardFormatListener(hwnd: HWND): Boolean
    @Suppress("FunctionName") fun RemoveClipboardFormatListener(hwnd: HWND): Boolean

    companion object {
        val INSTANCE: User32Ex = Native.load("user32", User32Ex::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}
