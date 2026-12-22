package com.pennywiseai.tracker.data.cloud

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.random.Random

class CloudBackupCodecTest {
    @Test
    fun roundTripPreservesEveryByte() {
        val raw = """{"_format":"PennyWise Backup v1.3","database":{"transactions":[]}}""".toByteArray()
        val encoded = CloudBackupCodec.encode(ByteArrayInputStream(raw))
        assertArrayEquals(raw, CloudBackupCodec.decode(encoded.bytes, encoded.sha256))
    }

    @Test
    fun modifiedPayloadIsRejected() {
        val encoded = CloudBackupCodec.encode(ByteArrayInputStream("Synthetic".toByteArray()))
        val changed = encoded.bytes.copyOf().also { it[0] = 0 }
        assertThrows(IllegalArgumentException::class.java) {
            CloudBackupCodec.decode(changed, encoded.sha256)
        }
    }

    @Test
    fun oversizedCompressedBackupIsRejected() {
        val raw = Random(17).nextBytes(CloudBackupCodec.MAX_COMPRESSED_BYTES + 65_536)
        assertThrows(IllegalArgumentException::class.java) {
            CloudBackupCodec.encode(ByteArrayInputStream(raw))
        }
    }

    @Test
    fun oversizedExpandedBackupIsRejected() {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { gzip ->
            repeat(CloudBackupCodec.MAX_RAW_BYTES / 8192 + 1) { gzip.write(ByteArray(8192)) }
        }
        val bytes = output.toByteArray()
        val checksum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
        assertThrows(IllegalArgumentException::class.java) {
            CloudBackupCodec.decode(bytes, checksum)
        }
    }

    @Test
    fun emptyBackupIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            CloudBackupCodec.encode(ByteArrayInputStream(byteArrayOf()))
        }
    }
}
