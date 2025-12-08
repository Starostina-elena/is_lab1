package org.lia.service.imports;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.lia.dto.imports.*;
import org.lia.imports.FileImportTask;
import org.lia.models.imports.ImportOperation;
import org.lia.repository.imports.ImportOperationRepository;
import org.springframework.stereotype.Service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class ImportProcessingService {
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final ImportOperationRepository importOperationRepository;
    private final ImportSavingService importSavingService;

    public ImportProcessingService(ObjectMapper objectMapper, Validator validator,
                                   ImportOperationRepository importOperationRepository,
                                   ImportSavingService importSavingService) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.importOperationRepository = importOperationRepository;
        this.importSavingService = importSavingService;
    }

    public void process(FileImportTask task) {
        ImportOperation op = null;
        try {
            if (task.getImportOperationId() != null) {
                op = importOperationRepository.findById(task.getImportOperationId()).orElse(null);
                if (op != null) {
                    op.setStatus(ImportOperation.Status.IN_PROGRESS);
                    importOperationRepository.save(op);
                }
            }

            String fileName = task.getFileName() != null ? task.getFileName().toLowerCase() : "";

            if (fileName.contains("person")) {
                List<PersonImportDto> dtos = parsePersons(task);
                List<String> validationErrors = validateList(dtos);
                if (!validationErrors.isEmpty()) throw new IllegalArgumentException(String.join("; ", validationErrors));
                int saved = importSavingService.savePersonsTransactional(dtos);
                if (op != null) { op.setProcessedCount(saved); op.setStatus(ImportOperation.Status.SUCCESS); }
            } else {
                List<DragonImportDto> dtos = parseDragons(task);
                List<String> validationErrors = validateList(dtos);
                if (!validationErrors.isEmpty()) throw new IllegalArgumentException(String.join("; ", validationErrors));
                int saved = importSavingService.saveAllFromDtosTransactional(dtos);
                if (op != null) { op.setProcessedCount(saved); op.setStatus(ImportOperation.Status.SUCCESS); }
            }

        } catch (Exception e) {
            if (op != null) {
                op.setStatus(ImportOperation.Status.FAILED);
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String stack = sw.toString();
                if (stack.length() > 2000) stack = stack.substring(0, 2000) + "...";
                op.setErrorMessage(stack);
            }
        } finally {
            if (op != null) {
                op.setFinishedAt(Instant.now());
                importOperationRepository.save(op);
            }
        }
    }

    public int processWithoutStatusUpdate(FileImportTask task) throws Exception {
        String fileName = task.getFileName() != null ? task.getFileName().toLowerCase() : "";

        if (fileName.contains("person")) {
            List<PersonImportDto> dtos = parsePersons(task);
            List<String> validationErrors = validateList(dtos);
            if (!validationErrors.isEmpty()) {
                throw new IllegalArgumentException(String.join("; ", validationErrors));
            }
            return importSavingService.savePersonsTransactional(dtos);
        } else {
            List<DragonImportDto> dtos = parseDragons(task);
            List<String> validationErrors = validateList(dtos);
            if (!validationErrors.isEmpty()) {
                throw new IllegalArgumentException(String.join("; ", validationErrors));
            }
            return importSavingService.saveAllFromDtosTransactional(dtos);
        }
    }

    public int processPersonsWithoutStatus(FileImportTask task) throws Exception {
        List<PersonImportDto> dtos = parsePersons(task);
        List<String> validationErrors = validateList(dtos);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", validationErrors));
        }
        return importSavingService.savePersonsTransactional(dtos);
    }

    public int processDragonsWithoutStatus(FileImportTask task) throws Exception {
        List<DragonImportDto> dtos = parseDragons(task);
        List<String> validationErrors = validateList(dtos);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", validationErrors));
        }
        return importSavingService.saveAllFromDtosTransactional(dtos);
    }

    private List<DragonImportDto> parseDragons(FileImportTask task) throws IOException {
        byte[] content = task.getContent();
        try (ByteArrayInputStream in = new ByteArrayInputStream(content)) {
            return objectMapper.readValue(in, new TypeReference<List<DragonImportDto>>() {});
        }
    }

    private List<PersonImportDto> parsePersons(FileImportTask task) throws IOException {
        byte[] content = task.getContent();
        try (ByteArrayInputStream in = new ByteArrayInputStream(content)) {
            return objectMapper.readValue(in, new TypeReference<List<PersonImportDto>>() {});
        }
    }

    private <T> List<String> validateList(List<T> dtos) {
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < dtos.size(); i++) {
            Set<ConstraintViolation<T>> viol = validator.validate(dtos.get(i));
            for (ConstraintViolation<T> v : viol) {
                errors.add("record " + (i+1) + ": " + v.getPropertyPath() + " " + v.getMessage());
            }
        }
        return errors;
    }
}
