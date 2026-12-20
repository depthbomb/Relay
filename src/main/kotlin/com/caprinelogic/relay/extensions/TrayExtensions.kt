package com.caprinelogic.relay.extensions

import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.Tray
import org.eclipse.swt.widgets.TrayItem

fun Tray.item(init: TrayItem.() -> Unit) = TrayItem(this, SWT.NONE).apply(init)
