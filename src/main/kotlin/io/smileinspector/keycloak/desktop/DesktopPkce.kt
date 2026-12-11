package io.smileinspector.keycloak.desktop

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class DesktopPkce(val verifier: String, val challenge: String) {

    companion object {

        private const val TOKEN_BYTES = 32

        private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()

        fun generate(random: SecureRandom = SecureRandom()): DesktopPkce {
            val verifier = randomToken(random)
            return DesktopPkce(verifier, challengeFor(verifier))
        }

        fun challengeFor(verifier: String): String = encoder.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
        )

        fun randomToken(random: SecureRandom = SecureRandom()): String {
            val bytes = ByteArray(TOKEN_BYTES)
            random.nextBytes(bytes)
            return encoder.encodeToString(bytes)
        }
    }
}
