package com.caprinelogic.relay.ui

import com.caprinelogic.relay.Helpers
import com.caprinelogic.relay.extensions.setCenterLocation
import com.caprinelogic.relay.generated.BuildConfig
import org.eclipse.swt.SWT
import org.eclipse.swt.graphics.*
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.program.Program
import org.eclipse.swt.widgets.*

class AboutWindow(display: Display) {
    private val windowIcon by lazy { getIconFromResources(display, 32) }
    private val appIcon by lazy { getIconFromResources(display, 48) }

    private val shell by lazy {
        Shell(display, SWT.DIALOG_TRIM).apply {
            text = "About Relay"
            image = windowIcon
            addDisposeListener {
                windowIcon.dispose()
                appIcon.dispose()
            }
            layout = GridLayout(2, false).apply {
                marginWidth = 20
                marginHeight = 20
                horizontalSpacing = 18
                verticalSpacing = 12
            }
        }
    }

    init {
        Label(shell, SWT.NONE).apply {
            image = appIcon
            layoutData = GridData(SWT.CENTER, SWT.TOP, false, false)
        }

        val infoContainer = Composite(shell, SWT.NONE).apply {
            layout = GridLayout(1, false).apply {
                marginWidth = 0
                marginHeight = 0
                verticalSpacing = 6
            }
            layoutData = GridData(SWT.FILL, SWT.TOP, true, false)
        }

        Label(infoContainer, SWT.NONE).apply {
            text = "Relay"
            val baseFont = font.fontData[0]
            val boldFont = Font(display, FontData(baseFont.name, (baseFont.height + 3).toInt(), SWT.BOLD))
            font = boldFont
            addDisposeListener { boldFont.dispose() }
        }

        Link(infoContainer, SWT.NONE).apply {
            text = "v$APP_VERSION.<a href=\"$APP_COMMIT_URL\">${APP_GIT_HASH.take(7)}</a> ($APP_BUILD_DATE)"
            addListener(SWT.Selection) {
                Program.launch(APP_COMMIT_URL)
            }
        }

        Label(infoContainer, SWT.WRAP).apply {
            text = "Running on $APP_JDK_VENDOR $APP_JDK_VERSION"
            layoutData = GridData(SWT.FILL, SWT.TOP, true, false).apply {
                widthHint = 280
            }
        }

        Link(infoContainer, SWT.NONE).apply {
            text = "Source code available on <a href=\"#\">GitHub.</a>"
            layoutData = GridData(SWT.FILL, SWT.TOP, true, false)
            addListener(SWT.Selection) {
                Program.launch(APP_REPO_URL)
            }
        }

        Label(infoContainer, SWT.NONE).apply {
            text = APP_COPYRIGHT
            foreground = display.getSystemColor(SWT.COLOR_DARK_GRAY)
            layoutData = GridData(SWT.FILL, SWT.TOP, true, false).apply {
                verticalIndent = 8
            }
        }

        Label(shell, SWT.SEPARATOR or SWT.HORIZONTAL).apply {
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1).apply {
                verticalIndent = 8
            }
        }

        Button(shell, SWT.PUSH).apply {
            text = "OK"
            layoutData = GridData(SWT.RIGHT, SWT.CENTER, true, false, 2, 1).apply {
                widthHint = 85
            }
            shell.defaultButton = this
            addListener(SWT.Selection) { shell.close() }
        }

        shell.pack()
        shell.setCenterLocation(display)
    }

    fun open() {
        shell.open()
    }

    private fun getIconFromResources(display: Display, size: Int): Image {
        val provider = ImageDataProvider {
            Helpers.resource("/icons/relay_${size}x${size}.png").use { ImageData(it) }
        }

        return Image(display, provider)
    }

    companion object {
        const val APP_VERSION = BuildConfig.APP_VERSION
        const val APP_COPYRIGHT = BuildConfig.APP_COPYRIGHT
        const val APP_REPO_URL = BuildConfig.APP_REPO_URL
        const val APP_COMMIT_URL = BuildConfig.APP_COMMIT_URL
        const val APP_GIT_HASH = BuildConfig.APP_GIT_HASH
        const val APP_BUILD_DATE = BuildConfig.APP_BUILD_DATE
        const val APP_JDK_VENDOR = BuildConfig.APP_JDK_VENDOR
        const val APP_JDK_VERSION = BuildConfig.APP_JDK_VERSION

        private var instance: AboutWindow? = null

        fun show(display: Display) {
            val current = instance
            if (current == null || current.shell.isDisposed) {
                instance = AboutWindow(display).also { it.open() }
            } else {
                current.shell.setActive()
            }
        }
    }
}
