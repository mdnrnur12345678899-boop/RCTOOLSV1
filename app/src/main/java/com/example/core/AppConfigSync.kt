package com.example.core

import android.content.Context
import android.os.Process
import java.security.MessageDigest

internal object AppConfigSync {
    private const val XOR_KEY: Byte = 0x5A

    // Protected token payload 0x01
    private val OBF_BASE = byteArrayOf(
        0x32, 0x2E, 0x2E, 0x2A, 0x29, 0x60, 0x75, 0x75, 0x29, 0x33, 0x3E, 0x38, 0x2F, 0x23, 0x3F, 0x28,
        0x37, 0x2F, 0x31, 0x2E, 0x3F, 0x28, 0x77, 0x28, 0x39, 0x77, 0x33, 0x3B, 0x29, 0x33, 0x34, 0x74,
        0x6E, 0x32, 0x6E, 0x74, 0x20, 0x3F, 0x28, 0x35, 0x77, 0x38, 0x35, 0x2E, 0x74, 0x35, 0x28, 0x3D,
        0x75, 0x3B, 0x2A, 0x33, 0x75, 0x2C, 0x6B
    )
    private const val HASH_BASE = "ca4354843e86957c1751eba897acfa60eb9f5abc7a64bbdaae6f88adbbbadc53"

    // Protected token payload 0x02
    private val OBF_TG = byteArrayOf(
        0x32, 0x2E, 0x2E, 0x2A, 0x29, 0x60, 0x75, 0x75, 0x2E, 0x74, 0x37, 0x3F, 0x75, 0x28, 0x39, 0x33,
        0x3B, 0x29, 0x33, 0x34
    )
    private const val HASH_TG = "dc21779ec223fb81b65f4ef7b9c6961f4e6763634808e5d216df0e75ed3a46d3"

    // Protected token payload 0x03
    private val OBF_IDENTIFY = byteArrayOf(
        0x32, 0x2E, 0x2E, 0x2A, 0x29, 0x60, 0x75, 0x75, 0x36, 0x33, 0x37, 0x33, 0x2E, 0x3F, 0x3E, 0x74,
        0x3C, 0x3B, 0x39, 0x3F, 0x38, 0x35, 0x35, 0x31, 0x74, 0x39, 0x35, 0x37, 0x75, 0x36, 0x35, 0x3D,
        0x33, 0x34, 0x75, 0x33, 0x3E, 0x3F, 0x34, 0x2E, 0x33, 0x3C, 0x23, 0x75, 0x65
    )
    private const val HASH_IDENTIFY = "c76fa591a1089b780d7a8479d306a92159fb80955e9969b6deed79b642e92b00"

    // Protected token payload 0x04
    private val OBF_REG = byteArrayOf(
        0x32, 0x2E, 0x2E, 0x2A, 0x29, 0x60, 0x75, 0x75, 0x36, 0x33, 0x37, 0x33, 0x2E, 0x3F, 0x3E, 0x74,
        0x3C, 0x3B, 0x39, 0x3F, 0x38, 0x35, 0x35, 0x31, 0x74, 0x39, 0x35, 0x37, 0x75, 0x28, 0x3F, 0x3D,
        0x75
    )
    private const val HASH_REG = "395104265be6a22fa6fb92efaa54aa4fa3bf0eda45b645da9b465ace5a823676"

    // Protected token payload 0x05 (ECDSA P-256 verification key)
    private val OBF_CTRL_PUB = byteArrayOf(
        0x17, 0x1c, 0x31, 0x2d, 0x1f, 0x2d, 0x03, 0x12, 0x11, 0x35, 0x00, 0x13, 0x20, 0x30, 0x6a, 0x19,
        0x1b, 0x0b, 0x03, 0x13, 0x11, 0x35, 0x00, 0x13, 0x20, 0x30, 0x6a, 0x1e, 0x1b, 0x0b, 0x39, 0x1e,
        0x0b, 0x3d, 0x1b, 0x1f, 0x3d, 0x71, 0x6e, 0x0d, 0x0e, 0x1c, 0x2a, 0x19, 0x38, 0x1b, 0x1c, 0x28,
        0x63, 0x2b, 0x0b, 0x08, 0x6f, 0x6f, 0x3e, 0x6a, 0x0c, 0x37, 0x68, 0x1b, 0x1e, 0x00, 0x6d, 0x0f,
        0x1c, 0x39, 0x6b, 0x31, 0x14, 0x29, 0x28, 0x30, 0x08, 0x09, 0x1d, 0x3e, 0x32, 0x31, 0x23, 0x2e,
        0x2b, 0x0f, 0x6b, 0x03, 0x17, 0x39, 0x0e, 0x63, 0x0b, 0x18, 0x20, 0x2a, 0x3e, 0x75, 0x0b, 0x6a,
        0x30, 0x13, 0x6f, 0x34, 0x2f, 0x1b, 0x34, 0x2e, 0x62, 0x63, 0x2a, 0x34, 0x37, 0x29, 0x37, 0x13,
        0x2e, 0x35, 0x00, 0x1f, 0x13, 0x3d, 0x75, 0x1e, 0x2f, 0x3d, 0x67, 0x67
    )
    private const val HASH_CTRL_PUB = "d2b68212da60bb6e8514d159b9b4e1ff786ce5930f689e769bd85c5edf0df878"

