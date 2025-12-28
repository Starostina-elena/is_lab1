package org.lia.service.imports;

import org.lia.imports.FileImportTask;
import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.lia.service.storage.MinIOStorageService;
import org.lia.service.storage.TwoPhaseCommitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.time.Instant;

@Service
public class ImportTransactionService {

    private static final Logger logger = LoggerFactory.getLogger(ImportTransactionService.class);

    private final ImportOperationRepository importOperationRepository;
    private final MinIOStorageService minIOStorageService;
    private final TwoPhaseCommitService twoPhaseCommitService;
    private final ImportProcessingService processingService;
    private final TransactionTemplate transactionTemplate;

    public ImportTransactionService(
            ImportOperationRepository importOperationRepository,
            MinIOStorageService minIOStorageService,
            TwoPhaseCommitService twoPhaseCommitService,
            ImportProcessingService processingService,
            TransactionTemplate transactionTemplate) {
        this.transactionTemplate = transactionTemplate;
        this.importOperationRepository = importOperationRepository;
        this.minIOStorageService = minIOStorageService;
        this.twoPhaseCommitService = twoPhaseCommitService;
        this.processingService = processingService;
    }

    public ImportOperation executeImportWithTwoPhaseCommit(
            Long operationId,
            String fileName,
            InputStream fileInputStream,
            long fileSize,
            String contentType,
            byte[] fileContent) {

        String txId;
        try {
            txId = twoPhaseCommitService.beginTransaction(fileName, fileSize);
        } catch (Exception e) {
            logger.error("[In-memory] Failed to start transaction for file: {}", fileName, e);
            return null;
        }

        try {
            logger.info("Starting two phase commit for file: {}, operationId: {}", fileName, operationId);

            try {
                transactionTemplate.execute(status -> {
                    ImportOperation op = importOperationRepository.findById(operationId)
                            .orElseThrow(() -> new RuntimeException("ImportOperation not found: " + operationId));
                    op.setTransactionId(txId);
                    importOperationRepository.save(op);
                    return null;
                });
                logger.info("Database prepared for transaction: {}", txId);
            } catch (Exception e) {
                logger.error("[Postgres] err while reading operation from db for transaction: {}", txId, e);
                return null;
            }

            try {
                minIOStorageService.checkBucketExists();
                logger.info("[MinIO] Storage prepared for transaction: {}", txId);
            } catch (Exception e) {
                logger.error("[MinIO] err while accessing MinIO bucket: {}", txId, e);
                rollbackDBTransaction(operationId, txId);
                twoPhaseCommitService.markFailed(txId, e);
                return null;
            }

            try {
                twoPhaseCommitService.markPrepareSuccess(txId);
                logger.info("[In-memory] marked as prepared: {}", txId);
            } catch (Exception e) {
                logger.error("[In-memory] err while marking transaction as prepared: {}", txId, e);
                twoPhaseCommitService.markFailed(txId, e);
                rollbackTransaction(operationId, txId);
                return null;
            }

            int processedCount;
            try {
                processedCount = processFile(fileName, fileContent);
                logger.info("[Business-logic] Data processed: {} items", processedCount);
            } catch (Exception e) {
                logger.error("[Business-logic] err while processing file: {}", fileName, e);
                twoPhaseCommitService.markFailed(txId, e);
                rollbackTransaction(operationId, txId);
                return null;
            }

            try {
                minIOStorageService.uploadFile(fileName, fileInputStream, fileSize, contentType);
                logger.info("[MinIO] File uploaded to MinIO: {}", fileName);
                try {
                    twoPhaseCommitService.markFileUploaded(txId);
                } catch (Exception e) {
                    logger.warn("Could not mark fileUploaded for tx {}: {}", txId, e.getMessage());
                }
            } catch (Exception e) {
                logger.error("[MinIO] err while uploading file: {}", fileName, e);
                twoPhaseCommitService.markFailed(txId, e);
                rollbackTransaction(operationId, txId);
                return null;
            }

            try {
                transactionTemplate.execute(status -> {
                    ImportOperation op = importOperationRepository.findById(operationId).orElseThrow();
                    op.setStatus(ImportOperation.Status.SUCCESS);
                    op.setProcessedCount(processedCount);
                    op.setFinishedAt(Instant.now());
                    importOperationRepository.save(op);
                    return null;
                });
                logger.info("[Postgres] Database committed: {} items imported", processedCount);
            } catch (Exception e) {
                logger.error("[Postgres] err while committing final status for transaction: {}", txId, e);
                try {
                    rollbackTransaction(operationId, txId);
                } catch (Exception ex) {
                    logger.error("Error during rollback after DB failure: {}", ex.getMessage(), ex);
                }
                twoPhaseCommitService.markFailed(txId, e);
                return null;
            }

            try {
                twoPhaseCommitService.markCompleted(txId);
                logger.info("[In-memory] marked as completed: {}", txId);
            } catch (Exception e) {
                logger.error("[In-memory] markCompleted failed for tx {}", txId, e);
                twoPhaseCommitService.markFailed(txId, e);
                rollbackTransaction(operationId, txId);
                return null;
            }

            try {
                return importOperationRepository.findById(operationId).orElse(null);
            } catch (Exception e) {
                logger.warn("After finalize: err reading ImportOperation {}: {}", operationId, e.getMessage());
                return null;
            }

        } catch (Exception e) {
            logger.error("Error during two-phase commit for transaction: {}", e.getMessage(), e);
            try {
                twoPhaseCommitService.markFailed(txId, e);
            } catch (Exception ex) {
                logger.error("Error while marking failed: {}", ex.getMessage(), ex);
            }
            try {
                rollbackTransaction(operationId, txId);
            } catch (Exception ex) {
                logger.error("Error during rollbackTransaction for tx {}: {}", txId, ex.getMessage(), ex);
            }
            return null;
        }
    }

