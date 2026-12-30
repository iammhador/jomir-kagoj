package io.github.iammhador.jomirkagoj.backup

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception()
class DamagedBackupException(message: String) : Exception(message)
class NewerBackupException : Exception()

/**
 * Backup file layout, version 1:
 *   "JKBK" | version (1 byte) | PBKDF2 rounds (int) | salt (16) | nonce prefix (7)
 *   then chunks: length (int) | AES-256-GCM(chunk)
 * Every chunk's nonce holds its number and a "last" flag, so cut, swapped or missing chunks are detected.
 * The header is authenticated with the first chunk. Chunk 0 is a fixed check text, so a wrong
 * password can be told apart from a damaged file.
 */
object BackupCrypto {
    const val VERSION = 1
    private val MAGIC = "JKBK".toByteArray()
    private val CHECK = "jomir-kagoj".toByteArray()
    // PBKDF2WithHmacSHA256 needs Android 8. SHA-1 exists on Android 7 and is still sound inside PBKDF2.
    private const val KDF = "PBKDF2WithHmacSHA1"
    private const val ROUNDS = 600_000
    private const val MAX_ROUNDS = 5_000_000
    private const val CHUNK = 64 * 1024

    fun encrypting(out: OutputStream, password: CharArray, rounds: Int = ROUNDS): OutputStream {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val prefix = ByteArray(7).also(random::nextBytes)
        val header = header(VERSION, rounds, salt, prefix)
        out.write(header)
        return Encryptor(DataOutputStream(out), key(same(password), salt, rounds), prefix, header)
    }

    fun decrypting(input: InputStream, password: CharArray): InputStream = open(input) { salt, rounds -> sequence {
        yield(key(same(password), salt, rounds))
        // Files from before passwords were made the same.
        if (!same(password).contentEquals(password)) yield(key(password, salt, rounds))
    } }

    /** Two Bangla keyboards can write the same letter (ড়, ঢ়, য়) in two ways. The password must fit from both. */
    private fun same(p: CharArray): CharArray = java.text.Normalizer.normalize(String(p), java.text.Normalizer.Form.NFC).toCharArray()

    /**
     * Reads back what [written] (from [encrypting]) has just made, with the key it already has. Working the key out
     * from the password takes seconds on a small phone. A changed header is still noticed: it is part of the first chunk's seal.
     */
    fun checking(input: InputStream, written: OutputStream): InputStream = open(input) { _, _ -> sequenceOf((written as Encryptor).key) }

    private fun open(input: InputStream, keys: (ByteArray, Int) -> Sequence<SecretKeySpec>): InputStream {
        val d = DataInputStream(input)
        val header = ByteArray(4 + 1 + 4 + 16 + 7)
        try { d.readFully(header) } catch (e: EOFException) { throw DamagedBackupException("short header") }
        if (!header.copyOfRange(0, 4).contentEquals(MAGIC)) throw DamagedBackupException("not a backup")
        if (header[4].toInt() > VERSION) throw NewerBackupException()
        val rounds = DataInputStream(header.inputStream(5, 4)).readInt()
        if (rounds !in 1..MAX_ROUNDS) throw DamagedBackupException("rounds")
        val salt = header.copyOfRange(9, 25)
        val prefix = header.copyOfRange(25, 32)
        val dec = Decryptor(d, prefix)
        dec.checkPassword(keys(salt, rounds), header)
        return dec
    }

    private fun header(version: Int, rounds: Int, salt: ByteArray, prefix: ByteArray): ByteArray {
        val b = java.io.ByteArrayOutputStream()
        DataOutputStream(b).apply { write(MAGIC); writeByte(version); writeInt(rounds); write(salt); write(prefix) }
        return b.toByteArray()
    }

    private fun key(password: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        try { return SecretKeySpec(SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded, "AES") } finally { spec.clearPassword() }
    }

    private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, n: Int, last: Boolean): Cipher {
        val nonce = prefix + byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte(), if (last) 1 else 0)
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, nonce)) }
    }

    private class Encryptor(val out: DataOutputStream, val key: SecretKeySpec, val prefix: ByteArray, header: ByteArray) : OutputStream() {
        private val buf = ByteArray(CHUNK); private var len = 0; private var n = 0; private var closed = false
        init { emit(CHECK, CHECK.size, false, header) }
        private fun emit(b: ByteArray, size: Int, last: Boolean, aad: ByteArray? = null) {
            val c = cipher(Cipher.ENCRYPT_MODE, key, prefix, n++, last)
            aad?.let(c::updateAAD)
            val e = c.doFinal(b, 0, size)
            out.writeInt(if (last) -e.size else e.size); out.write(e)
        }
        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
        override fun write(b: ByteArray, off: Int, count: Int) {
            var o = off; var left = count
            while (left > 0) {
                if (len == CHUNK) { emit(buf, len, false); len = 0 }
                val take = minOf(left, CHUNK - len)
                System.arraycopy(b, o, buf, len, take); len += take; o += take; left -= take
            }
        }
        override fun flush() = out.flush()
        override fun close() {
            if (closed) return
            closed = true
            out.use { emit(buf, len, true); it.flush() }
        }
    }

    private class Decryptor(val input: DataInputStream, val prefix: ByteArray) : InputStream() {
        private var buf = ByteArray(0); private var pos = 0; private var n = 0; private var done = false
        private lateinit var key: SecretKeySpec
        fun checkPassword(keys: Sequence<SecretKeySpec>, header: ByteArray) {
            val (e, last) = chunk()
            for (k in keys) {
                val plain = try { cipher(Cipher.DECRYPT_MODE, k, prefix, 0, last).run { updateAAD(header); doFinal(e) } } catch (x: GeneralSecurityException) { continue }
                if (last || !plain.contentEquals(CHECK)) throw DamagedBackupException("check text")
                key = k; n = 1; return
            }
            throw WrongPasswordException()
        }
        private fun chunk(): Pair<ByteArray, Boolean> {
            try {
                val raw = input.readInt(); val last = raw < 0; val size = if (last) -raw else raw
                if (size !in 16..CHUNK + 16) throw DamagedBackupException("chunk size")
                return ByteArray(size).also(input::readFully) to last
            } catch (e: EOFException) { throw DamagedBackupException("file is cut short") }
        }
        private fun next(): ByteArray {
            val (e, last) = chunk()
            return cipher(Cipher.DECRYPT_MODE, key, prefix, n++, last).doFinal(e).also { if (last) done = true }
        }
        private fun fill(): Boolean {
            while (pos >= buf.size) {
                if (done) return false
                buf = try { next() } catch (e: GeneralSecurityException) { throw DamagedBackupException("chunk") }
                pos = 0
            }
            return true
        }
        override fun read(): Int = if (fill()) buf[pos++].toInt() and 0xff else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val k = minOf(len, buf.size - pos)
            System.arraycopy(buf, pos, b, off, k); pos += k
            return k
        }
        override fun close() = input.close()
    }
}
