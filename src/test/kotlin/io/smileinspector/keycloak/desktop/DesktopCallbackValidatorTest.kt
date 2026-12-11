package io.smileinspector.keycloak.desktop

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class DesktopCallbackValidatorTest : StringSpec({

    val schemes = listOf("smileinspector://", "smileviewer://", "meshinspector://")

    fun allowed(url: String?) = DesktopCallbackValidator.isAllowed(url, schemes)

    "the url the desktop actually sends is allowed" {
        allowed("smileinspector:///") shouldBe true
    }

    "every desktop scheme is allowed" {
        allowed("smileviewer:///") shouldBe true
        allowed("meshinspector:///") shouldBe true
    }

    "the scheme comparison ignores case" {
        allowed("SmileInspector:///") shouldBe true
    }

    "an unknown scheme is rejected" {
        allowed("evil://") shouldBe false
        allowed("https://evil.example.com/") shouldBe false
    }

    "a scheme that merely starts the same is rejected" {
        allowed("smileinspector.evil://") shouldBe false
        allowed("smileinspectorx://") shouldBe false
    }

    "a missing or blank url is rejected" {
        allowed(null) shouldBe false
        allowed("") shouldBe false
        allowed("   ") shouldBe false
    }

    "whitespace and control characters are rejected so the windows argument cannot be split" {
        allowed("smileinspector:/// --extra") shouldBe false
        allowed("smileinspector:///\nx") shouldBe false
        allowed("smileinspector:///\tx") shouldBe false
    }
})
