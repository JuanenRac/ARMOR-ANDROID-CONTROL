// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/CertificatePins.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - trust in the certificate of the server: the key of the installation's certificate authority (or of the server's own certificate) is remembered the first time (trust on first
// use) or paired with the text of the QR code of Studio, and a different key is refused. The system's own checks still come first; the pin is added on top of them, never instead of the host name check.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import java.net.HttpURLConnection
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

sealed interface PinDecision {
    /** The chain holds a key already pinned for this server. */
    data object Trusted : PinDecision
    /** Nothing is pinned yet and the system already trusts the chain: this pin is kept for next time. */
    data class FirstUse(val pin: String) : PinDecision
    /** A pin exists and nothing in the chain matches it. */
    data object Mismatch : PinDecision
    /** Nothing is pinned and the system does not trust the chain either (a private authority): the person must pair first. */
    data class UnknownAuthority(val pin: String) : PinDecision
}

/** The answer of the chain and certificate check that follows a matching pin. */
enum class StrictVerdict {
    /** The switch is off: the pin alone decides. */
    Off,
    /** The chain leads to the certificate kept at pairing time. */
    Verified,
    /** A pairing made before certificates were kept: accepted, with a notice in the app. */
    Legacy,
    /** A new pairing whose certificate was not kept yet (a pasted QR code): the matching one is kept now. */
    Capture,
    /** The pin matched but the chain does not lead to the kept certificate. */
    Broken,
}

/** The pins kept for each server: the base64 SHA-256 of the public key (SubjectPublicKeyInfo) of a certificate. More than one may be kept (a renewal, a backup key). */
class PinStore(private val store: KeyValueStore) {
    private fun key(host: String) = "pin_" + host.lowercase()

    fun pins(host: String): List<String> = store.get(key(host)).orEmpty().split(',').filter { it.isNotBlank() }

    /** Adds a pin; a host keeps at most four, the newest last. A text that is not a pin is ignored. */
    fun add(pin: String, host: String) {
        val clean = pin.trim()
        if (!isWellFormed(clean)) return
        val list = pins(host).filter { it != clean } + clean
        store.put(key(host), list.takeLast(4).joinToString(","))
        store.put(newKey(host), "1")
    }

    fun clear(host: String) { store.remove(key(host)); store.remove(certKey(host)); store.remove(newKey(host)) }

    private fun certKey(host: String) = "pin_cert_" + host.lowercase()
    private fun newKey(host: String) = "pin_new_" + host.lowercase()

    /** True when the chain must also lead to the certificate kept at pairing time (on unless the person turned it off). */
    fun strictChain(): Boolean = store.get(STRICT_KEY) != "0"

    fun setStrictChain(on: Boolean) = store.put(STRICT_KEY, if (on) "1" else "0")

    /** The DER of the certificate kept when the server was paired, in base64; null for a pairing made before it was kept. */
    fun certificate(host: String): String? = store.get(certKey(host))?.takeIf { it.isNotBlank() }

    fun setCertificate(host: String, der: ByteArray) = store.put(certKey(host), Base64.getEncoder().encodeToString(der))

    /** True for a pin kept before certificates were kept: it still works, with a notice in the app. */
    fun isLegacy(host: String): Boolean = pins(host).isNotEmpty() && certificate(host) == null && store.get(newKey(host)) != "1"

    /**
     * Chain and certificate check for a chain that already matched a pin. `chainFingerprints` and `linked` are those of [decide]. Only a pairing made with a kept certificate is checked: the chain
     * must hold that very certificate, signed link by link from the leaf (so it is the anchor of the chain).
     */
    fun strictVerdict(host: String, chainFingerprints: List<String>, linked: Int): StrictVerdict {
        if (!strictChain()) return StrictVerdict.Off
        val stored = certificate(host)
            ?: return if (store.get(newKey(host)) == "1") StrictVerdict.Capture else StrictVerdict.Legacy
        val der = runCatching { Base64.getDecoder().decode(stored) }.getOrNull() ?: return StrictVerdict.Broken
        val index = chainFingerprints.indexOf(fingerprintOfDer(der))
        return if (index in 0 until linked) StrictVerdict.Verified else StrictVerdict.Broken
    }

    /**
     * Whether a certificate a page was refused for belongs to the installation paired for [host]: it is in date and either holds a pinned key itself, or is signed by the certificate kept at
     * pairing time, whose key is pinned. For the node panel's WebView, which only gives the certificate of the server and no chain.
     */
    fun trustsLeaf(host: String, leaf: X509Certificate): Boolean {
        val kept = pins(host)
        if (kept.isEmpty() || runCatching { leaf.checkValidity() }.isFailure) return false
        if (pinOf(leaf) in kept) return true
        val stored = certificate(host) ?: return false
        return runCatching {
            val anchor = java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(Base64.getDecoder().decode(stored).inputStream()) as X509Certificate
            anchor.checkValidity()
            leaf.verify(anchor.publicKey)
            pinOf(anchor) in kept
        }.getOrDefault(false)
    }

