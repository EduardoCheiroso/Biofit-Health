package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_events ORDER BY dateIso ASC, COALESCE(startMinuteOfDay, 1440) ASC, id ASC")
    fun observeAllEvents(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE id = :id LIMIT 1")
    suspend fun getEventById(id: Long): CalendarEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: CalendarEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<CalendarEventEntity>)

    @Update
    suspend fun updateEvent(event: CalendarEventEntity)

    @Query("UPDATE calendar_events SET isCompleted = :isCompleted, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateEventCompleted(id: Long, isCompleted: Boolean, updatedAt: Long)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM deload_weeks ORDER BY weekStartIso DESC")
    fun observeAllDeloadWeeks(): Flow<List<DeloadWeekEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeloadWeek(week: DeloadWeekEntity)

    @Query("DELETE FROM deload_weeks WHERE weekStartIso = :weekStartIso")
    suspend fun deleteDeloadWeek(weekStartIso: String)
}
