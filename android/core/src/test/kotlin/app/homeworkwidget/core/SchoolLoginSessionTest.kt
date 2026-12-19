package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class SchoolLoginSessionTest {
    private fun store() = Store(tempDir(), XorCipher())
    private fun callbackFor(flow: SchoolLoginFlow, token: String) =
        "homeworkwidget://token=" + Base64.getEncoder().encodeToString("${flow.fingerprint}:::$token".toByteArray())

    @Test fun startSavesPendingAndReturnsLaunchPage() {
        val s = store()
        val flow = SchoolLoginSession.start(s, SITE, NOW)
        assertEquals(PendingLogin(flow.passport, NOW), s.loadPendingLogin())
        assertEquals(true, flow.launchUrl.startsWith("$SITE/admin/tool/mobile/launch.php?"))
    }

    @Test fun finishSavesTokenLogsAndClearsPending() {
        val s = store()
        val flow = SchoolLoginSession.start(s, SITE, NOW)
        assertEquals(LoginResult.Ok, SchoolLoginSession.finish(s, SITE, callbackFor(flow, "TOK"), NOW + 30))
        assertEquals("TOK", s.getToken())
        assertEquals(NOW + 30, s.tokenLog().setAt)
        assertNull(s.loadPendingLogin())
    }

    @Test fun sameCallbackTwiceIsRejected() {
        val s = store()
        val uri = callbackFor(SchoolLoginSession.start(s, SITE, NOW), "TOK")
        SchoolLoginSession.finish(s, SITE, uri, NOW + 1)
        s.setToken("OTHER")
        assertEquals(LoginResult.NoPendingLogin, SchoolLoginSession.finish(s, SITE, uri, NOW + 2))
        assertEquals("OTHER", s.getToken())
    }

    @Test fun expiredClearsPendingAndKeepsOldToken() {
        val s = store()
        s.setToken("OLD")
        val uri = callbackFor(SchoolLoginSession.start(s, SITE, NOW), "TOK")
        assertEquals(LoginResult.Expired, SchoolLoginSession.finish(s, SITE, uri, NOW + SchoolLoginFlow.LIFETIME_SECONDS + 1))
        assertEquals("OLD", s.getToken())
        assertNull(s.loadPendingLogin())
    }

    @Test fun slowSignInWithinHalfAnHourIsAccepted() {
        val s = store()
        val uri = callbackFor(SchoolLoginSession.start(s, SITE, NOW), "TOK")
        assertEquals(LoginResult.Ok, SchoolLoginSession.finish(s, SITE, uri, NOW + 25 * 60))
        assertEquals("TOK", s.getToken())
    }

    @Test fun tappingSignInAgainKeepsThePassportSoTheFirstTabStillCounts() {
        val s = store()
        val first = SchoolLoginSession.start(s, SITE, NOW)
        val again = SchoolLoginSession.start(s, SITE, NOW + 120)
        assertEquals(first.passport, again.passport)
        assertEquals(LoginResult.Ok, SchoolLoginSession.finish(s, SITE, callbackFor(first, "TOK"), NOW + 300))
        assertEquals("TOK", s.getToken())
    }

    @Test fun signInAfterExpiryGetsANewPassport() {
        val s = store()
        val first = SchoolLoginSession.start(s, SITE, NOW)
        val later = SchoolLoginSession.start(s, SITE, NOW + SchoolLoginFlow.LIFETIME_SECONDS + 1)
        assertNotEquals(first.passport, later.passport)
    }

    @Test fun foreignCallbackKeepsPendingSoTheRealOneStillWorks() {
        val s = store()
        val mine = SchoolLoginSession.start(s, SITE, NOW)
        val other = SchoolLoginFlow(SITE, "someone-else", NOW)
        assertEquals(LoginResult.WrongFlow, SchoolLoginSession.finish(s, SITE, callbackFor(other, "EVIL"), NOW + 5))
        assertNull(s.getToken())
        assertNotNull(s.loadPendingLogin())
        assertEquals(LoginResult.Ok, SchoolLoginSession.finish(s, SITE, callbackFor(mine, "TOK"), NOW + 6))
    }

    @Test fun garbageIsInvalid() {
        val s = store()
        SchoolLoginSession.start(s, SITE, NOW)
        assertEquals(LoginResult.Invalid, SchoolLoginSession.finish(s, SITE, "homeworkwidget://token=%%%", NOW + 5))
        assertNotNull(s.loadPendingLogin())
    }

    @Test fun pastedTokenReplacesPendingLogin() {
        val s = store()
        SchoolLoginSession.start(s, SITE, NOW)
        SchoolLoginSession.savePasted(s, "  PASTED ", NOW + 9)
        assertEquals("PASTED", s.getToken())
        assertEquals(NOW + 9, s.tokenLog().setAt)
        assertNull(s.loadPendingLogin())
    }
}
