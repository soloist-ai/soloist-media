package com.soloist.media.config

import com.soloist.proto.config.interceptor.UserServerInterceptor
import io.grpc.ServerInterceptor
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.grpc.server.GlobalServerInterceptor

@Configuration
class GrpcConfig {

	@Bean
	@Order(100)
	@GlobalServerInterceptor
	fun userServerInterceptor(): ServerInterceptor = UserServerInterceptor()
}
