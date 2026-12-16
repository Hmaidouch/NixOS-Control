package com.example.myapplication.model

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionDao {
    @Query("SELECT * FROM custom_actions ORDER BY sortOrder ASC, id ASC")
    fun getAllActions(): Flow<List<CustomAction>>

    @Query("SELECT * FROM custom_actions ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllActionsList(): List<CustomAction>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAction(action: CustomAction)

    @Update
    suspend fun updateActions(actions: List<CustomAction>)

    @Delete
    suspend fun deleteAction(action: CustomAction)

    @Query("SELECT COUNT(*) FROM custom_actions")
    suspend fun getCount(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM custom_actions")
    suspend fun getMaxSortOrder(): Int
}
