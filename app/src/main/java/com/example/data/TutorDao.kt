package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TutorDao {

    // --- User Goal ---
    @Query("SELECT * FROM user_goals WHERE id = 1 LIMIT 1")
    fun getGoal(): Flow<UserGoal?>

    @Query("SELECT * FROM user_goals WHERE id = 1 LIMIT 1")
    suspend fun getGoalSync(): UserGoal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: UserGoal)

    // --- Sessions ---
    @Query("SELECT * FROM sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<Session>>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): Session?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: Session): Long

    @Update
    suspend fun updateSession(session: Session)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    @Query("SELECT * FROM sessions ORDER BY timestamp DESC LIMIT 10")
    suspend fun getRecentSessionsSync(): List<Session>

    // --- Chat Messages ---
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesForSession(sessionId: Long): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getMessagesForSessionSync(sessionId: Long): List<ChatMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage): Long

    // --- Vocabulary ---
    @Query("SELECT * FROM vocabulary ORDER BY dateAdded DESC")
    fun getAllVocabulary(): Flow<List<Vocabulary>>

    @Query("SELECT * FROM vocabulary WHERE language = :language ORDER BY dateAdded DESC")
    fun getVocabularyForLanguage(language: String): Flow<List<Vocabulary>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVocabulary(vocab: Vocabulary): Long

    @Update
    suspend fun updateVocabulary(vocab: Vocabulary)

    @Query("DELETE FROM vocabulary WHERE id = :id")
    suspend fun deleteVocabularyById(id: Long)

    @Query("SELECT * FROM vocabulary ORDER BY dateAdded DESC LIMIT 10")
    suspend fun getRecentVocabularySync(): List<Vocabulary>

    // --- Mistakes ---
    @Query("SELECT * FROM mistakes ORDER BY timestamp DESC")
    fun getAllMistakes(): Flow<List<Mistake>>

    @Query("SELECT * FROM mistakes ORDER BY timestamp DESC LIMIT 10")
    suspend fun getRecentMistakesSync(): List<Mistake>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMistake(mistake: Mistake): Long

    @Update
    suspend fun updateMistake(mistake: Mistake)

    @Query("DELETE FROM mistakes WHERE id = :id")
    suspend fun deleteMistakeById(id: Long)

    // --- Mnemonics ---
    @Query("SELECT * FROM mnemonics ORDER BY timestamp DESC")
    fun getAllMnemonics(): Flow<List<Mnemonic>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMnemonic(mnemonic: Mnemonic): Long

    @Query("DELETE FROM mnemonics WHERE id = :id")
    suspend fun deleteMnemonicById(id: Long)

    // --- Stories ---
    @Query("SELECT * FROM stories ORDER BY timestamp DESC")
    fun getAllStories(): Flow<List<Story>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStory(story: Story): Long

    @Query("DELETE FROM stories WHERE id = :id")
    suspend fun deleteStoryById(id: Long)
}
