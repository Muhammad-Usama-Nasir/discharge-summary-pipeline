package com.clintech.demo.DTO;

public record PdfMetadata(String originalFilename, String contentType, long sizeBytes, String uploadedAt) {
}
