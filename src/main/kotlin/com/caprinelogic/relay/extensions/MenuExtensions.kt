package com.caprinelogic.relay.extensions

import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.Menu
import org.eclipse.swt.widgets.MenuItem

fun Menu.item(text: String = "", action: () -> Unit) =
    MenuItem(this, SWT.PUSH).apply {
        this.text = text
        onClick { action() }
    }

fun Menu.separator() = MenuItem(this, SWT.SEPARATOR)

fun Menu.popUpAtCursor() {
    setLocation(display.cursorLocation)
    isVisible = true
}
