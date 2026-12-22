package com.pennywiseai.tracker.data.cloud

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Bounded, checksummed transport for the existing backup format. No wire-format change. */
internal object CloudBackupCodec {
    const val MAX_COMPRESSED_BYTES = 750_000
    const val MAX_RAW_BYTES = 24 * 1024 * 1024

    data class Snapshot(val bytes: ByteArray, val sha256: String)

    fun encode(input: InputStream): Snapshot {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { gzip ->
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_RAW_BYTES) { "Backup exceeds raw size limit" }
                gzip.write(buffer, 0, count)
                require(output.size() <= MAX_COMPRESSED_BYTES) { "Backup exceeds cloud size limit" }
            }
            require(total > 0)
        }
        val bytes = output.toByteArray()
        require(bytes.size <= MAX_COMPRESSED_BYTES) { "Backup exceeds cloud size limit" }
        return Snapshot(bytes, digest(bytes))
    }

    fun decode(bytes: ByteArray, sha256: String): ByteArray {
        require(bytes.size in 1..MAX_COMPRESSED_BYTES)
        require(digest(bytes) == sha256) { "Backup integrity check failed" }
        return GZIPInputStream(ByteArrayInputStream(bytes)).use { gzip ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = gzip.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_RAW_BYTES) { "Backup exceeds raw size limit" }
                output.write(buffer, 0, count)
            }
            output.toByteArray().also { require(it.isNotEmpty()) }
        }
    }

    private fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
}
