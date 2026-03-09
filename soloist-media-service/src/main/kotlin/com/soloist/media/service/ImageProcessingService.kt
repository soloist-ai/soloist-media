package com.soloist.media.service

interface ImageProcessingService {

	/**
	 * Compresses [data] to WebP format at the given [quality] (0.0–1.0).
	 */
	fun compressToWebP(data: ByteArray, quality: Float): ByteArray

	/**
	 * Resizes the image in [data] to [width] x [height], preserving aspect ratio
	 * when only one dimension is provided. The [contentType] indicates the source format.
	 */
	fun resize(data: ByteArray, width: Int?, height: Int?, contentType: String): ByteArray

	/**
	 * Generates small/medium/large thumbnails from [data], uploads each under a
	 * key derived from [baseKey], and returns a map of preset name -> public URL.
	 */
	fun generateThumbnails(data: ByteArray, baseKey: String): Map<String, String>
}
