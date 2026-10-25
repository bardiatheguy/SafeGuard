package com.bardject.safeguard.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.core.content.edit
import com.bardject.safeguard.Constants
import com.bardject.safeguard.ui.applock.AppLockType
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import kotlin.time.Duration.Companion.minutes

object AppLockManager {
    const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "safeguard_app_lock_key"
    private const val HASH_ITERATIONS = 20_000
    private const val HASH_BITS = 256
    private const val SALT_SIZE = 16
    private const val MAX_ATTEMPTS = 5
    private const val VAULT_KEY_ALIAS = "safeguard_app_lock_vault_key"
    private const val RECOVERY_KEY_COUNT = 5
    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val GCM_IV_SIZE = 12
    private const val GCM_TAG_BITS = 128
    private val COOLDOWN = 1.minutes
    var onUnlocked: (() -> Unit)? = null

    @Volatile
    private var isUnlocked = false

    @Volatile
    private var lockDeadline = 0L

    fun lock() {
        isUnlocked = false
    }

    fun unlock() {
        isUnlocked = true
        lockDeadline = 0L
        onUnlocked?.invoke()
    }

    fun getType(prefs: SharedPreferences): AppLockType =
        AppLockType.fromOrdinalSafe(prefs.getInt(Constants.Keys.APP_LOCK_TYPE, AppLockType.NONE.ordinal))

    fun isLockRequired(prefs: SharedPreferences): Boolean {
        removeIfExpired(prefs)
        if (lockDeadline > 0L && SystemClock.elapsedRealtime() >= lockDeadline)
            lock()
        lockDeadline = 0L
        return getType(prefs) != AppLockType.NONE && !isUnlocked
    }

    fun isBiometricEnabled(prefs: SharedPreferences): Boolean =
        getType(prefs) != AppLockType.NONE && prefs.getBoolean(Constants.Keys.APP_LOCK_BIOMETRIC, false)

