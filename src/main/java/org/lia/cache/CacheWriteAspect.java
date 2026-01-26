package org.lia.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.After;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

@Aspect
@Component
public class CacheWriteAspect {
    private static final Logger log = LoggerFactory.getLogger(CacheWriteAspect.class);
    private final RemoteCacheService remoteCacheService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Environment env;

    public CacheWriteAspect(RemoteCacheService remoteCacheService, Environment env) {
        this.remoteCacheService = remoteCacheService;
        this.env = env;
    }

    @AfterReturning(pointcut = "execution(* org.lia.repository..*(..))", returning = "ret")
    public void afterRepositoryMethod(JoinPoint jp, Object ret) {
        try {
            String method = jp.getSignature().getName();
            log.debug("CacheWriteAspect: repository method invoked: {}", method);
            if (ret == null) return;
            if (ret instanceof Iterable) {
                for (Object e : (Iterable<?>) ret) putIfEntity(e);
                return;
            }
            putIfEntity(ret);
        } catch (Throwable t) {
            log.error("CacheWriteAspect error handling repository return: {}", t.getMessage());
        }
    }

    @AfterReturning(pointcut = "execution(* org.springframework.data.repository.CrudRepository+.*(..))", returning = "ret")
    public void afterCrudRepositoryMethod(JoinPoint jp, Object ret) {
        try {
            String method = jp.getSignature().getName();
            if (method == null) return;
            if (!method.startsWith("save")) return;
            log.debug("CacheWriteAspect: CrudRepository method invoked: {}", method);
            if (ret == null) return;
            if (ret instanceof Iterable) {
                for (Object e : (Iterable<?>) ret) putIfEntity(e);
                return;
            }
            putIfEntity(ret);
        } catch (Throwable t) {
            log.error("CacheWriteAspect error handling CrudRepository return: {}", t.getMessage());
        }
    }

    @After("execution(* jakarta.persistence.EntityManager.persist(..)) && args(entity)")
    public void afterPersist(Object entity) {
        putIfEntity(entity);
    }

    @AfterReturning(pointcut = "execution(* jakarta.persistence.EntityManager.merge(..))", returning = "ret")
    public void afterMerge(Object ret) {
        putIfEntity(ret);
    }

    private void putIfEntity(Object ret) {
        if (ret == null) return;
        try {
            Class<?> cls = ret.getClass();
            Object id = null;
            try {
                Method getId = cls.getMethod("getId");
                id = getId.invoke(ret);
            } catch (NoSuchMethodException nsme) {
                try {
                    java.lang.reflect.Field f = cls.getDeclaredField("id");
                    f.setAccessible(true);
                    id = f.get(ret);
                } catch (Throwable ignored) {}
            }
            if (id == null) {
                try {
                    java.lang.reflect.Field[] fields = cls.getDeclaredFields();
                    for (java.lang.reflect.Field f : fields) {
                        if (f.getAnnotation(jakarta.persistence.Id.class) != null) {
                            f.setAccessible(true);
                            id = f.get(ret);
                            break;
                        }
                    }
                } catch (Throwable ignored) {}
            }
            if (id == null) {
                return;
            }
            Package pkg = cls.getPackage();
            if (pkg == null || !pkg.getName().startsWith("org.lia.models")) {
                return;
            }
            String regionCacheName = cls.getName();
            String key = String.valueOf(id);
            log.debug("CacheWriteAspect: detected save of {}, id='{}' — writing to region cache '{}' and configured cache if different", cls.getName(), key, regionCacheName);
            remoteCacheService.putEntity(regionCacheName, key, ret);
            try {
                String configured = env.getProperty("remote.cache.name", "app-cache");
                if (configured != null && !configured.equals(regionCacheName)) {
                    log.debug("CacheWriteAspect: also writing entity id='{}' to configured cache '{}'", key, configured);
                    remoteCacheService.putEntity(configured, key, ret);
                }
            } catch (Throwable t) {
            }
        } catch (Throwable t) {
            log.error("CacheWriteAspect failed to put entity into remote cache: {}", t.getMessage());
        }
    }
}
