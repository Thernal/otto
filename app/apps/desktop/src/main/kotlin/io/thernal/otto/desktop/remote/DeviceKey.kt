package io.thernal.otto.desktop.remote

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.spec.SecretKeySpec

/**
 * This desktop's own P-256 key, the one its signed commands answer to: made on the first use and kept in a PKCS#12
 * store under [folder] (the key is the store's one protected entry; its password is a random one beside it, readable
 * by the owner only). Only [publicKey] ever leaves it.
 */
class DeviceKey(private val folder: File) {
    private val store = File(folder, STORE)
    private val password = File(folder, PASSWORD)
    private val key: PrivateKey by lazy { loadOrCreate() }
    private val publicEncoded: ByteArray by lazy { publicHalf() }

    /** The public key, X.509 SubjectPublicKeyInfo in base64: what the phone writes to `/devices/{id}/publicKey`. */
    fun publicKey(): String {
        key
        return Base64.getEncoder().encodeToString(publicEncoded)
    }

    /** ECDSA P-256 over SHA-256 of [data], DER in base64: as the phone's keystore signs a command. */
    fun sign(data: ByteArray): String {
        val signature = Signature.getInstance(SIGNATURE).run {
            initSign(key)
            update(data)
            sign()
        }
        return Base64.getEncoder().encodeToString(signature)
    }

    private fun loadOrCreate(): PrivateKey {
        folder.mkdirs()
        if (store.exists() && password.exists() && File(folder, PUBLIC).exists()) {
            runCatching { return read() }
        }
        return create()
    }

    private fun read(): PrivateKey {
        val secret = KeyStore.getInstance(PKCS12).apply { store.inputStream().use { load(it, password.readText().toCharArray()) } }
        val entry = secret.getKey(ALIAS, password.readText().toCharArray()) ?: error("no key in the store")
        return KeyFactory.getInstance(EC).generatePrivate(PKCS8EncodedKeySpec(entry.encoded))
    }

    private fun create(): PrivateKey {
        val pair = KeyPairGenerator.getInstance(EC).apply { initialize(ECGenParameterSpec(CURVE)) }.generateKeyPair()
        val secret = ByteArray(PASSWORD_BYTES).also(SecureRandom()::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val keys = KeyStore.getInstance(PKCS12).apply { load(null, null) }
        // A PKCS#12 store keeps a private key only with a certificate; the key's PKCS#8 bytes go in as its secret entry.
        keys.setEntry(
            ALIAS,
            KeyStore.SecretKeyEntry(SecretKeySpec(pair.private.encoded, "AES")),
            KeyStore.PasswordProtection(secret.toCharArray()),
        )
        restricted(password).writeText(secret)
        restricted(store).outputStream().use { keys.store(it, secret.toCharArray()) }
        File(folder, PUBLIC).writeText(Base64.getEncoder().encodeToString(pair.public.encoded))
        return pair.private
    }

    private fun publicHalf(): ByteArray {
        val file = File(folder, PUBLIC)
        return Base64.getDecoder().decode(file.readText().trim())
    }

    /** [file], created empty for the owner alone where the file system has permissions. */
    private fun restricted(file: File): File {
        if (!file.exists()) {
            runCatching {
                Files.createFile(file.toPath(), java.nio.file.attribute.PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
            }.onFailure { file.createNewFile() }
        }
        return file
    }
}

private const val STORE = "desktop-device.p12"
private const val PASSWORD = "desktop-device.pass"
private const val PUBLIC = "desktop-device.pub"
private const val PKCS12 = "PKCS12"
private const val ALIAS = "otto-desktop"
private const val EC = "EC"
private const val CURVE = "secp256r1"
private const val SIGNATURE = "SHA256withECDSA"
private const val PASSWORD_BYTES = 32
