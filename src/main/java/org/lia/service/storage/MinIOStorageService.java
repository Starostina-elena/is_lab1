package org.lia.service.storage;

import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.GetObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.BucketExistsArgs;
import io.minio.errors.MinioException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;

@Service
public class MinIOStorageService {
    
    private static final Logger logger = LoggerFactory.getLogger(MinIOStorageService.class);
    
    private final MinioClient minioClient;
    
    @Value("${minio.bucket}")
    private String bucketName;

    public MinIOStorageService(MinioClient minioClient) {
        this.minioClient = minioClient;
    }

    public void uploadFile(String objectName, InputStream inputStream, long size, String contentType) throws Exception {
        try {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .stream(inputStream, size, -1)
                            .contentType(contentType)
                            .build()
            );
            // throw new RuntimeException("Simulated MinIO exception");
            logger.info("File uploaded successfully: {}", objectName);
        } catch (MinioException e) {
            logger.error("Error uploading file to MinIO: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to upload file to MinIO: " + e.getMessage(), e);
        }
    }

    public InputStream downloadFile(String objectName) throws Exception {
        try {
            return minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .build()
            );
        } catch (MinioException e) {
            logger.error("Error downloading file from MinIO: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to download file from MinIO: " + e.getMessage(), e);
        }
    }

    public void checkBucketExists() throws Exception {
        try {
            boolean exists = minioClient.bucketExists(
                    BucketExistsArgs.builder()
                            .bucket(bucketName)
                            .build()
            );
            if (!exists) {
                throw new RuntimeException("MinIO bucket does not exist: " + bucketName);
            }
            logger.info("MinIO bucket is available: {}", bucketName);
        } catch (MinioException e) {
            logger.error("Error checking MinIO bucket: {}", e.getMessage(), e);
            throw new RuntimeException("MinIO is not available: " + e.getMessage(), e);
        }
    }

    public void deleteFileByName(String name) throws Exception {
        minioClient.removeObject(
                io.minio.RemoveObjectArgs.builder()
                        .bucket(bucketName)
                        .object(name)
                        .build()
        );
        logger.info("File deleted successfully: {}", name);
    }
}