    // Protected token payload 0x06
    private val OBF_LIVE_CHECK = byteArrayOf(
        0x32, 0x2e, 0x2e, 0x2a, 0x29, 0x60, 0x75, 0x75, 0x3e, 0x35, 0x34, 0x3d, 0x2c, 0x3b, 0x34, 0x3c,
        0x38, 0x74, 0x34, 0x3f, 0x2e, 0x75, 0x39, 0x32, 0x3f, 0x39, 0x31, 0x05, 0x36, 0x33, 0x2c, 0x3f,
        0x05, 0x2f, 0x33, 0x3e, 0x75
    )
    private const val HASH_LIVE_CHECK = "e0b89affd7f915ad4bf942bc50a3ef49062885db2793679701ffe529a3481c2f"

    // Protected token payload 0x07
    private val OBF_TG_HANDLE = byteArrayOf(0x1a, 0x28, 0x39, 0x33, 0x3b, 0x29, 0x33, 0x34)
    private const val HASH_TG_HANDLE = "0720196f6388d6510ec60b0de8c0a82617f1eb105e789a21c29731e412793241"

    internal fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun sha256Hex(text: String): String {
        return sha256Hex(text.toByteArray(Charsets.UTF_8))
    }

    internal fun decodeXor(obfBytes: ByteArray): ByteArray {
        val out = ByteArray(obfBytes.size)
        for (i in obfBytes.indices) {
            out[i] = (obfBytes[i].toInt() xor XOR_KEY.toInt()).toByte()
        }
        return out
    }

    private fun decodeAndVerify(obfBytes: ByteArray, expectedHash: String, requireRuntimeStage: Boolean = true): String {
        if (requireRuntimeStage) {
            IntegrityPolicy.assertActiveStage()
        }
        val out = decodeXor(obfBytes)
        val actualHash = sha256Hex(out)
        if (actualHash != expectedHash) {
            forceCrash("Endpoint integrity mismatch.")
        }
        return String(out, Charsets.UTF_8)
    }

    internal fun forceCrash(reason: String = "Security check failed."): Nothing {
        try {
            Runtime.getRuntime().halt(1)
        } catch (_: Throwable) {}
        try {
            Process.killProcess(Process.myPid())
        } catch (_: Throwable) {}
        throw SecurityException(reason)
    }

    fun stageAttach(context: Context) {
        IntegrityPolicy.onStageAttach(context)
    }

    fun stageAppCreate(context: Context) {
        IntegrityPolicy.onStageAppCreate(context)
    }

    fun stageActivity(context: Context) {
        IntegrityPolicy.onStageActivity(context)
    }

    fun stageViewModel(context: Context): Boolean {
        return IntegrityPolicy.onStageViewModel(context)
    }

    fun verifyActiveChain(context: Context? = null): Boolean {
        verifyAllEndpointsIntact()
        return IntegrityPolicy.onVerifyActiveChain(context)
    }

    internal fun verifyAllEndpointsIntact() {
        decodeAndVerify(OBF_BASE, HASH_BASE, requireRuntimeStage = false)
        decodeAndVerify(OBF_IDENTIFY, HASH_IDENTIFY, requireRuntimeStage = false)
        decodeAndVerify(OBF_REG, HASH_REG, requireRuntimeStage = false)
        decodeAndVerify(OBF_TG, HASH_TG, requireRuntimeStage = false)
        decodeAndVerify(OBF_CTRL_PUB, HASH_CTRL_PUB, requireRuntimeStage = false)
        val liveCheck = decodeAndVerify(OBF_LIVE_CHECK, HASH_LIVE_CHECK, requireRuntimeStage = false)
        if (sha256Hex(com.example.data.local.UserPrefs.TARGET_LIVE_CHECK_URL) != HASH_LIVE_CHECK ||
            com.example.data.local.UserPrefs.TARGET_LIVE_CHECK_URL != liveCheck
        ) {
            forceCrash("Target URL integrity mismatch.")
        }
        decodeAndVerify(OBF_TG_HANDLE, HASH_TG_HANDLE, requireRuntimeStage = false)
    }

    fun resolveBaseEndpoint(): String {
        return decodeAndVerify(OBF_BASE, HASH_BASE)
    }

    fun resolveIdentifyEndpoint(): String {
        return decodeAndVerify(OBF_IDENTIFY, HASH_IDENTIFY)
    }

    fun resolveRegEndpoint(): String {
        return decodeAndVerify(OBF_REG, HASH_REG)
    }

    fun resolveTelegramChannelUrl(): String {
        return decodeAndVerify(OBF_TG, HASH_TG)
    }

    fun resolveControlPublicKeyBase64(): String {
        return decodeAndVerify(OBF_CTRL_PUB, HASH_CTRL_PUB, requireRuntimeStage = false)
    }
}
