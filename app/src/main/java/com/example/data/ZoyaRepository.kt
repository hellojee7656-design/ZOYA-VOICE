package com.example.data

import com.example.data.db.AppDatabase
import com.example.data.db.ChatMessageEntity
import com.example.data.db.IncomingMessageEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class DecryptedMemory(
    val id: Long,
    val category: String,
    val memoryKey: String,
    val value: String,
    val importance: Int,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long
)

class ZoyaRepository(private val database: AppDatabase) {

    val notes: Flow<List<NoteEntity>> = database.noteDao().observeNotes()
    val chatMessages: Flow<List<ChatMessageEntity>> = database.chatMessageDao().observeMessages()
    val incomingMessages: Flow<List<IncomingMessageEntity>> = database.incomingMessageDao().observeIncoming()

    val memories: Flow<List<DecryptedMemory>> = database.memoryDao().observeAll().map { list ->
        list.map { it.toDecrypted() }
    }

    suspend fun saveNote(
        title: String,
        content: String,
        fromVoice: Boolean = false
    ): Long {
        val cleanTitle = title.trim().ifEmpty {
            content.trim().take(32).ifEmpty { "Quick Note" }
        }
        return database.noteDao().insert(
            NoteEntity(
                title = cleanTitle,
                content = content.trim(),
                createdFromVoice = fromVoice,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateNote(note: NoteEntity) {
        database.noteDao().update(note.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun togglePinNote(note: NoteEntity) {
        database.noteDao().update(note.copy(isPinned = !note.isPinned))
    }

    suspend fun deleteNote(id: Long) {
        database.noteDao().deleteById(id)
    }

    // ---- Long-Term Encrypted Memory System ----

    suspend fun upsertMemory(
        category: String,
        key: String,
        value: String,
        importance: Int = 3,
        source: String = "user"
    ): Long {
        val normalizedKey = key.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_ ]"), "")
            .replace(Regex("\\s+"), "_")
            .ifBlank { "fact_${value.trim().take(20).lowercase(Locale.ROOT).hashCode()}" }

        val cleanCategory = category.trim().ifBlank { "Personal" }
        val cleanValue = value.trim()
        if (cleanValue.isEmpty()) return 0L

        val existing = database.memoryDao().findByKey(normalizedKey)
        val now = System.currentTimeMillis()
        val tokens = buildSearchTokens(cleanCategory, key, cleanValue)
        val encrypted = DataEncryptionHelper.encrypt(cleanValue)

        val entity = if (existing != null) {
            existing.copy(
                category = cleanCategory,
                encryptedValue = encrypted,
                searchTokens = tokens,
                importance = maxOf(existing.importance, importance.coerceIn(1, 5)),
                source = source,
                updatedAt = now
            )
        } else {
            MemoryEntity(
                category = cleanCategory,
                memoryKey = normalizedKey,
                encryptedValue = encrypted,
                searchTokens = tokens,
                importance = importance.coerceIn(1, 5),
                source = source,
                createdAt = now,
                updatedAt = now
            )
        }
        return database.memoryDao().upsert(entity)
    }

    suspend fun updateMemoryById(id: Long, category: String, key: String, value: String, importance: Int) {
        val existingList = database.memoryDao().getAllSnapshot()
        val existing = existingList.firstOrNull { it.id == id } ?: return
        val normalizedKey = key.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_ ]"), "")
            .replace(Regex("\\s+"), "_")
            .ifBlank { existing.memoryKey }
        val cleanValue = value.trim()
        if (cleanValue.isEmpty()) return

        database.memoryDao().update(
            existing.copy(
                category = category.trim().ifBlank { existing.category },
                memoryKey = normalizedKey,
                encryptedValue = DataEncryptionHelper.encrypt(cleanValue),
                searchTokens = buildSearchTokens(category, key, cleanValue),
                importance = importance.coerceIn(1, 5),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(id: Long) {
        database.memoryDao().deleteById(id)
    }

    suspend fun clearAllMemories() {
        database.memoryDao().clearAll()
    }

    /**
     * Retrieves top relevant long-term memories using token overlap + importance + recency scoring.
     * Independent of Gemini's short chat context window.
     */
    suspend fun retrieveRelevantMemories(query: String, limit: Int = 8): List<DecryptedMemory> {
        val all = database.memoryDao().getAllSnapshot()
        if (all.isEmpty()) return emptyList()

        val queryWords = query.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .toSet()

        return all.map { entity ->
            val tokenHits = if (queryWords.isEmpty()) 0 else queryWords.count { w ->
                entity.searchTokens.contains(w) || entity.memoryKey.contains(w)
            }
            val score = (tokenHits * 10.0) + (entity.importance * 1.5) + (entity.updatedAt / 1e13)
            entity to score
        }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first.toDecrypted() }
    }

    suspend fun exportMemoriesJson(): String {
        val items = database.memoryDao().getAllSnapshot().map { it.toDecrypted() }
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("category", m.category)
                    put("memoryKey", m.memoryKey)
                    put("value", m.value)
                    put("importance", m.importance)
                    put("source", m.source)
                    put("createdAt", m.createdAt)
                }
            )
        }
        return JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("memories", arr)
        }.toString(2)
    }

    suspend fun importMemoriesJson(rawJson: String): Int {
        return try {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("memories") ?: return 0
            var imported = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val value = obj.optString("value").trim()
                if (value.isNotEmpty()) {
                    upsertMemory(
                        category = obj.optString("category", "Personal"),
                        key = obj.optString("memoryKey", "imported_$i"),
                        value = value,
                        importance = obj.optInt("importance", 3),
                        source = obj.optString("source", "backup")
                    )
                    imported++
                }
            }
            imported
        } catch (_: Exception) {
            0
        }
    }

    // ---- Chat & Incoming ----

    suspend fun addChatMessage(
        isUser: Boolean,
        text: String,
        moodId: String,
        actionBadge: String = "",
        source: String = "local"
    ) {
        database.chatMessageDao().insert(
            ChatMessageEntity(
                isUser = isUser,
                text = text.trim(),
                moodId = moodId,
                actionBadge = actionBadge,
                source = source
            )
        )
    }

    suspend fun getRecentChatHistory(limit: Int = 10): List<ChatMessageEntity> {
        return database.chatMessageDao().getRecentMessages(limit).reversed()
    }

    suspend fun clearChatHistory() {
        database.chatMessageDao().clearAll()
    }

    suspend fun recordIncomingMessage(item: IncomingMessageEntity): Long {
        return database.incomingMessageDao().insert(item)
    }

    suspend fun getLatestIncomingMessage(): IncomingMessageEntity? {
        return database.incomingMessageDao().getLatest()
    }

    suspend fun findLatestIncomingBySender(senderQuery: String): IncomingMessageEntity? {
        return database.incomingMessageDao().findLatestBySender(senderQuery.trim())
    }

    suspend fun markIncomingReplied(id: Long) {
        database.incomingMessageDao().markReplied(id)
    }

    suspend fun clearIncomingMessages() {
        database.incomingMessageDao().clearAll()
    }

    private fun buildSearchTokens(category: String, key: String, value: String): String {
        return "$category $key $value"
            .lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .distinct()
            .joinToString(" ")
    }

    private fun MemoryEntity.toDecrypted() = DecryptedMemory(
        id = id,
        category = category,
        memoryKey = memoryKey,
        value = DataEncryptionHelper.decrypt(encryptedValue),
        importance = importance,
        source = source,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
