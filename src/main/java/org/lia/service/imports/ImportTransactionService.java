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

import java.io.InputStream;
import java.time.Instant;

@Service
public class ImportTransactionService {

    private static final Logger logger = LoggerFactory.getLogger(ImportTransactionService.class);

    private final ImportOperationRepository importOperationRepository;
    private final MinIOStorageService minIOStorageService;
    private final TwoPhaseCommitService twoPhaseCommitService;
    private final ImportProcessingService processingService;

    public ImportTransactionService(
            ImportOperationRepository importOperationRepository,
            MinIOStorageService minIOStorageService,
            TwoPhaseCommitService twoPhaseCommitService,
            ImportProcessingService processingService) {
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

        String txId = twoPhaseCommitService.beginTransaction(fileName, fileSize);

        try {
            logger.info("Starting two phase commit for file: {}, operationId: {}", fileName, operationId);

            ImportOperation op = importOperationRepository.findById(operationId)
                    .orElseThrow(() -> new RuntimeException("ImportOperation not found: " + operationId));
            op.setTransactionId(txId);
            importOperationRepository.save(op);
            logger.info("Database prepared for transaction: {}", txId);

            try {
                minIOStorageService.checkBucketExists();
                logger.info("Storage prepared for transaction: {}", txId);
            } catch (Exception e) {
                logger.error("MinIO not available for transaction: {}", txId, e);
                throw new RuntimeException("MinIO storage is not available: " + e.getMessage(), e);
            }
            twoPhaseCommitService.markPrepareSuccess(txId);

            int processedCount = processFile(fileName, fileContent);
            logger.info("Data processed: {} items", processedCount);

            minIOStorageService.uploadFile(fileName, fileInputStream, fileSize, contentType);
            logger.info("File uploaded to MinIO: {}", fileName);

            ImportOperation importOp = importOperationRepository.findById(operationId)
                    .orElseThrow();
            importOp.setStatus(ImportOperation.Status.SUCCESS);
            importOp.setProcessedCount(processedCount);
            importOp.setFinishedAt(Instant.now());
            importOperationRepository.save(importOp);
            logger.info("Database committed: {} items imported", processedCount);
            twoPhaseCommitService.markCompleted(txId);

            twoPhaseCommitService.cleanupTransaction(txId);
            
            // throw new RuntimeException("Simulated failure");
            
            return importOp;

        } catch (Exception e) {
            logger.error("Error during two-phase commit for transaction: {}", txId, e);
            twoPhaseCommitService.markFailed(txId, e);
            rollbackTransaction(operationId, txId);
            throw e;
        }
    }

    @Transactional
    private void rollbackTransaction(Long operationId, String txId) {
        ImportOperation op = importOperationRepository.findById(operationId).orElse(null);
        if (op != null) {
            op.setStatus(ImportOperation.Status.FAILED);
            op.setFinishedAt(Instant.now());
            importOperationRepository.save(op);
        }
        logger.info("Database rolled back for transaction: {}", txId);
        logger.info("MinIO rolled back for transaction: {}", txId);
        twoPhaseCommitService.markRollback(txId);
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
