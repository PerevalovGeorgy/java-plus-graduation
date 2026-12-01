package ru.practicum.gateway.client;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableFeignClients(basePackages = "ru.practicum.gateway.client")
public class FeignClientsConfig {
}
