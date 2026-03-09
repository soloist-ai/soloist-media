package com.soloist.media.config.properties

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.media")
data class MediaProperties(
	val maxFileSize: Long = 20_971_520L,
	val allowedContentTypes: List<String> = listOf(
		"image/jpeg",
		"image/png",
		"image/gif",
		"image/webp",
		"video/mp4",
		"audio/mpeg",
		"application/pdf"
	),
	val imageContentTypes: List<String> = listOf(
		"image/jpeg",
		"image/png",
		"image/gif",
		"image/webp"
	),
	val webpQuality: Float = 0.85f,
	val resizePresets: Map<String, Int> = mapOf(
		"small" to 150,
		"medium" to 400,
		"large" to 800
	)
)
