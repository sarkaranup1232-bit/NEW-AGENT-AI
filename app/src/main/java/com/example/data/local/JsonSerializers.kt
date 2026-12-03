package com.example.data.local

import com.example.data.model.AttachmentItem
import com.example.data.model.SourceOriginType
import com.example.data.model.WebCitation
import org.json.JSONArray
import org.json.JSONObject

object JsonSerializers {

  fun encodeCitations(citations: List<WebCitation>): String {
    val array = JSONArray()
    citations.forEach { item ->
      val obj = JSONObject().apply {
        put("title", item.title)
        put("url", item.url)
        put("domain", item.domain)
        put("snippet", item.snippet)
        put("thumbnailUrl", item.thumbnailUrl ?: JSONObject.NULL)
        put("faviconUrl", item.faviconUrl ?: JSONObject.NULL)
        put("sourceType", item.sourceType.name)
        put("extraMeta", item.extraMeta ?: JSONObject.NULL)
      }
      array.put(obj)
    }
    return array.toString()
  }

  fun decodeCitations(rawJson: String): List<WebCitation> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(rawJson)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          val sourceName = obj.optString("sourceType", SourceOriginType.WEB.name)
          val sourceType = runCatching { SourceOriginType.valueOf(sourceName) }.getOrDefault(SourceOriginType.WEB)
          add(
            WebCitation(
              title = obj.optString("title"),
              url = obj.optString("url"),
              domain = obj.optString("domain"),
              snippet = obj.optString("snippet"),
              thumbnailUrl = obj.optStringOrNull("thumbnailUrl"),
              faviconUrl = obj.optStringOrNull("faviconUrl"),
              sourceType = sourceType,
              extraMeta = obj.optStringOrNull("extraMeta"),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  fun encodeAttachments(attachments: List<AttachmentItem>): String {
    val array = JSONArray()
    attachments.forEach { item ->
      val obj = JSONObject().apply {
        put("id", item.id)
        put("displayName", item.displayName)
        put("mimeType", item.mimeType)
        put("localFilePath", item.localFilePath)
        put("isImage", item.isImage)
        put("sizeBytes", item.sizeBytes)
      }
      array.put(obj)
    }
    return array.toString()
  }

  fun decodeAttachments(rawJson: String): List<AttachmentItem> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(rawJson)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          add(
            AttachmentItem(
              id = obj.optString("id"),
              displayName = obj.optString("displayName"),
              mimeType = obj.optString("mimeType"),
              localFilePath = obj.optString("localFilePath"),
              isImage = obj.optBoolean("isImage", false),
              sizeBytes = obj.optLong("sizeBytes", 0L),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = optString(key)
    return value.ifBlank { null }
  }
}
