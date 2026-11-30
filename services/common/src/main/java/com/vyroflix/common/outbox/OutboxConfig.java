package com.vyroflix.common.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vyroflix.common.messaging.EventPublisher;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring auto-configuration for the Transactional Outbox pattern.
 *
 * <p>Auto-registers {@link OutboxRepository}, {@link OutboxService},
 * and conditionally {@link OutboxRelayScheduler} when an {@link EntityManager}
 * and {@link EventPublisher} are present.</p>
 */
@AutoConfiguration(after = HibernateJpaAutoConfiguration.class)
@EnableScheduling
@ConditionalOnClass(EntityManager.class)
// EntityManager is not a bean definition (it is injected through a shared proxy registered later by Spring Data),
// so this condition never matched and the outbox was silently absent. The factory is registered before this runs.
@ConditionalOnBean(EntityManagerFactory.class)
@EnableConfigurationProperties(OutboxProperties.class)
@ConditionalOnProperty(prefix = "vyroflix.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
@Import(OutboxConfig.OutboxEntityPackageRegistrar.class)
public class OutboxConfig {

    /**
     * Adds the outbox entity package to the auto-configuration packages. An {@code @EntityScan} here would
     * replace, not extend, the application's own entity packages and hide every service entity.
     */
    static class OutboxEntityPackageRegistrar implements ImportBeanDefinitionRegistrar {
        @Override
        public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
            AutoConfigurationPackages.register(registry, OutboxEvent.class.getPackageName());
        }
    }

    @Bean
    @ConditionalOnMissingBean(OutboxRepository.class)
    public OutboxRepository outboxRepository(EntityManager entityManager) {
        return new OutboxRepository(entityManager);
    }

    @Bean
    @ConditionalOnBean(OutboxRepository.class)
    @ConditionalOnMissingBean(OutboxService.class)
    public OutboxService outboxService(OutboxRepository outboxRepository, ObjectMapper objectMapper) {
        return new OutboxService(outboxRepository, objectMapper);
    }

    @Bean
    @ConditionalOnBean({OutboxService.class, EventPublisher.class})
    @ConditionalOnMissingBean(OutboxRelayScheduler.class)
    public OutboxRelayScheduler outboxRelayScheduler(
            OutboxService outboxService,
            EventPublisher eventPublisher,
            ObjectMapper objectMapper,
            OutboxProperties properties) {
        return new OutboxRelayScheduler(outboxService, eventPublisher, objectMapper, properties);
    }
}
