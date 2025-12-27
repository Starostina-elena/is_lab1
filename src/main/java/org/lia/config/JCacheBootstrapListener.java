package org.lia.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

public class JCacheBootstrapListener implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent sce) {
        System.setProperty("javax.cache.spi.CachingProvider", "org.infinispan.client.hotrod.jcache.RemoteInfinispanCachingProvider");
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
    }
}

