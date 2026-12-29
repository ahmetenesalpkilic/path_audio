package com.example.pathaudiotranscriber.auth

import android.content.Context
import com.example.pathaudiotranscriber.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Yalnızca kullanıcı açıkça seçtiğinde çağrılır: deşifre geçmişi, notlar ve medya dosyalarını siler.
 * Ayarlar, sözlükler ve API anahtarları cihazda kalır.
 */
object LocalDataCleaner {
    suspend fun deleteRecords(context: Context) = withContext(Dispatchers.IO) {
        val dao = AppDatabase.getDatabase(context).historyDao()
        dao.deleteAll()
        dao.getAllNotes().forEach { dao.deleteNote(it) }
        val notesCleared = context.getSharedPreferences("AppNotes", Context.MODE_PRIVATE).edit().clear().commit()
        val filesCleared = listOf("recordings", "videos", "note_images")
            .map { File(context.filesDir, it) }
            .filter { it.exists() }
            .map { it.deleteRecursively() }
            .all { it }
        if (!notesCleared || !filesCleared) throw IOException("Bazı yerel kayıtlar silinemedi")
    }
}
