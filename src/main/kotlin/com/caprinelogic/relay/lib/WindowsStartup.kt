package com.caprinelogic.relay.lib

import com.caprinelogic.relay.APP_NAME
import com.caprinelogic.relay.APP_RUN_REGISTRY_PATH
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.nio.file.Path
import kotlin.io.path.name

object WindowsStartup {
    private val rootKey = WinReg.HKEY_CURRENT_USER

    fun executablePath(): Path? {
        val command = ProcessHandle.current().info().command().orElse(null) ?: return null
        val path = Path.of(command)
        val fileName = path.name.lowercase()
        if (!fileName.endsWith(".exe") || fileName == "java.exe" || fileName == "javaw.exe") {
            return null
        }

        return path
    }

    fun isSupported(): Boolean = executablePath() != null

    fun isEnabled(): Boolean {
        if (!Advapi32Util.registryKeyExists(rootKey, APP_RUN_REGISTRY_PATH)) {
            return false
        }

        return Advapi32Util.registryValueExists(rootKey, APP_RUN_REGISTRY_PATH, APP_NAME)
    }

    fun setEnabled(enabled: Boolean) {
        if (enabled) {
            val exePath = requireNotNull(executablePath()) {
                "Windows startup registration is only available from the packaged executable"
            }

            Advapi32Util.registryCreateKey(rootKey, APP_RUN_REGISTRY_PATH)
            Advapi32Util.registrySetStringValue(
                rootKey,
                APP_RUN_REGISTRY_PATH,
                APP_NAME,
                "\"$exePath\""
            )
        } else if (isEnabled()) {
            Advapi32Util.registryDeleteValue(rootKey, APP_RUN_REGISTRY_PATH, APP_NAME)
        }
    }
}
