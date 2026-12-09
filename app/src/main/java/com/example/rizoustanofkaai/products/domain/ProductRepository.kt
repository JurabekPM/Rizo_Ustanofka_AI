package com.example.rizoustanofkaai.products.domain

internal interface ProductRepository {
    suspend fun load(): List<Product>

    /** Appends a product for a null ID, or changes the name of the matching product. */
    suspend fun save(id: String?, name: String): List<Product>

    suspend fun remove(id: String): List<Product>
}
