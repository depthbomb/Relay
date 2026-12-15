package com.caprinelogic.relay.lib

import com.caprinelogic.relay.APP_NAME
import com.caprinelogic.relay.APP_ORG
import java.nio.file.Path

internal object AppPaths {
    val dataDirectory: Path by lazy {
        val appData = System.getenv("APPDATA") ?: throw IllegalStateException("APPDATA environment variable is not set")
        Path.of(appData, APP_ORG, APP_NAME)
    }
}
