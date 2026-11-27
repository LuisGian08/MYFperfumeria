package com.myf.inventory.config;

import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiGroupsConfig {
    @Bean
    GroupedOpenApi inventoryOpenApi() {
        return GroupedOpenApi.builder()
                .group("inventory")
                .packagesToScan("com.myf.inventory.controller")
                .build();
    }

    @Bean
    GroupedOpenApi alertsOpenApi() {
        return GroupedOpenApi.builder()
                .group("alerts")
                .packagesToScan("com.myf.alert.controller")
                .build();
    }
}
