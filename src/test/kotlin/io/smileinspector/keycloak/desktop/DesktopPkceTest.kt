package io.smileinspector.keycloak.desktop

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.security.MessageDigest
import java.util.Base64

class DesktopPkceTest : StringSpec({

    "the challenge is the unpadded base64url sha-256 of the verifier" {
        val pkce = DesktopPkce.generate()

        val expected = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(pkce.verifier.toByteArray(Charsets.US_ASCII)),
        )

        pkce.challenge shouldBe expected
    }

    "the verifier is url safe and within the rfc 7636 length limits" {
        val verifier = DesktopPkce.generate().verifier

        verifier.length shouldBe 43
        verifier.all { it.isLetterOrDigit() || it == '-' || it == '_' } shouldBe true
    }

    "two generated verifiers differ" {
        DesktopPkce.generate().verifier shouldNotBe DesktopPkce.generate().verifier
    }

    "challengeFor matches the known rfc 7636 appendix b vector" {
        DesktopPkce.challengeFor("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk") shouldBe
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
    }

    "randomToken produces distinct url safe values" {
        val a = DesktopPkce.randomToken()
        val b = DesktopPkce.randomToken()

        a shouldNotBe b
        a.length shouldBe 43
        a.all { it.isLetterOrDigit() || it == '-' || it == '_' } shouldBe true
    }
})
