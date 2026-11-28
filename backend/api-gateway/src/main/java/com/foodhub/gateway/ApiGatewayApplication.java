package com.foodhub.gateway;

import io.netty.resolver.DefaultAddressResolverGroup;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;

import java.security.Security;

@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        // Đảm bảo cập nhật nhanh IP mới của container trong Docker network khi restart service con
        Security.setProperty("networkaddress.cache.ttl", "3");
        Security.setProperty("networkaddress.cache.negative.ttl", "0");
        SpringApplication.run(ApiGatewayApplication.class, args);
    }

    @Bean
    public HttpClientCustomizer dockerDnsResolverCustomizer() {
        return httpClient -> httpClient.resolver(DefaultAddressResolverGroup.INSTANCE);
    }
}
