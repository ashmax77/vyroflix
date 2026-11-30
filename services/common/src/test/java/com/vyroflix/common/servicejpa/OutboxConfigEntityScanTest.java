package com.vyroflix.common.servicejpa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vyroflix.common.outbox.OutboxConfig;
import com.vyroflix.common.outbox.OutboxEvent;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots JPA the way a standalone service does (entities found through the application's own package)
 * and checks that the outbox auto-configuration adds its entity instead of replacing the service's.
 */
class OutboxConfigEntityScanTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    HibernateJpaAutoConfiguration.class,
                    JpaRepositoriesAutoConfiguration.class,
                    TransactionAutoConfiguration.class,
                    OutboxConfig.class))
            .withUserConfiguration(StandaloneServiceApp.class)
            .withBean(DataSource.class, SimpleDriverDataSource::new)
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withPropertyValues(
                    "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
                    "spring.jpa.hibernate.ddl-auto=none",
                    "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false");

    @Test
    @DisplayName("Service entities stay managed when the outbox auto-configuration is active")
    void keepsServiceEntitiesAlongsideOutbox() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            EntityManagerFactory emf = context.getBean(EntityManagerFactory.class);
            assertThat(emf.getMetamodel().getEntities())
                    .extracting(type -> type.getJavaType().getName())
                    .contains(ServiceEntity.class.getName(), OutboxEvent.class.getName());
        });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage
    static class StandaloneServiceApp {
    }

    @Entity
    static class ServiceEntity {
        @Id
        private UUID id;
    }
}
