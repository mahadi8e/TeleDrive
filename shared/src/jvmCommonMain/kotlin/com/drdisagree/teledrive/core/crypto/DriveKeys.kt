package com.drdisagree.teledrive.core.crypto

import com.drdisagree.teledrive.data.local.dao.StorageChannelDao
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking

enum class EncryptionDecision { PLAINTEXT, ENCRYPT, BLOCKED }

class DriveKeys(
    private val wrappedKeyRepository: WrappedKeyRepository,
    private val channelDao: StorageChannelDao,
    private val settingsRepository: SettingsRepository
) {

    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    private val ownDrives: MutableSet<Long> by lazy {
        ConcurrentHashMap.newKeySet<Long>().apply {
            addAll(runBlocking { channelDao.ownKeyChatIds() })
        }
    }

    private val sharedDrives: MutableSet<Long> by lazy {
        ConcurrentHashMap.newKeySet<Long>().apply {
            addAll(runBlocking {
                if (settingsRepository.preferences.first().encryptFiles) {
                    channelDao.shareKeyWithUntouchedDrives()
                }
                channelDao.sharedKeyChatIds()
            })
        }
    }

    fun usesOwnKey(chatId: Long?): Boolean = chatId != null && chatId in ownDrives

    fun usesSharedKey(chatId: Long?): Boolean =
        chatId != null && chatId in sharedDrives && chatId !in ownDrives

    fun aliasFor(chatId: Long?): String =
        if (usesOwnKey(chatId)) ownAlias(chatId!!) else CryptoKeys.CONTENT

    fun ownAlias(chatId: Long): String = "${CryptoKeys.CONTENT}-$chatId"

    fun get(chatId: Long?): ByteArray? = wrappedKeyRepository.get(aliasFor(chatId))

    fun sharedKey(): ByteArray? = wrappedKeyRepository.get(CryptoKeys.CONTENT)

    fun ownKey(chatId: Long): ByteArray? = wrappedKeyRepository.get(ownAlias(chatId))

    fun hasSharedKey(): Boolean = wrappedKeyRepository.exists(CryptoKeys.CONTENT)

    fun hasOwnKey(chatId: Long): Boolean = wrappedKeyRepository.exists(ownAlias(chatId))

    fun require(chatId: Long?): ByteArray =
        get(chatId) ?: throw KeyUnavailableException(aliasFor(chatId))

    fun exists(chatId: Long?): Boolean = wrappedKeyRepository.exists(aliasFor(chatId))

    fun forEncryption(chatId: Long?): ByteArray = when {
        usesOwnKey(chatId) -> require(chatId)
        // Never mint a replacement shared key here: sealing with a fresh key
        // orphans the data from every other device and from key restore.
        // Key creation belongs to the explicit key-backup flow only.
        usesSharedKey(chatId) -> require(chatId)
        else -> throw KeyUnavailableException(chatId?.let(::ownAlias) ?: CryptoKeys.CONTENT)
    }

    fun store(alias: String, key: ByteArray) {
        wrappedKeyRepository.store(alias, key)
        _changes.update { it + 1 }
    }

    fun createOwnKey(chatId: Long): ByteArray =
        wrappedKeyRepository.getOrCreate(ownAlias(chatId)).also { _changes.update { it + 1 } }

    suspend fun markOwnKey(chatId: Long) {
        if (ownDrives.add(chatId)) {
            channelDao.setOwnKey(chatId, true)
            enableEncryptionIfUndecided(chatId)
            _changes.update { it + 1 }
        }
    }

    /**
     * A drive discovered to use a key was encrypted by its owner, so an
     * undecided (null) flag becomes on. An explicit user opt-out (false)
     * is never overridden.
     */
    private suspend fun enableEncryptionIfUndecided(chatId: Long) {
        if (channelDao.byId(chatId)?.encryptUploads == null) {
            channelDao.setEncryptUploads(chatId, true)
        }
    }

    suspend fun markSharedKey(chatId: Long) {
        if (usesOwnKey(chatId)) return
        if (sharedDrives.add(chatId)) {
            channelDao.setSharedKey(chatId)
            enableEncryptionIfUndecided(chatId)
            _changes.update { it + 1 }
        }
    }

    suspend fun encryptsUploads(chatId: Long?): Boolean {
        val prefs = settingsRepository.preferences.first()
        val channel = chatId?.let { channelDao.byId(it) }
        return channel?.encryptUploads ?: (usesOwnKey(chatId) || prefs.encryptFiles)
    }

    suspend fun keyReady(chatId: Long?): Boolean = when {
        usesOwnKey(chatId) -> exists(chatId)
        // A backup flag alone is not a key: the key must actually be present
        // and readable on this device.
        usesSharedKey(chatId) ->
            settingsRepository.preferences.first().keyBackupCreated && exists(chatId)
        else -> false
    }

    suspend fun shouldEncrypt(chatId: Long?): Boolean =
        encryptionDecision(chatId) == EncryptionDecision.ENCRYPT

    /**
     * Three states, kept apart so "encryption wanted but the key is missing
     * or unreadable" can never collapse into a silent plaintext upload.
     * Send paths must fail closed on [EncryptionDecision.BLOCKED].
     */
    suspend fun encryptionDecision(chatId: Long?): EncryptionDecision = when {
        !encryptsUploads(chatId) -> EncryptionDecision.PLAINTEXT
        keyReady(chatId) -> EncryptionDecision.ENCRYPT
        else -> EncryptionDecision.BLOCKED
    }
}
