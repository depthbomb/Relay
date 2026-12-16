package com.caprinelogic.relay.ui

import com.caprinelogic.relay.APP_NAME
import com.caprinelogic.relay.extensions.*
import com.caprinelogic.relay.lib.*
import org.eclipse.swt.SWT
import org.eclipse.swt.graphics.*
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.widgets.*
import kotlin.math.max

private val Throwable.displayMessage: String
    get() = message ?: javaClass.simpleName

class RelayApplication {
    private val defaultXRewriteHosts = listOf(
        "fixvx.com",
        "vxtwitter.com",
    )
    private val defaultInstagramRewriteHosts = listOf(
        "oginstagram.com",
        "kkinstagram.com",
        "vxinstagram.com",
        "gginstagram.com",
    )

    private var xRewriteHosts: List<String> = defaultXRewriteHosts
    private var instagramRewriteHosts: List<String> = defaultInstagramRewriteHosts

    private lateinit var display: Display
    private lateinit var shell: Shell
    private lateinit var xCombo: Combo
    private lateinit var instagramCombo: Combo
    private lateinit var autoStartCheck: Button
    private lateinit var startMinimizedCheck: Button
    private lateinit var windowsStartupCheck: Button
    private lateinit var statusLabel: Label
    private lateinit var listenerButton: Button

    private var trayItem: TrayItem? = null
    private var trayMenu: Menu? = null
    private var trayListenerItem: MenuItem? = null
    private var trayIdleIcon: Image? = null
    private var trayListeningIcon: Image? = null
    private var hasTray: Boolean = false
    private var loadError: String? = null

    private var listener: WindowsClipboardListener? = null
    private var savedStartupEnabled = false

    @Volatile
    private var savedSettings = Settings()

    @Volatile
    private var lastWrittenClipboardText: String? = null

    fun run() {
        WindowsClipboard.requireWindows()

        val instanceGuard = SingleInstanceGuard.tryAcquire {
            if (::display.isInitialized && !display.isDisposed) {
                display.asyncExec { showWindow() }
            }
        } ?: return

        display = Display()
        shell = Shell(display, SWT.TITLE or SWT.CLOSE or SWT.MIN)

        val windowIcon = createAppIcon()
        try {
            hasTray = createTray()

            createWindow(windowIcon)

            shell.pack()

            val minWidth = max(MIN_WINDOW_WIDTH, shell.size.x)

            shell.minimumSize = Point(minWidth, shell.size.y)
            shell.setSize(minWidth, shell.size.y)
            shell.setCenterLocation(display)

            if (savedSettings.autoStartListener) {
                startListener()
            }

            loadError?.let { error ->
                val startFailed = savedSettings.autoStartListener && listener == null
                setStatus(if (startFailed) "$error\n${statusLabel.text}" else error)
            }

            if (hasTray && savedSettings.startMinimized) {
                minimizeToTray()
            } else {
                shell.open()
            }

            while (!shell.isDisposed) {
                if (!display.readAndDispatch()) {
                    display.sleep()
                }
            }
        } finally {
            stopListener()
            trayMenu?.dispose()
            trayItem?.dispose()
            trayIdleIcon?.dispose()
            trayListeningIcon?.dispose()
            windowIcon.dispose()
            display.dispose()
            instanceGuard.close()
        }
    }

    private fun createAppIcon(): Image {
        val provider = ImageDataProvider { zoom ->
            val targetSize = (16 * zoom) / 100
            val size = ICON_SIZES.firstOrNull { it >= targetSize } ?: ICON_SIZES.last()
            resource("/icons/relay_${size}x${size}.png").use { ImageData(it) }
        }

        return Image(display, provider)
    }

    private fun createTrayIcon(path: String): Image {
        return resource(path).use { Image(display, it) }
    }

