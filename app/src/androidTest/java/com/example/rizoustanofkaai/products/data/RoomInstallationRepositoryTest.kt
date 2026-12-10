package com.example.rizoustanofkaai.products.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.rizoustanofkaai.products.domain.Product
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
class RoomInstallationRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val temporary = TemporaryFolder(context.cacheDir)

    @Test
    fun importsLegacyIdsAndOrderOnceAndKeepsTheOriginalFile() = runBlocking {
        val old = temporary.newFolder()
        val json = """[{"id":"one","name":"O‘zak 1,5 mm"},{"id":"two","name":"Nasos 200-2"}]"""
        val file = File(old, "products.json").apply { writeText(json) }
        withDatabase { db ->
            val repository = RoomInstallationRepository(db, JsonProductRepository(old), "Oldingi ro‘yxat")
            val visits = listOf(async { repository.list() }, async { repository.list() }).awaitAll()
            val imported = visits.first().single()
            assertEquals("Oldingi ro‘yxat", imported.name)
            assertEquals(visits.first(), visits.last())
            assertEquals(2, imported.productCount)
            val products = repository.products(imported.id)
            assertEquals(listOf(Product("one", "O‘zak 1,5 mm"), Product("two", "Nasos 200-2")), products.load())
            products.save("one", "O‘zak 2 mm")
            assertEquals("O‘zak 2 mm", repository.products(repository.list().single().id).load().first().name)
            assertEquals(json, file.readText())
        }
    }

    @Test
    fun retriesFailedImportsWithoutDroppingLegacyData() = runBlocking {
        val old = temporary.newFolder()
        val file = File(old, "products.json").apply { writeText("[") }
        withDatabase { db ->
            val repository = RoomInstallationRepository(db, JsonProductRepository(old), "Oldingi ro‘yxat")
            assertTrue(runCatching { repository.list() }.exceptionOrNull() is IOException)
            assertEquals("[", file.readText())
            file.writeText("""[{"id":"one","name":"Nasos"}]""")
            assertEquals(1, repository.list().single().productCount)
        }
    }

    @Test
    fun visitsWithTheSameShopNameStaySeparateDuringEditingAndExport() = runBlocking {
        withDatabase { db ->
            val repository = RoomInstallationRepository(db, JsonProductRepository(temporary.newFolder()), "Oldingi ro‘yxat")
            assertTrue(repository.list().isEmpty())
            val first = repository.create("Baraka market")
            val second = repository.create("Baraka market")
            assertNotEquals(first.id, second.id)
            val firstInventory = repository.products(first.id)
            val secondInventory = repository.products(second.id)
            val firstRow = firstInventory.save(null, "Nasos 200-2").single()
            val secondRow = secondInventory.save(null, "Domkrat 5 t").single()
            secondInventory.remove(firstRow.id)
            assertEquals(listOf(firstRow), firstInventory.load())
            assertEquals(listOf(secondRow), secondInventory.load())
            assertEquals(listOf(1, 1), repository.list().map { it.productCount })
            val output = ByteArrayOutputStream()
            ExcelExport.export(firstInventory.load()) { output }
            val sheet = ZipInputStream(output.toByteArray().inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.first { it.name == "xl/worksheets/sheet1.xml" }
                zip.readBytes().toString(Charsets.UTF_8)
            }
            assertTrue(sheet.contains("Nasos 200-2"))
            assertFalse(sheet.contains("Domkrat 5 t"))
        }
    }

    private suspend fun withDatabase(test: suspend (InventoryDatabase) -> Unit) {
        val database = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        try {
            test(database)
        } finally {
            database.close()
        }
    }
}
