package com.soloist.media.service.impl

import com.soloist.media.config.properties.MediaProperties
import com.soloist.media.exception.MediaStorageException
import com.soloist.media.exception.MediaValidationException
import com.soloist.media.service.ImageProcessingService
import com.soloist.media.service.S3StorageService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

@Service
class ImageProcessingServiceImpl(
	private val s3StorageService: S3StorageService,
	private val mediaProperties: MediaProperties
) : ImageProcessingService {

	private val log = LoggerFactory.getLogger(javaClass)

	companion object {
		private const val WEBP_FORMAT = "webp"
		private const val JPEG_FORMAT = "jpeg"
		private const val PNG_FORMAT = "png"
	}

	override fun compressToWebP(data: ByteArray, quality: Float): ByteArray {
		require(quality in 0.0f..1.0f) { "Quality must be between 0.0 and 1.0" }

		val image = readImage(data)
		return encodeToWebP(image, quality)
	}

	override fun resize(data: ByteArray, width: Int?, height: Int?, contentType: String): ByteArray {
		if (width == null && height == null) {
			throw MediaValidationException("At least one of width or height must be provided for resize")
		}

		val sourceImage = readImage(data)
		val resized = resizeImage(sourceImage, width, height)

		val outputFormat = when {
			contentType.contains("png", ignoreCase = true) -> PNG_FORMAT
			contentType.contains("webp", ignoreCase = true) -> WEBP_FORMAT
			else -> JPEG_FORMAT
		}

		return encodeImage(resized, outputFormat)
	}

	override fun generateThumbnails(data: ByteArray, baseKey: String): Map<String, String> {
		val sourceImage = readImage(data)
		val thumbnails = mutableMapOf<String, String>()

		for ((presetName, targetWidth) in mediaProperties.resizePresets) {
			try {
				val resized = resizeImage(sourceImage, width = targetWidth, height = null)
				val webpBytes = encodeToWebP(resized, mediaProperties.webpQuality)
				val thumbnailKey = buildThumbnailKey(baseKey, presetName)
				val url = s3StorageService.upload(webpBytes, thumbnailKey, "image/webp")
				thumbnails[presetName] = url
				log.debug("Generated thumbnail: preset={}, key={}, size={}", presetName, thumbnailKey, webpBytes.size)
			} catch (ex: Exception) {
				log.error("Failed to generate thumbnail for preset={}, baseKey={}: {}", presetName, baseKey, ex.message, ex)
				throw MediaStorageException("Failed to generate thumbnail '$presetName': ${ex.message}", ex)
			}
		}

		log.info("Generated {} thumbnails for key={}", thumbnails.size, baseKey)
		return thumbnails
	}

	private fun readImage(data: ByteArray): BufferedImage {
		return ImageIO.read(ByteArrayInputStream(data))
			?: throw MediaValidationException("Cannot decode image: unsupported or corrupt image data")
	}

	private fun resizeImage(source: BufferedImage, width: Int?, height: Int?): BufferedImage {
		val sourceWidth = source.width
		val sourceHeight = source.height

		val targetWidth: Int
		val targetHeight: Int

		when {
			width != null && height != null -> {
				targetWidth = width
				targetHeight = height
			}
			width != null -> {
				targetWidth = width
				targetHeight = (sourceHeight.toDouble() * width / sourceWidth).toInt().coerceAtLeast(1)
			}
			height != null -> {
				targetHeight = height
				targetWidth = (sourceWidth.toDouble() * height / sourceHeight).toInt().coerceAtLeast(1)
			}
			else -> throw MediaValidationException("At least one of width or height must be provided")
		}

		if (targetWidth == sourceWidth && targetHeight == sourceHeight) {
			return source
		}

		val imageType = if (source.type == BufferedImage.TYPE_CUSTOM) BufferedImage.TYPE_INT_RGB else source.type
		val resized = BufferedImage(targetWidth, targetHeight, imageType)
		val graphics = resized.createGraphics()

		try {
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
			graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
			graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null)
		} finally {
			graphics.dispose()
		}

		log.debug("Resized image from {}x{} to {}x{}", sourceWidth, sourceHeight, targetWidth, targetHeight)
		return resized
	}

	private fun encodeToWebP(image: BufferedImage, quality: Float): ByteArray {
		val writers = ImageIO.getImageWritersByFormatName(WEBP_FORMAT)
		if (!writers.hasNext()) {
			log.warn("WebP writer not available, falling back to JPEG for encoding")
			return encodeImage(image, JPEG_FORMAT)
		}

		val writer = writers.next()
		val output = ByteArrayOutputStream()
		val imageOutputStream = ImageIO.createImageOutputStream(output)

		try {
			writer.output = imageOutputStream
			val writeParam = writer.defaultWriteParam

			if (writeParam.canWriteCompressed()) {
				writeParam.compressionMode = ImageWriteParam.MODE_EXPLICIT
				writeParam.compressionQuality = quality
			}

			writer.write(null, IIOImage(image, null, null), writeParam)
		} finally {
			writer.dispose()
			imageOutputStream.close()
		}

		return output.toByteArray()
	}

	private fun encodeImage(image: BufferedImage, format: String): ByteArray {
		val output = ByteArrayOutputStream()
		ImageIO.write(image, format, output)
		return output.toByteArray()
	}

	private fun buildThumbnailKey(baseKey: String, presetName: String): String {
		val lastDot = baseKey.lastIndexOf('.')
		return if (lastDot >= 0) {
			"${baseKey.substring(0, lastDot)}_${presetName}.webp"
		} else {
			"${baseKey}_${presetName}.webp"
		}
	}
}