    private void rollbackDBTransaction(Long operationId, String txId) {
        try {
            transactionTemplate.execute(status -> {
                ImportOperation op = importOperationRepository.findById(operationId).orElse(null);
                if (op != null) {
                    op.setStatus(ImportOperation.Status.FAILED);
                    op.setFinishedAt(Instant.now());
                    importOperationRepository.save(op);
                }
                logger.info("[Postgres] db was rolled back for transaction: {}", txId);
                return null;
            });
        } catch (Exception ex) {
            logger.error("[Postgres] Error during rollback of transaction: {}", txId, ex);
        }
    }

    private void rollbackMinIOTransaction(String txId) {
        try {
            if (twoPhaseCommitService.isFileUploaded(txId)) {
                String name = twoPhaseCommitService.getMinIOFileName(txId);
                if (name != null && !name.isEmpty()) {
                    try {
                        minIOStorageService.deleteFileByName(name);
                        logger.info("[MinIO] file was deleted during rollback of transaction: {}", txId);
                    } catch (Exception ex) {
                        logger.error("[MinIO] err while deleting file from MinIO during rollback of transaction: {}", txId, ex);
                    }
                }
            } else {
                logger.debug("Skipping MinIO delete for tx {} because fileUploaded=false or unknown", txId);
            }
        } catch (Exception ex) {
            logger.error("[MinIO] err while deleting file from MinIO during rollback of transaction: {}", txId, ex);
        }
    }

    private void rollbackInMemoryTransaction(String txId) {
        try {
            twoPhaseCommitService.markRollback(txId);
            logger.info("[In-memory] transaction was marked as rollback: {}", txId);
        } catch (Exception ex) {
            logger.error("[In-memory] err while marking transaction as rollback in-memory: {}", txId, ex);
        }
    }

    protected void rollbackTransaction(Long operationId, String txId) {
        rollbackDBTransaction(operationId, txId);
        rollbackMinIOTransaction(txId);
        rollbackInMemoryTransaction(txId);
    }

    private int processFile(String fileName, byte[] content) throws Exception {
        FileImportTask task = new FileImportTask(fileName, content, null);
        if (fileName != null && fileName.toLowerCase().contains("person")) {
            return processingService.processPersonsWithoutStatus(task);
        } else {
            return processingService.processDragonsWithoutStatus(task);
        }
    }
}
