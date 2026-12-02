package com.example.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import android.util.Base64
import com.example.R
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Locale
import java.util.zip.ZipFile

internal object IntegrityPolicy {

    private const val EXPECTED_PACKAGE = "com.rc.tools.v2"
    private const val EXPECTED_APP_CLASS = "com.example.RcApplication"
    private const val MANIFEST_ASSET_NAME = "rc_integrity.sig"
    private const val MANIFEST_ZIP_PATH = "assets/rc_integrity.sig"

    // Release signing certificate SHA-256 (XOR 0x5A)
    private val OBF_REL_CERT_SHA256 = byteArrayOf(
        0x6b, 0x3e, 0x3e, 0x3e, 0x3e, 0x6b, 0x38, 0x6d, 0x6b, 0x63, 0x69, 0x63, 0x6f, 0x6b, 0x6c, 0x63,
        0x6e, 0x3e, 0x68, 0x3c, 0x6d, 0x68, 0x3e, 0x68, 0x3b, 0x39, 0x63, 0x6e, 0x68, 0x63, 0x6f, 0x69,
        0x3f, 0x3c, 0x3c, 0x6b, 0x38, 0x63, 0x62, 0x63, 0x3b, 0x38, 0x6b, 0x6c, 0x6b, 0x38, 0x6c, 0x3c,
        0x3e, 0x68, 0x6a, 0x3f, 0x3b, 0x6d, 0x62, 0x6f, 0x3e, 0x3f, 0x6f, 0x6e, 0x3c, 0x62, 0x6a, 0x6a
    )
    private const val HASH_OF_REL_CERT = "54cfadb9be12dd3fc80b4fca272a88591ae1d37f6938bf044f212d28ef6f49c0"

    private val EXPECTED_STRING_HASHES: List<Pair<Int, String>> = listOf(
        R.string.app_name to "94478748efb21c1889b662f06bffb88da1b645dd9f6262937e2211fcabf72d70",
        R.string.nav_home to "3a78695388b38b5cceefaf6796b0137877514593543b91af2752d5a17e3d736c",
        R.string.nav_history to "0e769600933790607b2a13b33ddfade0fa17810eb62c3b28ee23e59516516491",
        R.string.nav_web to "dcc839a4015c4b7dd9db959a8f757833b8adb92462a751b973386e453c6d58a3",
        R.string.nav_ranges to "f3ed96635e67afae9316cbe663b8205f23f262f8a62aff49c058630e67747089",
        R.string.nav_otp_api to "705d1bccd0795225ce5ed39a268e0281c81cb922c8d9259ccde3a94b37b70cb7",
        R.string.create_account to "0dffe234b44793b6158e663740fc9cf1b45738bce4be453244c96e056e6207c3",
        R.string.web_count_label to "ab128f21b85f302116f0361763f787593ab970ff7f286483acf37982a917b40e",
        R.string.input_range_label to "5de74a81b192304c10bf7b8cf50e863a19e8ae4c38a4d5c5116359db0deed29f",
        R.string.input_password_label to "3a3968f63310f9bf0d2f3638d427e0b1b820ecce6f5ca2cda52b776b8ac52423",
        R.string.api_key_label to "a6536842232d361d4497a1f92fff78ad6996e49d2b04e2e576ff4440725c7ac7",
        R.string.base_url_label to "70589413a3c9793339fcf764276727ac652fa7dfe2f15fb5671251303a52ca49",
        R.string.balance_title to "ffa7ea7e6732e095e62fad637c8432ba20c6cf09c6e6a25a98f3ad9dab5e0a3b",
        R.string.request_number to "efc0f6ea5e81ed802455e24757d743a698fb3c28e1274e6802f0715f8a27e6b1",
        R.string.waiting_otp to "37c4ce6e137b22f90fd19c737272567767b0a7fe0724ed271a578991e71eda86",
        R.string.copy_success to "d37078fe6a1faa15fc48c293dd1d4c37698eb0cfafae8ca1c456b0cc4600db11",
        R.string.target_url_display to "2b053903331637b0d833a9f866fab0e50fbb7f633a81151c592b0f7a0fc36d0f",
        R.string.setup_incomplete_warning to "493ede413c8be5cfd736f30c379eb24b3ca8f41a8cbf123d4528125aa76500a5",
        R.string.nav_profile to "d696a35bdd1883da07a8d6c41bb7a3153381b23aa197629ee273479a6eaa5a9c"
    )

