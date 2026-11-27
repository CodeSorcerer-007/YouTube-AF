package com.af.youtube.adblock.model

import java.util.Locale

enum class ResourceType {
    MAIN_FRAME,
    SUB_FRAME,
    STYLESHEET,
    SCRIPT,
    IMAGE,
    FONT,
    OBJECT,
    XMLHTTPREQUEST,
    PING,
    MEDIA,
    OTHER;

    companion object {
        fun fromAbpOption(option: String): ResourceType? {
            return when (option.lowercase(Locale.ROOT).trim()) {
                "script" -> SCRIPT
                "image" -> IMAGE
                "stylesheet", "css" -> STYLESHEET
                "xmlhttprequest", "xhr" -> XMLHTTPREQUEST
                "subdocument", "frame" -> SUB_FRAME
                "document" -> MAIN_FRAME
                "font" -> FONT
                "media" -> MEDIA
                "object" -> OBJECT
                "ping" -> PING
                "other" -> OTHER
                else -> null
            }
        }

        fun inferFromUrlAndHeaders(
            url: String,
            headers: Map<String, String>?,
            isForMainFrame: Boolean
        ): ResourceType {
            if (isForMainFrame) return MAIN_FRAME

            val acceptHeader = headers?.entries
                ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
                ?.value?.lowercase(Locale.ROOT) ?: ""

            val secFetchDest = headers?.entries
                ?.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }
                ?.value?.lowercase(Locale.ROOT) ?: ""

            when (secFetchDest) {
                "script" -> return SCRIPT
                "image" -> return IMAGE
                "style" -> return STYLESHEET
                "font" -> return FONT
                "empty" -> return XMLHTTPREQUEST
                "video", "audio" -> return MEDIA
                "iframe", "frame" -> return SUB_FRAME
            }

            val cleanUrl = url.substringBefore('?').lowercase(Locale.ROOT)
            return when {
                cleanUrl.endsWith(".js") -> SCRIPT
                cleanUrl.endsWith(".css") -> STYLESHEET
                cleanUrl.endsWith(".png") || cleanUrl.endsWith(".jpg") || cleanUrl.endsWith(".jpeg") ||
                        cleanUrl.endsWith(".webp") || cleanUrl.endsWith(".gif") || cleanUrl.endsWith(".svg") -> IMAGE
                cleanUrl.endsWith(".mp4") || cleanUrl.endsWith(".webm") || cleanUrl.endsWith(".m4s") ||
                        cleanUrl.endsWith(".ts") || cleanUrl.contains("videoplayback") -> MEDIA
                cleanUrl.endsWith(".woff") || cleanUrl.endsWith(".woff2") || cleanUrl.endsWith(".ttf") -> FONT
                acceptHeader.contains("application/json") || acceptHeader.contains("text/json") -> XMLHTTPREQUEST
                acceptHeader.contains("image/") -> IMAGE
                acceptHeader.contains("text/css") -> STYLESHEET
                acceptHeader.contains("javascript") -> SCRIPT
                else -> OTHER
            }
        }
    }
}
