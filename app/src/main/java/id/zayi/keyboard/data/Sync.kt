package id.zayi.keyboard.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional server sync, default OFF. Dictionary is encrypted
 * on this device with a key from the sign-in password
 * (PBKDF2 + AES-GCM). Server stores only the encrypted blob.
 * TLS in transit. Password fields never learn, so nothing
 * from them can sync.
 */
object SyncConfig {
    const val BASE = "https://keyboard.zayi.my.id"
}

@Serializable
data class LoginReply(val token: String = "", val username: String = "")

@Serializable
data class BlobReply(
    val salt: String = "",
    val iv: String = "",
    val ciphertext: String = "",
    val updated: Long = 0,
)

class DictionarySync {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(password: String, plain: String): BlobReply {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt),
            GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
        return BlobReply(b64(salt), b64(iv), b64(ct),
            System.currentTimeMillis())
    }

    fun decrypt(password: String, blob: BlobReply): String {
        fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,
            deriveKey(password, unb64(blob.salt)),
            GCMParameterSpec(128, unb64(blob.iv)))
        return String(cipher.doFinal(unb64(blob.ciphertext)),
            Charsets.UTF_8)
    }

    private fun call(request: Request): String {
        val response = try {
            http.newCall(request).execute()
        } catch (e: java.io.IOException) {
            throw IllegalStateException(
                "Cannot reach sync server. Check connection, " +
                    "then tap Sync now to retry.")
        }
        response.use { resp ->
            val body = resp.body?.string().orEmpty()
            check(resp.isSuccessful) {
                when (resp.code) {
                    401 -> "Sign-in failed. Check ID and password."
                    404 -> "No server copy yet."
                    else -> "Sync failed. Try again later."
                }
            }
            return body
        }
    }

    suspend fun login(username: String, password: String): String =
        withContext(Dispatchers.IO) {
            val body = """{"username":${json.encodeToString(
                kotlinx.serialization.serializer<String>(), username)},
                "password":${json.encodeToString(
                kotlinx.serialization.serializer<String>(), password)},
                "device_name":"Zayi Keyboard"}"""
            val req = Request.Builder()
                .url("${SyncConfig.BASE}/api/app/login")
                .post(body.toRequestBody(jsonType)).build()
            json.decodeFromString<LoginReply>(call(req)).token
        }

    suspend fun download(token: String): BlobReply? =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${SyncConfig.BASE}/api/app/keyboard-dictionary")
                .header("Authorization", "Bearer $token").build()
            try {
                json.decodeFromString<BlobReply>(call(req))
            } catch (e: IllegalStateException) {
                if (e.message == "No server copy yet.") null else throw e
            }
        }

    suspend fun upload(token: String, blob: BlobReply) =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${SyncConfig.BASE}/api/app/keyboard-dictionary")
                .header("Authorization", "Bearer $token")
                .put(json.encodeToString(BlobReply.serializer(), blob)
                    .toRequestBody(jsonType)).build()
            call(req)
            Unit
        }

    suspend fun deleteServerCopy(token: String) =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${SyncConfig.BASE}/api/app/keyboard-dictionary")
                .header("Authorization", "Bearer $token")
                .delete().build()
            call(req)
            Unit
        }

    /**
     * Full sync: download, merge by highest frequency
     * (recency wins ties via blob updated time), upload merged.
     * Returns merged dictionary.
     */
    suspend fun sync(
        username: String,
        password: String,
        local: LearnedDictionary,
    ): LearnedDictionary {
        val token = login(username, password)
        val remote = download(token)
        if (remote != null && remote.ciphertext.isNotEmpty()) {
            val remoteDict = LearnedDictionary()
            remoteDict.importText(decrypt(password, remote))
            // Merge: max count per word/pair (importText keeps max).
            local.importText(remoteDict.exportText())
        }
        upload(token, encrypt(password, local.exportText()))
        return local
    }
}
