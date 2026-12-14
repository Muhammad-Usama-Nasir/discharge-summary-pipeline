package com.clintech.demo.DTO;

public record DecryptedPdf(PdfMetadata metadata, byte[] pdfBytes) {

}
