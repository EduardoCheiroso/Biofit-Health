package com.biofit.health.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.biofit.health.data.dao.BackupDao
import com.biofit.health.data.dao.BodyMeasurementDao
import com.biofit.health.data.dao.CalendarDao
import com.biofit.health.data.dao.DailyStepDao
import com.biofit.health.data.dao.DietDao
import com.biofit.health.data.dao.ExerciseDao
import com.biofit.health.data.dao.MuscleGroupDao
import com.biofit.health.data.dao.ProgressionLadderDao
import com.biofit.health.data.dao.RecoveryLogDao
import com.biofit.health.data.dao.RoutineDao
import com.biofit.health.data.dao.RunDao
import com.biofit.health.data.dao.StructuredWorkoutDao
import com.biofit.health.data.dao.UserPreferenceDao
import com.biofit.health.data.dao.WorkoutDao
import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseEntity
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.data.entity.ProgressionLadderEntity
import com.biofit.health.data.entity.ProgressionStepEntity
import com.biofit.health.data.entity.RecipeEntity
import com.biofit.health.data.entity.RecipeIngredientEntity
import com.biofit.health.data.entity.RecoveryLogEntity
import com.biofit.health.data.entity.RoutineEntity
import com.biofit.health.data.entity.RoutineExerciseEntity
import com.biofit.health.data.entity.RoutineSetEntity
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.UserPreferenceEntity
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSessionEntity
import com.biofit.health.data.entity.WorkoutSetEntity

/**
 * Banco Room do Biofit-Health.
 * Regra de preservação: nunca usar fallbackToDestructiveMigration().
 * Toda mudança de esquema define uma Migration explícita preservando 100% dos dados.
 */
@Database(
    entities = [
        MuscleGroupEntity::class,
        ExerciseEntity::class,
        RoutineEntity::class,
        RoutineExerciseEntity::class,
        RoutineSetEntity::class,
        WorkoutSessionEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        ProgressionLadderEntity::class,
        ProgressionStepEntity::class,
        UserPreferenceEntity::class,
        FoodEntity::class,
        RecipeEntity::class,
        RecipeIngredientEntity::class,
        MealPlanEntryEntity::class,
        RunSessionEntity::class,
        RunPlanEntryEntity::class,
        CalendarEventEntity::class,
        DeloadWeekEntity::class,
        RecoveryLogEntity::class,
        BodyMeasurementEntity::class,
        CustomBodyMetricEntity::class,
        CustomBodyMetricValueEntity::class,
        DailyStepEntity::class,
        StructuredWorkoutEntity::class,
        StructuredWorkoutStepEntity::class,
        StructuredWorkoutLapEntity::class,
    ],
    version = 12,
    exportSchema = false,
)
abstract class BiofitDatabase : RoomDatabase() {
    abstract fun muscleGroupDao(): MuscleGroupDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun routineDao(): RoutineDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun progressionLadderDao(): ProgressionLadderDao
    abstract fun userPreferenceDao(): UserPreferenceDao
    abstract fun dietDao(): DietDao
    abstract fun runDao(): RunDao
    abstract fun structuredWorkoutDao(): StructuredWorkoutDao
    abstract fun calendarDao(): CalendarDao
    abstract fun recoveryLogDao(): RecoveryLogDao
    abstract fun bodyMeasurementDao(): BodyMeasurementDao
    abstract fun dailyStepDao(): DailyStepDao
    abstract fun backupDao(): BackupDao

