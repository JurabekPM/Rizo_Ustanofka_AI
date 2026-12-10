package com.example.rizoustanofkaai.voice.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerAddressTest {
    @Test
    fun acceptsTheNewPrivateAddressWithoutRebuildingTheApp() {
        val first = checkNotNull(ServerAddress.parse(" http://192.168.20.118:8788/ ", allowLocalHttp = true))
        val next = checkNotNull(ServerAddress.parse("http://10.0.1.27:8788", allowLocalHttp = true))
        assertEquals("http://192.168.20.118:8788", first.url)
        assertTrue(first.usesLocalNetwork)
        assertTrue(next.usesLocalNetwork)
        assertEquals("http://10.0.1.27:8788", next.url)
        assertFalse(checkNotNull(ServerAddress.parse("http://127.0.0.1:8787", true)).usesLocalNetwork)
    }

    @Test
    fun appliesTheTransportRulesForLocalAndReleaseBuilds() {
        assertNull(ServerAddress.parse("http://203.0.113.1:8788", allowLocalHttp = true))
        assertNull(ServerAddress.parse("http://192.168.20.118:8788", allowLocalHttp = false))
        assertNotNull(ServerAddress.parse("https://rizo.example/stt", allowLocalHttp = false))
    }

    @Test
    fun scansRizoQrUsingTheSameTransportRulesAsManualEntry() {
        fun debugAddress(input: String) = ServerAddress.parse(input, allowLocalHttp = true)
        fun releaseAddress(input: String) = ServerAddress.parse(input, allowLocalHttp = false)

        val payload = "rizo-server:http://192.168.20.118:8788"
        assertEquals("http://192.168.20.118:8788", addressFromServerQr(payload, ::debugAddress)?.url)
        assertNull(addressFromServerQr(payload, ::releaseAddress))
        assertEquals(
            "https://rizo.example",
            addressFromServerQr("rizo-server:https://rizo.example/", ::releaseAddress)?.url,
        )
        assertNull(addressFromServerQr("https://rizo.example", ::debugAddress))
        assertNull(addressFromServerQr("rizo-server:http://127.0.0.1:8787", ::debugAddress))
        assertNull(addressFromServerQr("rizo-server:http://203.0.113.1:8788", ::debugAddress))
        assertNull(addressFromServerQr("rizo-server:https://user:secret@rizo.example", ::debugAddress))
    }

    @Test
    fun rejectsAmbiguousAddressesAndCredentials() {
        val invalid = listOf(
            "", "rizo.example", "https://u:p@rizo.example", "https://rizo.example?key=1",
            "https://rizo.example#section", "https://rizo.example:65536", "http://192.168.20.999:8788",
        )
        invalid.forEach { assertNull(it, ServerAddress.parse(it, allowLocalHttp = true)) }
    }
}
