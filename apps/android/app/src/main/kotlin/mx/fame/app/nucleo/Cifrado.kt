package mx.fame.app.nucleo

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPublicKeyParameters

/**
 * Mismo protocolo que `apps/android-prueba/www/cifrado.js`, lado de la app: ML-KEM-768 + X25519 → HKDF → AES-256-GCM.
 * La app solo conoce llaves públicas y crea una clave nueva cada vez que se conecta.
 */
class Sesion(con: Conexion, azar: SecureRandom = SecureRandom()) {
    private val cabeza: ByteArray
    private val ida: SecretKeySpec
    private val vuelta: SecretKeySpec

    init {
        val kem = d64(con.kem)
        val x = d64(con.x)
        val capsula = MLKEMGenerator(azar).generateEncapsulated(MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, kem))
        val mia = X25519PrivateKeyParameters(azar)
        val comun = ByteArray(32)
        mia.generateSecret(X25519PublicKeyParameters(x, 0), comun, 0)
        cabeza = capsula.encapsulation + mia.generatePublicKey().encoded
        val sal = MessageDigest.getInstance("SHA-256").digest(kem + x + cabeza)
        val base = hmac(sal, capsula.secret + comun)
        fun clave(info: String) = SecretKeySpec(hmac(base, "fame-prueba-2 $info".toByteArray() + byteArrayOf(1)), "AES")
        ida = clave("ida"); vuelta = clave("vuelta")
    }

    class Peticion(val id: String, val datos: String)

    /** `ruta` no viaja cifrada, pero ata el mensaje a su destino. */
    fun pedir(texto: String, ruta: String): Peticion {
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val c = aes(Cipher.ENCRYPT_MODE, ida, iv, ruta).doFinal(texto.toByteArray())
        return Peticion(e64(iv), e64(cabeza + iv + c))
    }

    /** Lanza si la respuesta no es de este servidor o no corresponde a la pregunta `id`. */
    fun leer(datos: String, ruta: String, id: String): String {
        val b = d64(datos)
        return String(aes(Cipher.DECRYPT_MODE, vuelta, b.copyOf(12), "$ruta|$id").doFinal(b, 12, b.size - 12))
    }

    private fun aes(modo: Int, k: SecretKeySpec, iv: ByteArray, ligado: String) =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(modo, k, GCMParameterSpec(128, iv)); updateAAD(ligado.toByteArray()) }

    private fun hmac(k: ByteArray, m: ByteArray) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(k, "HmacSHA256")); doFinal(m) }
    private fun d64(s: String): ByteArray = Base64.getDecoder().decode(s)
    private fun e64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
}
