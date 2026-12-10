package com.example.rizoustanofkaai.voice.domain

import java.net.URI
import java.net.URISyntaxException

internal interface ServerSettings {
    val address: ServerAddress?
    fun parse(input: String): ServerAddress?
    fun save(address: ServerAddress)
}

internal fun addressFromServerQr(payload: String, parse: (String) -> ServerAddress?): ServerAddress? {
    val code = payload.trim()
    if (!code.startsWith(ServerQrPrefix)) return null
    val address = parse(code.removePrefix(ServerQrPrefix)) ?: return null
    return address.takeIf { it.usesLocalNetwork || it.url.startsWith("https://") }
}

private const val ServerQrPrefix = "rizo-server:"

internal class ServerAddress private constructor(val url: String, val usesLocalNetwork: Boolean) {
    companion object {
        fun parse(input: String, allowLocalHttp: Boolean): ServerAddress? {
            val uri = try {
                URI(input.trim().trimEnd('/'))
            } catch (_: URISyntaxException) {
                return null
            }
            val host = uri.host ?: return null
            if (uri.rawUserInfo != null || uri.rawFragment != null || uri.rawQuery != null ||
                uri.port !in -1..65535 || uri.port == 0
            ) return null
            val local = isPrivateIpv4(host)
            return when {
                uri.scheme == "https" -> ServerAddress(uri.toASCIIString(), local)
                uri.scheme == "http" && allowLocalHttp && (local || host == "127.0.0.1") ->
                    ServerAddress(uri.toASCIIString(), local)
                else -> null
            }
        }

        private fun isPrivateIpv4(host: String): Boolean {
            val octets = host.split('.').map { it.toIntOrNull() ?: return false }
            if (octets.size != 4 || octets.any { it !in 0..255 } || octets.joinToString(".") != host) return false
            val (first, second) = octets
            return first == 10 || (first == 172 && second in 16..31) || (first == 192 && second == 168)
        }
    }
}
