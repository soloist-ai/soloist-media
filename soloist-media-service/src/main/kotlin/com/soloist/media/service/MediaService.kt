package com.soloist.media.service

import java.time.Instant

data class AttachmentMetadata(
	val id: String,
	val filename: String,
	val originalFilename: String,
	val contentType: String,
	val size: Long,
	val s3Key: String,
	val url: String,
	val createdAt: Instant,
)

data class DownloadResult(
	val data: ByteArray,
	val contentType: String,
	val filename: String,
)

interface MediaService {

	/**
	 * Validates, processes and stores the uploaded file.
	 * Images are compressed to WebP before storage.
	 * @return metadata of the stored attachment
	 */
	fun uploadAttachment(data: ByteArray, filename: String, contentType: String): AttachmentMetadata

	/**
	 * Returns metadata for the attachment with [id].
	 */
	fun getAttachment(id: String): AttachmentMetadata

	/**
	 * Downloads the raw bytes, content type and filename for the attachment with [id].
	 */
	fun downloadAttachment(id: String): DownloadResult

	/**
	 * Downloads and resizes the image attachment with [id].
	 * At least one of [width] or [height] must be non-zero.
	 * Aspect ratio is preserved when only one dimension is given.
	 */
	fun downloadResized(id: String, width: Int, height: Int): DownloadResult

	/**
	 * Permanently deletes the attachment with [id] from storage.
	 */
	fun deleteAttachment(id: String)
}
