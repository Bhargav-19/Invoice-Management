package com.example.invoice_service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import com.example.invoice_dto.FileUploadResponseDTO;
import com.example.invoice_exception.FileDownloadException;
import com.example.invoice_exception.FileMetadataNotFoundException;
import com.example.invoice_exception.FileUploadException;
import com.example.invoice_exception.InvalidFileException;
import com.example.invoice_model.FileMetadata;
import com.example.invoice_repository.FileRepository;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Service
public class FileStorageService {

    private static final Logger logger =
            LoggerFactory.getLogger(FileStorageService.class);
    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";
    private static final int MAX_USERNAME_LENGTH = 100;
    private static final int MAX_FILENAME_LENGTH = 255;

    private final S3Client s3Client;
    private final FileRepository fileRepository;
    private final String bucketName;
    private final long maxFileSizeBytes;

    public FileStorageService(
            S3Client s3Client,
            FileRepository fileRepository,
            @Value("${aws.s3.bucket-name}") String bucketName,
            @Value("${spring.servlet.multipart.max-file-size:10MB}") String maxFileSize) {
        this.s3Client = s3Client;
        this.fileRepository = fileRepository;
        this.bucketName = bucketName;
        this.maxFileSizeBytes = DataSize.parse(maxFileSize).toBytes();
    }

    public FileUploadResponseDTO upload(
            String username,
            String filename,
            MultipartFile file) {

        String validatedUsername = validateUsername(username);
        String validatedFilename = validateFilename(filename);
        validateFile(file);

        String s3Key = "invoice-files/" + validatedFilename;
        String contentType = resolveContentType(file);
        uploadToS3(file, s3Key, contentType);

        FileMetadata metadata = new FileMetadata();
        metadata.setUsername(validatedUsername);
        metadata.setOriginalFilename(validatedFilename);
        metadata.setS3Key(s3Key);
        metadata.setBucketName(bucketName);
        metadata.setContentType(contentType);
        metadata.setFileSize(file.getSize());
        metadata.setUploadedAt(LocalDateTime.now(ZoneOffset.UTC));

        FileMetadata savedMetadata;
        try {
            savedMetadata = fileRepository.save(metadata);
        } catch (DataAccessException persistenceFailure) {
            deleteUploadedObject(s3Key, persistenceFailure);
            throw new FileUploadException(
                    "The uploaded file metadata could not be saved.",
                    persistenceFailure
            );
        }

        logger.atInfo()
                .addKeyValue("eventName", "file_uploaded")
                .addKeyValue("metadataId", savedMetadata.getId())
                .addKeyValue("fileSize", savedMetadata.getFileSize())
                .log("File uploaded to object storage and metadata saved");

        return new FileUploadResponseDTO(
                savedMetadata.getId(),
                savedMetadata.getUsername(),
                savedMetadata.getOriginalFilename(),
                savedMetadata.getS3Key(),
                savedMetadata.getBucketName(),
                savedMetadata.getContentType(),
                savedMetadata.getFileSize(),
                savedMetadata.getUploadedAt()
        );
    }

    public DownloadedFile download(long metadataId) {
        FileMetadata metadata = fileRepository.findById(metadataId)
                .orElseThrow(() -> new FileMetadataNotFoundException(
                        "File not found with ID: " + metadataId
                ));

        try {
            ResponseInputStream<GetObjectResponse> content = s3Client.getObject(
                    GetObjectRequest.builder()
                            .bucket(metadata.getBucketName())
                            .key(metadata.getS3Key())
                            .build()
            );
            return new DownloadedFile(metadata, content);
        } catch (NoSuchKeyException exception) {
            throw new FileMetadataNotFoundException(
                    "File content not found in object storage for ID: " + metadataId
            );
        } catch (SdkException exception) {
            throw new FileDownloadException(
                    "The file could not be retrieved from object storage.",
                    exception
            );
        }
    }

    private String validateUsername(String username) {
        String value = username == null ? "" : username.trim();
        if (value.isEmpty()
                || value.length() > MAX_USERNAME_LENGTH
                || containsControlCharacter(value)) {
            throw new InvalidFileException(
                    "username must contain 1 to 100 valid characters."
            );
        }
        return value;
    }

    private String validateFilename(String filename) {
        String value = filename == null ? "" : filename.trim();
        if (value.isEmpty()
                || value.length() > MAX_FILENAME_LENGTH
                || value.contains("/")
                || value.contains("\\")
                || containsControlCharacter(value)) {
            throw new InvalidFileException(
                    "filename must be a simple filename up to 255 characters."
            );
        }
        return value;
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("file must not be empty.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new InvalidFileException(
                    "The uploaded file exceeds the maximum allowed size."
            );
        }
    }

    private String resolveContentType(MultipartFile file) {
        String contentType = file.getContentType();
        return contentType == null || contentType.isBlank()
                ? DEFAULT_CONTENT_TYPE
                : contentType;
    }

    private void uploadToS3(
            MultipartFile file,
            String s3Key,
            String contentType) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .contentType(contentType)
                .contentLength(file.getSize())
                .build();

        try (InputStream inputStream = file.getInputStream()) {
            s3Client.putObject(
                    request,
                    RequestBody.fromInputStream(inputStream, file.getSize())
            );
        } catch (IOException | SdkException exception) {
            throw new FileUploadException(
                    "The file could not be uploaded to object storage.",
                    exception
            );
        }
    }

    private void deleteUploadedObject(
            String s3Key,
            DataAccessException persistenceFailure) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(s3Key)
                    .build());
        } catch (SdkException cleanupFailure) {
            persistenceFailure.addSuppressed(cleanupFailure);
            logger.atError()
                    .addKeyValue("eventName", "s3_cleanup_failed")
                    .setCause(cleanupFailure)
                    .log("Could not remove the uploaded object after metadata persistence failed");
        }
    }

    private boolean containsControlCharacter(String value) {
        return value.codePoints().anyMatch(Character::isISOControl);
    }

    public record DownloadedFile(
            FileMetadata metadata,
            ResponseInputStream<GetObjectResponse> content) implements AutoCloseable {

        @Override
        public void close() throws IOException {
            content.close();
        }
    }
}
