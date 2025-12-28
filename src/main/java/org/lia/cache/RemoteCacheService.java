package org.lia.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.infinispan.client.hotrod.RemoteCache;
import org.infinispan.client.hotrod.RemoteCacheManager;
import org.infinispan.client.hotrod.configuration.ConfigurationBuilder;
import org.infinispan.client.hotrod.configuration.ClientIntelligence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Service
public class RemoteCacheService {
    private static final Logger log = LoggerFactory.getLogger(RemoteCacheService.class);
    private RemoteCacheManager remoteCacheManager;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile boolean connected = false;
    private final Environment env;
    private String cacheName;
    private final Set<String> createdCaches = ConcurrentHashMap.newKeySet();

    public RemoteCacheService(Environment env) {
        this.env = env;
        try {
            objectMapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
            objectMapper.registerModule(new JavaTimeModule());
            objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        } catch (Throwable ignored) {
        }
    }

    @PostConstruct
    public void init() {
        try {
            ConfigurationBuilder builder = new ConfigurationBuilder();
            builder.clientIntelligence(ClientIntelligence.BASIC);

            String envHost = System.getenv("INFINISPAN_HOST");
            String envPort = System.getenv("INFINISPAN_PORT");
            String host = envHost != null ? envHost : env.getProperty("remote.cache.host", "localhost");
            String portProp = envPort != null ? envPort : env.getProperty("remote.cache.port", "11222");
            int port = 11222;
            try {
                port = Integer.parseInt(portProp);
            } catch (NumberFormatException ignored) {
            }

            String envUser = System.getenv("INFINISPAN_USER");
            String envPass = System.getenv("INFINISPAN_PASS");
            String username = envUser != null ? envUser : env.getProperty("remote.cache.username", env.getProperty("remote.cache.user", "developer"));
            String password = envPass != null ? envPass : env.getProperty("remote.cache.password", env.getProperty("remote.cache.pass", "developer"));
            String sasl = env.getProperty("remote.cache.sasl", "SCRAM-SHA-512");

            builder.addServer().host(host).port(port);
            builder.security().authentication()
                    .username(username)
                    .password(password)
                    .saslMechanism(sasl);

            remoteCacheManager = new RemoteCacheManager(builder.build());
            log.info("RemoteCacheManager started for Hot Rod client (programmatic config) connecting to {}:{} with user='{}'", host, port, username);

            cacheName = env.getProperty("remote.cache.name", "default");

            log.info("Configured to use remote cache name='{}' — ensure this cache exists on the server.", cacheName);
        } catch (Throwable t) {
            log.error("Failed to start RemoteCacheManager: {}", t.getMessage());
            remoteCacheManager = null;
        }
        pingOnce();
    }

    private void handlePossibleCacheNotFound(Throwable e) {
        String msg = e.getMessage() != null ? e.getMessage() : "";
        if (msg.contains("CacheNotFoundException") || msg.toLowerCase().contains("default cache requested") || msg.toLowerCase().contains("cache not found")) {
            if (cacheName != null && !createdCaches.contains(cacheName)) {
                try {
                    createCacheOnServer(cacheName);
                } catch (Throwable ignore) {
                    log.debug("Automatic cache creation failed for {}: {}", cacheName, ignore.getMessage());
                }
            }
           }
    }

    private void handlePossibleCacheNotFound(Throwable e, String attemptedCache) {
        String msg = e.getMessage() != null ? e.getMessage() : "";
        if (msg.contains("CacheNotFoundException") || msg.toLowerCase().contains("default cache requested") || msg.toLowerCase().contains("cache not found")) {
            String target = attemptedCache != null ? attemptedCache : cacheName;
            if (target != null && !createdCaches.contains(target)) {
                try {
                    createCacheOnServer(target);
                } catch (Throwable ignore) {
                    log.debug("Automatic cache creation failed for {}: {}", target, ignore.getMessage());
                }
            }
        }
    }

    @PreDestroy
    public void stop() {
        try {
            if (remoteCacheManager != null) remoteCacheManager.stop();
        } catch (Exception ignored) {
        }
    }

