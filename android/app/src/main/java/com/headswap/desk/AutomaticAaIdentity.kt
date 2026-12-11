package com.headswap.desk

import net.prototux.aare.aap.PhoneIdentity
import java.io.InputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.time.Instant

/**
 * Loads an Android Auto phone identity that the user placed on this device.
 *
 * DriveBridge never downloads a key from a third-party service and never reads one out of another
 * installed application. The identity comes from one of: a PKCS#12 file the user imported into the
 * app's own storage, an optional file bundled with this build, or a key the user selects from
 * Android's own credential storage (handled separately through KeyChain in ProjectionIdentity).
 */
internal object AutomaticAaIdentity {
    data class Selected(val source: String, val identity: PhoneIdentity)

    /** Reads a password-less PKCS#12 identity and verifies it is a valid automotive phone chain. */
    fun readStore(input: InputStream, references: AaCertificateReference, now: Instant): PhoneIdentity {
        val store = KeyStore.getInstance("PKCS12")
        store.load(input, EMPTY)
        val alias = store.aliases().toList().firstOrNull { store.isKeyEntry(it) }
            ?: error("Identity store has no key entry")
        val key = store.getKey(alias, EMPTY) as? PrivateKey ?: error("Identity entry is not a private key")
        val chain = (store.getCertificateChain(alias) ?: error("Identity has no certificate chain"))
            .map { it as X509Certificate }
        val verified = references.phoneChain(chain, now)
            ?: error("Identity is not a valid Android Auto phone certificate chain")
        return PhoneIdentity(verified.first(), key, verified.drop(1))
    }

    /** Tries each local provider in order; reports and skips the ones that fail. */
    fun choose(
        providers: List<Pair<String, () -> PhoneIdentity>>,
        onError: (String, Throwable) -> Unit,
    ): Selected? {
        for ((source, provider) in providers) {
            try {
                return Selected(source, provider())
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                throw interrupted
            } catch (error: Throwable) {
                onError(source, error)
            }
        }
        return null
    }

    private val EMPTY = CharArray(0)
}
