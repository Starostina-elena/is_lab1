package org.lia.service.imports;

import org.lia.imports.FileImportTask;
import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.lia.service.storage.MinIOStorageService;
import org.lia.service.storage.TwoPhaseCommitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

    @Transactional(rollbackFor = Exception.class)
    public ImportOperation executeImportWithTwoPhaseCommit(
            Long operationId,
            String fileName,
            InputStream fileInputStream,
            long fileSize,
            String contentType,
            byte[] fileContent) throws Exception {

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
                ImportOperation op = importOperationRepository.findById(operationId)
                        .orElseThrow(() -> new RuntimeException("ImportOperation not found: " + operationId));
                op.setTransactionId(txId);
                importOperationRepository.save(op);
                logger.info("Database prepared for transaction: {}", txId);
            } catch (Exception e) {
                logger.error("[Postgres] err while reading operation from db for transaction: {}", txId, e);
                twoPhaseCommitService.markFailed(txId, e);
                return null;
            }

            try {
                minIOStorageService.checkBucketExists();
                logger.info("Storage prepared for transaction: {}", txId);
            } catch (Exception e) {
                logger.error("[MinIO] err while accessing MinIO bucket: {}", txId, e);
                throw new RuntimeException("MinIO storage is not available: " + e.getMessage(), e);
            }

            try {
                twoPhaseCommitService.markPrepareSuccess(txId);
                logger.info("[In-memory] marked as prepared: {}", txId);
            } catch (Exception e) {
                logger.error("[In-memory] err while marking transaction as prepared: {}", txId, e);
                throw new RuntimeException("In-memory storage error: " + e.getMessage(), e);
            }

            int processedCount;
            try {
                processedCount = processFile(fileName, fileContent);
                logger.info("[Busines-logic] Data processed: {} items", processedCount);
            } catch (Exception e) {
                logger.error("[Business-logic] err while processing file: {}", fileName, e);
                throw new RuntimeException("Business-logic error: " + e.getMessage(), e);
            }


            try {
                minIOStorageService.uploadFile(fileName, fileInputStream, fileSize, contentType);
                logger.info("[MinIO] File uploaded to MinIO: {}", fileName);
            } catch (Exception e) {
                logger.error("[MinIO] err while uploading file: {}", fileName, e);
                throw new RuntimeException("MinIO storage error: " + e.getMessage(), e);
            }


            ImportOperation importOp = null;
            try {
                importOp = importOperationRepository.findById(operationId)
                        .orElseThrow();
                importOp.setStatus(ImportOperation.Status.SUCCESS);
                importOp.setProcessedCount(processedCount);
                importOp.setFinishedAt(Instant.now());
                importOperationRepository.save(importOp);
                logger.info("[Postgres] Database committed: {} items imported", processedCount);
            } catch (Exception e) {
                logger.error("[Postgres] err while commiting for transation: {}", txId, e);
            }

            try {
                twoPhaseCommitService.markCompleted(txId);
                logger.info("[In-memory] marked as completed: {}", txId);
            } catch (Exception ex) {
                logger.error("[In-memory] markCompleted failed for tx {}", txId, ex);
            }

            return importOp;

        } catch (Exception e) {
            logger.error("Error during two-phase commit for transaction: {}", txId, e);
            twoPhaseCommitService.markFailed(txId, e);
            rollbackTransaction(operationId, txId);
            throw e;
        }
    }

    protected void rollbackTransaction(Long operationId, String txId) {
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

        try {
            minIOStorageService.deleteFileByName(twoPhaseCommitService.getMinIOFileName(txId));
            logger.info("[MinIO] file was deleted during rollback of transaction: {}", txId);
        } catch (Exception ex) {
            logger.error("[MinIO] err while deleting file from MinIO during rollback of transaction: {}", txId, ex);
        }

        try {
            twoPhaseCommitService.markRollback(txId);
        } catch (Exception ex) {
            logger.error("[In-memory] err while marking transaction as rollback in-memory: {}", txId, ex);
        }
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
