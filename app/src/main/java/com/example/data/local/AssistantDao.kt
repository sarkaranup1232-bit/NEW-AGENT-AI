package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AssistantDao {

  @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
  fun observeConversations(): Flow<List<ConversationEntity>>

  @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
  suspend fun getConversationById(conversationId: Long): ConversationEntity?

  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
  fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
  suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity>

  @Insert
  suspend fun insertConversation(conversation: ConversationEntity): Long

  @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt, modelName = :modelName WHERE id = :id")
  suspend fun updateConversationMeta(id: Long, title: String, updatedAt: Long, modelName: String)

  @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
  suspend fun touchConversation(id: Long, updatedAt: Long)

  @Query("DELETE FROM conversations WHERE id = :id")
  suspend fun deleteConversation(id: Long)

  @Insert
  suspend fun insertMessage(message: MessageEntity): Long

  @Query(
    """
    UPDATE messages
    SET content = :content,
        citationsJson = :citationsJson,
        sourceSummaryLabel = :sourceSummaryLabel,
        providerLabel = :providerLabel,
        isError = :isError
    WHERE id = :messageId
    """,
  )
  suspend fun updateMessageResponse(
    messageId: Long,
    content: String,
    citationsJson: String,
    sourceSummaryLabel: String,
    providerLabel: String,
    isError: Boolean,
  )

  @Query("DELETE FROM messages WHERE id = :messageId")
  suspend fun deleteMessage(messageId: Long)
}
