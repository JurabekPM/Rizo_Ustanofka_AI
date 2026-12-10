package com.example.rizoustanofkaai.products.domain

internal data class Installation(
    val id: String,
    val name: String,
    val createdAt: Long,
    val productCount: Int = 0,
) {
    companion object {
        private const val MaxNameLength = 120

        fun nameForSaving(input: String): String? =
            input.trim().takeIf { it.isNotEmpty() && it.length <= MaxNameLength }
    }
}

internal interface InstallationRepository {
    suspend fun list(): List<Installation>
    suspend fun create(name: String): Installation
    fun products(installationId: String): ProductRepository
}
