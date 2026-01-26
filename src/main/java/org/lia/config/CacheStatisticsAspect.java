package org.lia.config;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManagerFactory;

@Aspect
@Component
public class CacheStatisticsAspect {

    private static final Logger logger = LoggerFactory.getLogger(CacheStatisticsAspect.class);
    private final EntityManagerFactory entityManagerFactory;
    private final Environment env;

    public CacheStatisticsAspect(EntityManagerFactory entityManagerFactory, Environment env) {
        this.entityManagerFactory = entityManagerFactory;
        this.env = env;
    }

    @Around("execution(* org.lia.repository..*(..))")
    public Object aroundRepository(ProceedingJoinPoint pjp) throws Throwable {
        Object result = pjp.proceed();

        boolean enabled = Boolean.parseBoolean(env.getProperty("app.cache.statistics.enabled", "false"));
        if (enabled) {
            logHibernateStats();
        }

        return result;
    }

    private void logHibernateStats() {
        try {
            if (entityManagerFactory != null) {
                org.hibernate.SessionFactory sessionFactory = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class);
                if (sessionFactory != null) {
                    org.hibernate.stat.Statistics stats = sessionFactory.getStatistics();
                    logger.info("Hibernate L2 - hits={}, misses={}, puts={}", 
                        stats.getSecondLevelCacheHitCount(), 
                        stats.getSecondLevelCacheMissCount(), 
                        stats.getSecondLevelCachePutCount());
                }
            }
        } catch (Exception e) {
            logger.warn("Err while reading Hibernate stats: {}", e.getMessage());
        }
    }
}