    private fun expectKey(host: String) = "ca_expect_" + host.lowercase()

    /**
     * The fingerprint (SHA-256 of the certificate, 64 lower-case hex characters) of the local authority that a set-up QR code of the installation named for [host]. It is waited for by the next
     * connection: if the chain holds that very certificate the key of it is paired, as a QR with a pin would. It never refuses a connection by itself.
     */
    fun expectAuthority(host: String, sha256Hex: String) { if (sha256Hex.length == 64 && sha256Hex.all { it in '0'..'9' || it in 'a'..'f' }) store.put(expectKey(host), sha256Hex) }

    fun expectedAuthority(host: String): String? = store.get(expectKey(host))?.takeIf { it.isNotBlank() }

    fun clearExpected(host: String) = store.remove(expectKey(host))

    /**
     * `chainPins` are the pins of every certificate of the chain, the leaf first; `systemTrusts` is the answer of the system's own evaluation. `linked` is how many certificates from the leaf on are
     * proven to belong to one chain (each signed by the next, all in date): only those can match a pin, so a certificate that the other end merely placed behind a forged leaf proves nothing.
     */
    fun decide(host: String, chainPins: List<String>, systemTrusts: Boolean, chainFingerprints: List<String> = emptyList(), linked: Int = chainPins.size): PinDecision {
        val kept = pins(host)
        if (kept.isNotEmpty()) return if (chainPins.take(linked).any { it in kept }) PinDecision.Trusted else PinDecision.Mismatch
        if (chainPins.isEmpty() || linked <= 0) return PinDecision.Mismatch
        // a set-up QR code named the authority of this installation: the chain that holds exactly that certificate pairs its key, whether or not the system knows the authority
        val expected = expectedAuthority(host)
        if (expected != null) chainFingerprints.indexOf(expected).let { index -> if (index in chainPins.indices && index < linked) return PinDecision.FirstUse(chainPins[index]) }
        // the key worth pinning is the one of the authority when there is one above the leaf, and the leaf's own when the server stands alone
        val candidate = if (linked > 1) chainPins[linked - 1] else chainPins.first()
        return if (systemTrusts) PinDecision.FirstUse(candidate) else PinDecision.UnknownAuthority(candidate)
    }

    companion object {
        /** A SHA-256 in base64 is 44 characters ending in one "=". */
        fun isWellFormed(pin: String): Boolean = pin.length == 44 && pin.endsWith("=") && pin.dropLast(1).all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' }

        /** The pin that a QR code of Studio carries: `armor-pin:<base64>` or `armor-pin:<host>:<base64>`; null for anything else. */
        fun parseQr(text: String): Pair<String?, String>? {
            val source = text.trim()
            val prefix = "armor-pin:"
            if (!source.startsWith(prefix)) return null
            val rest = source.removePrefix(prefix)
            if (isWellFormed(rest)) return null to rest
            val split = rest.lastIndexOf(':')
            if (split <= 0) return null
            val host = rest.substring(0, split)
            val pin = rest.substring(split + 1)
            return if (isWellFormed(pin)) host to pin else null
        }

        /** The pin of a certificate: the SHA-256 of its public key in X.509 form, in base64. */
        fun pinOf(certificate: X509Certificate): String = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(certificate.publicKey.encoded))

        /** The fingerprint of a whole certificate: the SHA-256 of its DER form in lower-case hex, the way a set-up QR code and the server write it. */
        fun fingerprintOf(certificate: X509Certificate): String = fingerprintOfDer(certificate.encoded)

        fun fingerprintOfDer(der: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

        const val STRICT_KEY = "pins_strict_chain"
    }
}

/**
 * The process-wide rules for https: set once by the app with the store of pins, used by the HTTP client of the server and by the camera stream. With no store (a test) nothing is added to
 * the system's checks.
 */
object TrustPins {
    @Volatile private var pins: PinStore? = null
    @Volatile private var mismatchHost: String? = null

    @Volatile private var schemes: SchemeMemory? = null

    fun install(store: KeyValueStore) { pins = PinStore(store); schemes = SchemeMemory(store) }
    fun store(): PinStore? = pins
    fun schemeMemory(): SchemeMemory? = schemes

