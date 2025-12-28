package org.lia.service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;


@Service
public class TwoPhaseCommitService {
    
    private static final Logger logger = LoggerFactory.getLogger(TwoPhaseCommitService.class);
    
    private final ConcurrentMap<String, TransactionState> transactionStates = new ConcurrentHashMap<>();

    public enum Phase {
        PREPARE, COMMIT, ROLLBACK, COMPLETED, FAILED
    }
    
    public static class TransactionState {
        public String transactionId;
        public Phase phase;
        public String fileName;
        public long fileSize;
        public Exception exception;
        public boolean fileUploaded;

        public TransactionState(String transactionId) {
            this.transactionId = transactionId;
            this.phase = Phase.PREPARE;
            this.fileUploaded = false;
        }
    }
    
    public String beginTransaction(String fileName, long fileSize) {
        String txId = UUID.randomUUID().toString();
        TransactionState state = new TransactionState(txId);
        state.fileName = fileName;
        state.fileSize = fileSize;
        transactionStates.put(txId, state);
        logger.info("Transaction started: {} for file: {}", txId, fileName);
        return txId;
    }
    
    public boolean markPrepareSuccess(String txId) {
        TransactionState state = transactionStates.get(txId);
        if (state == null) {
            logger.error("Transaction not found: {}", txId);
            return false;
        }
        state.phase = Phase.PREPARE;
        logger.info("Phase PREPARE marked as successful for transaction: {}", txId);
        return true;
    }

    public void markFailed(String txId, Exception e) {
        TransactionState state = transactionStates.get(txId);
        if (state == null) {
            logger.error("Transaction not found: {}", txId);
            return;
        }
        state.phase = Phase.FAILED;
        state.exception = e;
        logger.error("Transaction marked FAILED: {}", txId, e);
    }

    public void markFileUploaded(String txId) {
        TransactionState state = transactionStates.get(txId);
        if (state == null) return;
        state.fileUploaded = true;
        logger.info("Transaction {}: marked fileUploaded=true", txId);
    }

    public boolean isFileUploaded(String txId) {
        TransactionState state = transactionStates.get(txId);
        return state != null && state.fileUploaded;
    }

    public boolean markCompleted(String txId) {
        TransactionState state = transactionStates.get(txId);
        if (state == null) {
            logger.error("Transaction not found: {}", txId);
            return false;
        }
        state.phase = Phase.COMPLETED;
        logger.info("Transaction marked COMPLETED: {}", txId);
        return true;
    }

    public boolean markRollback(String txId) {
        TransactionState state = transactionStates.get(txId);
        if (state == null) {
            logger.error("Transaction not found: {}", txId);
            return false;
        }
        state.phase = Phase.ROLLBACK;
        logger.info("Transaction marked ROLLBACK: {}", txId);
        return true;
    }

    public TransactionState getTransactionState(String txId) {
        return transactionStates.get(txId);
    }

    public String getMinIOFileName(String txId) {
        TransactionState state = transactionStates.get(txId);
        if (state != null) {
            return state.fileName;
        }
        return null;
    }

    public void cleanupTransaction(String txId) {
        transactionStates.remove(txId);
        logger.info("Transaction cleaned up: {}", txId);
    }

    public int cleanupCompleted() {
        AtomicInteger removed = new AtomicInteger(0);
        transactionStates.entrySet().removeIf(e -> {
            boolean should = e.getValue() != null && e.getValue().phase == Phase.COMPLETED;
            if (should) {
                removed.incrementAndGet();
            }
            return should;
        });
        if (removed.get() > 0) {
            logger.info("Cleaned up {} completed transactions", removed.get());
        }
        return removed.get();
    }

    @Scheduled(fixedDelayString = "${twoPhase.cleanup.interval:60000}")
    public void scheduledCleanup() {
        try {
            cleanupCompleted();
        } catch (Throwable t) {
            logger.debug("scheduledCleanup failed: {}", t.getMessage());
        }
    }

    public java.util.Set<String> getAllTransactionIds() {
        return java.util.Collections.unmodifiableSet(transactionStates.keySet());
    }
}
