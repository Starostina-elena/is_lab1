package org.lia.service;

import org.lia.models.dragon.DragonCave;
import org.lia.repository.DragonCaveRepository;
import org.lia.cache.RemoteCacheService;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class DragonCaveService {
    private final DragonCaveRepository dragonCaveRepository;
    private final NotificationService notificationService;
    private final RemoteCacheService remoteCacheService;

    public DragonCaveService(DragonCaveRepository dragonCaveRepository, NotificationService notificationService, RemoteCacheService remoteCacheService) {
        this.dragonCaveRepository = dragonCaveRepository;
        this.notificationService = notificationService;
        this.remoteCacheService = remoteCacheService;
    }

    public DragonCave saveDragonCave(DragonCave dragonCave) {
        DragonCave saved = dragonCaveRepository.save(dragonCave);
        try {
            String region = saved.getClass().getName();
            String key = String.valueOf(saved.getId());
            remoteCacheService.putEntity(region, key, saved);
            //remoteCacheService.putEntity(null, key, saved);
        } catch (Throwable ignored) {}
        notificationService.sendReload("dragon_caves");
        return saved;
    }

    public Page<DragonCave> getDragonCavesPaged(Pageable pageable) {
        return dragonCaveRepository.findAll(pageable);
    }

    public long count() {
        return dragonCaveRepository.count();
    }

    public DragonCave findById(Long id) {
        return dragonCaveRepository.findById(id).orElse(null);
    }

    public void deleteById(Long id) {
        dragonCaveRepository.deleteById(id);
        notificationService.sendReload("dragon_caves");
    }

    public Iterable<DragonCave> findAll() {
        return dragonCaveRepository.findAll();
    }
}