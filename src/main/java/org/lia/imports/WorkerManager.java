package org.lia.imports;

import org.lia.service.imports.ImportProcessingService;
import org.lia.service.imports.ImportTransactionService;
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
    private final BlockingQueue<ImportWithStorageTask> storageQueue;
    private final List<Worker> workers = new CopyOnWriteArrayList<>();
    private final List<StorageWorker> storageWorkers = new CopyOnWriteArrayList<>();
    private final ImportProcessingService processingService;
    private final ImportTransactionService transactionService;
    private final ImportOperationRepository importOperationRepository;
    private final ScheduledExecutorService scaler = new ScheduledThreadPoolExecutor(1);

    private final int maxTotalConcurrency;
    private final int perWorkerBase;
    private final int minWorkers;
    private final int queueCapacity;

    private final java.util.logging.Logger logger;

    public WorkerManager(ImportProcessingService processingService,
                         ImportTransactionService transactionService,
                         ImportOperationRepository importOperationRepository,
                         @Value("${import.maxTotalConcurrency:15}") int maxTotal,
                         @Value("${import.perWorkerBase:3}") int perWorkerBase,
                         @Value("${import.minWorkers:1}") int minWorkers,
                         @Value("${import.queueCapacity:1000}") int queueCapacity) {
        this.processingService = processingService;
        this.transactionService = transactionService;
        this.importOperationRepository = importOperationRepository;
        this.maxTotalConcurrency = maxTotal;
        this.perWorkerBase = perWorkerBase;
        this.minWorkers = minWorkers;
        this.queueCapacity = queueCapacity;
        this.queue = new LinkedBlockingQueue<>(queueCapacity);
        this.storageQueue = new LinkedBlockingQueue<>(queueCapacity);
        this.logger = java.util.logging.Logger.getLogger(this.getClass().getName());

    }

    @PostConstruct
    public void init() {
        for (int i = 0; i < minWorkers; i++) {
            addWorker();
            addStorageWorker();
        }
        scaler.scheduleAtFixedRate(this::reconcileWorkers, 2, 2, TimeUnit.SECONDS);
    }

    public void submit(FileImportTask task) throws InterruptedException {
        queue.put(task);
    }
    
    public void submitWithStorage(ImportWithStorageTask task) throws InterruptedException {
        storageQueue.put(task);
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
    
    private synchronized void addStorageWorker() {
        int currentConsumers = storageWorkers.stream().mapToInt(StorageWorker::getConcurrency).sum();
        if (currentConsumers >= maxTotalConcurrency) return;
        int remaining = maxTotalConcurrency - currentConsumers;
        int assign = Math.min(perWorkerBase, remaining);
        if (assign <= 0) return;
        this.logger.log(Level.INFO, "Adding storage worker " + storageWorkers.size());
        StorageWorker w = new StorageWorker("storage-worker-" + storageWorkers.size(), 
            storageQueue, transactionService, processingService, importOperationRepository, assign);
        w.start();
        storageWorkers.add(w);
    }

    private synchronized void removeWorker() {
        if (workers.size() <= minWorkers) return;
        this.logger.log(Level.INFO, "Worker removing");
        Worker w = workers.remove(workers.size() - 1);
        w.stop();
    }
    
    private synchronized void removeStorageWorker() {
        if (storageWorkers.size() <= minWorkers) return;
        this.logger.log(Level.INFO, "Storage worker removing");
        StorageWorker w = storageWorkers.remove(storageWorkers.size() - 1);
        w.stop();
    }

    private void reconcileWorkers() {
        try {
            int queueSize = queue.size();
            int currentWorkers = workers.size();
            int currentConsumers = workers.stream().mapToInt(Worker::getConcurrency).sum();
            if (queueSize > currentConsumers && currentConsumers < maxTotalConcurrency) {
                addWorker();
            } else if (queueSize == 0 && currentWorkers > minWorkers) {
                removeWorker();
            }
            
            int storageQueueSize = storageQueue.size();
            int currentStorageWorkers = storageWorkers.size();
            int currentStorageConsumers = storageWorkers.stream().mapToInt(StorageWorker::getConcurrency).sum();
            if (storageQueueSize > currentStorageConsumers && currentStorageConsumers < maxTotalConcurrency) {
                addStorageWorker();
            } else if (storageQueueSize == 0 && currentStorageWorkers > minWorkers) {
                removeStorageWorker();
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
        for (StorageWorker w : new ArrayList<>(storageWorkers)) {
            w.stop();
        }
        storageWorkers.clear();
    }
}

