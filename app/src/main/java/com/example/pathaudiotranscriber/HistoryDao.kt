package com.example.pathaudiotranscriber

import androidx.room.*

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_table ORDER BY date DESC")
    suspend fun getAllHistory(): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: HistoryEntity)

    @Delete
    suspend fun deleteHistory(history: HistoryEntity)
    
    @Query("DELETE FROM history_table")
    suspend fun deleteAll()

    // Notes
    @Query("SELECT * FROM notes_table ORDER BY date DESC")
    suspend fun getAllNotes(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)
}
