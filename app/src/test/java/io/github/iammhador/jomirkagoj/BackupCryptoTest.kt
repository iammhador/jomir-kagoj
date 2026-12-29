package io.github.iammhador.jomirkagoj

import io.github.iammhador.jomirkagoj.backup.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class BackupCryptoTest {
    private val pw = "পাসওয়ার্ড 123"
    private fun lock(data: ByteArray): ByteArray = ByteArrayOutputStream().also { o ->
        BackupCrypto.encrypting(o, pw.toCharArray(), 1000).use { it.write(data) }
    }.toByteArray()
    private fun open(b: ByteArray, p: String = pw) = BackupCrypto.decrypting(b.inputStream(), p.toCharArray()).use { it.readBytes() }

    @Test fun roundTripAtChunkEdges() {
        for (n in listOf(0, 1, 65535, 65536, 65537, 131072, 300_000)) {
            val data = Random(n).nextBytes(n)
            assertArrayEquals("size $n", data, open(lock(data)))
        }
    }
    @Test(expected = WrongPasswordException::class) fun wrongPassword() { open(lock(ByteArray(10)), "nope") }
    @Test(expected = DamagedBackupException::class) fun notABackup() { open(ByteArray(500)) }
    @Test(expected = NewerBackupException::class) fun newerFile() { open(lock(ByteArray(5)).also { it[4] = 9 }) }

    @Test fun everyCutIsNoticed() {
        val b = lock(Random(1).nextBytes(140_000))
        for (cut in listOf(0, 3, 20, 40, 90, 70_000, 131_200, b.size - 1)) {
            try { open(b.copyOf(cut)); fail("cut at $cut passed") } catch (e: DamagedBackupException) { }
        }
    }
    @Test fun changedByteIsNoticed() {
        val b = lock(Random(2).nextBytes(100_000)); b[b.size - 30] = (b[b.size - 30] + 1).toByte()
        try { open(b); fail() } catch (e: DamagedBackupException) { }
    }
}
