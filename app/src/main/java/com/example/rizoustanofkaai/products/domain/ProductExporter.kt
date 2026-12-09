package com.example.rizoustanofkaai.products.domain

import java.io.OutputStream

internal fun interface ProductExporter {
    suspend fun export(products: List<Product>, openDestination: () -> OutputStream)
}
