package io.github.quazzong.gwado.masuk

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.InvalidAlgorithmParameterException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Penyimpanan token per sumber. Isinya tidak pernah dicetak ke log atau pesan. */
interface BrankasToken {
    fun simpan(sumber: String, token: String)
    fun baca(sumber: String): String?
    fun hapus(sumber: String)
}

/**
 * Hanya exception yang menandakan kunci/ciphertext rusak permanen (atau format sandi tidak sah)
 * yang boleh menghapus token; error transien (KeyStore sibuk, ProviderException, IOException)
 * harus mempertahankan sandi lama.
 */
internal fun errorKorupPermanen(e: Throwable): Boolean = when (e) {
    is KeyPermanentlyInvalidatedException,
    is AEADBadTagException,
    is BadPaddingException,
    is IllegalBlockSizeException,
    is UnrecoverableKeyException,
    is InvalidAlgorithmParameterException,
    is IllegalArgumentException,
    is IndexOutOfBoundsException,
    -> true
    else -> false
}

/** Inti enkripsi AES-GCM yang dapat diuji di JVM tanpa Android Keystore. */
internal class BrankasAes(
    private val bacaSandi: (String) -> String?,
    private val tulisSandi: (String, String) -> Unit,
    private val hapusSandi: (String) -> Unit,
    private val ambilKunci: () -> SecretKey,
) : BrankasToken {
    override fun simpan(sumber: String, token: String) {
        val c = Cipher.getInstance(TRANSFORMASI)
        c.init(Cipher.ENCRYPT_MODE, ambilKunci())    // IV acak dibuat penyedia kunci
        c.updateAAD(sumber.toByteArray())
        val sandi = c.doFinal(token.toByteArray())
        val b64 = Base64.getEncoder()
        tulisSandi(sumber, b64.encodeToString(c.iv) + ":" + b64.encodeToString(sandi))
    }

    override fun baca(sumber: String): String? {
        val isi = bacaSandi(sumber) ?: return null
        return try {
            val bagian = isi.split(":", limit = 2)
            if (bagian.size != 2) throw IllegalArgumentException("format sandi tidak lengkap")
            val (iv, sandi) = bagian.map { Base64.getDecoder().decode(it) }
            val c = Cipher.getInstance(TRANSFORMASI)
            c.init(Cipher.DECRYPT_MODE, ambilKunci(), GCMParameterSpec(128, iv))
            c.updateAAD(sumber.toByteArray())
            String(c.doFinal(sandi))
        } catch (e: Exception) {
            if (errorKorupPermanen(e)) hapus(sumber)    // rusak permanen: lebih aman minta login ulang
            null
        }
    }

    override fun hapus(sumber: String) {
        hapusSandi(sumber)
    }

    private companion object {
        const val TRANSFORMASI = "AES/GCM/NoPadding"
    }
}

/**
 * Token dienkripsi AES-GCM dengan kunci di Android Keystore (kunci tidak bisa dibaca aplikasi),
 * sandinya disimpan di SharedPreferences. Nama sumber jadi AAD: sandi Brone tidak bisa dibaca
 * sebagai Eling. Gagal membuka karena kunci/sandi rusak permanen → token dihapus, login ulang.
 */
class BrankasKeystore(context: Context) : BrankasToken {
    private val prefs = context.getSharedPreferences("brankas", Context.MODE_PRIVATE)
    private val inti = BrankasAes(
        bacaSandi = { prefs.getString(it, null) },
        tulisSandi = { k, v -> prefs.edit().putString(k, v).apply() },
        hapusSandi = { prefs.edit().remove(it).apply() },
        ambilKunci = ::kunci,
    )

    private fun kunci(): SecretKey = synchronized(kunciLock) {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        gen.generateKey()
    }

    override fun simpan(sumber: String, token: String) = inti.simpan(sumber, token)

    override fun baca(sumber: String): String? = inti.baca(sumber)

    override fun hapus(sumber: String) = inti.hapus(sumber)

    private companion object {
        const val ALIAS = "gwado-token"
        val kunciLock = Any()
    }
}
