package com.clintech.demo.DTO;

import java.util.List;

public record UploadResponse(
        Long documentId,
        List<PageResult> pages,
        ClinicalExtraction extraction) {}
