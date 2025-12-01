package org.lia.controller;

import org.lia.imports.FileImportTask;
import org.lia.imports.WorkerManager;
import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Controller
@RequestMapping("/imports")
public class ImportController {
    private final WorkerManager workerManager;
    private final ImportOperationRepository importOperationRepository;

    public ImportController(WorkerManager workerManager, ImportOperationRepository importOperationRepository) {
        this.workerManager = workerManager;
        this.importOperationRepository = importOperationRepository;
    }

    @PostMapping("/upload")
    @ResponseBody
    public ResponseEntity<List<Long>> uploadFiles(@RequestParam("files") MultipartFile[] files) {
        List<Long> ids = new ArrayList<>();
        for (MultipartFile file : files) {
            try {
                byte[] content = file.getBytes();
                ImportOperation op = new ImportOperation(file.getOriginalFilename(), Instant.now(), ImportOperation.Status.PENDING);
                op = importOperationRepository.save(op);
                ids.add(op.getId());
                FileImportTask task = new FileImportTask(file.getOriginalFilename(), content, op.getId());
                try {
                    workerManager.submit(task);
                } catch (InterruptedException e) {
                    op.setStatus(ImportOperation.Status.FAILED);
                    op.setErrorMessage("Interrupted while submitting");
                    op.setFinishedAt(Instant.now());
                    importOperationRepository.save(op);
                    Thread.currentThread().interrupt();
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
        Pageable p = PageRequest.of(page, size);
        return importOperationRepository.findAll(p);
    }

    @GetMapping("/history_view")
    public String historyView() {
        return "import_history";
    }
}
