package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "messages",
  foreignKeys = [
    ForeignKey(
      entity = ConversationEntity::class,
      parentColumns = ["id"],
      childColumns = ["conversationId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["conversationId"])],
)
data class MessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val conversationId: Long,
  val role: String,
  val content: String,
  val attachmentsJson: String = "[]",
  val citationsJson: String = "[]",
  val sourceSummaryLabel: String = "",
  val providerLabel: String = "",
  val isError: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
) {
  companion object {
    const val ROLE_USER = "user"
    const val ROLE_ASSISTANT = "assistant"
  }
}
