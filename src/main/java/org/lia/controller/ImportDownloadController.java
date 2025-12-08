package org.lia.controller;

import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.lia.service.storage.MinIOStorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletResponse;
import java.io.InputStream;
import java.io.OutputStream;

@Controller
@RequestMapping("/api/import")
public class ImportDownloadController {
    
    private static final Logger logger = LoggerFactory.getLogger(ImportDownloadController.class);
    
    private final ImportOperationRepository importOperationRepository;
    private final MinIOStorageService minIOStorageService;
    
    public ImportDownloadController(ImportOperationRepository importOperationRepository,
                                    MinIOStorageService minIOStorageService) {
        this.importOperationRepository = importOperationRepository;
        this.minIOStorageService = minIOStorageService;
    }

    @GetMapping("/{importId}/download")
    public void downloadFile(@PathVariable Long importId, HttpServletResponse response) {
        try {
            ImportOperation importOp = importOperationRepository.findById(importId)
                    .orElse(null);
            
            if (importOp == null || importOp.getStorageObjectName() == null) {
                logger.warn("Import operation not found or no file attached: {}", importId);
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            
            String objectName = importOp.getStorageObjectName();
            String fileName = importOp.getFileName() != null ? importOp.getFileName() : "download.json";
            
            response.setContentType("application/octet-stream");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
            
            InputStream fileStream = minIOStorageService.downloadFile(objectName);
            OutputStream outputStream = response.getOutputStream();
            
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = fileStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
            }
            
            fileStream.close();
            outputStream.flush();
                    
        } catch (Exception e) {
            logger.error("Error downloading file for import {}: {}", importId, e.getMessage(), e);
            try {
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            } catch (Exception ex) {
                logger.error("Failed to send error response", ex);
            }
        }
    }
}
