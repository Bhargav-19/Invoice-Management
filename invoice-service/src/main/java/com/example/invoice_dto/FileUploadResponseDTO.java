package com.example.invoice_dto;

import java.time.LocalDateTime;

public record FileUploadResponseDTO(
        Long id,
        String username,
        String filename,
        String s3Key,
        String bucketName,
        String contentType,
        Long fileSize,
        LocalDateTime uploadedAt) {
}
