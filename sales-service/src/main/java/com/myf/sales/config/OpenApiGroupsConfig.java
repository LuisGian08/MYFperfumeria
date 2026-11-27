package com.myf.sales.config;

import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiGroupsConfig {
    @Bean
    GroupedOpenApi salesOpenApi() {
        return GroupedOpenApi.builder()
                .group("sales")
                .packagesToScan("com.myf.sales.controller")
                .build();
    }

    @Bean
    GroupedOpenApi reportsOpenApi() {
        return GroupedOpenApi.builder()
                .group("reports")
                .packagesToScan("com.myf.report.controller")
                .build();
    }
}
