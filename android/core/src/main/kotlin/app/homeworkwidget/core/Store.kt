package app.homeworkwidget.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface TokenCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(blob: ByteArray): ByteArray
}

@Serializable
data class TokenLog(val setAt: Long? = null, val lastOkAt: Long? = null, val invalidAt: Long? = null)

@Serializable
data class Settings(
    val keywords: List<String> = Classify.DEFAULT_EXAM_KEYWORDS,
    val demo: Boolean = false,
    /** Manual per-item overrides: itemId -> "submitted" | "not_submitted" | "hidden". */
    val overrides: Map<String, String> = emptyMap(),
    /** Hide "Late Submission" dropboxes from the main list and widgets by default. */
    val hideLateSubmissions: Boolean = true,
    /** Local deadline reminder notifications (Android only, no external push). */
    val remindersEnabled: Boolean = true,
    /** Hours before deadline to remind. */
    val reminderHours: List<Int> = listOf(24, 6, 1),
    /** In-app language override: "system" | "zh-Hans" | "zh-Hant" | "en". */
    val language: String = "system",
    /** GPA grading scale: "hkbu_85" (A >= 85) | "hkbu_90" (A >= 90). */
    val gpaScale: String = "hkbu_85",
    /** Whether to show the Grades & GPA tab and real scores on the grade widget. */
    val showGrades: Boolean = true,
    /** Course shortnames excluded from GPA estimation and grade trend chart. */
    val hiddenGradeCourses: List<String> = emptyList(),
)

/** What the last refresh found: "no_token" | "ok" | "token_invalid" | "stale". Widgets read this, not the network. */
@Serializable
data class StoredState(val state: String, val staleSince: Long?)

/** A school login in progress. The passport is a one-time nonce, not a secret credential. */
@Serializable
data class PendingLogin(val passport: String, val startedAt: Long)

/** Files in the app's private directory. The token is only ever written encrypted (token.bin). */
class Store(private val dir: File, private val cipher: TokenCipher) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    init { dir.mkdirs() }

    private fun file(name: String) = File(dir, name)

    private inline fun <reified T> read(name: String): T? = try {
        json.decodeFromString<T>(file(name).readText(Charsets.UTF_8))
    } catch (e: Exception) {
        null
    }

    private inline fun <reified T> write(name: String, value: T) {
        val tmp = file("$name.tmp")
        tmp.writeText(json.encodeToString(value), Charsets.UTF_8)
        Files.move(tmp.toPath(), file(name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    fun setToken(token: String) {
        val value = token.trim()
        if (value.isEmpty()) { file("token.bin").delete(); return }
        val tmp = file("token.bin.tmp")
        tmp.writeBytes(cipher.encrypt(value.toByteArray(Charsets.UTF_8)))
        Files.move(tmp.toPath(), file("token.bin").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    fun getToken(): String? = try {
        String(cipher.decrypt(file("token.bin").readBytes()), Charsets.UTF_8).takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }

    fun saveSnapshot(snapshot: Snapshot) = write("snapshot.json", snapshot)
    fun loadSnapshot(): Snapshot? = read("snapshot.json")

    fun saveState(state: String, staleSince: Long?) = write("state.json", StoredState(state, staleSince))
    fun loadState(): StoredState = read("state.json") ?: StoredState("no_token", null)

    fun logToken(event: String, at: Long) {
        val log = if (event == "set") TokenLog(setAt = at) else tokenLog()
        write("token-log.json", when (event) {
            "ok" -> log.copy(lastOkAt = at)
            "invalid" -> if (log.invalidAt == null) log.copy(invalidAt = at) else log
            else -> log
        })
    }

    fun tokenLog(): TokenLog = read("token-log.json") ?: TokenLog()

    fun getSettings(): Settings = read("settings.json") ?: Settings()
    fun saveSettings(settings: Settings) = write("settings.json", settings)

    fun savePendingLogin(p: PendingLogin) = write("login.json", p)
    fun loadPendingLogin(): PendingLogin? = read("login.json")
    fun clearPendingLogin() { file("login.json").delete() }

    fun saveSentReminders(keys: Set<String>) = write("reminders-sent.json", keys.toList().sorted())
    fun loadSentReminders(): Set<String> = read<List<String>>("reminders-sent.json")?.toSet() ?: emptySet()
}