    private fun createWindow(windowIcon: Image) {
        shell.text = APP_NAME
        shell.image = windowIcon
        shell.layout = GridLayout(1, false).apply {
            marginWidth = 8
            marginHeight = 8
            verticalSpacing = 6
        }

        xCombo = createHostPicker("X / Twitter post URLs")
        instagramCombo = createHostPicker("Instagram post URLs")

        val optionsGroup = Group(shell, SWT.NONE).apply {
            text = "Options"
            layout = GridLayout(1, false).apply {
                marginWidth = 6
                marginHeight = 4
                verticalSpacing = 4
            }
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
        }

        autoStartCheck = Button(optionsGroup, SWT.CHECK).apply {
            text = "Start listener automatically on launch"
            onClick { refreshStatus() }
        }

        startMinimizedCheck = Button(optionsGroup, SWT.CHECK).apply {
            text = "Start minimized to system tray"
            enabled = hasTray
            if (!hasTray) {
                toolTipText = "System tray is unavailable"
            }
            onClick { refreshStatus() }
        }

        windowsStartupCheck = Button(optionsGroup, SWT.CHECK).apply {
            text = "Launch Relay on Windows startup"
            enabled = WindowsStartup.isSupported()
            if (!enabled) {
                toolTipText = "Available when running from the packaged Relay.exe"
            }
            onClick { refreshStatus() }
        }

        val actions = Composite(shell, SWT.NONE).apply {
            layout = GridLayout(2, false).apply {
                marginWidth = 0
                marginHeight = 0
                horizontalSpacing = 6
            }
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
        }

        createButton(actions, listOf(SAVE_LABEL)).apply {
            onClick { saveSelections() }
        }

        listenerButton = createButton(actions, listOf(START_LISTENER_LABEL, STOP_LISTENER_LABEL))
        listenerButton.onClick { toggleListener() }

        statusLabel = Label(shell, SWT.WRAP).apply {
            text = "Listener is off"
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
        }

        loadSelections()

        shell.onClose { event ->
            if (hasTray) {
                event.doit = false
                minimizeToTray()
            }
        }
        shell.onIconify {
            if (hasTray) {
                minimizeToTray()
            }
        }
    }

    private fun createHostPicker(labelText: String): Combo {
        val group = Group(shell, SWT.NONE).apply {
            text = labelText
            layout = GridLayout(1, false).apply {
                marginWidth = 6
                marginHeight = 4
                verticalSpacing = 3
            }
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
        }

        return Combo(group, SWT.DROP_DOWN or SWT.READ_ONLY).apply {
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
            onSelection { refreshStatus() }
        }
    }

    private fun comboItems(hosts: List<String>): Array<String> {
        return arrayOf(DISABLED_LABEL, ClipboardUrlRewriter.RANDOM_HOST, *hosts.toTypedArray())
    }

    private fun createButton(parent: Composite, labels: List<String>): Button {
        val button = Button(parent, SWT.PUSH)
        val maxWidth = labels.maxOf { label ->
            button.text = label
            button.computeSize(SWT.DEFAULT, SWT.DEFAULT).x
        }

        button.text = labels.first()
        button.layoutData = GridData().apply {
            widthHint = maxWidth + BUTTON_HORIZONTAL_PADDING * 2
        }

        return button
    }

    private fun loadSelections() {
        var customHostsError: String? = null
        var settingsError: String? = null
        val customHosts = try {
            CustomHostsStore.load()
        } catch (error: Exception) {
            AppLogger.error("Could not load custom hosts", error)
            customHostsError = "Could not load custom hosts: ${error.displayMessage}"
            null
        }

        try {
            savedSettings = SettingsStore.load()
        } catch (error: Exception) {
            AppLogger.error("Could not load settings", error)
            savedSettings = Settings()
            settingsError = "Could not load settings: ${error.displayMessage}"
        }

        val fallbackX = customHosts?.x ?: fixedHost(savedSettings.xHost)
        val fallbackInstagram = customHosts?.instagram ?: fixedHost(savedSettings.instagramHost)

        xRewriteHosts = CustomHostsStore.mergeHosts(defaultXRewriteHosts, fallbackX)
        instagramRewriteHosts = CustomHostsStore.mergeHosts(defaultInstagramRewriteHosts, fallbackInstagram)
        xCombo.setItems(*comboItems(xRewriteHosts))
        instagramCombo.setItems(*comboItems(instagramRewriteHosts))

        applyHostSelection(xCombo, savedSettings.xHost)
        applyHostSelection(instagramCombo, savedSettings.instagramHost)

        autoStartCheck.selection = savedSettings.autoStartListener
        startMinimizedCheck.selection = savedSettings.startMinimized

        if (customHosts != null && settingsError == null) {
            // Align runtime state with UI if a previously saved custom host was removed from custom-hosts.json.
            savedSettings = currentFormSettings()
        }

        savedStartupEnabled = runCatching { WindowsStartup.isEnabled() }
            .onFailure { AppLogger.error("Could not read Windows startup setting", it) }
            .getOrDefault(false)
        windowsStartupCheck.selection = savedStartupEnabled

        loadError = settingsError ?: customHostsError
    }

