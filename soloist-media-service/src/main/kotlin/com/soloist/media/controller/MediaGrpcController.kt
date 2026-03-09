package com.soloist.media.controller

import com.google.protobuf.ByteString
import com.google.protobuf.Empty
import com.google.protobuf.Timestamp
import com.soloist.media.service.AttachmentMetadata
import com.soloist.media.service.MediaService
import com.soloist.proto.media.AttachmentView
import com.soloist.proto.media.DeleteAttachmentRequest
import com.soloist.proto.media.DownloadAttachmentRequest
import com.soloist.proto.media.DownloadAttachmentResponse
import com.soloist.proto.media.DownloadResizedRequest
import com.soloist.proto.media.GetAttachmentRequest
import com.soloist.proto.media.MediaServiceGrpc
import com.soloist.proto.media.UploadAttachmentRequest
import io.grpc.stub.StreamObserver
import org.slf4j.LoggerFactory
import org.springframework.grpc.server.service.GrpcService

@GrpcService
class MediaGrpcController(
	private val mediaService: MediaService,
) : MediaServiceGrpc.MediaServiceImplBase() {

	private val log = LoggerFactory.getLogger(javaClass)

	override fun uploadAttachment(
		request: UploadAttachmentRequest,
		responseObserver: StreamObserver<AttachmentView>,
	) {
		log.debug("gRPC UploadAttachment: filename={}, contentType={}", request.filename, request.contentType)
		val metadata = mediaService.uploadAttachment(
			data = request.data.toByteArray(),
			filename = request.filename,
			contentType = request.contentType,
		)
		responseObserver.onNext(metadata.toProto())
		responseObserver.onCompleted()
	}

	override fun getAttachment(
		request: GetAttachmentRequest,
		responseObserver: StreamObserver<AttachmentView>,
	) {
		log.debug("gRPC GetAttachment: id={}", request.id)
		val metadata = mediaService.getAttachment(request.id)
		responseObserver.onNext(metadata.toProto())
		responseObserver.onCompleted()
	}

	override fun downloadAttachment(
		request: DownloadAttachmentRequest,
		responseObserver: StreamObserver<DownloadAttachmentResponse>,
	) {
		log.debug("gRPC DownloadAttachment: id={}", request.id)
		val result = mediaService.downloadAttachment(request.id)
		val response = DownloadAttachmentResponse.newBuilder()
			.setData(ByteString.copyFrom(result.data))
			.setContentType(result.contentType)
			.setFilename(result.filename)
			.build()
		responseObserver.onNext(response)
		responseObserver.onCompleted()
	}

	override fun downloadResized(
		request: DownloadResizedRequest,
		responseObserver: StreamObserver<DownloadAttachmentResponse>,
	) {
		log.debug("gRPC DownloadResized: id={}, width={}, height={}", request.id, request.width, request.height)
		val result = mediaService.downloadResized(request.id, request.width, request.height)
		val response = DownloadAttachmentResponse.newBuilder()
			.setData(ByteString.copyFrom(result.data))
			.setContentType(result.contentType)
			.setFilename(result.filename)
			.build()
		responseObserver.onNext(response)
		responseObserver.onCompleted()
	}

	override fun deleteAttachment(
		request: DeleteAttachmentRequest,
		responseObserver: StreamObserver<Empty>,
	) {
		log.debug("gRPC DeleteAttachment: id={}", request.id)
		mediaService.deleteAttachment(request.id)
		responseObserver.onNext(Empty.getDefaultInstance())
		responseObserver.onCompleted()
	}

	// ── Mapping ──────────────────────────────────────────────────────────────

	private fun AttachmentMetadata.toProto(): AttachmentView =
		AttachmentView.newBuilder()
			.setId(id)
			.setFilename(filename)
			.setOriginalFilename(originalFilename)
			.setContentType(contentType)
			.setSize(size)
			.setUrl(url)
			.setCreatedAt(
				Timestamp.newBuilder()
					.setSeconds(createdAt.epochSecond)
					.setNanos(createdAt.nano)
					.build()
			)
			.build()
}
