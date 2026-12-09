package com.hiddenpath.experience.integration;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableFeignClients(basePackages = "com.hiddenpath.experience.integration")
public class FeignConfig {
}