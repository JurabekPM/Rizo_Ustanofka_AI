package com.example.rizoustanofkaai

import android.app.Application
import com.example.rizoustanofkaai.products.data.ExcelExport
import com.example.rizoustanofkaai.products.data.JsonProductRepository
import com.example.rizoustanofkaai.products.domain.ProductExporter
import com.example.rizoustanofkaai.products.domain.ProductRepository

internal class RizoApplication : Application() {
    val products: ProductRepository by lazy { JsonProductRepository(filesDir) }
    val productExporter: ProductExporter = ExcelExport
}
