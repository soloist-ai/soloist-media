package com.soloist.media.config

import com.soloist.media.config.properties.S3Properties
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.net.URI

@Configuration
class S3Config(
	private val s3Properties: S3Properties
) {

	private val log = LoggerFactory.getLogger(javaClass)

	private fun credentialsProvider() = StaticCredentialsProvider.create(
		AwsBasicCredentials.create(s3Properties.accessKey, s3Properties.secretKey)
	)

	@Bean
	fun s3Client(): S3Client {
		log.info("Initializing S3 client: endpoint={}, bucket={}, region={}", s3Properties.endpoint, s3Properties.bucket, s3Properties.region)
		return S3Client.builder()
			.endpointOverride(URI.create(s3Properties.endpoint))
			.credentialsProvider(credentialsProvider())
			.region(Region.of(s3Properties.region))
			.forcePathStyle(true)
			.build()
	}

	@Bean
	fun s3Presigner(): S3Presigner {
		return S3Presigner.builder()
			.endpointOverride(URI.create(s3Properties.endpoint))
			.credentialsProvider(credentialsProvider())
			.region(Region.of(s3Properties.region))
			.build()
	}
}
