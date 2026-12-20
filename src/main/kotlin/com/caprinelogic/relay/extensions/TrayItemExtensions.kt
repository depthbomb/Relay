package com.caprinelogic.relay.extensions

import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.Listener
import org.eclipse.swt.widgets.TrayItem

fun TrayItem.onActivate(action: () -> Unit) {
    onSelection { action() }
    onDefaultSelection { action() }
}

fun TrayItem.onMenuDetect(listener: Listener) {
    addListener(SWT.MenuDetect, listener)
}

fun TrayItem.onDefaultSelection(listener: Listener) {
    addListener(SWT.DefaultSelection, listener)
}
