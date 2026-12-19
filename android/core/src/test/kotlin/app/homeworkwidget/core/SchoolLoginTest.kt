package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class SchoolLoginTest {
    private fun flow(passport: String = "pass-123", now: Long = NOW) = SchoolLoginFlow(SITE, passport, now)
    private fun callback(decoded: String, suffix: String = "") =
        "homeworkwidget://token=" + Base64.getEncoder().encodeToString(decoded.toByteArray()) + suffix

    private fun code(block: () -> Unit): String = try { block(); "none" } catch (e: SchoolLoginException) { e.code }

    @Test fun launchUrlUsesMoodleMobileServiceAndOurScheme() = assertEquals(
        "https://buelearning.hkbu.edu.hk/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=pass-123&urlscheme=homeworkwidget",
        flow().launchUrl,
    )

    @Test fun fingerprintIsMd5OfSiteAndPassport() = assertEquals("cf50f1506e6b7d990c322cc8c531090d", flow().fingerprint)

    @Test fun newPassportsAreRandomAndUrlSafe() {
        val a = SchoolLoginFlow.newPassport()
        assertNotEquals(a, SchoolLoginFlow.newPassport())
        assertTrue(a.length >= 32)
        assertTrue(Regex("^[A-Za-z0-9_-]+$").matches(a))
    }

    @Test fun validCallbackReturnsToken() {
        val f = flow()
        assertEquals("tok123", f.complete(callback(f.fingerprint + ":::tok123:::private"), NOW + 60))
    }

    @Test fun callbackWithoutPrivateTokenIsAccepted() {
        val f = flow()
        assertEquals("tok123", f.complete(callback(f.fingerprint + ":::tok123"), NOW + 60))
    }

    @Test fun trailingSlashIsIgnored() {
        val f = flow()
        assertEquals("tok123", f.complete(callback(f.fingerprint + ":::tok123", "/"), NOW + 60))
    }

    @Test fun percentEncodedPayloadIsAccepted() {
        val f = flow()
        val uri = callback(f.fingerprint + ":::tok12").replace("=", "%3D").replace("token%3D", "token=")
        assertEquals("tok12", f.complete(uri, NOW + 60))
    }

    @Test fun plusSignsStayPlus() {
        val f = flow()
        var token = "a"
        while (!Base64.getEncoder().encodeToString((f.fingerprint + ":::" + token).toByteArray()).contains('+')) token += ">"
        assertEquals(token, f.complete(callback(f.fingerprint + ":::" + token), NOW + 60))
    }

    @Test fun wrongFingerprintIsRejected() = assertEquals("wrong_flow", code { flow().complete(callback("0000:::tok123"), NOW + 60) })

    @Test fun expiredFlowIsRejected() {
        val f = flow()
        assertEquals("expired_flow", code { f.complete(callback(f.fingerprint + ":::tok123"), NOW + SchoolLoginFlow.LIFETIME_SECONDS + 1) })
    }

    @Test fun flowCanOnlyBeUsedOnce() {
        val f = flow()
        val uri = callback(f.fingerprint + ":::tok123")
        f.complete(uri, NOW + 1)
        assertEquals("expired_flow", code { f.complete(uri, NOW + 2) })
    }

    @Test fun malformedCallbacksAreRejected() {
        for (uri in listOf("academicos://token=YWJj", "homeworkwidget://token=", "homeworkwidget://token=!!!not-base64!!!", "homeworkwidget://other=YWJj", "", null))
            assertEquals(uri.toString(), "invalid_callback", code { flow().complete(uri, NOW + 60) })
    }

    @Test fun emptyTokenIsRejected() {
        val f = flow()
        assertEquals("invalid_callback", code { f.complete(callback(f.fingerprint + ":::"), NOW + 60) })
    }

    @Test fun overlongCallbackIsRejected() =
        assertEquals("invalid_callback", code { flow().complete("homeworkwidget://token=" + "A".repeat(9000), NOW + 60) })

    @Test fun errorsNeverContainTheToken() {
        try { flow().complete(callback("0000:::secret-token-xyz"), NOW + 60) } catch (e: SchoolLoginException) {
            assertFalse(e.stackTraceToString().contains("secret-token-xyz"))
            return
        }
        throw AssertionError("nothing thrown")
    }
}
