package com.soloist.media.service.impl

import com.soloist.media.config.properties.S3Properties
import com.soloist.media.exception.MediaStorageException
import com.soloist.media.service.S3StorageService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import java.time.Duration

@Service
class S3StorageServiceImpl(
	private val s3Client: S3Client,
	private val s3Presigner: S3Presigner,
	private val s3Properties: S3Properties
) : S3StorageService {

	private val log = LoggerFactory.getLogger(javaClass)

	override fun upload(data: ByteArray, key: String, contentType: String): String {
		try {
			val request = PutObjectRequest.builder()
				.bucket(s3Properties.bucket)
				.key(key)
				.contentType(contentType)
				.contentLength(data.size.toLong())
				.build()

			s3Client.putObject(request, RequestBody.fromBytes(data))

			val url = resolvePublicUrl(key)
			log.info("Uploaded to S3: key={}, size={}, contentType={}", key, data.size, contentType)
			return url

		} catch (ex: Exception) {
			log.error("Failed to upload to S3: key={}, error={}", key, ex.message, ex)
			throw MediaStorageException("Failed to upload file to storage: ${ex.message}", ex)
		}
	}

	override fun download(key: String): ByteArray {
		try {
			val request = GetObjectRequest.builder()
				.bucket(s3Properties.bucket)
				.key(key)
				.build()

			return s3Client.getObjectAsBytes(request).asByteArray().also {
				log.debug("Downloaded from S3: key={}, size={}", key, it.size)
			}

		} catch (ex: NoSuchKeyException) {
			log.warn("Object not found in S3: key={}", key)
			throw MediaStorageException("Object not found in storage: $key", ex)

		} catch (ex: Exception) {
			log.error("Failed to download from S3: key={}, error={}", key, ex.message, ex)
			throw MediaStorageException("Failed to download file from storage: ${ex.message}", ex)
		}
	}

	override fun delete(key: String) {
		try {
			val request = DeleteObjectRequest.builder()
				.bucket(s3Properties.bucket)
				.key(key)
				.build()

			s3Client.deleteObject(request)
			log.info("Deleted from S3: key={}", key)

		} catch (ex: Exception) {
			log.error("Failed to delete from S3: key={}, error={}", key, ex.message, ex)
			throw MediaStorageException("Failed to delete file from storage: ${ex.message}", ex)
		}
	}

	override fun exists(key: String): Boolean {
		return try {
			val request = HeadObjectRequest.builder()
				.bucket(s3Properties.bucket)
				.key(key)
				.build()

			s3Client.headObject(request)
			true

		} catch (_: NoSuchKeyException) {
			false

		} catch (ex: Exception) {
			log.error("Failed to check existence in S3: key={}, error={}", key, ex.message, ex)
			throw MediaStorageException("Failed to check file existence in storage: ${ex.message}", ex)
		}
	}

	override fun getPresignedUrl(key: String): String {
		try {
			val getObjectRequest = GetObjectRequest.builder()
				.bucket(s3Properties.bucket)
				.key(key)
				.build()

			val presignRequest = GetObjectPresignRequest.builder()
				.signatureDuration(Duration.ofHours(1))
				.getObjectRequest(getObjectRequest)
				.build()

			return s3Presigner.presignGetObject(presignRequest).url().toString().also {
				log.debug("Generated presigned URL for key={}", key)
			}

		} catch (ex: Exception) {
			log.error("Failed to generate presigned URL: key={}, error={}", key, ex.message, ex)
			throw MediaStorageException("Failed to generate presigned URL: ${ex.message}", ex)
		}
	}

	private fun resolvePublicUrl(key: String): String =
		if (s3Properties.cdnUrl.isNotBlank()) {
			"${s3Properties.cdnUrl.trimEnd('/')}/$key"
		} else {
			"${s3Properties.endpoint.trimEnd('/')}/${s3Properties.bucket}/$key"
		}
}
