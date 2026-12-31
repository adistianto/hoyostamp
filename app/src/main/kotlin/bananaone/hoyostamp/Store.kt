package bananaone.hoyostamp

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.BLOCK_MODE_GCM
import android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE
import android.security.keystore.KeyProperties.PURPOSE_DECRYPT
import android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import org.json.JSONObject

class Session(val cookie: String, val userAgent: String) {
    /** The account number, for when HoYoLAB does not tell the name. */
    val accountId get() = cookie.split("; ").firstOrNull { it.startsWith("ltuid") }?.substringAfter("=")
}

/** What the UI shows. */
data class Snapshot(
    val loggedIn: Boolean = false,
    /** In the user's order, without the games that are switched off. */
    val stamps: Map<Game, Stamp> = emptyMap(),
    val rewardNews: Boolean = false,
    val paused: Boolean = false,
    val setupSeen: Boolean = false,
    /** Every game, also those switched [off]. */
    val order: List<Game> = Game.entries,
    val off: Set<Game> = emptySet(),
    val account: String? = null,
    /** A newer version than this one, if there is one. */
    val update: String? = null,
) {
    val games get() = order - off
}

/** Moves [game] to the place of [to]. */
fun List<Game>.move(game: Game, to: Game) = toMutableList().apply {
    val place = indexOf(to)
    remove(game)
    add(place, game)
}

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("hoyostamp", Context.MODE_PRIVATE)

    private val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    fun snapshot(): Snapshot {
        val order = (games(ORDER) + Game.entries).distinct() // games added by an update go last
        val off = games(OFF).toSet()
        return Snapshot(
            loggedIn = prefs.contains(COOKIE),
            stamps = (order - off).mapNotNull { g -> stamp(g)?.let { g to it } }.toMap(),
            rewardNews = prefs.getBoolean(REWARD_NEWS, false),
            paused = prefs.getBoolean(PAUSED, false),
            setupSeen = prefs.getBoolean(SETUP_SEEN, false),
            order = order,
            off = off,
            account = prefs.getString(ACCOUNT, null),
            update = prefs.getString(LATEST, null)?.takeIf { isNewer(it, version) },
        )
    }

    private fun games(key: String) = prefs.getString(key, null).orEmpty().split(",").mapNotNull { name -> Game.entries.find { it.name == name } }

    fun arrange(order: List<Game>, off: Set<Game>) = prefs.edit {
        putString(ORDER, order.joinToString(",") { it.name })
        putString(OFF, off.joinToString(",") { it.name })
    }

    fun setAccount(name: String) = prefs.edit { putString(ACCOUNT, name) }

    /** True when [version] is news. */
    fun setLatest(version: String): Boolean {
        if (prefs.getString(LATEST, null) == version) return false
        prefs.edit { putString(LATEST, version) }
        return isNewer(version, this.version)
    }

    /** True once a day, and after a login. */
    fun startDailyQuestions(): Boolean {
        val today = today().toString()
        if (prefs.getString(ASKED, null) == today) return false
        prefs.edit { putString(ASKED, today) }
        return true
    }

    val snapshots = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(snapshot()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(snapshot())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate()

    /** Null when logged out. An unreadable session becomes an empty one, which HoYoLAB answers with "log in". */
    fun session(): Session? {
        val sealed = prefs.getString(COOKIE, null) ?: return null
        val cookie = try {
            val bytes = Base64.decode(sealed, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
            String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE))
        } catch (_: GeneralSecurityException) {
            ""
        }
        return Session(cookie, prefs.getString(USER_AGENT, null).orEmpty())
    }

    fun logIn(session: Session) {
        val cipher = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(session.cookie.toByteArray())
        prefs.edit {
            forgetAccount() // the new login may be a different one
            putString(COOKIE, Base64.encodeToString(sealed, Base64.NO_WRAP))
            putString(USER_AGENT, session.userAgent)
        }
    }

    fun logOut() = prefs.edit { forgetAccount() }

    fun setRewardNews(on: Boolean) = prefs.edit { putBoolean(REWARD_NEWS, on) }

    fun setPaused(on: Boolean) = prefs.edit { putBoolean(PAUSED, on) }

    fun setSetupSeen() = prefs.edit { putBoolean(SETUP_SEEN, true) }

    /** Everything except what is not about the account. A new login starts unpaused, and is offered the setup screen again. */
    private fun SharedPreferences.Editor.forgetAccount() = (prefs.all.keys - setOf(REWARD_NEWS, ORDER, OFF, LATEST)).forEach(::remove)

    fun save(game: Game, stamp: Stamp) = prefs.edit {
        putString(
            game.name,
            JSONObject()
                .put("date", stamp.date).put("status", stamp.status).put("error", stamp.error)
                .put("reward", stamp.reward).put("days", stamp.days)
                .toString(),
        )
    }

    private fun stamp(game: Game) = prefs.getString(game.name, null)?.let {
        val j = JSONObject(it)
        Stamp(
            LocalDate.parse(j.getString("date")), Status.valueOf(j.getString("status")),
            j.getString("error"), j.getString("reward"), j.getInt("days"),
        )
    }

    /** True once per distinct [message], so the same problem does not notify every few hours. */
    fun shouldNotify(message: String): Boolean {
        if (prefs.getString(NOTIFIED, null) == message) return false
        prefs.edit { putString(NOTIFIED, message) }
        return true
    }

    private fun key(): SecretKey {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keys.getKey("session", null) as SecretKey? ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder("session", PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                    .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val AES = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val COOKIE = "cookie"
        const val USER_AGENT = "userAgent"
        const val NOTIFIED = "notified"
        const val REWARD_NEWS = "rewardNews"
        const val PAUSED = "paused"
        const val SETUP_SEEN = "setupSeen"
        const val ORDER = "order"
        const val OFF = "off"
        const val ACCOUNT = "account"
        const val LATEST = "latest"
        const val ASKED = "asked"
    }
}
