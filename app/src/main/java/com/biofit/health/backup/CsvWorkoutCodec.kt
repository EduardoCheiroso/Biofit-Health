package com.biofit.health.backup

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.round

enum class ImportFileFormat {
    BIOFIT_BACKUP_JSON,
    BIOFIT_CSV,
    HEVY_CSV,
    UNKNOWN,
}

data class ExportWorkoutCsvRow(
    val sessionDateIso: String,
    val routineName: String,
    val exerciseName: String,
    val setNumber: Int,
    val setType: String,
    val weightKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
    val notes: String,
)

data class HevyParsedSet(
    val setIndex: Int,
    val isWarmup: Boolean,
    val isDropSet: Boolean,
    val reachedFailure: Boolean,
    val weightKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
)

data class HevyParsedExercise(
    val exerciseTitle: String,
    val notes: String,
    val sets: List<HevyParsedSet>,
)

data class HevyParsedSession(
    val title: String,
    val startedAtMs: Long,
    val finishedAtMs: Long,
    val description: String = "",
    val exercises: List<HevyParsedExercise>,
)

data class HevyParseResult(
    val sessions: List<HevyParsedSession>,
    val skippedIncompatibleRows: Int = 0,
)

data class HevyImportSummary(
    val importedSessions: Int,
    val skippedDuplicateSessions: Int,
    val importedSets: Int,
    val createdExercises: Int,
    val skippedIncompatibleItems: Int = 0,
    val createdRoutines: Int = 0,
)

/**
 * Codificador/decodificador CSV puro em Kotlin (sem bibliotecas externas):
 * - Exporta histórico de treinos do Biofit-Health em CSV limpo (RFC 4180)
 * - Importa CSV padrão do Hevy (PT/EN/ES), convertendo weight_lbs -> kg automaticamente
 *   e ignorando colunas extras ou linhas incompatíveis sem abortar o arquivo.
 */
object CsvWorkoutCodec {

    private const val LBS_TO_KG = 0.45359237

