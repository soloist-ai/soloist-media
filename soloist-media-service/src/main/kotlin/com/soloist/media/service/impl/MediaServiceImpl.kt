package com.soloist.media.service.impl

import com.soloist.media.config.properties.MediaProperties
import com.soloist.media.exception.MediaNotFoundException
import com.soloist.media.exception.MediaValidationException
import com.soloist.media.service.AttachmentMetadata
import com.soloist.media.service.DownloadResult
import com.soloist.media.service.ImageProcessingService
import com.soloist.media.service.MediaService
import com.soloist.media.service.S3StorageService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory metadata store keyed by attachment ID.
 * Replace with a persistent store (database, Redis) for multi-instance or durable deployments.
 */
@Service
class MediaServiceImpl(
	private val s3StorageService: S3StorageService,
	private val imageProcessingService: ImageProcessingService,
	private val mediaProperties: MediaProperties,
) : MediaService {

	private val log = LoggerFactory.getLogger(javaClass)

	private val metadataStore = ConcurrentHashMap<String, AttachmentMetadata>()

	override fun uploadAttachment(data: ByteArray, filename: String, contentType: String): AttachmentMetadata {
		val resolvedContentType = contentType.ifBlank { guessContentTypeFromName(filename) ?: "application/octet-stream" }

		validateContentType(resolvedContentType)
		validateFileSize(data.size.toLong())

		val id = UUID.randomUUID().toString()
		val extension = resolveExtension(filename, resolvedContentType)

		val (storedBytes, storedContentType, storedKey) = processAndStore(id, data, resolvedContentType, extension)

		val url = s3StorageService.upload(storedBytes, storedKey, storedContentType)

		if (isImage(resolvedContentType) && resolvedContentType != "image/webp") {
			try {
				imageProcessingService.generateThumbnails(data, storedKey)
			} catch (ex: Exception) {
				log.warn("Thumbnail generation failed for id={}: {}", id, ex.message)
				// Non-fatal: proceed without thumbnails
			}
		}

		val metadata = AttachmentMetadata(
			id = id,
			filename = storedKey.substringAfterLast('/'),
			originalFilename = filename.ifBlank { "unknown" },
			contentType = storedContentType,
			size = storedBytes.size.toLong(),
			s3Key = storedKey,
			url = url,
			createdAt = Instant.now(),
		)

		metadataStore[id] = metadata
		log.info(
			"Uploaded attachment: id={}, originalFilename={}, contentType={}, size={}",
			id, filename, storedContentType, storedBytes.size,
		)

		return metadata
	}

	override fun getAttachment(id: String): AttachmentMetadata = findMetadata(id)

	override fun downloadAttachment(id: String): DownloadResult {
		val metadata = findMetadata(id)
		val bytes = s3StorageService.download(metadata.s3Key)
		log.debug("Downloaded attachment: id={}, size={}", id, bytes.size)
		return DownloadResult(data = bytes, contentType = metadata.contentType, filename = metadata.originalFilename)
	}

	override fun downloadResized(id: String, width: Int, height: Int): DownloadResult {
		if (width == 0 && height == 0) {
			throw MediaValidationException("At least one of width or height must be non-zero for resize")
		}

		val metadata = findMetadata(id)

		if (!isImage(metadata.contentType)) {
			throw MediaValidationException(
				"Resize is only supported for image attachments, but contentType=${metadata.contentType}"
			)
		}

		val bytes = s3StorageService.download(metadata.s3Key)
		val resized = imageProcessingService.resize(
			bytes,
			width.takeIf { it > 0 },
			height.takeIf { it > 0 },
			metadata.contentType,
		)
		log.debug("Resized attachment: id={}, width={}, height={}, outputSize={}", id, width, height, resized.size)
		return DownloadResult(data = resized, contentType = "image/webp", filename = "resized.webp")
	}

	override fun deleteAttachment(id: String) {
		val metadata = findMetadata(id)
		s3StorageService.delete(metadata.s3Key)
		deleteThumbnails(metadata.s3Key)
		metadataStore.remove(id)
		log.info("Deleted attachment: id={}", id)
	}

	// ── Private helpers ──────────────────────────────────────────────────────

	private fun processAndStore(
		id: String,
		data: ByteArray,
		contentType: String,
		extension: String,
	): Triple<ByteArray, String, String> =
		if (isImage(contentType) && contentType != "image/webp") {
			val webpBytes = imageProcessingService.compressToWebP(data, mediaProperties.webpQuality)
			Triple(webpBytes, "image/webp", "attachments/$id.webp")
		} else {
			Triple(data, contentType, "attachments/$id.$extension")
		}

	private fun deleteThumbnails(baseKey: String) {
		for (presetName in mediaProperties.resizePresets.keys) {
			val thumbnailKey = buildThumbnailKey(baseKey, presetName)
			if (s3StorageService.exists(thumbnailKey)) {
				try {
					s3StorageService.delete(thumbnailKey)
				} catch (ex: Exception) {
					log.warn("Failed to delete thumbnail: key={}, error={}", thumbnailKey, ex.message)
				}
			}
		}
	}

	private fun buildThumbnailKey(baseKey: String, presetName: String): String {
		val lastDot = baseKey.lastIndexOf('.')
		return if (lastDot >= 0) {
			"${baseKey.substring(0, lastDot)}_${presetName}.webp"
		} else {
			"${baseKey}_${presetName}.webp"
		}
	}

	private fun guessContentTypeFromName(filename: String?): String? {
		if (filename == null) return null
		return when (filename.substringAfterLast('.', "").lowercase()) {
			"jpg", "jpeg" -> "image/jpeg"
			"png" -> "image/png"
			"gif" -> "image/gif"
			"webp" -> "image/webp"
			"mp4" -> "video/mp4"
			"mp3" -> "audio/mpeg"
			"pdf" -> "application/pdf"
			else -> null
		}
	}

	private fun resolveExtension(filename: String, contentType: String): String {
		val fromFilename = filename.substringAfterLast('.', "").lowercase()
		if (fromFilename.isNotBlank() && fromFilename.length <= 5) return fromFilename
		return when (contentType) {
			"image/jpeg" -> "jpg"
			"image/png" -> "png"
			"image/gif" -> "gif"
			"image/webp" -> "webp"
			"video/mp4" -> "mp4"
			"audio/mpeg" -> "mp3"
			"application/pdf" -> "pdf"
			else -> "bin"
		}
	}

	private fun validateContentType(contentType: String) {
		if (contentType !in mediaProperties.allowedContentTypes) {
			throw MediaValidationException(
				"Content type '$contentType' is not allowed. Allowed types: ${mediaProperties.allowedContentTypes.joinToString()}"
			)
		}
	}

	private fun validateFileSize(size: Long) {
		if (size == 0L) throw MediaValidationException("File is empty")
		if (size > mediaProperties.maxFileSize) {
			throw MediaValidationException(
				"File size $size bytes exceeds the maximum allowed size of ${mediaProperties.maxFileSize} bytes"
			)
		}
	}

	private fun isImage(contentType: String): Boolean = contentType in mediaProperties.imageContentTypes

	private fun findMetadata(id: String): AttachmentMetadata =
		metadataStore[id] ?: throw MediaNotFoundException("Attachment with id=$id not found")
}