    private val SUSPICIOUS_HOOK_CLASSES = arrayOf(
        "bin.mt.signature.KillerApplication",
        "cc.binmt.signature.PmsHookApplication",
        "bin.mt.apksignaturekiller.HookApplication",
        "np.manager.SignatureKill",
        "np.manager.KillerApplication",
        "com.anfengde.android.hook.Hook",
        "de.robv.android.xposed.XposedBridge",
        "com.saurik.substrate.MS"
    )

    private val SUSPICIOUS_MAP_TOKENS = arrayOf(
        "frida",
        "xposed",
        "lsposed",
        "edxposed",
        "substrate",
        "signaturekiller",
        "origin.apk",
        "bin.mt.",
        "cc.binmt.",
        "libmt_kill"
    )

    @Volatile
    private var stageMask: Int = 0

    @Volatile
    private var fullApkDone: Boolean = false

    @Volatile
    private var fullApkVerified: Boolean = false

    @Volatile
    private var fullApkCheckStarted: Boolean = false

    @Volatile
    private var cachedCertSha256: String? = null

    @Volatile
    private var lastDeepVerifyMs: Long = 0L

    private fun expectedCertSha256(): String {
        val cached = cachedCertSha256
        if (cached != null) return cached
        val decoded = String(AppConfigSync.decodeXor(OBF_REL_CERT_SHA256), Charsets.UTF_8)
        if (AppConfigSync.sha256Hex(decoded) != HASH_OF_REL_CERT) {
            AppConfigSync.forceCrash("Cert reference mismatch.")
        }
        cachedCertSha256 = decoded
        return decoded
    }

    fun onStageAttach(context: Context) {
        runFastChecks(context)
        stageMask = stageMask or 0x01
    }

    fun onStageAppCreate(context: Context) {
        if ((stageMask and 0x01) == 0) {
            runFastChecks(context)
            stageMask = stageMask or 0x01
        }
        verifyApplicationClass(context)
        runFastChecks(context)
        stageMask = stageMask or 0x02
        startFullApkVerificationAsync(context.applicationContext ?: context)
    }

    fun onStageActivity(context: Context) {
        if ((stageMask and 0x03) != 0x03) {
            AppConfigSync.forceCrash("Invalid startup stage.")
        }
        verifyApplicationClass(context)
        runFastChecks(context)
        if (fullApkDone && !fullApkVerified) {
            AppConfigSync.forceCrash("APK integrity failed.")
        }
        stageMask = stageMask or 0x04
    }

    fun onStageViewModel(context: Context): Boolean {
        if ((stageMask and 0x03) != 0x03) {
            AppConfigSync.forceCrash("Invalid VM stage.")
        }
        verifyApplicationClass(context)
        runFastChecks(context)
        if (fullApkDone && !fullApkVerified) {
            AppConfigSync.forceCrash("APK integrity failed.")
        }
        stageMask = stageMask or 0x08
        return true
    }

    fun onVerifyActiveChain(context: Context?): Boolean {
        if ((stageMask and 0x03) != 0x03) {
            AppConfigSync.forceCrash("Broken chain stage.")
        }
        if (fullApkDone && !fullApkVerified) {
            AppConfigSync.forceCrash("APK integrity failed.")
        }
        verifyEnvironmentHooks(context)
        if (context != null) {
            runFastChecks(context)
            val now = System.currentTimeMillis()
            if (!fullApkVerified || (now - lastDeepVerifyMs) > 60_000L) {
                if (Looper.myLooper() != Looper.getMainLooper()) {
                    verifyFullApkSync(context)
                } else if (!fullApkCheckStarted) {
                    startFullApkVerificationAsync(context.applicationContext ?: context)
                }
            }
        }
        return true
    }

    fun assertActiveStage() {
        if ((stageMask and 0x01) == 0) {
            AppConfigSync.forceCrash("Missing attach stage.")
        }
        if (fullApkDone && !fullApkVerified) {
            AppConfigSync.forceCrash("Tampered APK.")
        }
    }

