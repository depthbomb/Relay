package com.caprinelogic.relay.win32

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.BaseTSD.SIZE_T
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.win32.W32APIOptions

interface Kernel32Ex : Kernel32 {
    @Suppress("FunctionName") fun GlobalAlloc(flags: Int, bytes: SIZE_T): Pointer?
    @Suppress("FunctionName") fun GlobalLock(memory: Pointer): Pointer?
    @Suppress("FunctionName") fun GlobalUnlock(memory: Pointer): Boolean

    companion object {
        val INSTANCE: Kernel32Ex = Native.load("kernel32", Kernel32Ex::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}