    fun setBiometricEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit { putBoolean(Constants.Keys.APP_LOCK_BIOMETRIC, enabled) }
    }

    fun canUseBiometric(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun isScreenshotBlockEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(Constants.Keys.APP_LOCK_BLOCK_SCREENSHOTS, false)

    fun setScreenshotBlockEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit { putBoolean(Constants.Keys.APP_LOCK_BLOCK_SCREENSHOTS, enabled) }
    }

    fun isAutoUnlockEnabled(prefs: SharedPreferences): Boolean {
        val type = getType(prefs)
        return (type == AppLockType.PIN || type == AppLockType.PASSWORD) &&
                prefs.getBoolean(Constants.Keys.APP_LOCK_AUTO_UNLOCK, false)
    }

    fun setAutoUnlockEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit { putBoolean(Constants.Keys.APP_LOCK_AUTO_UNLOCK, enabled) }
    }

    fun getCredentialLength(prefs: SharedPreferences): Int =
        prefs.getInt(Constants.Keys.APP_LOCK_LENGTH, 0)

    fun getRecoveryKeys(prefs: SharedPreferences): List<String> {
        val stored = prefs.getString(Constants.Keys.APP_LOCK_RECOVERY_KEYS, null) ?: return emptyList()
        return try {
            val key = loadVaultKey() ?: return emptyList()
            val data = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, data, 0, GCM_IV_SIZE))
            }
            String(cipher.doFinal(data, GCM_IV_SIZE, data.size - GCM_IV_SIZE)).split("\n")
        }
        catch (_: Exception) {
            emptyList()
        }
    }

    fun hasRecoveryKeys(prefs: SharedPreferences): Boolean =
        prefs.contains(Constants.Keys.APP_LOCK_RECOVERY_KEYS)

    fun setAutoRemove(prefs: SharedPreferences, durationMillis: Long) {
        prefs.edit(commit = true) {
            putLong(Constants.Keys.APP_LOCK_AUTO_REMOVE_END, System.currentTimeMillis() + durationMillis)
        }
    }

    fun cancelAutoRemove(prefs: SharedPreferences) {
        prefs.edit { remove(Constants.Keys.APP_LOCK_AUTO_REMOVE_END) }
    }

    fun getAutoRemoveEnd(prefs: SharedPreferences): Long =
        prefs.getLong(Constants.Keys.APP_LOCK_AUTO_REMOVE_END, 0L)

    fun getLockDelayMinutes(prefs: SharedPreferences): Int =
        prefs.getInt(Constants.Keys.APP_LOCK_DELAY_MINUTES, 0)

    fun setLockDelayMinutes(prefs: SharedPreferences, minutes: Int) {
        prefs.edit { putInt(Constants.Keys.APP_LOCK_DELAY_MINUTES, minutes) }
    }

    fun onAppBackgrounded(prefs: SharedPreferences) {
        val minutes = getLockDelayMinutes(prefs)
        if (minutes == 0)
            lock()
        else if (lockDeadline == 0L)
            lockDeadline = SystemClock.elapsedRealtime() + minutes * 60_000L
    }

    fun removeIfExpired(prefs: SharedPreferences) {
        val end = getAutoRemoveEnd(prefs)
        if (end > 0L && end <= System.currentTimeMillis())
            clear(prefs)
    }

    fun generateRecoveryKeys(prefs: SharedPreferences): List<String> {
        val keys = List(RECOVERY_KEY_COUNT) { newRecoveryKey() }
        deleteVaultKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, createVaultKey()) }
        val sealed = cipher.iv + cipher.doFinal(keys.joinToString("\n").toByteArray())
        prefs.edit(commit = true) {
            putString(Constants.Keys.APP_LOCK_RECOVERY_KEYS, Base64.encodeToString(sealed, Base64.NO_WRAP))
        }
        return keys
    }

    fun setCredential(prefs: SharedPreferences, type: AppLockType, credential: String) {
        val salt = ByteArray(SALT_SIZE).also { SecureRandom().nextBytes(it) }
        deleteKey()
        val key = createKey()
        prefs.edit(commit = true) {
            putInt(Constants.Keys.APP_LOCK_TYPE, type.ordinal)
            putString(Constants.Keys.APP_LOCK_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            putInt(Constants.Keys.APP_LOCK_LENGTH, credential.length)
            putString(Constants.Keys.APP_LOCK_HASH, hash(credential, salt, key))
            putInt(Constants.Keys.APP_LOCK_FAILED_ATTEMPTS, 0)
            putLong(Constants.Keys.APP_LOCK_COOLDOWN_END, 0L)
            putLong(Constants.Keys.APP_LOCK_COOLDOWN_END_CLOCK, 0L)
        }
        if (getRecoveryKeys(prefs).isEmpty())
            generateRecoveryKeys(prefs)
    }

    fun clear(prefs: SharedPreferences) {
        deleteKey()
        deleteVaultKey()
        prefs.edit {
            remove(Constants.Keys.APP_LOCK_TYPE)
            remove(Constants.Keys.APP_LOCK_SALT)
            remove(Constants.Keys.APP_LOCK_HASH)
            remove(Constants.Keys.APP_LOCK_BIOMETRIC)
            remove(Constants.Keys.APP_LOCK_FAILED_ATTEMPTS)
            remove(Constants.Keys.APP_LOCK_COOLDOWN_END)
            remove(Constants.Keys.APP_LOCK_COOLDOWN_END_CLOCK)
            remove(Constants.Keys.APP_LOCK_LENGTH)
            remove(Constants.Keys.APP_LOCK_AUTO_UNLOCK)
            remove(Constants.Keys.APP_LOCK_RECOVERY_KEYS)
            remove(Constants.Keys.APP_LOCK_AUTO_REMOVE_END)
        }
    }


    fun getCooldownMillis(prefs: SharedPreferences): Long {
        val uptimeLeft = prefs.getLong(Constants.Keys.APP_LOCK_COOLDOWN_END, 0L) - SystemClock.elapsedRealtime()
        val clockLeft = prefs.getLong(Constants.Keys.APP_LOCK_COOLDOWN_END_CLOCK, 0L) - System.currentTimeMillis()
        return maxOf(validCooldown(uptimeLeft), validCooldown(clockLeft))
    }


    private fun validCooldown(millis: Long): Long =
        if (millis in 1..COOLDOWN.inWholeMilliseconds) millis else 0L

    fun verify(prefs: SharedPreferences, credential: String): Boolean {
        val key = loadKey() ?: run {
            clear(prefs)
            return true
        }

        val failed = countAttempt(prefs)
        val salt = Base64.decode(prefs.getString(Constants.Keys.APP_LOCK_SALT, "").orEmpty(), Base64.NO_WRAP)
        val stored = prefs.getString(Constants.Keys.APP_LOCK_HASH, "").orEmpty()
        val matches = MessageDigest.isEqual(hash(credential, salt, key).toByteArray(), stored.toByteArray())
        return settleAttempt(prefs, failed, matches)
    }

    fun verifyRecoveryKey(prefs: SharedPreferences, input: String): Boolean {
        val failed = countAttempt(prefs)
        val typed = input.uppercase().filter { it.isLetterOrDigit() }.toByteArray()
        var matches = false
        for (recoveryKey in getRecoveryKeys(prefs)) {
            if (MessageDigest.isEqual(recoveryKey.replace("-", "").toByteArray(), typed))
                matches = true
        }
        return settleAttempt(prefs, failed, matches)
    }

    private fun countAttempt(prefs: SharedPreferences): Int {
        val failed = prefs.getInt(Constants.Keys.APP_LOCK_FAILED_ATTEMPTS, 0) + 1
        prefs.edit(commit = true) { putInt(Constants.Keys.APP_LOCK_FAILED_ATTEMPTS, failed) }
        return failed
    }

    private fun settleAttempt(prefs: SharedPreferences, failed: Int, matches: Boolean): Boolean {
        prefs.edit(commit = true) {
            if (matches) {
                putInt(Constants.Keys.APP_LOCK_FAILED_ATTEMPTS, 0)
            }
            else if (failed >= MAX_ATTEMPTS) {
                putInt(Constants.Keys.APP_LOCK_FAILED_ATTEMPTS, 0)
                putLong(Constants.Keys.APP_LOCK_COOLDOWN_END, SystemClock.elapsedRealtime() + COOLDOWN.inWholeMilliseconds)
                putLong(Constants.Keys.APP_LOCK_COOLDOWN_END_CLOCK, System.currentTimeMillis() + COOLDOWN.inWholeMilliseconds)
            }
        }
        return matches
    }


    private fun hash(credential: String, salt: ByteArray, key: SecretKey): String {
        val spec = PBEKeySpec(credential.toCharArray(), salt, HASH_ITERATIONS, HASH_BITS)
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val sealed = Mac.getInstance("HmacSHA256").run {
            init(key)
            doFinal(derived)
        }
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    private fun loadKey(): SecretKey? {
        return try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.getKey(KEY_ALIAS, null) as? SecretKey
        }
        catch (_: Exception) {
            null
        }
    }

    private fun createKey(): SecretKey {
        return try {
            generateKey(strongBox = true)
        }
        catch (_: Exception) {
            generateKey(strongBox = false)
        }
    }

    private fun generateKey(strongBox: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN).apply {
            if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                setIsStrongBoxBacked(true)
        }.build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    private fun newRecoveryKey(): String {
        val random = SecureRandom()
        return List(4) {
            String(CharArray(4) { RECOVERY_ALPHABET[random.nextInt(RECOVERY_ALPHABET.length)] })
        }.joinToString("-")
    }

    private fun loadVaultKey(): SecretKey? {
        return try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.getKey(VAULT_KEY_ALIAS, null) as? SecretKey
        }
        catch (_: Exception) {
            null
        }
    }

    private fun createVaultKey(): SecretKey {
        return try {
            generateVaultKey(strongBox = true)
        }
        catch (_: Exception) {
            generateVaultKey(strongBox = false)
        }
    }

    private fun generateVaultKey(strongBox: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(VAULT_KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).apply {
            setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                setIsStrongBoxBacked(true)
        }.build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    private fun deleteVaultKey() {
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(VAULT_KEY_ALIAS)
        }
    }

    private fun deleteKey() {
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }
}