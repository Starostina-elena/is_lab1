package org.lia.imports;

import lombok.Getter;
import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.lia.service.imports.ImportProcessingService;
import org.lia.service.imports.ImportTransactionService;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

public class StorageWorker {
    private final String name;
    private final BlockingQueue<ImportWithStorageTask> queue;
    private final ImportTransactionService transactionService;
    private final ImportProcessingService processingService;
    private final ImportOperationRepository importOperationRepository;
    private final List<Thread> consumers = new ArrayList<>();
    @Getter
    private final int concurrency;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Logger logger;

    public StorageWorker(String name, BlockingQueue<ImportWithStorageTask> queue,
                         ImportTransactionService transactionService,
                         ImportProcessingService processingService,
                         ImportOperationRepository importOperationRepository,
                         int concurrency) {
        this.name = name;
        this.queue = queue;
        this.transactionService = transactionService;
        this.processingService = processingService;
        this.importOperationRepository = importOperationRepository;
        this.concurrency = concurrency;
        this.logger = Logger.getLogger(this.getClass().getName());
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        for (int i = 0; i < concurrency; i++) {
            logger.log(Level.INFO, "StorageWorker " + name + " thread " + i + " started");
            int finalI = i;
            Thread t = new Thread(() -> {
                while (running.get() && !Thread.currentThread().isInterrupted()) {
                    try {
                        ImportWithStorageTask task = queue.take();
                        logger.log(Level.INFO, "StorageWorker " + name + " thread " + finalI + 
                                   " processing task " + task.getId());
                        processTask(task);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                }
            }, name + "-storage-consumer-" + i);
            t.start();
            consumers.add(t);
        }
    }

    private void processTask(ImportWithStorageTask task) {
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(task.getContent());
            
            transactionService.executeImportWithTwoPhaseCommit(
                task.getImportOperationId(),
                task.getStorageObjectName(),
                inputStream,
                task.getFileSize(),
                task.getContentType(),
                () -> {
                    FileImportTask simpleTask = new FileImportTask(
                        task.getFileName(), 
                        task.getContent(), 
                        null
                    );
                    return processingService.processWithoutStatusUpdate(simpleTask);
                }
            );
        } catch (Exception e) {
            try {
                ImportOperation failedOp = importOperationRepository
                    .findById(task.getImportOperationId())
                    .orElse(null);
                if (failedOp != null) {
                    failedOp.setStatus(ImportOperation.Status.FAILED);
                    failedOp.setFinishedAt(Instant.now());
                    failedOp.setErrorMessage(e.getMessage() != null ? 
                        e.getMessage() : e.getClass().getSimpleName());
                    importOperationRepository.save(failedOp);
                }
            } catch (Exception ex) {
                ex.printStackTrace();
            }
            e.printStackTrace();
        }
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) return;
        logger.log(Level.INFO, "Stopping StorageWorker " + name);
        for (Thread t : consumers) {
            t.interrupt();
        }
        for (Thread t : consumers) {
            try {
                t.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        consumers.clear();
    }

    public boolean isRunning() {
        return running.get();
    }
}
