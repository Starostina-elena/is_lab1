package org.lia.web;

import org.lia.cache.RemoteCacheService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/cache")
public class CacheStatusController {
    private final RemoteCacheService remoteCacheService;

    public CacheStatusController(RemoteCacheService remoteCacheService) {
        this.remoteCacheService = remoteCacheService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        boolean connected = remoteCacheService.isConnected();
        return Map.of(
                "connected", connected,
                "message", connected ? "remote cache available" : "remote cache unavailable"
        );
    }
}