    @Scheduled(fixedDelayString = "${remote.cache.ping.interval:10000}")
    public void ping() {
        pingOnce();
    }

    private void pingOnce() {
        try {
            if (remoteCacheManager == null) throw new IllegalStateException("RemoteCacheManager not initialized");
            RemoteCache<String, String> cache = remoteCacheManager.getCache(cacheName);
            if (cache == null) throw new IllegalStateException("RemoteCache '" + cacheName + "' not available");
            cache.get("__ping__");
            if (!connected) {
                connected = true;
                log.info("Remote cache '{}' became AVAILABLE", cacheName);
            }
        } catch (Throwable e) {
            handlePossibleCacheNotFound(e);
            if (connected) {
                log.warn("Remote cache '{}' became UNAVAILABLE: {}", cacheName, e.getMessage());
            } else {
                log.debug("Remote cache '{}' still unavailable: {}", cacheName, e.getMessage());
            }
            connected = false;
        }
    }

    public boolean isConnected() {
        return connected;
    }

    public <T> Optional<T> getEntity(String cacheName, String key, Class<T> cls) {
        try {
            RemoteCache<String, String> cache = remoteCacheManager.getCache(cacheName != null ? cacheName : this.cacheName);
            if (cache == null) {
                log.warn("Requested cache '{}' is not available (getEntity)", cacheName != null ? cacheName : this.cacheName);
                handlePossibleCacheNotFound(new IllegalStateException("cache not found"), cacheName != null ? cacheName : this.cacheName);
                return Optional.empty();
            }
            String json = cache.get(key);
            if (json == null) return Optional.empty();
            try {
                JsonNode root = objectMapper.readTree(json);
                if (root.has("data")) {
                    JsonNode data = root.get("data");
                    T obj = objectMapper.treeToValue(data, cls);
                    return Optional.ofNullable(obj);
                } else {
                    T obj = objectMapper.readValue(json, cls);
                    return Optional.ofNullable(obj);
                }
            } catch (Exception parseEx) {
                log.error("Failed to parse cached JSON for key='{}' cache='{}': {}", key, cache.getName(), parseEx.getMessage());
                return Optional.empty();
            }
        } catch (Exception e) {
            handlePossibleCacheNotFound(e, cacheName != null ? cacheName : this.cacheName);
            log.error("RemoteCacheService.getEntity error: {}", e.getMessage(), e);
            return Optional.empty();
        }
    }

    private RemoteCache<String, String> getOrCreateCache(String targetCache) {
        try {
            if (remoteCacheManager == null) {
                try { init(); } catch (Throwable ignored) {}
            }
            if (remoteCacheManager == null) return null;
            RemoteCache<String, String> cache = remoteCacheManager.getCache(targetCache);
            if (cache == null) {
                try { createCacheOnServer(targetCache); } catch (Throwable ignored) {}
                try { Thread.sleep(200); } catch (InterruptedException ignored) {}
                cache = remoteCacheManager.getCache(targetCache);
            }
            return cache;
        } catch (Throwable t) {
            log.debug("getOrCreateCache error for '{}': {}", targetCache, t.getMessage());
            return null;
        }
    }

