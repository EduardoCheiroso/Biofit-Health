package com.biofit.health.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun compareSemVer_comparesByIntegersNotStrings() {
        assertTrue(UpdateChecker.compareSemVer("1.10.0", "1.2.0") > 0)
        assertTrue(UpdateChecker.compareSemVer("1.2.0", "1.10.0") < 0)
        assertTrue(UpdateChecker.compareSemVer("v2.0.0", "1.9.9") > 0)
        assertTrue(UpdateChecker.compareSemVer("V1.0.2", "1.0.1") > 0)
        assertEquals(0, UpdateChecker.compareSemVer("v1.0.1", "1.0.1"))
        assertEquals(0, UpdateChecker.compareSemVer("1.2", "1.2.0"))
        assertTrue(UpdateChecker.compareSemVer("1.2.0", "1.2.0-beta.1") > 0)
    }

    @Test
    fun parseReleaseJson_detectsUpdateAvailable() {
        val json = """
            {
              "tag_name": "v1.10.0",
              "html_url": "https://github.com/AveChristusRex/Biofit-Health/releases/tag/v1.10.0",
              "body": "Melhorias de desempenho e novos recursos."
            }
        """.trimIndent()

        val result = UpdateChecker.parseReleaseJson(jsonBody = json, currentVersion = "1.2.0")
        assertTrue(result is UpdateResult.UpdateAvailable)
        val update = result as UpdateResult.UpdateAvailable
        assertEquals("1.2.0", update.currentVersion)
        assertEquals("1.10.0", update.latestVersion)
        assertEquals("Melhorias de desempenho e novos recursos.", update.releaseNotes)
        assertEquals(
            "https://github.com/AveChristusRex/Biofit-Health/releases/tag/v1.10.0",
            update.releaseUrl,
        )
    }

    @Test
    fun parseReleaseJson_detectsUpToDate() {
        val json = """
            {
              "tag_name": "v1.0.1",
              "html_url": "https://github.com/AveChristusRex/Biofit-Health/releases/tag/v1.0.1",
              "body": "Versão atual."
            }
        """.trimIndent()

        val result = UpdateChecker.parseReleaseJson(jsonBody = json, currentVersion = "1.0.1")
        assertTrue(result is UpdateResult.UpToDate)
    }

    @Test
    fun parseReleaseJson_rejectsInvalidOrInsecureUrl() {
        val json = """
            {
              "tag_name": "v2.0.0",
              "html_url": "http://example.com/fake.apk",
              "body": "Teste"
            }
        """.trimIndent()

        val result = UpdateChecker.parseReleaseJson(jsonBody = json, currentVersion = "1.0.1")
        assertTrue(result is UpdateResult.Error)
    }
}
