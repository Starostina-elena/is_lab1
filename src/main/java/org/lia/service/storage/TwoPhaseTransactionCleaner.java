package org.lia.service.storage;

import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.lia.service.storage.TwoPhaseCommitService.TransactionState;
import org.lia.service.storage.TwoPhaseCommitService.Phase;
import org.lia.service.storage.MinIOStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Set;

@Service
public class TwoPhaseTransactionCleaner {
    private static final Logger logger = LoggerFactory.getLogger(TwoPhaseTransactionCleaner.class);

    private final TwoPhaseCommitService twoPhaseCommitService;
    private final MinIOStorageService minIOStorageService;
    private final ImportOperationRepository importOperationRepository;

    public TwoPhaseTransactionCleaner(TwoPhaseCommitService twoPhaseCommitService,
                                      MinIOStorageService minIOStorageService,
                                      ImportOperationRepository importOperationRepository) {
        this.twoPhaseCommitService = twoPhaseCommitService;
        this.minIOStorageService = minIOStorageService;
        this.importOperationRepository = importOperationRepository;
    }

    @Scheduled(fixedDelayString = "${twoPhase.cleanup.retryInterval:60000}")
    public void cleanupFailedUploaded() {
        try {
            Set<String> ids = twoPhaseCommitService.getAllTransactionIds();
            for (String txId : ids) {
                try {
                    TransactionState st = twoPhaseCommitService.getTransactionState(txId);
                    if (st == null || st.phase != Phase.FAILED || !st.fileUploaded) {
                        continue;
                    }

                    String fileName = st.fileName;
                    if (fileName == null || fileName.isEmpty()) {
                        logger.debug("Cleaner: tx {} has no fileName, cleaning in-memory", txId);
                        twoPhaseCommitService.cleanupTransaction(txId);
                        continue;
                    }

                    logger.info("Cleaner: attempting cleanup for tx {} file={}", txId, fileName);
                    try {
                        minIOStorageService.deleteFileByName(fileName);
                        logger.info("Cleaner: deleted MinIO file {} for tx {}", fileName, txId);
                    } catch (Exception ex) {
                        logger.warn("Cleaner: failed to delete MinIO file {} for tx {}: {}", fileName, txId, ex.getMessage());
                        continue;
                    }

                    try {
                        importOperationRepository.findByTransactionId(txId).ifPresent(op -> {
                            op.setStatus(ImportOperation.Status.FAILED);
                            op.setFinishedAt(Instant.now());
                            importOperationRepository.save(op);
                        });
                    } catch (Exception ex) {
                        logger.warn("Cleaner: could not mark ImportOperation as FAILED for tx {}: {}", txId, ex.getMessage());
                    }

                    twoPhaseCommitService.cleanupTransaction(txId);
                    logger.info("Cleaner: cleaned in-memory tx {}", txId);
                } catch (Throwable inner) {
                    logger.debug("Cleaner: error while processing tx {}: {}", txId, inner.getMessage());
                }
            }
        } catch (Throwable t) {
            logger.debug("TwoPhaseTransactionCleaner failed: {}", t.getMessage());
        }
    }
}

