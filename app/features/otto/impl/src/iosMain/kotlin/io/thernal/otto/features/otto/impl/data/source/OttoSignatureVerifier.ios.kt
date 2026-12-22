package io.thernal.otto.features.otto.impl.data.source

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import okio.ByteString.Companion.decodeBase64
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Security.SecKeyCreateWithData
import platform.Security.SecKeyVerifySignature
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPublic
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeECSECPrimeRandom
import platform.Security.kSecKeyAlgorithmECDSASignatureMessageX962SHA256

actual fun ottoSignatureVerifier(): OttoSignatureVerifier {
    return OttoSignatureVerifier(::isValid)
}

/** Security.framework takes the point as it is — SEC1, uncompressed — and the signature as DER (X9.62). */
@OptIn(ExperimentalForeignApi::class)
private fun isValid(
    key: String,
    text: String,
    signature: String,
): Boolean {
    val point = key.decodeBase64()?.takeIf { point -> point.size == POINT_BYTES } ?: return false
    val der = signature.decodeBase64()?.takeIf { der -> der.size > 0 } ?: return false
    val pointData = point.toByteArray().toCFData()
    val message = text.encodeToByteArray().toCFData()
    val signed = der.toByteArray().toCFData()
    val attributes = CFDictionaryCreateMutable(
        null,
        ATTRIBUTES.toLong(),
        kCFTypeDictionaryKeyCallBacks.ptr,
        kCFTypeDictionaryValueCallBacks.ptr,
    )
    CFDictionaryAddValue(attributes, kSecAttrKeyType, kSecAttrKeyTypeECSECPrimeRandom)
    CFDictionaryAddValue(attributes, kSecAttrKeyClass, kSecAttrKeyClassPublic)
    val publicKey = SecKeyCreateWithData(pointData, attributes, null)
    return try {
        publicKey != null &&
            SecKeyVerifySignature(publicKey, kSecKeyAlgorithmECDSASignatureMessageX962SHA256, message, signed, null)
    } finally {
        publicKey?.let { created -> CFRelease(created) }
        CFRelease(attributes)
        CFRelease(signed)
        CFRelease(message)
        CFRelease(pointData)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toCFData(): CFDataRef? {
    if (isEmpty()) {
        return CFDataCreate(null, null, 0)
    }
    return usePinned { pinned ->
        CFDataCreate(null, pinned.addressOf(0).reinterpret<UByteVar>(), size.toLong())
    }
}

private const val POINT_BYTES = 65
private const val ATTRIBUTES = 2
