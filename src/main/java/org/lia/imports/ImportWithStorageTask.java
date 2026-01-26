package org.lia.imports;

public class ImportWithStorageTask extends FileImportTask {
    private final String storageObjectName;
    private final long fileSize;
    private final String contentType;

    public ImportWithStorageTask(String fileName, byte[] content, Long importOperationId, 
                                  String storageObjectName, long fileSize, String contentType) {
        super(fileName, content, importOperationId);
        this.storageObjectName = storageObjectName;
        this.fileSize = fileSize;
        this.contentType = contentType;
    }

    public String getStorageObjectName() {
        return storageObjectName;
    }

    public long getFileSize() {
        return fileSize;
    }

    public String getContentType() {
        return contentType;
    }
}
