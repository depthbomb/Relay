package com.caprinelogic.relay.extensions

import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.*

fun Shell.popupMenu(init: Menu.() -> Unit) = Menu(this, SWT.POP_UP).apply(init)

fun Shell.onClose(listener: Listener) {
    addListener(SWT.Close, listener)
}

fun Shell.onIconify(listener: Listener) {
    addListener(SWT.Iconify, listener)
}

fun Shell.setCenterLocation(display: Display) {
    val primaryMonitor = display.getPrimaryMonitor()
    val bounds = primaryMonitor.bounds
    val rect = getBounds()

    val x = bounds.x + (bounds.width - rect.width) / 2
    val y = bounds.y + (bounds.height - rect.height) / 2

    setLocation(x, y)
}
