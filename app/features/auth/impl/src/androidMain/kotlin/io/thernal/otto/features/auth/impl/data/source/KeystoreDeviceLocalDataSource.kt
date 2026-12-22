package io.thernal.otto.features.auth.impl.data.source

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.thernal.otto.core.protocol.Platform
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

actual fun platformDeviceLocalDataSource(): DeviceLocalDataSource {
    return KeystoreDeviceLocalDataSource()
}

/** The key never leaves the Android Keystore; only its public half (X.509 SPKI) is read. */
internal class KeystoreDeviceLocalDataSource(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DeviceLocalDataSource {
    override val model: String
        get() = Build.MODEL

    override val platform: Platform
        get() = Platform.Android

    override suspend fun publicKey(): String {
        return withContext(dispatcher) {
            val keyStore = KeyStore.getInstance(KEY_STORE).apply { load(null) }
            if (!keyStore.containsAlias(ALIAS)) {
                generate()
            }
            Base64.encodeToString(keyStore.getCertificate(ALIAS).publicKey.encoded, Base64.NO_WRAP)
        }
    }

    override suspend fun sign(data: ByteArray): String {
        return withContext(dispatcher) {
            val keyStore = KeyStore.getInstance(KEY_STORE).apply { load(null) }
            val key = keyStore.getKey(ALIAS, null) as PrivateKey
            val signature = Signature.getInstance(SIGNATURE).run {
                initSign(key)
                update(data)
                sign()
            }
            Base64.encodeToString(signature, Base64.NO_WRAP)
        }
    }

    private fun generate() {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            .setAlgorithmParameterSpec(ECGenParameterSpec(CURVE))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEY_STORE).run {
            initialize(spec)
            generateKeyPair()
        }
    }
}

private const val KEY_STORE = "AndroidKeyStore"
private const val ALIAS = "otto_device"
private const val CURVE = "secp256r1"
private const val SIGNATURE = "SHA256withECDSA"
