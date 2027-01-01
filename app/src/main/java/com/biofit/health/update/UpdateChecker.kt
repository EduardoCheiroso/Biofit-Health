package com.biofit.health.update

import com.biofit.health.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Resultado da verificação manual de atualizações via GitHub Releases.
 */
sealed class UpdateResult {
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
    ) : UpdateResult()

    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val releaseUrl: String,
    ) : UpdateResult()

    data class Error(
        val message: String,
    ) : UpdateResult()
}

/**
 * Verificador manual e leve de atualizações via API pública de Releases do GitHub.
 *
 * Regras de arquitetura:
 * - Usa apenas APIs nativas (`HttpURLConnection` + `org.json.JSONObject`).
 * - Só deve ser acionado por clique explícito do usuário (nunca ao iniciar o app).
 * - Nunca baixa nem instala APKs; apenas fornece a URL da página da release.
 * - Controlado por `BuildConfig.ENABLE_GITHUB_UPDATE_CHECK` para compatibilidade com F-Droid.
 */
object UpdateChecker {

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val USER_AGENT = "Biofit-Health"
    private const val ACCEPT_HEADER = "application/vnd.github+json"

    suspend fun checkForUpdates(
        currentVersion: String = BuildConfig.VERSION_NAME,
        releasesUrl: String = BuildConfig.GITHUB_RELEASES_URL,
        enabled: Boolean = BuildConfig.ENABLE_GITHUB_UPDATE_CHECK,
    ): UpdateResult {
        if (!enabled) {
            return UpdateResult.Error(
                "A verificação pelo GitHub está desativada nesta compilação.",
            )
        }

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(releasesUrl)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Accept", ACCEPT_HEADER)
                    setRequestProperty("User-Agent", USER_AGENT)
                }

                val statusCode = connection.responseCode
                if (statusCode !in 200..299) {
                    return@withContext UpdateResult.Error(httpErrorMessage(statusCode))
                }

                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseReleaseJson(jsonBody = body, currentVersion = currentVersion)
            } catch (_: UnknownHostException) {
                UpdateResult.Error("Sem conexão com a internet. Verifique sua rede e tente novamente.")
            } catch (_: ConnectException) {
                UpdateResult.Error("Não foi possível conectar ao servidor de atualizações. Verifique sua internet.")
            } catch (_: SocketTimeoutException) {
                UpdateResult.Error("A conexão demorou muito para responder. Tente novamente em instantes.")
            } catch (_: IOException) {
                UpdateResult.Error("Falha de rede ao verificar atualizações. Tente novamente.")
            } catch (_: Exception) {
                UpdateResult.Error("Erro inesperado ao verificar atualizações.")
            } finally {
                connection?.disconnect()
            }
        }
    }

    internal fun parseReleaseJson(
        jsonBody: String,
        currentVersion: String,
    ): UpdateResult {
        return try {
            val json = JSONObject(jsonBody)
            val rawTag = json.optString("tag_name", "").trim()
            val htmlUrl = json.optString("html_url", "").trim()
            val releaseNotes = json.optString("body", "").trim()

            if (rawTag.isBlank() || htmlUrl.isBlank() || !htmlUrl.startsWith("https://")) {
                return UpdateResult.Error("Resposta inválida recebida do servidor de atualizações.")
            }

            val latestClean = normalizeVersion(rawTag)
            val currentClean = normalizeVersion(currentVersion)

            val comparison = compareSemVer(latestClean, currentClean)
            if (comparison > 0) {
                UpdateResult.UpdateAvailable(
                    currentVersion = currentClean,
                    latestVersion = latestClean,
                    releaseNotes = releaseNotes,
                    releaseUrl = htmlUrl,
                )
            } else {
                UpdateResult.UpToDate(
                    currentVersion = currentClean,
                    latestVersion = latestClean,
                )
            }
        } catch (_: Exception) {
            UpdateResult.Error("Não foi possível ler os dados da versão mais recente.")
        }
    }

    internal fun normalizeVersion(version: String): String {
        val trimmed = version.trim()
        return if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    /**
     * Compara duas versões SemVer numericamente por inteiros (ex.: `1.10.0` > `1.2.0`).
     *
     * Retorna > 0 se [candidate] for mais recente que [current], 0 se equivalentes, < 0 se menor.
     */
    internal fun compareSemVer(candidate: String, current: String): Int {
        val parsedCandidate = parseSemVer(candidate)
        val parsedCurrent = parseSemVer(current)

        val maxLen = maxOf(parsedCandidate.parts.size, parsedCurrent.parts.size)
        for (i in 0 until maxLen) {
            val a = parsedCandidate.parts.getOrElse(i) { 0 }
            val b = parsedCurrent.parts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }

        // Se a base numérica for igual, versão estável (sem sufixo) > pré-release (ex.: 1.2.0 > 1.2.0-rc1)
        if (parsedCandidate.preRelease == null && parsedCurrent.preRelease != null) return 1
        if (parsedCandidate.preRelease != null && parsedCurrent.preRelease == null) return -1
        return 0
    }

    private data class ParsedSemVer(
        val parts: List<Int>,
        val preRelease: String?,
    )

    private fun parseSemVer(raw: String): ParsedSemVer {
        val clean = normalizeVersion(raw).substringBefore('+')
        val core = clean.substringBefore('-')
        val preRelease = if ('-' in clean) clean.substringAfter('-').ifBlank { null } else null

        val parts = core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
        return ParsedSemVer(
            parts = if (parts.isEmpty()) listOf(0) else parts,
            preRelease = preRelease,
        )
    }

    private fun httpErrorMessage(statusCode: Int): String = when (statusCode) {
        404 -> "Nenhuma versão publicada foi encontrada no repositório ainda."
        403, 429 -> "Limite de consultas do GitHub atingido. Tente novamente mais tarde."
        in 500..599 -> "O servidor do GitHub está temporariamente indisponível (HTTP $statusCode)."
        else -> "Não foi possível verificar atualizações (HTTP $statusCode)."
    }
}
