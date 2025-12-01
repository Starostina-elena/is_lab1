package org.lia.imports;

import lombok.Getter;
import org.lia.service.imports.ImportProcessingService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class Worker {
    private final String name;
    private final java.util.concurrent.BlockingQueue<FileImportTask> queue;
    private final ImportProcessingService processingService;
    private final List<Thread> consumers = new ArrayList<>();
    @Getter
    private final int concurrency;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public Worker(String name, java.util.concurrent.BlockingQueue<FileImportTask> queue,
                  ImportProcessingService processingService, int concurrency) {
        this.name = name;
        this.queue = queue;
        this.processingService = processingService;
        this.concurrency = concurrency;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        for (int i = 0; i < concurrency; i++) {
            Thread t = new Thread(() -> {
                while (running.get() && !Thread.currentThread().isInterrupted()) {
                    try {
                        FileImportTask task = queue.take();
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

