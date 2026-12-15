package com.caprinelogic.relay

import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.*

fun Widget.onSelection(listener: Listener) {
    addListener(SWT.Selection, listener)
}

fun Widget.onClick(listener: Listener) = onSelection(listener)

fun Shell.onClose(listener: Listener) {
    addListener(SWT.Close, listener)
}

fun Shell.onIconify(listener: Listener) {
    addListener(SWT.Iconify, listener)
}

fun TrayItem.onMenuDetect(listener: Listener) {
    addListener(SWT.MenuDetect, listener)
}

fun TrayItem.onDefaultSelection(listener: Listener) {
    addListener(SWT.DefaultSelection, listener)
}
