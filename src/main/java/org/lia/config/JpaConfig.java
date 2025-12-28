package org.lia.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.core.env.Environment;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import java.util.Properties;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@EnableJpaRepositories(basePackages = "org.lia.repository")
@EnableTransactionManagement
@EnableAspectJAutoProxy
@EnableScheduling
@PropertySource("classpath:application.properties")
@ComponentScan("org.lia")
public class JpaConfig {

    private final Environment env;

    public JpaConfig(Environment env) {
        this.env = env;
    }

    @Bean
    public DataSource dataSource() {
        HikariConfig config = new HikariConfig();
        config.setDriverClassName(env.getProperty("db.driver"));
        config.setJdbcUrl(env.getProperty("db.url"));
        config.setUsername(env.getProperty("db.username"));
        config.setPassword(env.getProperty("db.password"));

        String maxPool = env.getProperty("hikari.maximumPoolSize");
        if (maxPool != null) {
            config.setMaximumPoolSize(Integer.parseInt(maxPool));
        }
        String minIdle = env.getProperty("hikari.minimumIdle");
        if (minIdle != null) {
            config.setMinimumIdle(Integer.parseInt(minIdle));
        }
        String connTimeout = env.getProperty("hikari.connectionTimeout");
        if (connTimeout != null) {
            config.setConnectionTimeout(Long.parseLong(connTimeout));
        }
        String validationTimeout = env.getProperty("hikari.validationTimeout");
        if (validationTimeout != null) {
            config.setValidationTimeout(Long.parseLong(validationTimeout));
        }
        String idleTimeout = env.getProperty("hikari.idleTimeout");
        if (idleTimeout != null) {
            config.setIdleTimeout(Long.parseLong(idleTimeout));
        }
        String maxLifetime = env.getProperty("hikari.maxLifetime");
        if (maxLifetime != null) {
            config.setMaxLifetime(Long.parseLong(maxLifetime));
        }

        return new HikariDataSource(config);
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory() {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setDataSource(dataSource());
        emf.setPackagesToScan("org.lia.models");
        emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());

        Properties jpaProperties = new Properties();
        jpaProperties.put("hibernate.hbm2ddl.auto", "update");
        jpaProperties.put("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        jpaProperties.put("hibernate.cache.use_second_level_cache", "false");
        jpaProperties.put("hibernate.generate_statistics", "true");
        jpaProperties.put("hibernate.session.events.log", "false");

        emf.setJpaProperties(jpaProperties);

        return emf;
    }

    @Bean
    public PlatformTransactionManager transactionManager(EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }

    @Bean
    public TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
        return new TransactionTemplate(transactionManager);
    }
}