    private fun fixedHost(host: String?): List<String> = listOfNotNull(
        host?.takeUnless { it.equals(ClipboardUrlRewriter.RANDOM_HOST, ignoreCase = true) },
    )

    private fun applyHostSelection(combo: Combo, host: String?) {
        if (host == null) {
            combo.select(0)
            return
        }

        val index = combo.items.indexOfFirst { it.equals(host, ignoreCase = true) }
        combo.select(if (index < 0) 0 else index)
    }

    private fun selectedHost(combo: Combo): String? {
        return combo.text.takeUnless { it.isBlank() || it == DISABLED_LABEL }
    }

    private fun currentFormSettings(): Settings {
        return Settings(
            xHost = selectedHost(xCombo),
            instagramHost = selectedHost(instagramCombo),
            autoStartListener = autoStartCheck.selection,
            startMinimized = startMinimizedCheck.selection,
        )
    }

    private fun hasUnsavedChanges(): Boolean {
        return currentFormSettings() != savedSettings ||
            (windowsStartupCheck.enabled && windowsStartupCheck.selection != savedStartupEnabled)
    }

    private fun listenerStatusText(): String {
        return if (listener == null) "Listener is off" else "Listener is on"
    }

    private fun refreshStatus() {
        if (hasUnsavedChanges()) {
            val message = if (listener == null) {
                "Unsaved changes - click Save to apply"
            } else {
                "${listenerStatusText()} (unsaved changes - click Save to apply)"
            }

            setStatus(message)
        } else {
            setStatus(listenerStatusText())
        }
    }

    private fun saveSelections() {
        val nextSettings = currentFormSettings()
        try {
            SettingsStore.save(nextSettings)
            savedSettings = nextSettings

            if (windowsStartupCheck.enabled && windowsStartupCheck.selection != savedStartupEnabled) {
                WindowsStartup.setEnabled(windowsStartupCheck.selection)
                savedStartupEnabled = windowsStartupCheck.selection
            }

            setStatus("Settings saved")
        } catch (error: Exception) {
            AppLogger.error("Could not save settings", error)
            setStatus("Could not save settings: ${error.displayMessage}")
        }
    }

    private fun createTray(): Boolean {
        val tray: Tray = display.systemTray ?: return false
        trayIdleIcon = createTrayIcon(TRAY_IDLE_ICON_PATH)
        trayListeningIcon = createTrayIcon(TRAY_LISTENING_ICON_PATH)

        val item = TrayItem(tray, SWT.NONE).apply {
            toolTipText = APP_NAME
            visible = false
        }
        trayItem = item

        val menu = Menu(shell, SWT.POP_UP)
        trayMenu = menu

        MenuItem(menu, SWT.PUSH).apply {
            text = "Show window"
            onClick { showWindow() }
        }
        trayListenerItem = MenuItem(menu, SWT.PUSH).apply {
            onClick { toggleListener() }
        }
        MenuItem(menu, SWT.SEPARATOR)
        MenuItem(menu, SWT.PUSH).apply {
            text = "Quit"
            onClick { shell.dispose() }
        }

        item.onMenuDetect {
            menu.setLocation(display.cursorLocation)
            menu.isVisible = true
        }
        item.onSelection { showWindow() }
        item.onDefaultSelection { showWindow() }

        updateTrayState()

        return true
    }