    companion object {
        @Volatile
        private var instance: BiofitDatabase? = null

        /**
         * Migração explícita v1 -> v2 (Estação 2B: Calistenia):
         * - Adiciona trackingType em exercises
         * - Adiciona targetDurationSeconds em routine_exercises
         * - Adiciona trackingTypeSnapshot em workout_exercises
         * - Adiciona assistanceKg e recordedAt em workout_sets
         * - Cria tabelas progression_ladders e progression_steps
         * Preserva 100% dos dados já salvos pelo usuário.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE exercises ADD COLUMN trackingType TEXT NOT NULL DEFAULT 'WEIGHT_REPS'"
                )
                db.execSQL(
                    "ALTER TABLE routine_exercises ADD COLUMN targetDurationSeconds INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE workout_exercises ADD COLUMN trackingTypeSnapshot TEXT NOT NULL DEFAULT 'WEIGHT_REPS'"
                )
                db.execSQL(
                    "ALTER TABLE workout_sets ADD COLUMN assistanceKg REAL"
                )
                db.execSQL(
                    "ALTER TABLE workout_sets ADD COLUMN recordedAt INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `progression_ladders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `externalKey` TEXT,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `primaryMuscleGroupId` TEXT NOT NULL,
                        `defaultTrackingType` TEXT NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`primaryMuscleGroupId`) REFERENCES `muscle_groups`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_progression_ladders_externalKey` ON `progression_ladders` (`externalKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_progression_ladders_primaryMuscleGroupId` ON `progression_ladders` (`primaryMuscleGroupId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `progression_steps` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ladderId` INTEGER NOT NULL,
                        `stepOrder` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetHint` TEXT NOT NULL,
                        `trackingType` TEXT NOT NULL,
                        `exerciseId` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`ladderId`) REFERENCES `progression_ladders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_progression_steps_ladderId` ON `progression_steps` (`ladderId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_progression_steps_exerciseId` ON `progression_steps` (`exerciseId`)"
                )
            }
        }

        /**
         * Migração explícita v2 -> v3 (Estação 3: Treino de hoje):
         * - Adiciona restSeconds em workout_exercises
         * - Cria tabela user_preferences (unidade kg/lb e preferências locais)
         * Preserva 100% dos dados já salvos pelo usuário.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE workout_exercises ADD COLUMN restSeconds INTEGER NOT NULL DEFAULT 90"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_preferences` (
                        `key` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Migração explícita v3 -> v4 (Estação 4A: Sugestão de carga):
         * - Adiciona minIncrementKg em exercises
         * - Adiciona targetRepsMin, targetRepsMax, targetDurationSeconds e hadPain em workout_exercises
         * - Adiciona reachedFailure em workout_sets
         * Preserva 100% dos dados já salvos pelo usuário.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN minIncrementKg REAL")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetRepsMin INTEGER NOT NULL DEFAULT 8")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetRepsMax INTEGER NOT NULL DEFAULT 12")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetDurationSeconds INTEGER")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN hadPain INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN reachedFailure INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Migração explícita v4 -> v5 (Estação 5: Dieta e Tabela TACO offline):
         * - Cria tabelas foods, recipes, recipe_ingredients e meal_plan_entries.
         * Preserva 100% dos dados de treino, rotinas, calistenia e preferências.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `foods` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `externalId` TEXT,
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `servingDescription` TEXT NOT NULL,
                        `servingGrams` REAL NOT NULL,
                        `kcalPer100g` REAL NOT NULL,
                        `proteinPer100g` REAL NOT NULL,
                        `carbsPer100g` REAL NOT NULL,
                        `fatPer100g` REAL NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_foods_externalId` ON `foods` (`externalId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_foods_name` ON `foods` (`name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recipes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `servings` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recipe_ingredients` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `recipeId` INTEGER NOT NULL,
                        `foodId` INTEGER,
                        `foodNameSnapshot` TEXT NOT NULL,
                        `quantityGrams` REAL NOT NULL,
                        `kcalPer100gSnapshot` REAL NOT NULL,
                        `proteinPer100gSnapshot` REAL NOT NULL,
                        `carbsPer100gSnapshot` REAL NOT NULL,
                        `fatPer100gSnapshot` REAL NOT NULL,
                        FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`foodId`) REFERENCES `foods`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_ingredients_recipeId` ON `recipe_ingredients` (`recipeId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_ingredients_foodId` ON `recipe_ingredients` (`foodId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `meal_plan_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dayOfWeek` INTEGER NOT NULL,
                        `mealSlotName` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `foodId` INTEGER,
                        `recipeId` INTEGER,
                        `itemNameSnapshot` TEXT NOT NULL,
                        `isRecipe` INTEGER NOT NULL,
                        `quantityValue` REAL NOT NULL,
                        `unitLabel` TEXT NOT NULL,
                        `kcalTotal` REAL NOT NULL,
                        `proteinTotal` REAL NOT NULL,
                        `carbsTotal` REAL NOT NULL,
                        `fatTotal` REAL NOT NULL,
                        `isConsumed` INTEGER NOT NULL,
                        `consumedAt` INTEGER,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`foodId`) REFERENCES `foods`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plan_entries_dayOfWeek` ON `meal_plan_entries` (`dayOfWeek`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plan_entries_foodId` ON `meal_plan_entries` (`foodId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plan_entries_recipeId` ON `meal_plan_entries` (`recipeId`)")
            }
        }

        /**
         * Migração explícita v5 -> v6 (Estação 6: Corrida e passos):
         * - Cria tabelas run_sessions e run_plan_entries.
         * Preserva 100% dos dados de treino, calistenia, dieta e preferências.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `run_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `finishedAt` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `distanceMeters` REAL NOT NULL,
                        `avgPaceSecondsPerKm` INTEGER,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_run_sessions_startedAt` ON `run_sessions` (`startedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `run_plan_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dayOfWeek` INTEGER NOT NULL,
                        `runType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetDistanceKm` REAL,
                        `targetDurationMinutes` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `completedAt` INTEGER,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_run_plan_entries_dayOfWeek` ON `run_plan_entries` (`dayOfWeek`)")
            }
        }

        /**
         * Migração explícita v6 -> v7 (Estação 6B: Calendário e Semana de Deload):
         * - Cria tabelas calendar_events (com eventUid fixo/único) e deload_weeks.
         * Preserva 100% dos dados de treino, calistenia, dieta, corrida e preferências.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calendar_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `eventUid` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `startMinuteOfDay` INTEGER,
                        `durationMinutes` INTEGER NOT NULL,
                        `linkedRoutineId` INTEGER,
                        `linkedRunPlanId` INTEGER,
                        `recurrenceRule` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_calendar_events_eventUid` ON `calendar_events` (`eventUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_calendar_events_dateIso` ON `calendar_events` (`dateIso`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `deload_weeks` (
                        `weekStartIso` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `markedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`weekStartIso`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Migração explícita v7 -> v8 (Estação 7B: Dor e descanso):
         * - Cria tabela recovery_logs para histórico opcional de dor, sono e cansaço.
         * Preserva 100% dos dados existentes.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recovery_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER,
                        `recordedAt` INTEGER NOT NULL,
                        `painArea` TEXT NOT NULL,
                        `painIntensity` INTEGER NOT NULL,
                        `sleepQuality` INTEGER NOT NULL,
                        `fatigueLevel` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recovery_logs_recordedAt` ON `recovery_logs` (`recordedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recovery_logs_sessionId` ON `recovery_logs` (`sessionId`)")
            }
        }

        /**
         * Migração explícita v8 -> v9 (Estações 8 e 8B: Medidas corporais, biblioteca customizável e passos diários):
         * - Adiciona technicalNotes, isFavorite e tags em exercises
         * - Cria tabelas body_measurement_entries, custom_body_metrics, custom_body_metric_values e daily_steps
         * Preserva 100% dos dados existentes.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN technicalNotes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exercises ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE exercises ADD COLUMN tags TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `body_measurement_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `recordedAt` INTEGER NOT NULL,
                        `weightKg` REAL,
                        `bodyFatPercent` REAL,
                        `leanMassKg` REAL,
                        `neckCm` REAL,
                        `shouldersCm` REAL,
                        `chestCm` REAL,
                        `leftArmCm` REAL,
                        `rightArmCm` REAL,
                        `leftForearmCm` REAL,
                        `rightForearmCm` REAL,
                        `waistCm` REAL,
                        `abdomenCm` REAL,
                        `hipsCm` REAL,
                        `leftThighCm` REAL,
                        `rightThighCm` REAL,
                        `leftCalfCm` REAL,
                        `rightCalfCm` REAL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_measurement_entries_dateIso` ON `body_measurement_entries` (`dateIso`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_measurement_entries_recordedAt` ON `body_measurement_entries` (`recordedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_body_metrics` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `unit` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_body_metrics_name` ON `custom_body_metrics` (`name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_body_metric_values` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `metricId` INTEGER NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `recordedAt` INTEGER NOT NULL,
                        `value` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`metricId`) REFERENCES `custom_body_metrics`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_body_metric_values_metricId` ON `custom_body_metric_values` (`metricId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_body_metric_values_dateIso` ON `custom_body_metric_values` (`dateIso`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_steps` (
                        `dateIso` TEXT NOT NULL,
                        `steps` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`dateIso`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Migração explícita v9 -> v10 (Séries planejadas na rotina estilo Hevy):
         * - Cria tabela routine_sets vinculada a routine_exercises (ON DELETE CASCADE)
         * - Popula automaticamente as séries planejadas das rotinas já cadastradas
         *   a partir de targetSets / targetRepsMin / targetDurationSeconds.
         * Preserva 100% dos dados existentes.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `routine_sets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `routineExerciseId` INTEGER NOT NULL,
                        `setIndex` INTEGER NOT NULL,
                        `setType` TEXT NOT NULL,
                        `targetWeightKg` REAL,
                        `targetReps` INTEGER,
                        `targetDurationSeconds` INTEGER,
                        `targetAssistanceKg` REAL,
                        FOREIGN KEY(`routineExerciseId`) REFERENCES `routine_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_routine_sets_routineExerciseId` ON `routine_sets` (`routineExerciseId`)"
                )

                db.query(
                    "SELECT id, targetSets, targetRepsMin, targetDurationSeconds FROM routine_exercises"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val routineExId = cursor.getLong(0)
                        val setsCount = cursor.getInt(1).coerceIn(1, 20)
                        val repsMin = cursor.getInt(2).coerceIn(1, 100)
                        val durationSec = if (cursor.isNull(3)) null else cursor.getInt(3)
                        val targetReps = if (durationSec == null) repsMin else null

                        for (setIdx in 1..setsCount) {
                            db.execSQL(
                                """
                                INSERT INTO routine_sets (
                                    routineExerciseId, setIndex, setType,
                                    targetWeightKg, targetReps, targetDurationSeconds, targetAssistanceKg
                                ) VALUES (?, ?, 'NORMAL', NULL, ?, ?, NULL)
                                """.trimIndent(),
                                arrayOf<Any?>(routineExId, setIdx, targetReps, durationSec),
                            )
                        }
                    }
                }
            }
        }

        /**
         * Migração explícita v10 -> v11 (Ampliação do catálogo: Calistenia, Musculação, TAF e Natação):
         * - Garante os grupos musculares 'full_body' (Corpo inteiro) e 'cardio_aquatic' (Cardio / Aquático).
         * - O seeding idempotente de novos exercícios e tags ocorre em DatabaseSeeder sem duplicar nem perder dados.
         * Preserva 100% dos dados existentes.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "INSERT OR IGNORE INTO muscle_groups (id, namePt, nameEn) VALUES ('full_body', 'Corpo inteiro', 'full body')"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO muscle_groups (id, namePt, nameEn) VALUES ('cardio_aquatic', 'Cardio / Aquático', 'cardio / aquatic')"
                )
            }
        }

        /**
         * Migração explícita v11 -> v12 (Etapa R2: Treinos estruturados de Corrida e Natação):
         * - Cria tabelas structured_workouts, structured_workout_steps e structured_workout_laps
         *   com suporte a repetições, pace alvo, descanso fixo vs. send-off, piscina 25m/50m,
         *   SWOLF, estilo e equipamento/foco.
         * Preserva 100% dos dados existentes.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `structured_workouts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `modality` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `restMode` TEXT NOT NULL,
                        `poolLengthMeters` INTEGER,
                        `cssPaceSecondsPer100m` INTEGER,
                        `defaultPaceToleranceSeconds` INTEGER NOT NULL,
                        `isTemplate` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_structured_workouts_modality` ON `structured_workouts` (`modality`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_structured_workouts_updatedAt` ON `structured_workouts` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `structured_workout_steps` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `workoutId` INTEGER NOT NULL,
                        `stepOrder` INTEGER NOT NULL,
                        `phaseType` TEXT NOT NULL,
                        `repetitions` INTEGER NOT NULL,
                        `repeatGroupId` INTEGER,
                        `targetType` TEXT NOT NULL,
                        `targetDurationSeconds` INTEGER,
                        `targetDistanceMeters` INTEGER,
                        `restModeOverride` TEXT,
                        `sendOffSeconds` INTEGER,
                        `targetPaceSecondsPerUnit` INTEGER,
                        `targetPaceMinSecondsPerUnit` INTEGER,
                        `targetPaceMaxSecondsPerUnit` INTEGER,
                        `paceToleranceSeconds` INTEGER,
                        `swimStrokeStyle` TEXT,
                        `swimEquipmentFocus` TEXT,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`workoutId`) REFERENCES `structured_workouts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_structured_workout_steps_workoutId` ON `structured_workout_steps` (`workoutId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `structured_workout_laps` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `workoutId` INTEGER,
                        `runSessionId` INTEGER,
                        `sessionTimestamp` INTEGER NOT NULL,
                        `modality` TEXT NOT NULL,
                        `lapIndex` INTEGER NOT NULL,
                        `phaseType` TEXT NOT NULL,
                        `repetitionIndex` INTEGER NOT NULL,
                        `repetitionTotal` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `distanceMeters` REAL NOT NULL,
                        `paceSecondsPerUnit` INTEGER,
                        `targetPaceSecondsPerUnit` INTEGER,
                        `restMode` TEXT NOT NULL,
                        `sendOffSeconds` INTEGER,
                        `computedRestSeconds` INTEGER,
                        `sendOffOverrunSeconds` INTEGER NOT NULL,
                        `poolLengthMeters` INTEGER,
                        `strokeCount` INTEGER,
                        `swolfScore` INTEGER,
                        `swimStrokeStyle` TEXT,
                        `swimEquipmentFocus` TEXT,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`workoutId`) REFERENCES `structured_workouts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`runSessionId`) REFERENCES `run_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_structured_workout_laps_workoutId` ON `structured_workout_laps` (`workoutId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_structured_workout_laps_runSessionId` ON `structured_workout_laps` (`runSessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_structured_workout_laps_sessionTimestamp` ON `structured_workout_laps` (`sessionTimestamp`)")
            }
        }

        fun getInstance(context: Context): BiofitDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BiofitDatabase::class.java,
                    "biofit_health.db",
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
