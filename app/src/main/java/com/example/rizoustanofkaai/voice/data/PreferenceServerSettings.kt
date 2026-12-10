package com.example.rizoustanofkaai.voice.data

import android.content.SharedPreferences
import com.example.rizoustanofkaai.voice.domain.ServerAddress
import com.example.rizoustanofkaai.voice.domain.ServerSettings

internal class PreferenceServerSettings(
    private val preferences: SharedPreferences,
    private val defaultUrl: String,
    private val allowLocalHttp: Boolean,
) : ServerSettings {
    override val address: ServerAddress?
        get() = parse(preferences.getString(AddressKey, null) ?: defaultUrl)

    override fun parse(input: String): ServerAddress? = ServerAddress.parse(input, allowLocalHttp)

    override fun save(address: ServerAddress) {
        preferences.edit().putString(AddressKey, address.url).apply()
    }

    private companion object {
        const val AddressKey = "server_url"
    }
}
