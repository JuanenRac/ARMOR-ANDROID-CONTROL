// ARMOR-ANDROID-CONTROL - the certificate a WebView refused is let through only when it belongs to the installation paired for that server.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>. GPL-3.0-or-later.
package es.electrohobby3d.armor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

class PairedLeafTest {
    // Certificates made for this test; their private keys were thrown away.
    private val authority = read("MIIBdDCCARqgAwIBAgIUFmDB+R761o0YSjVo0aJun4UohjgwCgYIKoZIzj0EAwIwHzEdMBsGA1UEAwwUVGVzdCBsb2NhbCBhdXRob3JpdHkwIBcNMjYxMjEwMjAzNjQxWhgPMjEyNjExMTYyMDM2NDFaMB8xHTAbBgNVBAMMFFRlc3QgbG9jYWwgYXV0aG9yaXR5MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEF8GGpjOmxns2JBLMlPQTATndguSLpnuWgfULaFaZz1kmAtmBoYpRErgbc4LxAuWUDjpp7WYnJkKTv0YelyAYU6MyMDAwDwYDVR0TAQH/BAUwAwEB/zAdBgNVHQ4EFgQUcF1FUC29ko0N8bZlW/wt/96NvTQwCgYIKoZIzj0EAwIDSAAwRQIhAM9a2YisbhEm/qy9HQevrhBl+1f42EDU8/bUDYmpIjPNAiBP/aCJLxFYmZa/+JtnDVJwnh3aOJ4R3miqFN7ONrBp3w==")
    private val leaf = read("MIIBZjCCAQygAwIBAgIBAjAKBggqhkjOPQQDAjAfMR0wGwYDVQQDDBRUZXN0IGxvY2FsIGF1dGhvcml0eTAgFw0yNjEyMTAyMDM2NDJaGA8yMTI2MTExNjIwMzY0MlowFDESMBAGA1UEAwwJY2FzYS50ZXN0MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEahqRx4upP7+86vNF7aPcb1q5Y/LQV6kdI11wunNFQyzp3gmPGOOzPkQW8mWsAmEvp8v1jMUIQIlBI/0kCyHDvqNCMEAwHQYDVR0OBBYEFDY3BP+c1hRJCyKCeheiYQ5OQJ6RMB8GA1UdIwQYMBaAFHBdRVAtvZKNDfG2ZVv8Lf/ejb00MAoGCCqGSM49BAMCA0gAMEUCIQDIAQtEt82yMVHnyktHhg+aTkgJokB4x84yKGpNEb5sjAIgYu95wcJkJAzG11o7zVIg1ZoQam85XmwxbhnYE/PMl1E=")
    private val stranger = read("MIIBXjCCAQSgAwIBAgIUCDP1wPsAfniBXXe/ztpBAzRTts8wCgYIKoZIzj0EAwIwFDESMBAGA1UEAwwJY2FzYS50ZXN0MCAXDTI2MTIxMDIwMzY0MloYDzIxMjYxMTE2MjAzNjQyWjAUMRIwEAYDVQQDDAljYXNhLnRlc3QwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAAQGNN+b2e4qBHclfnRabUAUm6QO1WPXvwZLwc0XZI5Yd5ElytIaDGWFR789UVKQRyfSwFx6oX0znd6qxCM0WDyPozIwMDAPBgNVHRMBAf8EBTADAQH/MB0GA1UdDgQWBBQG7h5g0aGnkQRpKi0MVnbDqXrUuDAKBggqhkjOPQQDAgNIADBFAiB+MgReEWzTRDmcn87rqmhmsNZMzyz4EJK8O3fdoNgnAQIhAMAZlIA9SxF7DDS6I/OfpiRAFj4qo4aS8rkBwPbQtFCw")

    private fun read(text: String) = CertificateFactory.getInstance("X.509").generateCertificate(Base64.getDecoder().decode(text).inputStream()) as X509Certificate

    private fun paired() = PinStore(MapStore()).apply { add(PinStore.pinOf(authority), "casa.test"); setCertificate("casa.test", authority.encoded) }

    @Test fun `a certificate signed by the paired authority passes, for that server only`() {
        val pins = paired()
        assertTrue(pins.trustsLeaf("casa.test", leaf))
        assertFalse(pins.trustsLeaf("other.test", leaf))
    }

    @Test fun `a certificate of anyone else is refused`() {
        assertFalse(paired().trustsLeaf("casa.test", stranger))
        assertFalse(PinStore(MapStore()).trustsLeaf("casa.test", leaf))          // nothing paired
    }

    @Test fun `a server that stands alone is known by its own key`() {
        val pins = PinStore(MapStore()).apply { add(PinStore.pinOf(stranger), "casa.test") }
        assertTrue(pins.trustsLeaf("casa.test", stranger))
        assertFalse(pins.trustsLeaf("casa.test", leaf))
    }

    @Test fun `a kept certificate whose key is no longer pinned vouches for nothing`() {
        val pins = PinStore(MapStore()).apply { add(PinStore.pinOf(stranger), "casa.test"); setCertificate("casa.test", authority.encoded) }
        assertFalse(pins.trustsLeaf("casa.test", leaf))
    }
}
