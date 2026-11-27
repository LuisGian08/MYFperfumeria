package com.myf.report.config;

import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@EnableJpaRepositories(
        basePackages = "com.myf.report.repository",
        entityManagerFactoryRef = "reportEntityManagerFactory",
        transactionManagerRef = "reportTransactionManager")
public class ReportDatabaseConfig {
    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    DataSourceProperties salesDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    DataSource salesDataSource(
            @Qualifier("salesDataSourceProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().build();
    }

    @Bean(name = "entityManagerFactory")
    @Primary
    LocalContainerEntityManagerFactoryBean salesEntityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("salesDataSource") DataSource dataSource) {
        return builder.dataSource(dataSource).packages("com.myf.sales.entity")
                .persistenceUnit("salesDatabase").build();
    }

    @Bean(name = "transactionManager")
    @Primary
    PlatformTransactionManager salesTransactionManager(
            @Qualifier("entityManagerFactory")
            jakarta.persistence.EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    @Bean
    @ConfigurationProperties("app.datasource.report")
    DataSourceProperties reportDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "reportDataSource")
    DataSource reportDataSource(@Qualifier("reportDataSourceProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().build();
    }

    @Bean(name = "reportEntityManagerFactory")
    LocalContainerEntityManagerFactoryBean reportEntityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("reportDataSource") DataSource dataSource) {
        return builder.dataSource(dataSource).packages("com.myf.report.entity")
                .persistenceUnit("reportDatabase").build();
    }

    @Bean(name = "reportTransactionManager")
    PlatformTransactionManager reportTransactionManager(
            @Qualifier("reportEntityManagerFactory")
            jakarta.persistence.EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
