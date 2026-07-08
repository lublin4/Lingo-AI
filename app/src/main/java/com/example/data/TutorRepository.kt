package com.example.data

import kotlinx.coroutines.flow.Flow

class TutorRepository(private val tutorDao: TutorDao) {

    val goal: Flow<UserGoal?> = tutorDao.getGoal()

    val allSessions: Flow<List<Session>> = tutorDao.getAllSessions()

    val allVocabulary: Flow<List<Vocabulary>> = tutorDao.getAllVocabulary()

    val allMistakes: Flow<List<Mistake>> = tutorDao.getAllMistakes()

    suspend fun getGoalSync(): UserGoal? = tutorDao.getGoalSync()

    suspend fun insertGoal(goal: UserGoal) = tutorDao.insertGoal(goal)

    suspend fun getSessionById(id: Long): Session? = tutorDao.getSessionById(id)

    suspend fun insertSession(session: Session): Long = tutorDao.insertSession(session)

    suspend fun updateSession(session: Session) = tutorDao.updateSession(session)

    suspend fun deleteSessionById(id: Long) = tutorDao.deleteSessionById(id)

    fun getMessagesForSession(sessionId: Long): Flow<List<ChatMessage>> =
        tutorDao.getMessagesForSession(sessionId)

    suspend fun getMessagesForSessionSync(sessionId: Long): List<ChatMessage> =
        tutorDao.getMessagesForSessionSync(sessionId)

    suspend fun insertMessage(message: ChatMessage): Long = tutorDao.insertMessage(message)

    suspend fun getRecentSessionsSync(): List<Session> = tutorDao.getRecentSessionsSync()

    fun getVocabularyForLanguage(language: String): Flow<List<Vocabulary>> =
        tutorDao.getVocabularyForLanguage(language)

    suspend fun getRecentVocabularySync(): List<Vocabulary> = tutorDao.getRecentVocabularySync()

    suspend fun insertVocabulary(vocab: Vocabulary): Long = tutorDao.insertVocabulary(vocab)

    suspend fun updateVocabulary(vocab: Vocabulary) = tutorDao.updateVocabulary(vocab)

    suspend fun deleteVocabularyById(id: Long) = tutorDao.deleteVocabularyById(id)

    suspend fun getRecentMistakesSync(): List<Mistake> = tutorDao.getRecentMistakesSync()

    suspend fun insertMistake(mistake: Mistake): Long = tutorDao.insertMistake(mistake)

    suspend fun updateMistake(mistake: Mistake) = tutorDao.updateMistake(mistake)

    suspend fun deleteMistakeById(id: Long) = tutorDao.deleteMistakeById(id)

    // --- Mnemonics ---
    val allMnemonics: Flow<List<Mnemonic>> = tutorDao.getAllMnemonics()

    suspend fun insertMnemonic(mnemonic: Mnemonic): Long = tutorDao.insertMnemonic(mnemonic)

    suspend fun deleteMnemonicById(id: Long) = tutorDao.deleteMnemonicById(id)

    // --- Stories ---
    val allStories: Flow<List<Story>> = tutorDao.getAllStories()

    suspend fun insertStory(story: Story): Long = tutorDao.insertStory(story)

    suspend fun deleteStoryById(id: Long) = tutorDao.deleteStoryById(id)
}
