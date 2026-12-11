package io.smileinspector.keycloak.desktop

object DesktopCallbackValidator {

    fun isAllowed(callbackUrl: String?, allowedSchemes: List<String>): Boolean {
        if (callbackUrl.isNullOrBlank()) return false
        if (callbackUrl.any { it.isWhitespace() || it.isISOControl() }) return false

        val normalized = callbackUrl.lowercase()
        return allowedSchemes.any { normalized.startsWith(it.lowercase()) }
    }
}
