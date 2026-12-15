package com.caprinelogic.relay.win32

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.win32.W32APIOptions

interface User32Ex : User32 {
    fun OpenClipboard(hwnd: HWND?): Boolean
    fun CloseClipboard(): Boolean
    fun EmptyClipboard(): Boolean

    fun IsClipboardFormatAvailable(format: Int): Boolean
    fun GetClipboardData(format: Int): Pointer?
    fun SetClipboardData(format: Int, memory: Pointer): Pointer?

    fun AddClipboardFormatListener(hwnd: HWND): Boolean
    fun RemoveClipboardFormatListener(hwnd: HWND): Boolean

    companion object {
        val INSTANCE: User32Ex = Native.load("user32", User32Ex::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}
