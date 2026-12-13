package com.clintech.demo.DTO;

import java.util.List;

import com.clintech.demo.Service.PdfInspectionService;

public record UploadResponse(Long documentId, List<PdfInspectionService.PageResult> pages) {
}
