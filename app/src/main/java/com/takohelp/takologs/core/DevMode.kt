package com.takohelp.takologs.core

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Espace développeur, ouvert en écrivant le code à TakoAI. L'app ne connaît que des empreintes : le code n'est
 * ni affiché, ni gardé, ni envoyé. Ce n'est pas une barrière de sécurité, tout tourne sur le téléphone : l'espace
 * réunit des outils de diagnostic et les thèmes, rien qui touche aux données d'autres personnes.
 */
object DevMode {
    private const val ROUNDS = 120_000
    private const val SALT = "Smxsu7++abWIIYSAuBd/8A=="
    private const val KEY = "yOIWjIfMNSIHAwe4CjVvxJfNdi7Bn5HThOpvzZPc+jM="
    /** Premier code, reconnu depuis la version 51 de l'app iPhone (SHA-256). */
    private const val FORMER = "1cabe64fc1c4fafcb477f3cbf1b47e54237498ceead3ef8429fff858e5dcebb1"

    /** Écrit d'un seul tenant, avec lettres, chiffres et signe : un code, pas une question. Il ne part jamais vers le serveur. */
    fun looksLikeCode(text: String): Boolean = text.trim().let { t ->
        t.length in 8..64 && t.none(Char::isWhitespace) && t.any(Char::isLetter) && t.any(Char::isDigit) && t.any { it in "@$#" }
    }

    /** Volontairement lent (dérivation de clé) : à appeler hors du fil principal. */
    fun matches(text: String, salt: String = SALT, key: String = KEY): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 64 || t.any(Char::isWhitespace)) return false
        if (MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(t.toByteArray()), FORMER.chunked(2).map { it.toInt(16).toByte() }.toByteArray())) return true
        if (!looksLikeCode(t)) return false
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(t.toCharArray(), Base64.getDecoder().decode(salt), ROUNDS, 256)).encoded
        return MessageDigest.isEqual(derived, Base64.getDecoder().decode(key))
    }
}
