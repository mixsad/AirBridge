package com.airbridge.relay.update

import android.content.pm.PackageInfo
import android.os.Build
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.min

/**
 * 读取 APK 签名证书的 SHA-256 摘要。
 *
 * 部分系统（尤其 Android 8 / 9 等旧版本）的 PackageManager 在解析「只有 v2 签名」的安装包时
 * 拿不到签名信息，会导致应用内更新误报签名不一致。这里优先直接解析 APK Signature Scheme v2
 * 区块中的证书，解析不到时再回退 PackageManager。
 */
internal object ApkSignatures {

    private const val V2_SCHEME_ID = 0x7109871a
    private const val EOCD_SIGNATURE = 0x06054b50
    private const val EOCD_MIN_SIZE = 22
    private const val MAX_EOCD_SEARCH = 65557
    private val BLOCK_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)

    /** 优先从 v2 签名区块提取，失败时用 PackageManager 的结果兜底。 */
    fun digests(apk: File, info: PackageInfo?): Set<String> {
        val fromBlock = runCatching { digestsFromV2Block(apk) }.getOrDefault(emptySet())
        if (fromBlock.isNotEmpty()) return fromBlock
        return info?.let { digestsFromInfo(it) }.orEmpty()
    }

    /** 当前已安装 App 的签名摘要：同样先读它自己的 APK 文件，避免旧系统 PackageInfo 字段为空。 */
    fun currentDigests(apkPath: String?, info: PackageInfo): Set<String> {
        if (!apkPath.isNullOrBlank()) {
            val fromBlock = runCatching { digestsFromV2Block(File(apkPath)) }.getOrDefault(emptySet())
            if (fromBlock.isNotEmpty()) return fromBlock
        }
        return digestsFromInfo(info)
    }

    fun digestsFromInfo(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        return signatures.mapNotNull { signature ->
            runCatching { sha256Hex(signature.toByteArray()) }.getOrNull()
        }.toSet()
    }

    private fun digestsFromV2Block(file: File): Set<String> {
        if (!file.exists() || file.length() < 32) return emptySet()
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            // 1. 找 ZIP 中央目录结束记录（EOCD）
            val searchSize = min(length, MAX_EOCD_SEARCH.toLong()).toInt()
            val tail = ByteArray(searchSize)
            raf.seek(length - searchSize)
            raf.readFully(tail)
            var eocd = -1
            for (i in tail.size - EOCD_MIN_SIZE downTo 0) {
                if (u32(tail, i) == EOCD_SIGNATURE) {
                    val commentLength = (tail[i + 20].toInt() and 0xff) or
                        ((tail[i + 21].toInt() and 0xff) shl 8)
                    if (i + EOCD_MIN_SIZE + commentLength == tail.size) {
                        eocd = i
                        break
                    }
                }
            }
            if (eocd < 0) return emptySet()
            val cdOffset = u32(tail, eocd + 16).toLong() and 0xffffffffL
            if (cdOffset < 32 || cdOffset > length) return emptySet()

            // 2. 中央目录前 24 字节是 APK 签名区块尾部：块大小 + 魔数
            raf.seek(cdOffset - 24)
            val footer = ByteArray(24)
            raf.readFully(footer)
            if (!footer.copyOfRange(8, 24).contentEquals(BLOCK_MAGIC)) return emptySet()
            val blockSize = u64(footer, 0)
            if (blockSize < 24 || blockSize > cdOffset - 8) return emptySet()
            val blockStart = cdOffset - blockSize - 8
            raf.seek(blockStart)
            val sizeHeader = ByteArray(8)
            raf.readFully(sizeHeader)
            if (u64(sizeHeader, 0) != blockSize) return emptySet()

            // 3. 遍历 ID-值对，取 v2 签名块（0x7109871a）
            val pairsEnd = cdOffset - 24
            var position = blockStart + 8
            while (position + 12 <= pairsEnd) {
                raf.seek(position)
                val pairHeader = ByteArray(12)
                raf.readFully(pairHeader)
                val pairLength = u64(pairHeader, 0)
                if (pairLength < 4 || position + 8 + pairLength > pairsEnd) break
                val id = u32(pairHeader, 8)
                if (id == V2_SCHEME_ID) {
                    val valueLength = pairLength - 4
                    if (valueLength > 4 * 1024 * 1024) return emptySet()
                    val value = ByteArray(valueLength.toInt())
                    raf.readFully(value)
                    return v2Certificates(value).map { sha256Hex(it) }.toSet()
                }
                position += 8 + pairLength.toInt()
            }
        }
        return emptySet()
    }

    /** 解析 v2 签名块里的签名者证书：signers -> signer -> signedData -> certificates。 */
    private fun v2Certificates(block: ByteArray): List<ByteArray> {
        val result = ArrayList<ByteArray>()
        val signers = readLengthPrefixed(block, 0)?.first ?: return result
        var signerPos = 0
        while (signerPos < signers.size) {
            val signerResult = readLengthPrefixed(signers, signerPos) ?: break
            val signer = signerResult.first
            signerPos = signerResult.second
            val signedData = readLengthPrefixed(signer, 0)?.first ?: continue
            val afterDigests = readLengthPrefixed(signedData, 0)?.second ?: continue
            val certificates = readLengthPrefixed(signedData, afterDigests)?.first ?: continue
            var certPos = 0
            while (certPos < certificates.size) {
                val certResult = readLengthPrefixed(certificates, certPos) ?: break
                if (certResult.first.isNotEmpty()) result.add(certResult.first)
                certPos = certResult.second
            }
        }
        return result
    }

    private fun readLengthPrefixed(data: ByteArray, offset: Int): Pair<ByteArray, Int>? {
        if (offset < 0 || offset + 4 > data.size) return null
        val length = u32(data, offset)
        if (length < 0 || offset + 4L + length > data.size) return null
        val start = offset + 4
        return data.copyOfRange(start, start + length) to (start + length)
    }

    private fun u32(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xff) or
            ((buf[offset + 1].toInt() and 0xff) shl 8) or
            ((buf[offset + 2].toInt() and 0xff) shl 16) or
            ((buf[offset + 3].toInt() and 0xff) shl 24)

    private fun u64(buf: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) {
            value = value or ((buf[offset + i].toLong() and 0xffL) shl (8 * i))
        }
        return value
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
