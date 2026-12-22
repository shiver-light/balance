package date.shiverlight.balance.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import date.shiverlight.balance.domain.AccountKind
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PrivateVaultPayload(
    val accounts: List<AccountRecord>,
    val transactions: List<TransactionRecord>
) {
    companion object {
        fun empty(): PrivateVaultPayload = PrivateVaultPayload(
            accounts = listOf(
                AccountRecord(
                    id = AccountRecord.DEFAULT_PRIVATE_ID,
                    name = "私密账户",
                    kind = AccountKind.CUSTOM,
                    icon = "wallet",
                    initialBalanceCents = 0L,
                    isPrivate = true,
                    isDefault = true,
                    sortOrder = 0,
                    archived = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            ),
            transactions = emptyList()
        )
    }
}

class PrivateVaultStore(
    private val vaultFile: File,
    private val prefs: SharedPreferences,
    private val keyAlias: String = "balance_private_vault_aes_key",
    private val testKey: SecretKey? = null
) {
    constructor(context: Context) : this(
        vaultFile = File(context.filesDir, "private_vault.enc"),
        prefs = context.getSharedPreferences("balance_private_prefs", Context.MODE_PRIVATE)
    )

    var isBiometricsEnabled: Boolean
        get() = prefs.getBoolean("biometrics_enabled", false)
        set(value) { prefs.edit().putBoolean("biometrics_enabled", value).apply() }

    var isEntryHidden: Boolean
        get() = prefs.getBoolean("hide_entry", false)
        set(value) { prefs.edit().putBoolean("hide_entry", value).apply() }

    val hasPasscode: Boolean
        get() = !prefs.getString("passcode_hash", null).isNullOrEmpty()

    fun setPasscode(passcode: String) {
        val trimmed = passcode.trim()
        require(trimmed.length >= 4) { "密码至少需要 4 位" }
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = sha256(trimmed, salt)
        prefs.edit()
            .putString("passcode_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("passcode_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    fun verifyPasscode(passcode: String): Boolean {
        val trimmed = passcode.trim()
        val saltB64 = prefs.getString("passcode_salt", null) ?: return false
        val hashB64 = prefs.getString("passcode_hash", null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        return MessageDigest.isEqual(sha256(trimmed, salt), expected)
    }

    fun loadVault(): PrivateVaultPayload {
        if (!vaultFile.exists()) return PrivateVaultPayload.empty()
        val bytes = vaultFile.readBytes()
        if (bytes.size <= 12) return PrivateVaultPayload.empty()
        val iv = bytes.copyOfRange(0, 12)
        val cipherBytes = bytes.copyOfRange(12, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(cipherBytes)
        val root = JSONObject(String(plain, Charsets.UTF_8))

        val accounts = mutableListOf<AccountRecord>()
        val accArr = root.optJSONArray("accounts") ?: JSONArray()
        for (i in 0 until accArr.length()) {
            val o = accArr.getJSONObject(i)
            accounts.add(
                AccountRecord(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    kind = AccountKind.fromRaw(o.optString("kind", "custom")),
                    icon = o.optString("icon", "wallet"),
                    initialBalanceCents = o.optLong("initialBalanceCents", 0L),
                    isPrivate = true,
                    isDefault = o.optBoolean("isDefault", false),
                    sortOrder = o.optInt("sortOrder", i),
                    archived = o.optBoolean("archived", false),
                    createdAtMillis = o.optLong("createdAtMillis", 0L)
                )
            )
        }
        val txs = mutableListOf<TransactionRecord>()
        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txArr.length()) {
            val o = txArr.getJSONObject(i)
            txs.add(
                TransactionRecord(
                    id = o.getString("id"),
                    dateEpochMillis = o.getLong("dateEpochMillis"),
                    dateKey = o.getString("dateKey"),
                    occurredTimeZoneId = o.optString("occurredTimeZoneId", ""),
                    type = TransactionType.fromRaw(o.getString("type")),
                    amount = o.getLong("amount"),
                    categoryId = o.getString("categoryId"),
                    accountId = o.optString("accountId", AccountRecord.DEFAULT_PRIVATE_ID),
                    toAccountId = o.optString("toAccountId").takeIf { it.isNotEmpty() && it != "null" },
                    sceneId = o.optString("sceneId").takeIf { it.isNotEmpty() && it != "null" },
                    remark = o.optString("remark").takeIf { it.isNotEmpty() && it != "null" },
                    hasReimbursement = o.optBoolean("hasReimbursement", false),
                    sourceId = o.optString("sourceId").takeIf { it.isNotEmpty() && it != "null" },
                    isUserModified = o.optBoolean("isUserModified", false),
                    isPrivate = true,
                    createdAtMillis = if (o.isNull("createdAtMillis")) null else o.optLong("createdAtMillis"),
                    updatedAtMillis = o.optLong("updatedAtMillis", 0L)
                )
            )
        }
        return PrivateVaultPayload(
            accounts = accounts.ifEmpty { PrivateVaultPayload.empty().accounts },
            transactions = txs
        )
    }

    fun saveVault(payload: PrivateVaultPayload) {
        val root = JSONObject()
        val accArr = JSONArray()
        for (a in payload.accounts) {
            accArr.put(JSONObject().apply {
                put("id", a.id)
                put("name", a.name)
                put("kind", a.kind.rawValue)
                put("icon", a.icon)
                put("initialBalanceCents", a.initialBalanceCents)
                put("isDefault", a.isDefault)
                put("sortOrder", a.sortOrder)
                put("archived", a.archived)
                put("createdAtMillis", a.createdAtMillis)
            })
        }
        val txArr = JSONArray()
        for (t in payload.transactions) {
            txArr.put(JSONObject().apply {
                put("id", t.id)
                put("dateEpochMillis", t.dateEpochMillis)
                put("dateKey", t.dateKey)
                put("occurredTimeZoneId", t.occurredTimeZoneId)
                put("type", t.type.rawValue)
                put("amount", t.amount)
                put("categoryId", t.categoryId)
                put("accountId", t.accountId)
                put("toAccountId", t.toAccountId ?: JSONObject.NULL)
                put("sceneId", t.sceneId ?: JSONObject.NULL)
                put("remark", t.remark ?: JSONObject.NULL)
                put("hasReimbursement", t.hasReimbursement)
                put("sourceId", t.sourceId ?: JSONObject.NULL)
                put("isUserModified", t.isUserModified)
                put("createdAtMillis", t.createdAtMillis ?: JSONObject.NULL)
                put("updatedAtMillis", t.updatedAtMillis)
            })
        }
        root.put("accounts", accArr)
        root.put("transactions", txArr)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(root.toString().toByteArray(Charsets.UTF_8))

        vaultFile.parentFile?.mkdirs()
        val tmp = File(vaultFile.parentFile, "${vaultFile.name}.tmp")
        tmp.writeBytes(iv + encrypted)
        if (!tmp.renameTo(vaultFile)) {
            vaultFile.writeBytes(iv + encrypted)
            tmp.delete()
        }
    }

    private fun sha256(passcode: String, salt: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(passcode.toByteArray(Charsets.UTF_8))
        return md.digest()
    }

    private fun getOrCreateKey(): SecretKey {
        if (testKey != null) return testKey
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
