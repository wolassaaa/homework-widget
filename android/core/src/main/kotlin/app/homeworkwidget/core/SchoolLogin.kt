package app.homeworkwidget.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** A login error whose message names only the kind of failure, never the token. */
class SchoolLoginException(val code: String) : Exception("school login failed: $code")

/**
 * One school login through Moodle's official mobile launch page (same protocol as Academic OS and the Windows widget):
 * the person signs in in a browser; Moodle opens homeworkwidget://token=base64(md5(site+passport):::token[:::private]).
 */
class SchoolLoginFlow(site: String, val passport: String, startedAt: Long) {
    val site = site.trimEnd('/')
    val expiresAt = startedAt + LIFETIME_SECONDS
    val fingerprint: String = MessageDigest.getInstance("MD5").digest((this.site + passport).toByteArray())
        .joinToString("") { "%02x".format(it) }
    private var used = false

    val launchUrl: String
        get() = "$site/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=$passport&urlscheme=$SCHEME"

    /** Checks the callback against this flow and returns the token; the flow is spent afterwards. */
    fun complete(uri: String?, now: Long): String {
        val parts = try {
            if (uri == null || uri.length > 8192 || !uri.startsWith(PREFIX)) throw IllegalArgumentException()
            var payload = percentDecode(uri.substring(PREFIX.length))
            // Some launchers append a path slash after the Base64 authority; a real trailing '/' keeps the length a multiple of 4.
            if (payload.length % 4 == 1 && payload.endsWith("/")) payload = payload.dropLast(1)
            if (payload.isEmpty()) throw IllegalArgumentException()
            String(Base64.getDecoder().decode(payload), Charsets.UTF_8).split(":::")
        } catch (e: IllegalArgumentException) {
            throw SchoolLoginException("invalid_callback")
        }
        if (parts.size < 2 || parts[1].isEmpty()) throw SchoolLoginException("invalid_callback")
        if (!MessageDigest.isEqual(parts[0].toByteArray(), fingerprint.toByteArray())) throw SchoolLoginException("wrong_flow")
        if (used || now > expiresAt) throw SchoolLoginException("expired_flow")
        used = true
        return parts[1]
    }

    companion object {
        const val SCHEME = "homeworkwidget"
        /** Long enough for Duo on a slow phone network; the one-time passport is what keeps it safe. */
        const val LIFETIME_SECONDS = 1800L
        private const val PREFIX = "$SCHEME://token="

        fun newPassport(): String {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        /** %XX only: unlike URLDecoder, a '+' stays a '+' (it is part of Base64). */
        private fun percentDecode(s: String): String {
            val out = java.io.ByteArrayOutputStream()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '%') {
                    if (i + 2 >= s.length) throw IllegalArgumentException()
                    out.write(s.substring(i + 1, i + 3).toInt(16))
                    i += 3
                } else {
                    out.write(c.toString().toByteArray(Charsets.UTF_8))
                    i++
                }
            }
            return out.toString("UTF-8")
        }
    }
}

enum class LoginResult { Ok, NoPendingLogin, Expired, WrongFlow, Invalid }

/** A school login that survives the app being killed: the one-time passport waits in the store until the callback. */
object SchoolLoginSession {
    /** Tapping sign-in again while one is under way reuses its passport, so the first, slower tab still counts. */
    fun start(store: Store, site: String, now: Long): SchoolLoginFlow {
        store.loadPendingLogin()?.let { p ->
            if (now <= p.startedAt + SchoolLoginFlow.LIFETIME_SECONDS) return SchoolLoginFlow(site, p.passport, p.startedAt)
        }
        val flow = SchoolLoginFlow(site, SchoolLoginFlow.newPassport(), now)
        store.savePendingLogin(PendingLogin(flow.passport, now))
        return flow
    }

    /** A callback from someone else's login leaves ours pending; an expired one ends it. The token is only ever saved. */
    fun finish(store: Store, site: String, uri: String?, now: Long): LoginResult {
        val pending = store.loadPendingLogin() ?: return LoginResult.NoPendingLogin
        val token = try {
            SchoolLoginFlow(site, pending.passport, pending.startedAt).complete(uri, now)
        } catch (e: SchoolLoginException) {
            return when (e.code) {
                "expired_flow" -> LoginResult.Expired.also { store.clearPendingLogin() }
                "wrong_flow" -> LoginResult.WrongFlow
                else -> LoginResult.Invalid
            }
        }
        store.clearPendingLogin()
        store.setToken(token)
        store.logToken("set", now)
        return LoginResult.Ok
    }

    fun savePasted(store: Store, token: String, now: Long) {
        store.setToken(token)
        store.logToken("set", now)
        store.clearPendingLogin()
    }
}
