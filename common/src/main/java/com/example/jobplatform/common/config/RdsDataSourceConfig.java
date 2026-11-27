package com.example.jobplatform.common.config;

import com.example.jobplatform.common.secrets.SecretsProvider;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;

@Configuration
@Profile("!trigger-api & !notifier")  // trigger-api and notifier skip this bean
public class RdsDataSourceConfig {

    @Bean
    public DataSource dataSource(SecretsProvider secrets,
                                 @Value("${aws.rds.proxy-endpoint}") String proxyEndpoint,
                                 @Value("${aws.rds.secret-name}") String secretName,
                                 @Value("${aws.rds.db-name}") String dbName) {

        String user = secrets.getValue(secretName, "username");
        String pass = secrets.getValue(secretName, "password");

        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl("jdbc:mysql://" + proxyEndpoint + ":3306/" + dbName
                + "?useSSL=true&requireSSL=true&serverTimezone=UTC&characterEncoding=UTF-8"
                + "&useAffectedRows=true");   // ← add this
        cfg.setUsername(user);
        cfg.setPassword(pass);
        cfg.setMaximumPoolSize(8);
        cfg.setMinimumIdle(2);
        cfg.setMaxLifetime(600_000);
        cfg.setIdleTimeout(180_000);
        cfg.setConnectionTimeout(10_000);
        cfg.setValidationTimeout(3_000);
        cfg.setPoolName("rds-proxy-pool");
        cfg.setConnectionTestQuery("SELECT 1");
        return new HikariDataSource(cfg);
    }
}