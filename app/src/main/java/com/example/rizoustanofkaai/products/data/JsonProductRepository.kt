package com.example.rizoustanofkaai.products.data

import android.util.AtomicFile
import com.example.rizoustanofkaai.products.domain.Product
import com.example.rizoustanofkaai.products.domain.ProductRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

internal class JsonProductRepository(directory: File) : ProductRepository {
    private val file = AtomicFile(File(directory, "products.json"))
    private val access = Mutex()

    override suspend fun load(): List<Product> = withContext(Dispatchers.IO) {
        access.withLock { read() }
    }

    override suspend fun save(id: String?, name: String): List<Product> = update { products ->
        if (id == null) {
            products + Product(UUID.randomUUID().toString(), name)
        } else {
            products.map { if (it.id == id) it.copy(name = name) else it }
        }
    }

    override suspend fun remove(id: String): List<Product> = update { products ->
        products.filterNot { it.id == id }
    }

    private suspend fun update(transform: (List<Product>) -> List<Product>): List<Product> =
        withContext(Dispatchers.IO) {
            access.withLock {
                // Read and replace together so successive edits keep each other's products.
                val products = transform(read())
                write(products)
                products
            }
        }

    private fun read(): List<Product> {
        val bytes = try {
            file.readFully()
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists()) throw error
            return emptyList()
        }
        return try {
            val rows = JSONArray(bytes.toString(Charsets.UTF_8))
            List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                Product(row.getString("id"), row.getString("name"))
            }
        } catch (error: JSONException) {
            throw IOException("Invalid product list", error)
        }
    }

    private fun write(products: List<Product>) {
        val rows = JSONArray()
        products.forEach { product ->
            rows.put(JSONObject().put("id", product.id).put("name", product.name))
        }
        val stream = file.startWrite()
        try {
            stream.write(rows.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: IOException) {
            file.failWrite(stream)
            throw error
        }
    }
}