    private fun toggleListener() {
        if (listener == null) {
            startListener()
        } else {
            stopListener()
            refreshStatus()
        }
    }

    private fun startListener() {
        if (listener != null) {
            return
        }

        try {
            listener = WindowsClipboard.listen(
                onError = { error ->
                    AppLogger.error("Clipboard listener error", error)
                    if (!display.isDisposed) {
                        display.asyncExec {
                            if (!shell.isDisposed) {
                                setStatus("Clipboard error: ${error.displayMessage}")
                            }
                        }
                    }
                }
            ) { text ->
                if (text != null && text == lastWrittenClipboardText) {
                    lastWrittenClipboardText = null
                    return@listen
                }

                lastWrittenClipboardText = null

                (val xHost, val instagramHost) = savedSettings
                val rewritten = ClipboardUrlRewriter.rewrite(
                    text = text,
                    xTarget = ClipboardUrlRewriter.resolveTarget(xHost, xRewriteHosts),
                    instagramTarget = ClipboardUrlRewriter.resolveTarget(instagramHost, instagramRewriteHosts),
                )
                if (rewritten != null && rewritten != text) {
                    lastWrittenClipboardText = rewritten

                    try {
                        WindowsClipboard.writeText(rewritten)
                    } catch (error: Throwable) {
                        lastWrittenClipboardText = null
                        throw error
                    }
                }
            }

            listenerButton.text = STOP_LISTENER_LABEL

            refreshStatus()
        } catch (error: Exception) {
            AppLogger.error("Could not start listener", error)
            setStatus("Could not start listener: ${error.displayMessage}")
        }

        updateTrayState()
    }

    private fun stopListener() {
        listener?.close()
        listener = null
        lastWrittenClipboardText = null
        if (::listenerButton.isInitialized && !listenerButton.isDisposed) {
            listenerButton.text = START_LISTENER_LABEL
        }

        updateTrayState()
    }

    private fun updateTrayState() {
        val isListening = listener != null
        trayListenerItem?.takeIf { !it.isDisposed }?.text = if (isListening) {
            STOP_LISTENER_LABEL
        } else {
            START_LISTENER_LABEL
        }

        trayItem?.takeIf { !it.isDisposed }?.image = if (isListening) {
            trayListeningIcon
        } else {
            trayIdleIcon
        }
    }

    private fun setStatus(message: String) {
        if (!::statusLabel.isInitialized || statusLabel.isDisposed) {
            return
        }

        statusLabel.text = message
        shell.layout(true, true)

        val currentSize = shell.size
        if (currentSize.x > 0) {
            val preferredHeight = shell.computeSize(currentSize.x, SWT.DEFAULT).y
            if (preferredHeight > currentSize.y) {
                shell.setSize(currentSize.x, preferredHeight)
            }
        }
    }

    private fun minimizeToTray() {
        trayItem?.visible = true
        shell.visible = false
    }

    private fun showWindow() {
        if (shell.isDisposed) {
            return
        }

        trayItem?.visible = false
        shell.visible = true
        shell.minimized = false
        shell.forceActive()
    }

    private fun resource(path: String) = requireNotNull(javaClass.getResourceAsStream(path)) {
        "Missing app resource: $path"
    }

    private companion object {
        const val BUTTON_HORIZONTAL_PADDING = 8
        const val MIN_WINDOW_WIDTH = 360
        const val DISABLED_LABEL = "Disabled"
        const val SAVE_LABEL = "Save"
        const val START_LISTENER_LABEL = "Start listener"
        const val STOP_LISTENER_LABEL = "Stop listener"
        const val TRAY_IDLE_ICON_PATH = "/icons/tray-idle.ico"
        const val TRAY_LISTENING_ICON_PATH = "/icons/tray-listening.ico"
        val ICON_SIZES = listOf(16, 20, 24, 32, 40, 48, 64, 128, 256)
    }
}
