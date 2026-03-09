package com.soloist.media.config.properties

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.s3")
data class S3Properties(
	val endpoint: String = "",
	val accessKey: String = "",
	val secretKey: String = "",
	val bucket: String = "soloist",
	val region: String = "us-east-1",
	val cdnUrl: String = ""
)
