package com.example.pathaudiotranscriber

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "history_table")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val date: Long,
    val fileName: String,
    val segmentsJson: String, // We store segments as JSON string
    val audioFilePath: String? = null,
    val knowledgeArchiveJson: String? = null
)

@Entity(tableName = "notes_table")
data class NoteEntity(
    @PrimaryKey val id: String,
    val date: Long,
    val systemOrOrgan: String,
    val findings: String,
    val diagnosis: String
)

class HistoryTypeConverters {
    @TypeConverter
    fun fromSegmentsList(segments: List<TranscriptionSegment>): String {
        return Json.encodeToString(segments)
    }

    @TypeConverter
    fun toSegmentsList(segmentsJson: String): List<TranscriptionSegment> {
        return Json.decodeFromString(segmentsJson)
    }
}
