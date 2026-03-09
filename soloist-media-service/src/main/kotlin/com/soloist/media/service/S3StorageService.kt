package com.soloist.media.service

interface S3StorageService {

	/**
	 * Uploads bytes to S3 under the given key and content type.
	 * @return the public URL to access the object
	 */
	fun upload(data: ByteArray, key: String, contentType: String): String

	/**
	 * Downloads the object identified by [key] and returns its bytes.
	 */
	fun download(key: String): ByteArray

	/**
	 * Deletes the object identified by [key].
	 */
	fun delete(key: String)

	/**
	 * Returns true if an object with [key] exists in the configured bucket.
	 */
	fun exists(key: String): Boolean

	/**
	 * Returns a pre-signed URL for direct client access to the object.
	 */
	fun getPresignedUrl(key: String): String
}
