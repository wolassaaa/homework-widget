package app.homeworkwidget.core

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

class XorCipher : TokenCipher {
    override fun encrypt(plain: ByteArray) = plain.reversedArray().map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    override fun decrypt(blob: ByteArray) = blob.map { (it.toInt() xor 0x5a).toByte() }.toByteArray().reversedArray()
}

fun tempDir(): File = Files.createTempDirectory("hw-store").toFile()

private fun snap(at: Long) = Snapshot(at, listOf(Item("assign:1", "assign", "assignment", "数据库", "C", "C", 5, "not_submitted", "$SITE/x")))

class StoreTest {
    @Test fun tokenRoundTripsAndNeverHitsDiskInPlainText() {
        val dir = tempDir()
        val s = Store(dir, XorCipher())
        assertNull(s.getToken())
        s.setToken("  SECRET123 ")
        s.saveSnapshot(snap(1))
        s.saveState("ok", null)
        assertEquals("SECRET123", s.getToken())
        for (f in dir.listFiles()!!) assertFalse(f.name, String(f.readBytes(), Charsets.ISO_8859_1).contains("SECRET123"))
    }

    @Test fun emptyTokenClearsIt() {
        val s = Store(tempDir(), XorCipher())
        s.setToken("T")
        s.setToken("   ")
        assertNull(s.getToken())
    }

    @Test fun tokenLogKeepsFirstSetLastOkAndInvalid() {
        val s = Store(tempDir(), XorCipher())
        s.logToken("set", 100); s.logToken("ok", 200); s.logToken("ok", 300); s.logToken("invalid", 400); s.logToken("invalid", 450)
        assertEquals(TokenLog(100, 300, 400), s.tokenLog())
        s.logToken("set", 500)
        assertEquals(TokenLog(500, null, null), s.tokenLog())
    }

    @Test fun snapshotStateAndLogSurviveRestart() {
        val dir = tempDir()
        val s = Store(dir, XorCipher())
        s.saveSnapshot(snap(1))
        s.saveState("stale", 1)
        s.logToken("set", 7)
        val again = Store(dir, XorCipher())
        assertEquals("数据库", again.loadSnapshot()!!.items[0].title)
        assertEquals(StoredState("stale", 1), again.loadState())
        assertEquals(7L, again.tokenLog().setAt)
    }

    @Test fun settingsDefaultAndPersist() {
        val dir = tempDir()
        val s = Store(dir, XorCipher())
        assertEquals(listOf("exam", "midterm"), s.getSettings().keywords.take(2))
        s.saveSettings(Settings(keywords = listOf("quiz9")))
        assertEquals(listOf("quiz9"), Store(dir, XorCipher()).getSettings().keywords)
    }

    @Test fun corruptFilesReadAsDefaults() {
        val dir = tempDir()
        File(dir, "snapshot.json").writeText("{not json")
        File(dir, "state.json").writeText("[")
        File(dir, "token.bin").writeBytes(byteArrayOf(1, 2, 3))
        val s = Store(dir, object : TokenCipher {
            override fun encrypt(plain: ByteArray) = plain
            override fun decrypt(blob: ByteArray): ByteArray = throw IllegalStateException("bad key")
        })
        assertNull(s.loadSnapshot())
        assertEquals(StoredState("no_token", null), s.loadState())
        assertNull(s.getToken())
    }

    @Test fun pendingLoginRoundTripsAndClears() {
        val s = Store(tempDir(), XorCipher())
        s.savePendingLogin(PendingLogin("p", 10))
        assertEquals(PendingLogin("p", 10), s.loadPendingLogin())
        s.clearPendingLogin()
        assertNull(s.loadPendingLogin())
    }
}

class RefresherTest {
    private fun newStore() = Store(tempDir(), XorCipher())

    @Test fun noTokenGivesNoTokenWithoutCallingMoodle() = runTest {
        var called = false
        val r = Refresher(newStore(), { called = true; snap(1) }, { 10 })
        assertEquals("no_token", r.refresh().state)
        assertFalse(called)
    }

    @Test fun successSavesSnapshotStateAndLogsOk() = runTest {
        val s = newStore()
        s.setToken("T")
        val r = Refresher(s, { t -> assertEquals("T", t); snap(20) }, { 20 })
        assertEquals("ok", r.refresh().state)
        assertEquals(20L, s.loadSnapshot()!!.fetchedAt)
        assertEquals(20L, s.tokenLog().lastOkAt)
        assertEquals(StoredState("ok", null), s.loadState())
    }

    @Test fun invalidTokenKeepsSnapshot() = runTest {
        val s = newStore()
        s.setToken("T")
        s.saveSnapshot(snap(5))
        val res = Refresher(s, { throw TokenInvalidException() }, { 30 }).refresh()
        assertEquals("token_invalid", res.state)
        assertEquals(5L, res.snapshot!!.fetchedAt)
        assertEquals(5L, s.loadSnapshot()!!.fetchedAt)
        assertEquals(30L, s.tokenLog().invalidAt)
        assertEquals("token_invalid", s.loadState().state)
    }

    @Test fun networkFailureIsStaleWithOldFetchTime() = runTest {
        val s = newStore()
        s.setToken("T")
        s.saveSnapshot(snap(5))
        val res = Refresher(s, { throw MoodleException("x", "network") }, { 40 }).refresh()
        assertEquals("stale", res.state)
        assertEquals(5L, res.staleSince)
        assertEquals(StoredState("stale", 5), s.loadState())
    }

    @Test fun unexpectedErrorsAreStaleNeverThrown() = runTest {
        val s = newStore()
        s.setToken("T")
        val res = Refresher(s, { throw ClassCastException("bad") }, { 40 }).refresh()
        assertEquals("stale", res.state)
        assertNull(res.snapshot)
    }

    @Test fun overlappingRefreshesShareOneRun() = runTest {
        val s = newStore()
        s.setToken("T")
        var runs = 0
        val r = Refresher(s, { runs++; delay(30); snap(1) }, { 1 })
        val a = async { r.refresh() }
        val b = async { r.refresh() }
        a.await(); b.await()
        assertEquals(1, runs)
    }
}
