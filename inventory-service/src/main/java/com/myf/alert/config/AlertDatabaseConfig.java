package com.myf.alert.config;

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
        basePackages = "com.myf.alert.repository",
        entityManagerFactoryRef = "alertEntityManagerFactory",
        transactionManagerRef = "alertTransactionManager")
public class AlertDatabaseConfig {
    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    DataSourceProperties inventoryDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    DataSource inventoryDataSource(
            @Qualifier("inventoryDataSourceProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().build();
    }

    @Bean(name = "entityManagerFactory")
    @Primary
    LocalContainerEntityManagerFactoryBean inventoryEntityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("inventoryDataSource") DataSource dataSource) {
        return builder.dataSource(dataSource).packages("com.myf.inventory.entity")
                .persistenceUnit("inventoryDatabase").build();
    }

    @Bean(name = "transactionManager")
    @Primary
    PlatformTransactionManager inventoryTransactionManager(
            @Qualifier("entityManagerFactory")
            jakarta.persistence.EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    @Bean
    @ConfigurationProperties("app.datasource.alert")
    DataSourceProperties alertDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "alertDataSource")
    DataSource alertDataSource(@Qualifier("alertDataSourceProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().build();
    }

    @Bean(name = "alertEntityManagerFactory")
    LocalContainerEntityManagerFactoryBean alertEntityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("alertDataSource") DataSource dataSource) {
        return builder.dataSource(dataSource).packages("com.myf.alert.entity")
                .persistenceUnit("alertDatabase").build();
    }

    @Bean(name = "alertTransactionManager")
    PlatformTransactionManager alertTransactionManager(
            @Qualifier("alertEntityManagerFactory")
            jakarta.persistence.EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
