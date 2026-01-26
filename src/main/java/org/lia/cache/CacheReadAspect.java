package org.lia.cache;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Optional;

@Aspect
@Component
public class CacheReadAspect {
    private static final Logger log = LoggerFactory.getLogger(CacheReadAspect.class);
    private final RemoteCacheService remoteCacheService;

    public CacheReadAspect(RemoteCacheService remoteCacheService) {
        this.remoteCacheService = remoteCacheService;
    }

    @Around("execution(* org.springframework.data.repository.CrudRepository+.findById(..)) && args(id)")
    public Object aroundCrudFindById(ProceedingJoinPoint pjp, Object id) throws Throwable {
        return aroundGeneric(pjp, id);
    }

    @Around("execution(* org.lia.service..*.find*(..)) || execution(* org.lia.service..*.get*(..))")
    public Object aroundServiceReads(ProceedingJoinPoint pjp) throws Throwable {
        Object[] args = pjp.getArgs();
        Object id = (args != null && args.length > 0) ? args[0] : null;
        return aroundGeneric(pjp, id);
    }

    private Object aroundGeneric(ProceedingJoinPoint pjp, Object id) throws Throwable {
        MethodSignature sig = (MethodSignature) pjp.getSignature();
        Method method = sig.getMethod();
        Class<?> returnType = sig.getReturnType();

        if (id == null) {
            return pjp.proceed();
        }

        Class<?> entityClass = resolveEntityClassFromMethod(method, returnType);
        if (entityClass == null) {
            return pjp.proceed();
        }

        Package pkg = entityClass.getPackage();
        if (entityClass.isPrimitive() || entityClass == String.class || (pkg != null && (pkg.getName().startsWith("java.") || pkg.getName().startsWith("javax.")))) {
            return pjp.proceed();
        }
        if (pkg == null || !pkg.getName().startsWith("org.lia.models")) {
            return pjp.proceed();
        }

        String cacheName = entityClass.getName();
        String key = String.valueOf(id);

        try {
            Optional<?> cached = remoteCacheService.getEntity(cacheName, key, entityClass);
            if (cached.isPresent()) {
                Object entity = cached.get();
                log.info("CacheReadAspect: cache hit for {} id={}", cacheName, key);
                if (Optional.class.isAssignableFrom(returnType)) {
                    return Optional.of(entity);
                }
                return entity;
            }
        } catch (Throwable t) {
            log.info("CacheReadAspect: error reading from cache {} key={}: {}", cacheName, key, t.getMessage());
        }

        Object result = pjp.proceed();

        try {
            Object toCache = null;
            if (result == null) return result;
            if (result instanceof Optional) {
                Optional<?> opt = (Optional<?>) result;
                if (!opt.isPresent()) return result;
                toCache = opt.get();
            } else {
                toCache = result;
            }
            if (toCache != null && entityClass.isInstance(toCache)) {
                try {
                    remoteCacheService.putEntity(cacheName, key, toCache);
                    log.debug("CacheReadAspect: cached {} id={}", cacheName, key);
                } catch (Throwable t) {
                    log.debug("CacheReadAspect: failed to write to cache {} key={}: {}", cacheName, key, t.getMessage());
                }
            }
        } catch (Throwable t) {
            log.debug("CacheReadAspect: post-process caching failed: {}", t.getMessage());
        }

        return result;
    }

    private Class<?> resolveEntityClassFromMethod(Method method, Class<?> returnType) {
        try {
            Type genericReturn = method.getGenericReturnType();
            if (genericReturn instanceof ParameterizedType) {
                ParameterizedType pt = (ParameterizedType) genericReturn;
                Type raw = pt.getRawType();
                if (raw instanceof Class) {
                    Class<?> rawClass = (Class<?>) raw;
                    Type[] args = pt.getActualTypeArguments();
                    if (args != null && args.length == 1) {
                        Type arg = args[0];
                        if (arg instanceof Class) {
                            return (Class<?>) arg;
                        } else if (arg instanceof ParameterizedType) {
                            Type inner = ((ParameterizedType) arg).getRawType();
                            if (inner instanceof Class) return (Class<?>) inner;
                        }
                    }
                }
            }
            if (!Iterable.class.isAssignableFrom(returnType) && !Optional.class.isAssignableFrom(returnType)) {
                return returnType;
            }
        } catch (Throwable t) {
            log.debug("resolveEntityClassFromMethod failed: {}", t.getMessage());
        }
        return null;
    }
}
