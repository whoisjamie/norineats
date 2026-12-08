package uz.norineats

import kotlinx.serialization.json.Json
import uz.norineats.modules.telegram.TelegramUpdate
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TelegramFixturePayloadTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `telegram e2e fixtures are valid unique updates`() {
        val fixtureDir = listOf(
            Path.of("scripts", "telegram-fixtures"),
            Path.of("..", "scripts", "telegram-fixtures"),
        ).firstOrNull { it.exists() } ?: error("Telegram fixture directory not found.")

        val updates = Files.list(fixtureDir).use { stream ->
            stream
                .filter { it.fileName.toString().endsWith(".json") }
                .sorted()
                .map { json.decodeFromString<TelegramUpdate>(it.readText()) }
                .toList()
        }

        assertTrue(updates.size >= 6)
        assertEquals(updates.size, updates.map { it.updateId }.toSet().size)
        assertTrue(updates.any { it.message?.contact != null })
        assertTrue(updates.any { it.message?.location != null })
        assertTrue(updates.any { it.message?.text == "/online" })
    }
}
