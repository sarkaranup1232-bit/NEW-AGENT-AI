package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ConversationEntity
import com.example.data.local.JsonSerializers
import com.example.data.local.MessageEntity
import com.example.data.local.MousomiDatabase
import com.example.data.model.AiProvider
import com.example.data.model.AttachmentItem
import com.example.data.model.SourceOriginType
import com.example.data.model.WebCitation
import com.example.data.preferences.ApiConfigStore
import com.example.data.preferences.ApiKeyVault
import com.example.data.remote.ChatTurnInput
import com.example.data.remote.GeminiApiClient
import com.example.data.remote.GroqApiClient
import com.example.data.remote.WebSearchRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DataLayerAndSearchTest {

  private lateinit var app: Application
  private lateinit var server: MockWebServer
  private lateinit var db: MousomiDatabase

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    server = MockWebServer()
    server.start()
    db =
      Room.inMemoryDatabaseBuilder(app, MousomiDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    db.close()
    server.shutdown()
  }

  @Test
  fun roomDatabase_insertsConversationsMessagesAndCascadesDeletes() = runBlocking {
    val dao = db.assistantDao()
    val convId =
      dao.insertConversation(
        ConversationEntity(title = "Bird Migration", modelName = "GEMINI_FLASH"),
      )

    val citations =
      listOf(
        WebCitation(
          title = "Bird Migration Basics",
          url = "https://en.wikipedia.org/wiki/Bird_migration",
          domain = "en.wikipedia.org",
          snippet = "Seasonal movement of birds.",
          sourceType = SourceOriginType.WIKIPEDIA,
        ),
      )
    val attachments =
      listOf(
        AttachmentItem(
          id = "att-1",
          displayName = "plant.jpg",
          mimeType = "image/jpeg",
          localFilePath = "/tmp/plant.jpg",
          isImage = true,
          sizeBytes = 1024L,
        ),
      )

    dao.insertMessage(
      MessageEntity(
        conversationId = convId,
        role = MessageEntity.ROLE_USER,
        content = "How do birds navigate?",
        attachmentsJson = JsonSerializers.encodeAttachments(attachments),
      ),
    )
    dao.insertMessage(
      MessageEntity(
        conversationId = convId,
        role = MessageEntity.ROLE_ASSISTANT,
        content = "They use magnetoreception, stars, and landmarks.",
        citationsJson = JsonSerializers.encodeCitations(citations),
        sourceSummaryLabel = "Google Search • 1 site",
        providerLabel = "Gemini Flash",
      ),
    )

    val loaded = dao.getMessagesOnce(convId)
    assertEquals(2, loaded.size)
    assertEquals("plant.jpg", JsonSerializers.decodeAttachments(loaded[0].attachmentsJson).first().displayName)
    assertEquals("Bird Migration Basics", JsonSerializers.decodeCitations(loaded[1].citationsJson).first().title)

    dao.deleteConversation(convId)
    assertTrue(dao.observeConversations().first().isEmpty())
    assertTrue(dao.getMessagesOnce(convId).isEmpty())
  }

  @Test
  fun apiKeyVault_andConfigStore_saveMaskAndClearKeys() {
    val vault = ApiKeyVault(app)
    vault.saveSecret(ApiKeyVault.KEY_GROQ, "gsk_example_secret_token_9988")
    assertEquals("gsk_example_secret_token_9988", vault.readSecret(ApiKeyVault.KEY_GROQ))

    val config = ApiConfigStore(app)
    config.saveGroqKey("gsk_example_secret_token_9988")
    assertTrue(config.snapshot.value.hasGroqKey)
    assertEquals("gsk_••••••••9988", config.snapshot.value.maskedGroqKey)

    config.saveGroqKey("")
    assertFalse(config.snapshot.value.hasGroqKey)
    assertEquals("Not configured", config.snapshot.value.maskedGroqKey)
  }

  @Test
  fun geminiApiClient_testConnectionAndStreamingGroundingChunks_parseCorrectly() = runBlocking {
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody("""{"models":[{"name":"models/gemini-2.5-flash"},{"name":"models/gemini-2.5-pro"}]}"""),
    )
    server.enqueue(
      MockResponse()
        .setResponseCode(401)
        .setBody("""{"error":{"message":"API key not valid."}}"""),
    )

    val ssePayload =
      """
      data: {"candidates":[{"content":{"parts":[{"text":"Hello "}]}}]}

      data: {"candidates":[{"content":{"parts":[{"text":"world!"}]},"groundingMetadata":{"groundingChunks":[{"web":{"uri":"https://en.wikipedia.org/wiki/Moon","title":"Moon - Wikipedia"}}]}}]}

      """.trimIndent()
    server.enqueue(MockResponse().setResponseCode(200).setBody(ssePayload))

    val client = GeminiApiClient(baseUrl = server.url("/").toString())

    val ok = client.testConnection("AIzaTest123")
    assertTrue(ok.success)
    assertEquals(AiProvider.GEMINI, ok.provider)
    assertEquals(2, ok.availableModelsCount)

    val fail = client.testConnection("bad_key")
    assertFalse(fail.success)
    assertTrue(fail.statusText.contains("401"))

    val collectedText = StringBuilder()
    var lastCitations: List<WebCitation> = emptyList()
    var grounded = false

    client
      .streamChat(
        apiKey = "AIzaTest123",
        modelId = "gemini-2.5-flash",
        turns = listOf(ChatTurnInput("user", "Tell me about the moon")),
        systemPrompt = "Be brief.",
        enableGoogleSearch = true,
      )
      .collect { chunk ->
        collectedText.append(chunk.textDelta)
        if (chunk.citations.isNotEmpty()) lastCitations = chunk.citations
        if (chunk.usedGoogleGrounding) grounded = true
      }

    assertEquals("Hello world!", collectedText.toString())
    assertTrue(grounded)
    assertEquals(1, lastCitations.size)
    assertEquals("en.wikipedia.org", lastCitations[0].domain)
    assertEquals(SourceOriginType.GOOGLE_SEARCH, lastCitations[0].sourceType)
  }

  @Test
  fun groqApiClient_testConnectionAndSseStreaming_parseCorrectly() = runBlocking {
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody("""{"data":[{"id":"llama-3.3-70b-versatile"},{"id":"meta-llama/llama-4-scout-17b-16e-instruct"}]}"""),
    )
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setBody(
          """
          data: {"choices":[{"delta":{"content":"Fast "}}]}

          data: {"choices":[{"delta":{"content":"Groq reply"}}]}

          data: [DONE]
          """.trimIndent(),
        ),
    )

    val client = GroqApiClient(baseUrl = server.url("/").toString())
    val testRes = client.testConnection("gsk_valid_key")
    assertTrue(testRes.success)
    assertEquals(2, testRes.availableModelsCount)

    val sb = StringBuilder()
    client
      .streamChat(
        apiKey = "gsk_valid_key",
        modelId = "llama-3.3-70b-versatile",
        turns = listOf(ChatTurnInput("user", "Hi")),
        systemPrompt = "",
      )
      .collect { sb.append(it.textDelta) }

    assertEquals("Fast Groq reply", sb.toString())
  }

  @Test
  fun webSearchParsers_extractOnlyRealParsedItemsAndZeroFabricatedFallback() {
    assertTrue(WebSearchRepository.parseWikipediaResponse("").isEmpty())
    assertTrue(WebSearchRepository.parseDuckDuckGoResponse("{}").isEmpty())
    assertTrue(WebSearchRepository.parseYouTubeSearchHtml("<html>no videos</html>").isEmpty())
    assertTrue(WebSearchRepository.parsePlayStoreHtml("<html>no apps</html>").isEmpty())

    val wikiJson =
      """
      {
        "query": {
          "pages": {
            "123": {
              "index": 1,
              "title": "Monstera deliciosa",
              "fullurl": "https://en.wikipedia.org/wiki/Monstera_deliciosa",
              "extract": "A species of flowering plant native to tropical forests.",
              "thumbnail": {"source": "https://upload.wikimedia.org/thumb.jpg"}
            }
          }
        }
      }
      """.trimIndent()
    val wiki = WebSearchRepository.parseWikipediaResponse(wikiJson)
    assertEquals(1, wiki.size)
    assertEquals("Monstera deliciosa", wiki[0].title)
    assertEquals("https://upload.wikimedia.org/thumb.jpg", wiki[0].thumbnailUrl)
    assertEquals(SourceOriginType.WIKIPEDIA, wiki[0].sourceType)

    val ytHtml =
      """{"videoRenderer":{"videoId":"dQw4w9WgXcQ","title":{"runs":[{"text":"Sample Science Talk"}]}}}"""
    val yt = WebSearchRepository.parseYouTubeSearchHtml(ytHtml)
    assertEquals(1, yt.size)
    assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", yt[0].url)
    assertEquals(SourceOriginType.YOUTUBE, yt[0].sourceType)

    val playHtml = """<a href="/store/apps/details?id=org.wikipedia">Wikipedia</a>"""
    val play = WebSearchRepository.parsePlayStoreHtml(playHtml)
    assertEquals(1, play.size)
    assertEquals("https://play.google.com/store/apps/details?id=org.wikipedia", play[0].url)
    assertEquals(SourceOriginType.PLAY_STORE, play[0].sourceType)
  }
}
