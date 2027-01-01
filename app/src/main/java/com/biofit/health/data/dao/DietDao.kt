package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.RecipeEntity
import com.biofit.health.data.entity.RecipeIngredientEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DietDao {
    // --- Alimentos ---

    @Query("SELECT COUNT(*) FROM foods")
    suspend fun countFoods(): Int

    @Query("SELECT * FROM foods WHERE isArchived = 0 ORDER BY isCustom DESC, name ASC")
    fun observeActiveFoods(): Flow<List<FoodEntity>>

    @Query("SELECT * FROM foods WHERE id = :id LIMIT 1")
    suspend fun getFoodById(id: Long): FoodEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFoods(foods: List<FoodEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFood(food: FoodEntity): Long

    @Update
    suspend fun updateFood(food: FoodEntity)

    @Query("UPDATE foods SET isArchived = 1 WHERE id = :id")
    suspend fun archiveFood(id: Long)

    @Query("DELETE FROM foods WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomFood(id: Long)

    // --- Receitas ---

    @Query("SELECT * FROM recipes ORDER BY updatedAt DESC, name ASC")
    fun observeRecipes(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipes WHERE id = :id LIMIT 1")
    suspend fun getRecipeById(id: Long): RecipeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Update
    suspend fun updateRecipe(recipe: RecipeEntity)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteRecipe(id: Long)

    @Query("SELECT * FROM recipe_ingredients ORDER BY id ASC")
    fun observeAllRecipeIngredients(): Flow<List<RecipeIngredientEntity>>

    @Query("SELECT * FROM recipe_ingredients WHERE recipeId = :recipeId ORDER BY id ASC")
    suspend fun getIngredientsForRecipe(recipeId: Long): List<RecipeIngredientEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipeIngredients(ingredients: List<RecipeIngredientEntity>)

    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredientsForRecipe(recipeId: Long)

    // --- Planner semanal de refeições ---

    @Query("SELECT * FROM meal_plan_entries ORDER BY dayOfWeek ASC, position ASC, id ASC")
    fun observeAllMealPlanEntries(): Flow<List<MealPlanEntryEntity>>

    @Query("SELECT * FROM meal_plan_entries WHERE dayOfWeek = :dayOfWeek ORDER BY position ASC, id ASC")
    fun observeEntriesForDay(dayOfWeek: Int): Flow<List<MealPlanEntryEntity>>

    @Query("SELECT * FROM meal_plan_entries WHERE dayOfWeek = :dayOfWeek ORDER BY position ASC, id ASC")
    suspend fun getEntriesForDayOnce(dayOfWeek: Int): List<MealPlanEntryEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM meal_plan_entries WHERE dayOfWeek = :dayOfWeek")
    suspend fun nextPositionForDay(dayOfWeek: Int): Int

    @Query("SELECT * FROM meal_plan_entries WHERE id = :id LIMIT 1")
    suspend fun getMealPlanEntryById(id: Long): MealPlanEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealPlanEntry(entry: MealPlanEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealPlanEntries(entries: List<MealPlanEntryEntity>)

    @Update
    suspend fun updateMealPlanEntry(entry: MealPlanEntryEntity)

    @Query("UPDATE meal_plan_entries SET isConsumed = :consumed, consumedAt = :consumedAt WHERE id = :id")
    suspend fun updateEntryConsumed(id: Long, consumed: Boolean, consumedAt: Long?)

    @Query("DELETE FROM meal_plan_entries WHERE id = :id")
    suspend fun deleteMealPlanEntry(id: Long)

    @Query("DELETE FROM meal_plan_entries WHERE dayOfWeek = :dayOfWeek")
    suspend fun deleteEntriesForDay(dayOfWeek: Int)
}
