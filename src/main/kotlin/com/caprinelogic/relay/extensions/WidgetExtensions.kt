package com.caprinelogic.relay.extensions

import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.Listener
import org.eclipse.swt.widgets.Widget

fun Widget.onSelection(listener: Listener) {
    addListener(SWT.Selection, listener)
}

fun Widget.onClick(listener: Listener) = onSelection(listener)