    private fun verifyApplicationClass(context: Context) {
        val appCtx = context.applicationContext ?: AppConfigSync.forceCrash("Null app context.")
        if (appCtx.javaClass.name != EXPECTED_APP_CLASS) {
            AppConfigSync.forceCrash("Application class tampered.")
        }
        if (appCtx.javaClass.superclass?.name != "android.app.Application") {
            AppConfigSync.forceCrash("Application superclass tampered.")
        }
    }

    private fun runFastChecks(context: Context) {
        if (context.packageName != EXPECTED_PACKAGE) {
            AppConfigSync.forceCrash("Package name mismatch.")
        }
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            AppConfigSync.forceCrash("Debuggable flag set.")
        }
        AppConfigSync.verifyAllEndpointsIntact()
        verifyEnvironmentHooks(context)
        verifyPackageManagerSignatures(context)
        verifyStringResources(context)
        verifyAssetIntegrityHeader(context)
    }

    private fun verifyEnvironmentHooks(context: Context?) {
        for (clsName in SUSPICIOUS_HOOK_CLASSES) {
            val found = try {
                Class.forName(clsName, false, IntegrityPolicy::class.java.classLoader)
                true
            } catch (_: Throwable) {
                false
            }
            if (found) {
                AppConfigSync.forceCrash("Hook framework detected.")
            }
        }

        if (context != null) {
            val pm = context.packageManager
            val pmClass = pm.javaClass
            val pmName = pmClass.name
            if (pmName.contains("Proxy", ignoreCase = true) ||
                pmName.contains("Hook", ignoreCase = true) ||
                pmName.contains("Kill", ignoreCase = true) ||
                pmName.contains("bin.mt", ignoreCase = true)
            ) {
                AppConfigSync.forceCrash("PackageManager proxy detected.")
            }
            if (pmClass.classLoader === IntegrityPolicy::class.java.classLoader) {
                AppConfigSync.forceCrash("PackageManager classloader tampered.")
            }

            // Check root assets for injected signature-killer payloads
            val rootAssets = try {
                context.assets.list("") ?: emptyArray()
            } catch (_: Throwable) {
                AppConfigSync.forceCrash("Assets unreadable.")
            }
            if (!rootAssets.contains(MANIFEST_ASSET_NAME)) {
                AppConfigSync.forceCrash("Missing integrity asset.")
            }
            for (name in rootAssets) {
                if (name == MANIFEST_ASSET_NAME) continue
                val lower = name.lowercase(Locale.US)
                if (lower.endsWith(".apk") ||
                    lower.endsWith(".dex") ||
                    lower.endsWith(".jar") ||
                    lower.endsWith(".so") ||
                    lower.contains("origin") ||
                    lower.contains("signature") ||
                    lower.contains("mt_kill")
                ) {
                    AppConfigSync.forceCrash("Unexpected asset payload.")
                }
            }
        }

        try {
            val mapsFile = File("/proc/self/maps")
            if (mapsFile.canRead()) {
                mapsFile.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val lower = line.lowercase(Locale.US)
                        for (token in SUSPICIOUS_MAP_TOKENS) {
                            if (lower.contains(token)) {
                                AppConfigSync.forceCrash("Injected module detected.")
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun verifyPackageManagerSignatures(context: Context) {
        val expected = expectedCertSha256()
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes: ByteArray = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: AppConfigSync.forceCrash("Missing signingInfo.")
                if (signingInfo.hasMultipleSigners()) {
                    AppConfigSync.forceCrash("Multiple signers rejected.")
                }
                val signers = signingInfo.apkContentsSigners
                if (signers == null || signers.size != 1) {
                    AppConfigSync.forceCrash("Signer count mismatch.")
                }
                signers[0].toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                val sigs = info.signatures
                if (sigs == null || sigs.size != 1) {
                    AppConfigSync.forceCrash("Legacy signer count mismatch.")
                }
                sigs[0].toByteArray()
            }
        } catch (t: Throwable) {
            if (t is SecurityException) throw t
            AppConfigSync.forceCrash("Signature query failed.")
        }
        val actual = AppConfigSync.sha256Hex(certBytes)
        if (actual != expected) {
            AppConfigSync.forceCrash("APK signing certificate mismatch.")
        }
    }

    private fun verifyStringResources(context: Context) {
        val res = context.resources
        for ((resId, expectedHash) in EXPECTED_STRING_HASHES) {
            val value = try {
                res.getString(resId)
            } catch (_: Throwable) {
                AppConfigSync.forceCrash("Missing string resource.")
            }
            if (AppConfigSync.sha256Hex(value) != expectedHash) {
                AppConfigSync.forceCrash("String resource tampered.")
            }
        }
    }

    private fun verifyAssetIntegrityHeader(context: Context): ParsedIntegrityManifest {
        val assetBytes = try {
            context.assets.open(MANIFEST_ASSET_NAME).use { it.readBytes() }
        } catch (_: Throwable) {
            AppConfigSync.forceCrash("Integrity manifest missing.")
        }
        return parseAndVerifyManifestBytes(assetBytes)
    }

    private data class ParsedIntegrityManifest(
        val rawBytes: ByteArray,
        val fileHashes: Map<String, String>,
        val expectedFileCount: Int
    )

    private fun parseAndVerifyManifestBytes(bytes: ByteArray): ParsedIntegrityManifest {
        if (bytes.size < 16) {
            AppConfigSync.forceCrash("Corrupt integrity manifest.")
        }
        if (bytes[0] != 'R'.code.toByte() ||
            bytes[1] != 'C'.code.toByte() ||
            bytes[2] != 'I'.code.toByte() ||
            bytes[3] != 'G'.code.toByte()
        ) {
            AppConfigSync.forceCrash("Invalid integrity header.")
        }
        val payloadLen = ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        if (payloadLen <= 0 || 8 + payloadLen >= bytes.size) {
            AppConfigSync.forceCrash("Invalid integrity length.")
        }
        val payload = bytes.copyOfRange(8, 8 + payloadLen)
        val sigBytes = bytes.copyOfRange(8 + payloadLen, bytes.size)

        val pubKeyB64 = AppConfigSync.resolveControlPublicKeyBase64()
        val pubKeyDer = Base64.decode(pubKeyB64, Base64.DEFAULT)
        val pubKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(pubKeyDer))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(pubKey)
        verifier.update(payload)
        if (!verifier.verify(sigBytes)) {
            AppConfigSync.forceCrash("Integrity ECDSA signature invalid.")
        }

        val text = String(payload, Charsets.UTF_8)
        var pkgSeen = false
        var certSeen = false
        var filesCount = -1
        val hashes = HashMap<String, String>(256)

        for (rawLine in text.lineSequence()) {
            if (rawLine.isEmpty()) continue
            val eqIdx = rawLine.indexOf('=')
            if (eqIdx <= 0) AppConfigSync.forceCrash("Malformed manifest line.")
            val k = rawLine.substring(0, eqIdx)
            val v = rawLine.substring(eqIdx + 1)
            when (k) {
                "VERSION" -> {
                    if (v != "1") AppConfigSync.forceCrash("Unsupported manifest version.")
                }
                "PACKAGE" -> {
                    if (v != EXPECTED_PACKAGE) AppConfigSync.forceCrash("Manifest package mismatch.")
                    pkgSeen = true
                }
                "CERT" -> {
                    if (v != expectedCertSha256()) AppConfigSync.forceCrash("Manifest cert mismatch.")
                    certSeen = true
                }
                "FILES" -> {
                    filesCount = v.toIntOrNull() ?: AppConfigSync.forceCrash("Manifest count invalid.")
                }
                else -> {
                    if (hashes.put(k, v) != null) {
                        AppConfigSync.forceCrash("Duplicate manifest entry.")
                    }
                }
            }
        }

        if (!pkgSeen || !certSeen || filesCount <= 0 || hashes.size != filesCount) {
            AppConfigSync.forceCrash("Incomplete manifest.")
        }

        return ParsedIntegrityManifest(bytes, hashes, filesCount)
    }

    private fun startFullApkVerificationAsync(context: Context) {
        if (fullApkCheckStarted) return
        fullApkCheckStarted = true
        Thread({
            try {
                verifyFullApkSync(context)
            } catch (_: Throwable) {
                fullApkVerified = false
                fullApkDone = true
                AppConfigSync.forceCrash("Background integrity check failed.")
            }
        }, "rc-integrity-verifier").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun isApkSignatureMetadataEntry(name: String): Boolean {
        if (name == MANIFEST_ZIP_PATH || name == "stamp-cert-sha256") return true
        if (name == "META-INF/MANIFEST.MF") return true
        if (name.startsWith("META-INF/") && !name.substringAfter("META-INF/").contains('/')) {
            val upper = name.uppercase(Locale.US)
            if (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".EC") || upper.endsWith(".DSA")) {
                return true
            }
        }
        return false
    }

    @Synchronized
    private fun verifyFullApkSync(context: Context) {
        val sourcePath = context.applicationInfo.sourceDir
        if (sourcePath.isNullOrBlank()) {
            AppConfigSync.forceCrash("Missing sourceDir.")
        }
        val apkFile = File(sourcePath)
        if (!apkFile.isFile || !apkFile.canRead()) {
            AppConfigSync.forceCrash("Unreadable APK file.")
        }

        // 1. Parse raw APK Signing Block (v2 / v3) directly from disk (bypasses PackageManager hooks)
        verifyRawApkSigningBlock(apkFile, expectedCertSha256())

        // 2. Verify asset manifest bytes match the ZIP entry bytes exactly and verify ECDSA signature
        val parsed = verifyAssetIntegrityHeader(context)

        ZipFile(apkFile).use { zip ->
            val zipSigEntry = zip.getEntry(MANIFEST_ZIP_PATH)
                ?: AppConfigSync.forceCrash("Missing ZIP integrity entry.")
            val zipSigBytes = zip.getInputStream(zipSigEntry).use { it.readBytes() }
            if (!zipSigBytes.contentEquals(parsed.rawBytes)) {
                AppConfigSync.forceCrash("Asset vs ZIP manifest mismatch.")
            }

            val seenNames = HashSet<String>(parsed.expectedFileCount + 16)
            var verifiedCount = 0
            val buf = ByteArray(16384)
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                if (!seenNames.add(name)) {
                    AppConfigSync.forceCrash("Duplicate ZIP entry: $name")
                }
                if (isApkSignatureMetadataEntry(name)) continue

                val expectedEntryHash = parsed.fileHashes[name]
                    ?: AppConfigSync.forceCrash("Unexpected APK entry: $name")

                val md = MessageDigest.getInstance("SHA-256")
                zip.getInputStream(entry).use { stream ->
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        md.update(buf, 0, read)
                    }
                }
                val actualEntryHash = md.digest().joinToString("") { "%02x".format(it) }
                if (actualEntryHash != expectedEntryHash) {
                    AppConfigSync.forceCrash("Modified APK entry: $name")
                }
                verifiedCount++
            }

            if (verifiedCount != parsed.expectedFileCount) {
                AppConfigSync.forceCrash("APK entry count mismatch.")
            }
        }

        lastDeepVerifyMs = System.currentTimeMillis()
        fullApkVerified = true
        fullApkDone = true
    }

    private fun verifyRawApkSigningBlock(apkFile: File, expectedCertSha256: String) {
        RandomAccessFile(apkFile, "r").use { raf ->
            val fileLen = raf.length()
            if (fileLen < 22L) AppConfigSync.forceCrash("Truncated APK.")

            val maxSearch = minOf(fileLen, 65557L).toInt()
            val tailOffset = fileLen - maxSearch
            val tail = ByteArray(maxSearch)
            raf.seek(tailOffset)
            raf.readFully(tail)

            var eocdInTail = -1
            for (i in maxSearch - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4b.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    val commentLen = ((tail[i + 20].toInt() and 0xFF) or
                        ((tail[i + 21].toInt() and 0xFF) shl 8))
                    if (i + 22 + commentLen == maxSearch) {
                        eocdInTail = i
                        break
                    }
                }
            }
            if (eocdInTail < 0) AppConfigSync.forceCrash("Missing ZIP EoCD.")

            val cdOffset = ByteBuffer.wrap(tail, eocdInTail + 16, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int.toLong() and 0xFFFFFFFFL
            if (cdOffset < 32L || cdOffset >= fileLen) {
                AppConfigSync.forceCrash("Invalid ZIP CD offset.")
            }

            val footer = ByteArray(24)
            raf.seek(cdOffset - 24L)
            raf.readFully(footer)
            val magic = String(footer, 8, 16, Charsets.US_ASCII)
            if (magic != "APK Sig Block 42") {
                AppConfigSync.forceCrash("Missing APK Sig Block v2/v3.")
            }

            val blockSizeExcludeFirst8 = ByteBuffer.wrap(footer, 0, 8)
                .order(ByteOrder.LITTLE_ENDIAN).long
            val blockStart = cdOffset - blockSizeExcludeFirst8 - 8L
            if (blockStart < 0L || blockSizeExcludeFirst8 < 24L || blockSizeExcludeFirst8 > 16L * 1024 * 1024) {
                AppConfigSync.forceCrash("Invalid APK Sig Block size.")
            }

            val blockBytes = ByteArray((cdOffset - blockStart).toInt())
            raf.seek(blockStart)
            raf.readFully(blockBytes)
            val bb = ByteBuffer.wrap(blockBytes).order(ByteOrder.LITTLE_ENDIAN)
            val headerSize = bb.long
            if (headerSize != blockSizeExcludeFirst8) {
                AppConfigSync.forceCrash("APK Sig Block header/footer mismatch.")
            }

            var foundVerifiedV2OrV3 = false
            val pairsEnd = blockBytes.size - 24
            while (bb.position() < pairsEnd) {
                val pairLen = bb.long
                if (pairLen < 4L || bb.position() + pairLen > pairsEnd) {
                    AppConfigSync.forceCrash("Corrupt APK Sig pair.")
                }
                val id = bb.int
                val valLen = (pairLen - 4L).toInt()
                val valuePos = bb.position()
                if (id == 0x7109871a || id == 0xf05368c0.toInt()) {
                    val valueSlice = ByteBuffer.wrap(blockBytes, valuePos, valLen)
                        .order(ByteOrder.LITTLE_ENDIAN)
                    verifySignerCertificatesInV2V3(valueSlice, expectedCertSha256)
                    foundVerifiedV2OrV3 = true
                }
                bb.position(valuePos + valLen)
            }

            if (!foundVerifiedV2OrV3) {
                AppConfigSync.forceCrash("No v2/v3 signature block found.")
            }
        }
    }

    private fun readLengthPrefixed(buf: ByteBuffer): ByteBuffer {
        if (buf.remaining() < 4) AppConfigSync.forceCrash("Truncated Sig Block field.")
        val len = buf.int
        if (len < 0 || len > buf.remaining()) AppConfigSync.forceCrash("Invalid Sig Block length.")
        val slice = buf.slice().order(ByteOrder.LITTLE_ENDIAN)
        slice.limit(len)
        buf.position(buf.position() + len)
        return slice
    }

    private fun verifySignerCertificatesInV2V3(schemeBlock: ByteBuffer, expectedCertSha256: String) {
        val signers = readLengthPrefixed(schemeBlock)
        var signerCount = 0
        while (signers.hasRemaining()) {
            signerCount++
            if (signerCount > 1) AppConfigSync.forceCrash("Multiple v2/v3 signers.")
            val signer = readLengthPrefixed(signers)
            val signedData = readLengthPrefixed(signer)
            readLengthPrefixed(signedData) // digests
            val certs = readLengthPrefixed(signedData)
            if (!certs.hasRemaining()) AppConfigSync.forceCrash("No certificate in signer.")
            val firstCert = readLengthPrefixed(certs)
            val certBytes = ByteArray(firstCert.remaining())
            firstCert.get(certBytes)
            val actualHash = AppConfigSync.sha256Hex(certBytes)
            if (actualHash != expectedCertSha256) {
                AppConfigSync.forceCrash("Raw APK Sig Block cert mismatch.")
            }
        }
        if (signerCount != 1) AppConfigSync.forceCrash("Empty v2/v3 signers.")
    }
}
