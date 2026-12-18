package app.homeworkwidget.core

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoodleClientTest {
    private val site = "https://buelearning.hkbu.edu.hk"

    private fun make(
        token: String = "t",
        sleep: suspend (Long) -> Unit = {},
        now: () -> Long = { 0L },
        post: suspend (String, Map<String, String>) -> Pair<Int, String>,
    ) = MoodleClient(site, token, post, sleep, now)

    private suspend inline fun <reified E : Throwable> thrown(crossinline block: suspend () -> Unit): E {
        try { block() } catch (e: Throwable) { if (e is E) return e; throw AssertionError("wrong exception: $e") }
        throw AssertionError("nothing thrown")
    }

    @Test
    fun rejectsFunctionsOutsideTheWhitelist() = runTest {
        var called = false
        val c = make { _, _ -> called = true; 200 to "{}" }
        thrown<NotAllowedException> { c.call("core_user_update_users") }
        assertFalse(called)
    }

    @Test
    fun sendsTokenFunctionJsonFormatAndFlattenedParams() = runTest {
        var url: String? = null
        var form: Map<String, String>? = null
        val c = make(token = "abc") { u, f -> url = u; form = f; 200 to "{}" }
        c.call("mod_assign_get_assignments", mapOf("courseids" to listOf(5, 9), "flag" to true, "none" to null))
        assertEquals("$site/webservice/rest/server.php", url)
        assertEquals(
            mapOf(
                "wstoken" to "abc", "wsfunction" to "mod_assign_get_assignments", "moodlewsrestformat" to "json",
                "courseids[0]" to "5", "courseids[1]" to "9", "flag" to "1",
            ),
            form,
        )
    }

    @Test
    fun spacesCallsAtLeast150msApart() = runTest {
        var t = 0L
        val waits = mutableListOf<Long>()
        val c = make(sleep = { waits += it; t += it }, now = { t }) { _, _ -> 200 to "{}" }
        c.call("core_webservice_get_site_info")
        t += 40
        c.call("core_webservice_get_site_info")
        assertEquals(listOf(110L), waits)
    }

    @Test
    fun callsMadeAtTheSameTimeStillStart150msApart() = runTest {
        val waits = mutableListOf<Long>()
        val c = make(sleep = { waits += it }, now = { 1000L }) { _, _ -> 200 to "{}" }
        kotlinx.coroutines.coroutineScope {
            repeat(3) { launch { c.call("core_webservice_get_site_info") } }
        }
        assertEquals(listOf(150L, 300L), waits.sorted())
    }

    @Test
    fun mapsInvalidTokenAndOtherMoodleErrors() = runTest {
        val bad = make { _, _ -> 200 to """{"exception":"moodle_exception","errorcode":"invalidtoken"}""" }
        thrown<TokenInvalidException> { bad.call("core_webservice_get_site_info") }
        val other = make { _, _ -> 200 to """{"exception":"x","errorcode":"nopermissions"}""" }
        assertEquals("nopermissions", thrown<MoodleException> { other.call("core_webservice_get_site_info") }.code)
    }

    @Test
    fun mapsHttpStatusAndBadJson() = runTest {
        val gateway = make { _, _ -> 502 to "<html>Bad Gateway</html>" }
        assertEquals("http_502", thrown<MoodleException> { gateway.call("core_webservice_get_site_info") }.code)
        val html = make { _, _ -> 200 to "<html>login</html>" }
        assertEquals("bad_response", thrown<MoodleException> { html.call("core_webservice_get_site_info") }.code)
    }

    @Test
    fun errorsNeverContainTheToken() = runTest {
        val c = make(token = "SECRET123") { _, _ -> throw IllegalStateException("boom SECRET123") }
        val e = thrown<MoodleException> { c.call("core_webservice_get_site_info") }
        assertEquals("network", e.code)
        assertFalse(e.stackTraceToString().contains("SECRET123"))
        assertNull(e.cause)
    }

    @Test
    fun returnsParsedBody() = runTest {
        val c = make { _, _ -> 200 to """{"userid":42}""" }
        assertTrue(c.call("core_webservice_get_site_info").field("userid").long() == 42L)
    }
}
