package org.lia.imports;

import lombok.Getter;
import org.lia.service.imports.ImportProcessingService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

import static java.lang.Thread.sleep;

public class Worker {
    private final String name;
    private final java.util.concurrent.BlockingQueue<FileImportTask> queue;
    private final ImportProcessingService processingService;
    private final List<Thread> consumers = new ArrayList<>();
    @Getter
    private final int concurrency;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final java.util.logging.Logger logger;

    public Worker(String name, java.util.concurrent.BlockingQueue<FileImportTask> queue,
                  ImportProcessingService processingService, int concurrency) {
        this.name = name;
        this.queue = queue;
        this.processingService = processingService;
        this.concurrency = concurrency;
        this.logger = java.util.logging.Logger.getLogger(this.getClass().getName());
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        for (int i = 0; i < concurrency; i++) {
            this.logger.log(Level.INFO, "Worker " + name + " thread " + i + " started");
            int finalI = i;
            Thread t = new Thread(() -> {
                while (running.get() && !Thread.currentThread().isInterrupted()) {
                    try {
                        FileImportTask task = queue.take();
                        this.logger.log(Level.INFO, "Worker " + name + " thread " + finalI + " processing task " + task.getId());
                        processingService.process(task);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                }
            }, name + "-consumer-" + i);
            t.setDaemon(true);
            consumers.add(t);
            t.start();
        }
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) return;
        for (Thread t : consumers) t.interrupt();
        consumers.clear();
    }

    public boolean isRunning() {
        return running.get();
    }

}

