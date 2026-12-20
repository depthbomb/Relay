package com.caprinelogic.relay

class Helpers {
    companion object {
        fun resource(path: String) = requireNotNull(javaClass.getResourceAsStream(path)) {
            "Missing app resource: $path"
        }
    }
}
