package com.tvappstore.tv.data.repository

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.ReleaseInfo
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogPersistenceTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun legacyAppJson(): String = """
        {
          "id": "jellyfin-androidtv",
          "packageName": "org.jellyfin.androidtv",
          "name": "Jellyfin",
          "releases": [
            {"versionName": "0.20.3", "publishedAt": "2026-01-01T00:00:00Z"}
          ]
        }
    """.trimIndent()

    @Test
    fun legacyRawJsonWithoutAppVersionIsBackfilledFromLatestRelease() {
        val legacy = json.decodeFromString<AppEntry>(legacyAppJson())
        assertNull(legacy.versionName)

        val normalized = CatalogPersistence.normalizeForCurrentSchema(legacy)
        assertEquals("0.20.3", normalized.versionName)

        val encoded = json.encodeToString(normalized)
        assertTrue(encoded.contains("\"versionName\":\"0.20.3\""))
        assertEquals("0.20.3", json.decodeFromString<AppEntry>(encoded).versionName)
    }

    @Test
    fun existingAppVersionIsPreserved() {
        val app = AppEntry(
            id = "a",
            packageName = "com.example.a",
            name = "A",
            versionName = "2.0",
            releases = listOf(ReleaseInfo(versionName = "1.0")),
        )
        assertEquals("2.0", CatalogPersistence.normalizeForCurrentSchema(app).versionName)
    }

    @Test
    fun missingVersionWithoutReleasesStaysNull() {
        val app = AppEntry(id = "b", packageName = "com.example.b", name = "B")
        assertNull(CatalogPersistence.normalizeForCurrentSchema(app).versionName)
        assertFalse(json.encodeToString(CatalogPersistence.normalizeForCurrentSchema(app)).contains("\"versionName\""))
    }
}