    private val hevyDateFormatters = listOf(
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.US),
        DateTimeFormatter.ISO_LOCAL_DATE_TIME,
    )

    private val localDateOnlyFormatters = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US),
    )

    private val localizedDateRegex = Regex(
        """^(\d{1,2})\s+([A-Za-zÀ-ÿ]+)\.?\s+(\d{4}),?\s+(\d{1,2}):(\d{2})(?::(\d{2}))?$"""
    )

    private val monthNameToNumber = mapOf(
        // Português
        "jan" to 1, "janeiro" to 1,
        "fev" to 2, "fevereiro" to 2,
        "mar" to 3, "março" to 3, "marco" to 3,
        "abr" to 4, "abril" to 4,
        "mai" to 5, "maio" to 5,
        "jun" to 6, "junho" to 6,
        "jul" to 7, "julho" to 7,
        "ago" to 8, "agosto" to 8,
        "set" to 9, "setembro" to 9,
        "out" to 10, "outubro" to 10,
        "nov" to 11, "novembro" to 11,
        "dez" to 12, "dezembro" to 12,
        // Inglês
        "january" to 1,
        "feb" to 2, "february" to 2,
        "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "june" to 6,
        "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "november" to 11,
        "dec" to 12, "december" to 12,
        // Espanhol
        "ene" to 1, "enero" to 1,
        "febrero" to 2,
        "marzo" to 3,
        "mayo" to 5,
        "junio" to 6,
        "julio" to 7,
        "septiembre" to 9,
        "octubre" to 10,
        "noviembre" to 11,
        "dic" to 12, "diciembre" to 12,
    )

    fun detectImportFormat(rawContent: String): ImportFileFormat {
        val cleaned = rawContent.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return ImportFileFormat.UNKNOWN

        // 1. Backup completo JSON do Biofit-Health (schemaVersion 1, 2, 3...)
        if (cleaned.startsWith("{")) {
            val isBiofitJson = runCatching {
                val root = JSONObject(cleaned)
                val app = root.optString("app")
                val schemaVersion = root.optInt("schemaVersion", -1)
                app == BiofitBackupPayload.APP_SIGNATURE && schemaVersion >= 1
            }.getOrDefault(false)
            return if (isBiofitJson) ImportFileFormat.BIOFIT_BACKUP_JSON else ImportFileFormat.UNKNOWN
        }

        // 2. Planilhas CSV (Biofit-Health vs Hevy)
        val delimiter = detectDelimiter(cleaned)
        val firstLine = cleaned.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val headerRecord = parseCsvRecords(firstLine, delimiter).firstOrNull().orEmpty()
        if (headerRecord.size < 2) return ImportFileFormat.UNKNOWN

        val header = headerRecord.map { it.trim().lowercase(Locale.US).removePrefix("\uFEFF") }.toSet()

        if ("exercise_title" in header && ("title" in header || "start_time" in header || "set_index" in header || "reps" in header || "weight_kg" in header || "weight_lbs" in header)) {
            return ImportFileFormat.HEVY_CSV
        }

        if ("date" in header && "exercise" in header && ("routine" in header || "set_number" in header || "set_type" in header)) {
            return ImportFileFormat.BIOFIT_CSV
        }

        return ImportFileFormat.UNKNOWN
    }

    fun exportBiofitCsv(rows: List<ExportWorkoutCsvRow>): String {
        val sb = StringBuilder()
        sb.append("date,routine,exercise,set_number,set_type,weight_kg,reps,duration_seconds,notes\n")
        rows.forEach { row ->
            sb.append(escapeCsv(row.sessionDateIso)).append(',')
            sb.append(escapeCsv(row.routineName)).append(',')
            sb.append(escapeCsv(row.exerciseName)).append(',')
            sb.append(row.setNumber).append(',')
            sb.append(escapeCsv(row.setType)).append(',')
            sb.append(row.weightKg?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()).append(',')
            sb.append(row.reps?.toString().orEmpty()).append(',')
            sb.append(row.durationSeconds?.toString().orEmpty()).append(',')
            sb.append(escapeCsv(row.notes)).append('\n')
        }
        return sb.toString()
    }

    fun parseBiofitCsv(
        csvContent: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<HevyParsedSession> = parseBiofitCsvDetailed(csvContent, zoneId).sessions

    fun parseBiofitCsvDetailed(
        csvContent: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): HevyParseResult {
        val delimiter = detectDelimiter(csvContent)
        val records = parseCsvRecords(csvContent, delimiter)
        if (records.size < 2) return HevyParseResult(emptyList(), 0)

        val header = records.first().map { it.trim().lowercase(Locale.US).removePrefix("\uFEFF") }
        val idxDate = header.indexOf("date")
        val idxRoutine = header.indexOf("routine")
        val idxExercise = header.indexOf("exercise")
        val idxSetNumber = header.indexOf("set_number")
        val idxSetType = header.indexOf("set_type")
        val idxWeightKg = header.indexOf("weight_kg")
        val idxReps = header.indexOf("reps")
        val idxDuration = header.indexOf("duration_seconds")
        val idxNotes = header.indexOf("notes")

        if (idxDate < 0 || idxExercise < 0) {
            return HevyParseResult(emptyList(), (records.size - 1).coerceAtLeast(0))
        }

        data class SessionKey(val routine: String, val dateRaw: String)
        val sessionBuckets = LinkedHashMap<SessionKey, MutableList<List<String>>>()
        var skippedRows = 0

        for (i in 1 until records.size) {
            val row = records[i]
            if (row.all { it.isBlank() }) continue
            val exName = row.getOrNull(idxExercise)?.trim().orEmpty()
            if (exName.isBlank()) {
                skippedRows++
                continue
            }
            val routine = row.getOrNull(idxRoutine)?.trim().orEmpty().ifBlank { "Treino importado" }
            val dateRaw = row.getOrNull(idxDate)?.trim().orEmpty()
            val key = SessionKey(routine, dateRaw)
            sessionBuckets.getOrPut(key) { mutableListOf() }.add(row)
        }

        val fallbackNow = System.currentTimeMillis()
        val sessions = sessionBuckets.entries.mapIndexedNotNull { sessionOrder, (key, rows) ->
            val startMs = parseHevyTimestamp(key.dateRaw, zoneId) ?: (fallbackNow - sessionOrder * 60_000L)
            val endMs = startMs + 45 * 60 * 1000L

            val exerciseBuckets = LinkedHashMap<String, MutableList<List<String>>>()
            rows.forEach { row ->
                val exName = row.getOrNull(idxExercise)?.trim().orEmpty()
                if (exName.isNotBlank()) {
                    exerciseBuckets.getOrPut(exName) { mutableListOf() }.add(row)
                }
            }

            val parsedExercises = exerciseBuckets.mapNotNull { (exName, exRows) ->
                val notes = exRows.firstNotNullOfOrNull { r ->
                    r.getOrNull(idxNotes)?.trim()?.takeIf { it.isNotBlank() }
                }.orEmpty()

                val sets = exRows.mapIndexedNotNull { idx, r ->
                    val setIndex = r.getOrNull(idxSetNumber)?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: (idx + 1)
                    val setTypeRaw = r.getOrNull(idxSetType)?.trim()?.lowercase(Locale.US).orEmpty()
                    val weightKgDirect = r.getOrNull(idxWeightKg)?.trim()?.replace(',', '.')?.toDoubleOrNull()
                    val resolvedWeightKg = when {
                        weightKgDirect != null && weightKgDirect > 0.0 -> round(weightKgDirect * 100.0) / 100.0
                        weightKgDirect != null && weightKgDirect == 0.0 -> 0.0
                        else -> null
                    }
                    val reps = r.getOrNull(idxReps)?.trim()?.replace(',', '.')?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
                    val durationSec = r.getOrNull(idxDuration)?.trim()?.replace(',', '.')?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }

                    val hasPositiveMetric = (resolvedWeightKg != null && resolvedWeightKg > 0.0) ||
                        reps != null ||
                        durationSec != null
                    if (!hasPositiveMetric) {
                        skippedRows++
                        return@mapIndexedNotNull null
                    }

                    HevyParsedSet(
                        setIndex = setIndex,
                        isWarmup = setTypeRaw == "warmup",
                        isDropSet = setTypeRaw == "dropset",
                        reachedFailure = setTypeRaw == "failure",
                        weightKg = resolvedWeightKg,
                        reps = reps,
                        durationSeconds = durationSec,
                    )
                }.sortedBy { it.setIndex }

                if (sets.isEmpty()) null else HevyParsedExercise(
                    exerciseTitle = exName,
                    notes = notes,
                    sets = sets,
                )
            }

            if (parsedExercises.isEmpty()) null else HevyParsedSession(
                title = key.routine,
                startedAtMs = startMs,
                finishedAtMs = endMs,
                description = "",
                exercises = parsedExercises,
            )
        }

        return HevyParseResult(sessions = sessions, skippedIncompatibleRows = skippedRows)
    }

    fun parseHevyCsv(
        csvContent: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<HevyParsedSession> = parseHevyCsvDetailed(csvContent, zoneId).sessions

    fun parseHevyCsvDetailed(
        csvContent: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): HevyParseResult {
        val delimiter = detectDelimiter(csvContent)
        val records = parseCsvRecords(csvContent, delimiter)
        if (records.size < 2) return HevyParseResult(emptyList(), 0)

        val header = records.first().map { it.trim().lowercase(Locale.US).removePrefix("\uFEFF") }
        val idxTitle = header.indexOf("title")
        val idxStart = header.indexOf("start_time")
        val idxEnd = header.indexOf("end_time")
        val idxDescription = header.indexOf("description")
        val idxExercise = header.indexOf("exercise_title")
        val idxSetIndex = header.indexOf("set_index")
        val idxSetType = header.indexOf("set_type")
        val idxWeightKg = header.indexOf("weight_kg")
        val idxWeightLbs = header.indexOf("weight_lbs")
        val idxReps = header.indexOf("reps")
        val idxDuration = header.indexOf("duration_seconds")
        val idxNotes = header.indexOf("exercise_notes")

        if (idxExercise < 0) return HevyParseResult(emptyList(), (records.size - 1).coerceAtLeast(0))

        data class SessionKey(val title: String, val startRaw: String)
        val sessionBuckets = LinkedHashMap<SessionKey, MutableList<List<String>>>()
        var skippedRows = 0

        for (i in 1 until records.size) {
            val row = records[i]
            if (row.all { it.isBlank() }) continue
            val exTitle = row.getOrNull(idxExercise)?.trim().orEmpty()
            if (exTitle.isBlank()) {
                skippedRows++
                continue
            }
            val title = row.getOrNull(idxTitle)?.trim().orEmpty().ifBlank { "Treino Hevy" }
            val startRaw = row.getOrNull(idxStart)?.trim().orEmpty()
            val key = SessionKey(title, startRaw)
            sessionBuckets.getOrPut(key) { mutableListOf() }.add(row)
        }

        val fallbackNow = System.currentTimeMillis()
        val sessions = sessionBuckets.entries.mapIndexedNotNull { sessionOrder, (key, rows) ->
            val firstRow = rows.first()
            val parsedStart = parseHevyTimestamp(key.startRaw, zoneId)
            val startMs = parsedStart ?: (fallbackNow - sessionOrder * 60_000L)
            val endRaw = firstRow.getOrNull(idxEnd)?.trim().orEmpty()
            val endMs = parseHevyTimestamp(endRaw, zoneId)?.takeIf { it >= startMs } ?: (startMs + 45 * 60 * 1000L)
            val description = rows.firstNotNullOfOrNull { r ->
                r.getOrNull(idxDescription)?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()

            val exerciseBuckets = LinkedHashMap<String, MutableList<List<String>>>()
            rows.forEach { row ->
                val exTitle = row.getOrNull(idxExercise)?.trim().orEmpty()
                if (exTitle.isNotBlank()) {
                    exerciseBuckets.getOrPut(exTitle) { mutableListOf() }.add(row)
                }
            }

            val parsedExercises = exerciseBuckets.mapNotNull { (exTitle, exRows) ->
                val notes = exRows.firstNotNullOfOrNull { r ->
                    r.getOrNull(idxNotes)?.trim()?.takeIf { it.isNotBlank() }
                }.orEmpty()

                val sets = exRows.mapIndexedNotNull { idx, r ->
                    val setIndex = r.getOrNull(idxSetIndex)?.trim()?.toIntOrNull()?.plus(1) ?: (idx + 1)
                    val setTypeRaw = r.getOrNull(idxSetType)?.trim()?.lowercase(Locale.US).orEmpty()
                    val weightKgDirect = r.getOrNull(idxWeightKg)?.trim()?.replace(',', '.')?.toDoubleOrNull()
                    val weightLbs = r.getOrNull(idxWeightLbs)?.trim()?.replace(',', '.')?.toDoubleOrNull()
                    val resolvedWeightKg = when {
                        weightKgDirect != null && weightKgDirect > 0.0 -> round(weightKgDirect * 100.0) / 100.0
                        weightLbs != null && weightLbs > 0.0 -> round(weightLbs * LBS_TO_KG * 10.0) / 10.0
                        else -> null
                    }
                    val reps = r.getOrNull(idxReps)?.trim()?.replace(',', '.')?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
                    val durationSec = r.getOrNull(idxDuration)?.trim()?.replace(',', '.')?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }

                    if (resolvedWeightKg == null && reps == null && durationSec == null) {
                        skippedRows++
                        return@mapIndexedNotNull null
                    }

                    HevyParsedSet(
                        setIndex = setIndex,
                        isWarmup = setTypeRaw == "warmup",
                        isDropSet = setTypeRaw == "dropset",
                        reachedFailure = setTypeRaw == "failure",
                        weightKg = resolvedWeightKg,
                        reps = reps,
                        durationSeconds = durationSec,
                    )
                }

                if (sets.isEmpty()) null else HevyParsedExercise(
                    exerciseTitle = exTitle,
                    notes = notes,
                    sets = sets,
                )
            }

            if (parsedExercises.isEmpty()) null else HevyParsedSession(
                title = key.title,
                startedAtMs = startMs,
                finishedAtMs = endMs,
                description = description,
                exercises = parsedExercises,
            )
        }

        return HevyParseResult(sessions = sessions, skippedIncompatibleRows = skippedRows)
    }

    internal fun parseHevyTimestamp(raw: String, zoneId: ZoneId): Long? {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return null
        runCatching { return Instant.parse(cleaned).toEpochMilli() }

        // Suporte determinístico a meses em PT-BR, EN e ES (ex.: "22 dez 2026, 18:05")
        localizedDateRegex.matchEntire(cleaned)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val monthRaw = match.groupValues[2].lowercase(Locale.ROOT)
            val month = monthNameToNumber[monthRaw]
            val year = match.groupValues[3].toIntOrNull()
            val hour = match.groupValues[4].toIntOrNull()
            val minute = match.groupValues[5].toIntOrNull()
            val second = match.groupValues[6].toIntOrNull() ?: 0
            if (day != null && month != null && year != null && hour != null && minute != null) {
                runCatching {
                    val ldt = LocalDateTime.of(year, month, day, hour, minute, second)
                    return ldt.atZone(zoneId).toInstant().toEpochMilli()
                }
            }
        }

        for (formatter in hevyDateFormatters) {
            runCatching {
                val ldt = LocalDateTime.parse(cleaned, formatter)
                return ldt.atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        for (dateFormatter in localDateOnlyFormatters) {
            runCatching {
                val ld = LocalDate.parse(cleaned, dateFormatter)
                return ld.atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun detectDelimiter(content: String): Char {
        val firstLine = content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        var commas = 0
        var semicolons = 0
        var inQuotes = false
        for (ch in firstLine) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                !inQuotes && ch == ',' -> commas++
                !inQuotes && ch == ';' -> semicolons++
            }
        }
        return if (semicolons > commas) ';' else ','
    }

    internal fun parseCsvRecords(content: String, delimiter: Char = ','): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = content.length

        while (i < n) {
            val ch = content[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && content[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < n && content[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            records.add(currentRow.toList())
        }
        return records
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