    public void putEntity(String cacheName, String key, Object value) {
        String targetCache = cacheName != null ? cacheName : this.cacheName;
        boolean retried = false;
        while (true) {
            try {
                if (value instanceof String) {
                    String s = ((String) value).trim();
                    boolean jsonLike = s.startsWith("{") || s.startsWith("[");
                    if (!jsonLike && targetCache != null && targetCache.contains(".")) {
                        log.warn("Skipping writing plain String to region cache '{}' key='{}'. Likely an error message — not storing.", targetCache, key);
                        return;
                    }
                }

                RemoteCache<String, String> cache = getOrCreateCache(targetCache);
                if (cache == null) {
                    log.error("RemoteCacheService.putEntity: cache '{}' is not available (cache object is null). Aborting put for key='{}'", targetCache, key);
                    return;
                }
                String json;
                try {
                    ObjectNode envelope = objectMapper.createObjectNode();
                    String className = value != null ? value.getClass().getName() : "null";
                    envelope.put("_class", className);
                    JsonNode dataNode = value != null ? objectMapper.valueToTree(value) : objectMapper.nullNode();
                    envelope.set("data", dataNode);
                    json = objectMapper.writeValueAsString(envelope);
                } catch (JsonProcessingException jpe) {
                    json = "{\"_class\":\"" + (value != null ? value.getClass().getName() : "null") + "\", \"id\": \"" + key + "\"}";
                    log.warn("Serialization to JSON failed for class {} id={}, storing fallback JSON", value != null ? value.getClass().getName() : "null", key);
                }
                cache.put(key, json);
                log.debug("Wrote to remote cache '{}', key='{}', valueClass={}", cache.getName(), key, value != null ? value.getClass().getName() : "null");
                return;
            } catch (Exception e) {
                log.error("RemoteCacheService.putEntity error on cache='{}' key='{}': {}", targetCache, key, e.getMessage(), e);
                try {
                    handlePossibleCacheNotFound(e, targetCache);
                } catch (Throwable ignored) {}
                if (!retried) {
                    retried = true;
                    try { Thread.sleep(150); } catch (InterruptedException ignored) {}
                    continue;
                }
                return;
            }
        }
    }

    public void removeEntity(String cacheName, String key) {
        try {
            RemoteCache<String, String> cache = getOrCreateCache(cacheName != null ? cacheName : this.cacheName);
            if (cache == null) {
                log.warn("Cannot remove key='{}' from cache='{}' because cache is not available", key, cacheName != null ? cacheName : this.cacheName);
                return;
            }
            cache.remove(key);
        } catch (Exception e) {
            try { handlePossibleCacheNotFound(e, cacheName != null ? cacheName : this.cacheName); } catch (Throwable ignored) {}
            log.error("RemoteCacheService.removeEntity error: {}", e.getMessage(), e);
        }
    }

    private void createCacheOnServer(String cacheToCreate) {
        if (cacheToCreate == null || cacheToCreate.isEmpty()) return;
        if (createdCaches.contains(cacheToCreate)) return;

        String restHost = System.getenv("INFINISPAN_REST_HOST");
        String restPortEnv = System.getenv("INFINISPAN_REST_PORT");
        String restHostProp = env.getProperty("remote.cache.rest.host");
        String restPortProp = env.getProperty("remote.cache.rest.port");
        String restHostFinal = restHost != null ? restHost : (restHostProp != null ? restHostProp : env.getProperty("remote.cache.host", "localhost"));
        String restPortFinal = restPortEnv != null ? restPortEnv : (restPortProp != null ? restPortProp : "8080");

        String username = System.getenv("INFINISPAN_USER") != null ? System.getenv("INFINISPAN_USER") : env.getProperty("remote.cache.username", env.getProperty("remote.cache.user", "developer"));
        String password = System.getenv("INFINISPAN_PASS") != null ? System.getenv("INFINISPAN_PASS") : env.getProperty("remote.cache.password", env.getProperty("remote.cache.pass", "developer"));

        try {
            String encodedName = URLEncoder.encode(cacheToCreate, StandardCharsets.UTF_8.name());
            String url = "http://" + restHostFinal + ":" + restPortFinal + "/rest/v2/cache-managers/default/caches/" + encodedName + "?template=org.infinispan.DIST_SYNC";
            log.info("Attempting to create cache '{}' on server via REST {}", cacheToCreate, url);
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            String auth = username + ":" + password;
            String basic = Base64.getEncoder().encodeToString(auth.getBytes(StandardCharsets.UTF_8));
            conn.setRequestProperty("Authorization", "Basic " + basic);
            conn.setRequestProperty("Content-Type", "text/plain");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(5000);
            conn.connect();
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                createdCaches.add(cacheToCreate);
                log.info("Successfully created cache '{}' on server (HTTP {})", cacheToCreate, code);
            } else {
                log.warn("Failed to create cache '{}' on server (HTTP {})", cacheToCreate, code);
            }
        } catch (Throwable t) {
            log.warn("Error creating cache '{}' via REST: {}", cacheToCreate, t.getMessage());
        }
    }
}
