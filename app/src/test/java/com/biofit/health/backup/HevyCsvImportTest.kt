package com.biofit.health.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class HevyCsvImportTest {

    @Test
    fun hevyCsvParser_handlesPortugueseDatesExtraColumnsAndIncompatibleRows() {
        val csv = """
            "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","Treino firme","Levantamento Terra (Barra)",,"",0,"normal",60,8,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","Treino firme","Levantamento Terra (Barra)",,"",1,"warmup",40,10,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","Treino firme","Abdominal Canivete",,"",0,"normal",,15,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","Treino firme","Esteira",,"",0,"normal",,,1.2,600,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","","",,"",0,"normal",10,10,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","","Linha sem metrica",,"",0,"normal",,,,,
            "Casa","27 ago 2026, 15:53","27 ago 2026, 16:19","","Flexão",,"",0,"normal",,12,,,
        """.trimIndent()

        val result = CsvWorkoutCodec.parseHevyCsvDetailed(csv, ZoneOffset.UTC)
        assertEquals(2, result.sessions.size)
        assertEquals(2, result.skippedIncompatibleRows)

        val s1 = result.sessions[0]
        assertEquals("Inferiores", s1.title)
        assertEquals("Treino firme", s1.description)
        val dt1 = Instant.ofEpochMilli(s1.startedAtMs).atZone(ZoneOffset.UTC)
        assertEquals(2026, dt1.year)
        assertEquals(12, dt1.monthValue)
        assertEquals(22, dt1.dayOfMonth)
        assertEquals(18, dt1.hour)
        assertEquals(5, dt1.minute)
        assertEquals(3, s1.exercises.size)
        assertEquals(2, s1.exercises[0].sets.size)
        assertEquals(60.0, s1.exercises[0].sets[0].weightKg ?: 0.0, 0.01)
        assertTrue(s1.exercises[0].sets[1].isWarmup)
        assertEquals(15, s1.exercises[1].sets[0].reps)
        assertEquals(600, s1.exercises[2].sets[0].durationSeconds)

        val s2 = result.sessions[1]
        val dt2 = Instant.ofEpochMilli(s2.startedAtMs).atZone(ZoneOffset.UTC)
        assertEquals(2026, dt2.year)
        assertEquals(8, dt2.monthValue)
        assertEquals(27, dt2.dayOfMonth)
    }
}
