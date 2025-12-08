package org.lia.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.infinispan.manager.DefaultCacheManager;
import org.infinispan.manager.EmbeddedCacheManager;

@Configuration
public class InfinispanConfig {

    @Bean(destroyMethod = "stop")
    public EmbeddedCacheManager embeddedCacheManager() {
        return new DefaultCacheManager();
    }
}
