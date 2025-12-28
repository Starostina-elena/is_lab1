package org.lia.controller;

import org.lia.imports.FileImportTask;
import org.lia.imports.ImportWithStorageTask;
import org.lia.imports.WorkerManager;
import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.lia.service.imports.ImportTransactionService;
import org.lia.service.imports.ImportProcessingService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/imports")
public class ImportController {
    private final WorkerManager workerManager;
    private final ImportOperationRepository importOperationRepository;
    private final ImportTransactionService importTransactionService;
    private final ImportProcessingService importProcessingService;

    public ImportController(WorkerManager workerManager, 
                          ImportOperationRepository importOperationRepository,
                          ImportTransactionService importTransactionService,
                          ImportProcessingService importProcessingService) {
        this.workerManager = workerManager;
        this.importOperationRepository = importOperationRepository;
        this.importTransactionService = importTransactionService;
        this.importProcessingService = importProcessingService;
    }

    @PostMapping("/upload")
    @ResponseBody
    public ResponseEntity<List<Long>> uploadFiles(@RequestParam("files") MultipartFile[] files) {
        List<Long> ids = new ArrayList<>();
        
        for (MultipartFile file : files) {
            try {
                String fileName = file.getOriginalFilename();
                byte[] content = file.getBytes();
                long fileSize = file.getSize();
                String contentType = file.getContentType() != null ? file.getContentType() : "application/json";
                
                String uniqueStorageName = UUID.randomUUID().toString() + "_" + fileName;
                
                ImportOperation operation = new ImportOperation();
                operation.setFileName(fileName);
                operation.setStorageObjectName(uniqueStorageName);
                operation.setStatus(ImportOperation.Status.IN_PROGRESS);
                operation.setCreatedAt(Instant.now());

                Long operationId;
                try {
                    ImportOperation savedOperation = importOperationRepository.save(operation);
                    operationId = savedOperation.getId();
                    ids.add(operationId);
                } catch (DataAccessException dbEx) {
                    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ids);
                }
                
                ImportWithStorageTask storageTask = new ImportWithStorageTask(
                    fileName, content, operationId, uniqueStorageName, fileSize, contentType
                );
                
                try {
                    workerManager.submitWithStorage(storageTask);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    operation.setStatus(ImportOperation.Status.FAILED);
                    operation.setFinishedAt(Instant.now());
                    operation.setErrorMessage("Interrupted while submitting task");
                    importOperationRepository.save(operation);
                    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ids);
                }
                
            } catch (IOException e) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ids);
            }
        }
        
        return ResponseEntity.accepted().body(ids);
    }

    @GetMapping("/history")
    @ResponseBody
    public Page<ImportOperation> history(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        Pageable p = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return importOperationRepository.findAll(p);
    }

    @GetMapping("/history_view")
    public String historyView() {
        return "import_history";
    }
}
