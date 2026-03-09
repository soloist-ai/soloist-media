package com.soloist.media.exception

import io.grpc.Status
import io.grpc.StatusException
import org.slf4j.LoggerFactory
import org.springframework.grpc.server.exception.GrpcExceptionHandler
import org.springframework.stereotype.Component

@Component
class ApiExceptionHandler : GrpcExceptionHandler {

	private val log = LoggerFactory.getLogger(javaClass)

	override fun handleException(e: Throwable): StatusException {
		val status = when (e) {
			is MediaNotFoundException -> {
				log.warn("Attachment not found: {}", e.message)
				Status.NOT_FOUND.withDescription(e.message)
			}

			is MediaValidationException -> {
				log.warn("Media validation error: {}", e.message)
				Status.INVALID_ARGUMENT.withDescription(e.message)
			}

			is MediaStorageException -> {
				log.error("Media storage error: {}", e.message, e)
				Status.INTERNAL.withDescription(e.message)
			}

			else -> {
				log.error("Unexpected error occurred", e)
				Status.INTERNAL.withDescription("Internal server error")
			}
		}

		return status.withCause(e).asException()
	}
}