    /** Refuses plain http to a host that has been reached over https; no-op until [install]. */
    fun checkScheme(origin: String) {
        val memory = schemes ?: return
        if (!memory.allows(origin)) throw es.electrohobby3d.armor.network.ArmorApiException("This server was reached over https before: plain http to it is refused (it could be someone else answering). Use https again, or forget the server in the settings.", null)
    }

    /** Remembers that [origin] answered over https. */
    fun reached(origin: String) {
        val memory = schemes ?: return
        val uri = runCatching { java.net.URI(origin) }.getOrNull() ?: return
        if (uri.scheme == "https") memory.sawHttps(uri.host.orEmpty())
    }

    /** True once if a certificate was refused because it did not match the pin (or no pin was paired for a private authority). */
    fun takeMismatch(): Boolean { val had = mismatchHost != null; mismatchHost = null; return had }
    internal fun noteMismatch(host: String) { mismatchHost = host }

    /** Puts the pin rules on an https connection to [host]; a plain http one is left alone. */
    fun apply(connection: HttpURLConnection, host: String) {
        if (connection !is HttpsURLConnection) return
        connection.sslSocketFactory = socketTrust(host)?.first ?: return
    }

    /** The socket factory and trust manager with the pin rules of [host], for a client that is not an HttpURLConnection; null until [install]. */
    fun socketTrust(host: String): Pair<SSLSocketFactory, X509TrustManager>? {
        val store = pins ?: return null
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as java.security.KeyStore?) }
        val system = factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull() ?: return null
        val pinning = PinningTrustManager(host, system, store)
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(pinning), null) }
        return context.socketFactory to pinning
    }
}

/**
 * How many certificates from the leaf on form one real chain: the leaf is in date and each next certificate is in date and holds the key that signed the one before. The chain a server sends is
 * not checked by anyone when the system does not know the authority, so a pin is only worth something for certificates reached this way.
 */
fun linkedCount(chain: Array<X509Certificate>): Int {
    var count = 0
    for (index in chain.indices) {
        try { chain[index].checkValidity() } catch (_: CertificateException) { break }
        if (index > 0) {
            try { chain[index - 1].verify(chain[index].publicKey) } catch (_: Exception) { break }
        }
        count = index + 1
    }
    return count
}

/** The system's trust manager with the pin on top: a chain the system trusts is also checked against the pin, and a chain it does not trust is accepted only if a paired pin is in the part of it that is signed link by link from the leaf. */
class PinningTrustManager(private val host: String, private val system: X509TrustManager, private val store: PinStore) : X509TrustManager {
    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = system.checkClientTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val systemTrusts = try { system.checkServerTrusted(chain, authType); true } catch (error: CertificateException) { false }
        val decision = store.decide(host, chain.map(PinStore::pinOf), systemTrusts, chain.map(PinStore::fingerprintOf), linkedCount(chain))
        val pinPositions = chain.indices.filter { it < linkedCount(chain) }
        fun keep(pin: String) { pinPositions.firstOrNull { PinStore.pinOf(chain[it]) == pin }?.let { store.setCertificate(host, chain[it].encoded) } }
        when (decision) {
            PinDecision.Trusted -> when (store.strictVerdict(host, chain.map(PinStore::fingerprintOf), linkedCount(chain))) {
                StrictVerdict.Broken -> { TrustPins.noteMismatch(host); throw CertificateException("The certificate of $host does not lead to the one that was paired") }
                StrictVerdict.Capture -> store.pins(host).forEach { keep(it) }
                else -> Unit
            }
            is PinDecision.FirstUse -> { store.add(decision.pin, host); keep(decision.pin); store.clearExpected(host) }
            PinDecision.Mismatch, is PinDecision.UnknownAuthority -> { TrustPins.noteMismatch(host); throw CertificateException("The certificate of $host does not match the one that was paired") }
        }
    }
}

/**
 * Once a server has been reached over https, plain http to the same host is refused (a downgrade would send the password in the clear to whoever answers at that address). Forgotten when the
 * person changes the server's address in the settings.
 */
class SchemeMemory(private val store: KeyValueStore) {
    private fun key(host: String) = "https_seen_" + host.lowercase()
    fun sawHttps(host: String) = store.put(key(host), "1")
    fun forget(host: String) = store.remove(key(host))

    /** False when [origin] is plain http to a host that has been seen over https. */
    fun allows(origin: String): Boolean {
        val endpoint = ServerEndpoint.parse(origin) ?: return false
        val uri = runCatching { java.net.URI(endpoint.origin) }.getOrNull() ?: return false
        return !(uri.scheme == "http" && store.get(key(uri.host.orEmpty())) == "1")
    }
}
