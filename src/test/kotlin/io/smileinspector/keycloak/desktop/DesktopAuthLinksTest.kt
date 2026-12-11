package io.smileinspector.keycloak.desktop

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

class DesktopAuthLinksTest : StringSpec({

    val base = "https://id.dev.example.com"

    "a trailing slash on the base url does not double up" {
        DesktopAuthLinks.redirectUri("$base/", "main") shouldBe
            "https://id.dev.example.com/realms/main/desktop-auth/callback"
        DesktopAuthLinks.tokenUrl("$base/", "main") shouldBe
            "https://id.dev.example.com/realms/main/protocol/openid-connect/token"
    }

    "the authorization url carries the code flow parameters" {
        val url = DesktopAuthLinks.authorizationUrl(
            baseUrl = base,
            realm = "main",
            clientId = "si-desktop",
            redirectUri = DesktopAuthLinks.redirectUri(base, "main"),
            state = "st4te",
            codeChallenge = "ch4llenge",
        )

        url shouldContain "https://id.dev.example.com/realms/main/protocol/openid-connect/auth?"
        url shouldContain "client_id=si-desktop"
        url shouldContain "response_type=code"
        url shouldContain "code_challenge=ch4llenge"
        url shouldContain "code_challenge_method=S256"
        url shouldContain "state=st4te"
        url shouldContain
            "redirect_uri=https%3A%2F%2Fid.dev.example.com%2Frealms%2Fmain%2Fdesktop-auth%2Fcallback"
    }

    "the scope keeps offline_access so the refresh token outlives the sso idle timeout" {
        DesktopAuthLinks.SCOPE shouldBe "openid profile email offline_access"

        DesktopAuthLinks.authorizationUrl(base, "main", "si-desktop", "https://x/cb", "s", "c") shouldContain
            "scope=openid+profile+email+offline_access"
    }

    "the deep link uses the keys the desktop parses" {
        DesktopAuthLinks.deepLink("smileinspector:///", "rt-value", "user@example.com") shouldBe
            "smileinspector:///?refresh-token=rt-value&email=user%40example.com"
    }

    "the deep link percent encodes spaces rather than using a plus" {
        val link = DesktopAuthLinks.deepLink("smileinspector:///", "a b", "c d@example.com")

        link shouldContain "refresh-token=a%20b"
        link shouldNotContain "+"
        link shouldNotContain " "
    }

    "the logout url points at the realm's openid-connect endpoint" {
        DesktopAuthLinks.logoutUrl("$base/", "main") shouldBe
            "https://id.dev.example.com/realms/main/protocol/openid-connect/logout"
    }
})
