package org.lia.imports;

import org.lia.service.imports.ImportProcessingService;
import org.lia.repository.imports.ImportOperationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

@Component
public class WorkerManager {
    private final BlockingQueue<FileImportTask> queue;
    private final List<Worker> workers = new CopyOnWriteArrayList<>();
    private final ImportProcessingService processingService;
    private final ImportOperationRepository importOperationRepository;
    private final ScheduledExecutorService scaler = new ScheduledThreadPoolExecutor(1);

    private final int maxTotalConcurrency;
    private final int perWorkerBase;
    private final int minWorkers;
    private final int queueCapacity;

    private final java.util.logging.Logger logger;

    public WorkerManager(ImportProcessingService processingService,
                         ImportOperationRepository importOperationRepository,
                         @Value("${import.maxTotalConcurrency:15}") int maxTotal,
                         @Value("${import.perWorkerBase:3}") int perWorkerBase,
                         @Value("${import.minWorkers:1}") int minWorkers,
                         @Value("${import.queueCapacity:1000}") int queueCapacity) {
        this.processingService = processingService;
        this.importOperationRepository = importOperationRepository;
        this.maxTotalConcurrency = maxTotal;
        this.perWorkerBase = perWorkerBase;
        this.minWorkers = minWorkers;
        this.queueCapacity = queueCapacity;
        this.queue = new LinkedBlockingQueue<>(queueCapacity);
        this.logger = java.util.logging.Logger.getLogger(this.getClass().getName());

    }

    @PostConstruct
    public void init() {
        for (int i = 0; i < minWorkers; i++) addWorker();
        scaler.scheduleAtFixedRate(this::reconcileWorkers, 2, 2, TimeUnit.SECONDS);
    }

    public void submit(FileImportTask task) throws InterruptedException {
        queue.put(task);
    }

    private synchronized void addWorker() {
        int currentConsumers = workers.stream().mapToInt(Worker::getConcurrency).sum();
        if (currentConsumers >= maxTotalConcurrency) return;
        int remaining = maxTotalConcurrency - currentConsumers;
        int assign = Math.min(perWorkerBase, remaining);
        if (assign <= 0) return;
        this.logger.log(Level.INFO, "Adding worker " + workers.size());
        Worker w = new Worker("worker-" + workers.size(), queue, processingService, assign);
        w.start();
        workers.add(w);
    }

    private synchronized void removeWorker() {
        if (workers.size() <= minWorkers) return;
        this.logger.log(Level.INFO, "Worker removing");
        Worker w = workers.remove(workers.size() - 1);
        w.stop();
    }

    private void reconcileWorkers() {
        try {
            int queueSize = queue.size();
            int currentWorkers = workers.size();
            int currentConsumers = workers.stream().mapToInt(Worker::getConcurrency).sum();
            if (queueSize > currentConsumers && currentConsumers < maxTotalConcurrency) {
                addWorker();
                return;
            }
            if (queueSize == 0 && currentWorkers > minWorkers) {
                removeWorker();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @PreDestroy
    public void shutdown() {
        scaler.shutdownNow();
        for (Worker w : new ArrayList<>(workers)) {
            w.stop();
        }
        workers.clear();
    }
}

