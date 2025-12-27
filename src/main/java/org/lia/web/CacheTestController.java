package org.lia.web;

import org.lia.cache.RemoteCacheService;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
public class CacheTestController {
    private final RemoteCacheService remoteCacheService;
    private final Environment env;

    public CacheTestController(RemoteCacheService remoteCacheService, Environment env) {
        this.remoteCacheService = remoteCacheService;
        this.env = env;
    }

    @GetMapping("/internal/cache-test")
    public Map<String, Object> testCacheWrite(@RequestParam(value = "cache", required = false) String cache,
                                              @RequestParam(value = "key", required = false) String key,
                                              @RequestParam(value = "value", required = false) String value) {
        Map<String, Object> res = new HashMap<>();
        String configured = env.getProperty("remote.cache.name", "app-cache");
        String usedCache = (cache == null || cache.isEmpty()) ? configured : cache;
        String usedKey = (key == null || key.isEmpty()) ? "test-key" : key;
        String usedValue = (value == null || value.isEmpty()) ? "{\"msg\":\"hello\"}" : value;

        res.put("remoteConnected", remoteCacheService.isConnected());
        res.put("targetCache", usedCache);
        res.put("key", usedKey);

        try {
            remoteCacheService.putEntity(usedCache, usedKey, usedValue);
            res.put("status", "ok");
        } catch (Throwable t) {
            res.put("status", "error");
            res.put("error", t.getMessage());
        }
        return res;
    }
}

