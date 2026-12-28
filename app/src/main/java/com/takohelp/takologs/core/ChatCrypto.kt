package com.takohelp.takologs.core

import com.google.crypto.tink.subtle.ChaCha20Poly1305
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.X25519
import java.security.MessageDigest
import java.util.Base64

/**
 * Chiffrement de TakoApp, identique à l'app iPhone (CryptoKit) :
 * accord X25519 → HKDF-SHA256 (sel « takologs-chat-v1 ») → clé de 256 bits → ChaCha20-Poly1305.
 * Un message scellé = nonce (12 octets) + chiffré + sceau (16 octets), en base64.
 */
object ChatCrypto {
    private val SALT = "takologs-chat-v1".toByteArray()

    fun newPrivateKey(): ByteArray = X25519.generatePrivateKey()
    fun publicKey(privateKey: ByteArray): String = b64(X25519.publicFromPrivate(privateKey))

    /** Clé d'une conversation : la même des deux côtés. */
    fun conversationKey(privateKey: ByteArray, peerPublicKey: String): ByteArray {
        val peer = unb64(peerPublicKey)
        require(peer.size == 32) { "cle_invalide" }
        return Hkdf.computeHkdf("HMACSHA256", X25519.computeSharedSecret(privateKey, peer), SALT, ByteArray(0), 32)
    }

    fun seal(data: ByteArray, key: ByteArray): String = b64(ChaCha20Poly1305(key).encrypt(data, ByteArray(0)))
    fun open(sealed: String, key: ByteArray): ByteArray = ChaCha20Poly1305(key).decrypt(unb64(sealed), ByteArray(0))

    /** Empreinte lisible d'une clé publique (à comparer de vive voix). */
    fun fingerprint(publicKey: String): String {
        val d = runCatching { unb64(publicKey) }.getOrNull() ?: return "—"
        return sha256(d).take(8).joinToString("") { "%02X".format(it) }.chunked(4).joinToString(" ")
    }

    fun sha256(d: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(d)
    fun b64(d: ByteArray): String = Base64.getEncoder().encodeToString(d)
    fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s.trim())
}
