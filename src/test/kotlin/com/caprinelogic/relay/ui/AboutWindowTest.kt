package com.caprinelogic.relay.ui

import org.eclipse.swt.widgets.Display
import org.eclipse.swt.widgets.Label
import kotlin.test.Test
import kotlin.test.assertTrue

class AboutWindowTest {
    @Test
    fun disposingAboutWindowDisposesItsImages() {
        val display = Display()

        try {
            AboutWindow(display)

            val shell = display.shells.single()
            val images = listOfNotNull(
                shell.image,
                shell.children.filterIsInstance<Label>().single { it.image != null }.image,
            )

            shell.dispose()

            assertTrue(images.all { it.isDisposed }, "About window images must be disposed with the shell")
        } finally {
            display.dispose()
        }
    }
}