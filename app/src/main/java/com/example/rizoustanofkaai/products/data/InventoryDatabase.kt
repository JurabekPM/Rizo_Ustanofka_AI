package com.example.rizoustanofkaai.products.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.example.rizoustanofkaai.products.domain.Installation

@Entity(tableName = "installations")
internal data class InstallationRow(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "inventory_products",
    foreignKeys = [ForeignKey(
        entity = InstallationRow::class,
        parentColumns = ["id"],
        childColumns = ["installationId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["installationId", "id"], unique = true)],
)
internal data class ProductRow(
    val installationId: String,
    val id: String,
    val name: String,
    @PrimaryKey(autoGenerate = true) val position: Long = 0,
)

@Entity(tableName = "inventory_migrations")
internal data class InventoryMigration(@PrimaryKey val name: String)

@Dao
internal interface InventoryDao {
    @Query("""
        SELECT i.*, (SELECT COUNT(*) FROM inventory_products p WHERE p.installationId = i.id) AS productCount
        FROM installations i ORDER BY i.createdAt DESC, i.id
    """)
    suspend fun installations(): List<Installation>

    @Insert suspend fun addInstallation(row: InstallationRow)

    @Query("SELECT * FROM inventory_products WHERE installationId = :installationId ORDER BY position")
    suspend fun products(installationId: String): List<ProductRow>

    @Insert suspend fun addProduct(row: ProductRow)
    @Insert suspend fun addProducts(rows: List<ProductRow>)

    @Query("UPDATE inventory_products SET name = :name WHERE installationId = :installationId AND id = :id")
    suspend fun renameProduct(installationId: String, id: String, name: String)

    @Query("DELETE FROM inventory_products WHERE installationId = :installationId AND id = :id")
    suspend fun removeProduct(installationId: String, id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM inventory_migrations WHERE name = :name)")
    suspend fun imported(name: String): Boolean

    @Insert suspend fun markImported(row: InventoryMigration)
}

@Database(entities = [InstallationRow::class, ProductRow::class, InventoryMigration::class], version = 1, exportSchema = true)
internal abstract class InventoryDatabase : RoomDatabase() {
    abstract fun inventory(): InventoryDao
}
