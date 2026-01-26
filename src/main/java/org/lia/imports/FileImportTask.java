package org.lia.imports;

public class FileImportTask {
    private final String fileName;
    private final byte[] content;
    private final Long importOperationId;

    public FileImportTask(String fileName, byte[] content, Long importOperationId) {
        this.fileName = fileName;
        this.content = content;
        this.importOperationId = importOperationId;
    }
    
    public Long getId() {
        return importOperationId;
    }

    public String getFileName() {
        return fileName;
    }

    public byte[] getContent() {
        return content;
    }

    public Long getImportOperationId() {
        return importOperationId;
    }
}
