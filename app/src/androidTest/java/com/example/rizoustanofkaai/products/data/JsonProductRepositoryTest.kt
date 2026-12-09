package com.example.rizoustanofkaai.products.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.rizoustanofkaai.products.domain.Product
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class JsonProductRepositoryTest {
    @get:Rule
    val temporary = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    @Test
    fun readsExistingProductsAndPersistsChangesWithTheirIdsAndOrder() = runBlocking {
        val directory = temporary.newFolder()
        val oldProducts = listOf(Product("old-1", "Nasos 200-2"), Product("old-2", "O‘zak 1,5 mm"))
        File(directory, "products.json").writeText(
            """[{"id":"old-1","name":"Nasos 200-2"},{"id":"old-2","name":"O‘zak 1,5 mm"}]""",
        )

        val repository = JsonProductRepository(directory)
        assertEquals(oldProducts, repository.load())
        val appended = repository.save(null, "0021").last()
        assertTrue(appended.id.isNotEmpty())
        val changed = oldProducts.first().copy(name = "Nasos AB.123")
        assertEquals(listOf(changed, oldProducts[1], appended), repository.save(changed.id, changed.name))
        assertEquals(listOf(changed, appended), repository.remove("old-2"))
        assertEquals(listOf(changed, appended), JsonProductRepository(directory).load())
    }

    @Test
    fun simultaneousAppendsKeepAllTheProducts() = runBlocking {
        val directory = temporary.newFolder()
        val repository = JsonProductRepository(directory)
        assertTrue(repository.load().isEmpty())
        val names = (1..6).map { "Tovar $it" }

        names.map { name -> async { repository.save(null, name) } }.awaitAll()

        val products = JsonProductRepository(directory).load()
        assertEquals(names.size, products.size)
        assertEquals(names.toSet(), products.map(Product::name).toSet())
        assertEquals(names.size, products.map(Product::id).distinct().size)
    }

    @Test
    fun savingDoesNotReplaceAnUnreadableProductList() = runBlocking {
        val directory = temporary.newFolder()
        val file = File(directory, "products.json")
        val unfinishedJson = """[{"id":"existing","name":"""
        file.writeText(unfinishedJson)

        val error = runCatching { JsonProductRepository(directory).save(null, "Yangi tovar") }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(unfinishedJson, file.readText())
    }
}
