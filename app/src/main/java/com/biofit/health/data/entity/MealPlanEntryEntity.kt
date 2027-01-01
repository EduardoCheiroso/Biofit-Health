package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "meal_plan_entries",
    foreignKeys = [
        ForeignKey(
            entity = FoodEntity::class,
            parentColumns = ["id"],
            childColumns = ["foodId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["dayOfWeek"]),
        Index(value = ["foodId"]),
        Index(value = ["recipeId"]),
    ],
)
data class MealPlanEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOfWeek: Int, // 1 = Segunda .. 7 = Domingo
    val mealSlotName: String,
    val position: Int = 0,
    val foodId: Long? = null,
    val recipeId: Long? = null,
    val itemNameSnapshot: String,
    val isRecipe: Boolean = false,
    val quantityValue: Double,
    val unitLabel: String,
    val kcalTotal: Double,
    val proteinTotal: Double,
    val carbsTotal: Double,
    val fatTotal: Double,
    val isConsumed: Boolean = false,
    val consumedAt: Long? = null,
    val notes: String = "",
)
