package com.example.rizoustanofkaai.products.data

import android.database.SQLException
import androidx.room.withTransaction
import com.example.rizoustanofkaai.products.domain.Installation
import com.example.rizoustanofkaai.products.domain.InstallationRepository
import com.example.rizoustanofkaai.products.domain.Product
import com.example.rizoustanofkaai.products.domain.ProductRepository
import java.io.IOException
import java.util.UUID

internal class RoomInstallationRepository(
    private val database: InventoryDatabase,
    private val legacyProducts: ProductRepository,
    private val legacyName: String,
) : InstallationRepository {
    private val dao = database.inventory()

    override suspend fun list(): List<Installation> = storage {
        importLegacyProducts()
        dao.installations()
    }

    override suspend fun create(name: String): Installation = storage {
        importLegacyProducts()
        val id = UUID.randomUUID().toString()
        val createdAt = System.currentTimeMillis()
        dao.addInstallation(InstallationRow(id, name, createdAt))
        Installation(id, name, createdAt)
    }

    override fun products(installationId: String): ProductRepository = object : ProductRepository {
        override suspend fun load(): List<Product> = storage { readProducts(installationId) }

        override suspend fun save(id: String?, name: String): List<Product> = storage {
            database.withTransaction {
                if (id == null) {
                    dao.addProduct(ProductRow(installationId, UUID.randomUUID().toString(), name))
                } else {
                    dao.renameProduct(installationId, id, name)
                }
                readProducts(installationId)
            }
        }

        override suspend fun remove(id: String): List<Product> = storage {
            database.withTransaction {
                dao.removeProduct(installationId, id)
                readProducts(installationId)
            }
        }
    }

    private suspend fun readProducts(installationId: String): List<Product> =
        dao.products(installationId).map { Product(it.id, it.name) }

    private suspend fun importLegacyProducts() {
        if (dao.imported(LegacyImport)) return
        val products = legacyProducts.load()
        database.withTransaction {
            if (dao.imported(LegacyImport)) return@withTransaction
            if (products.isNotEmpty()) {
                dao.addInstallation(InstallationRow(LegacyInstallation, legacyName, 0L))
                dao.addProducts(products.map { ProductRow(LegacyInstallation, it.id, it.name) })
            }
            // A single transaction keeps the imported list and its marker in sync after a restart.
            dao.markImported(InventoryMigration(LegacyImport))
        }
    }

    private suspend fun <T> storage(action: suspend () -> T): T = try {
        action()
    } catch (error: SQLException) {
        throw IOException("Could not access the local inventory", error)
    }

    private companion object {
        const val LegacyImport = "products-json"
        const val LegacyInstallation = "legacy-products"
    }
}
