
package com.clintech.demo.Controller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.clintech.demo.DTO.DecryptedPdf;
import com.clintech.demo.DTO.PageResult;
import com.clintech.demo.DTO.PdfMetadata;
import com.clintech.demo.DTO.UploadResponse;
import com.clintech.demo.Service.EncryptionService;
import com.clintech.demo.Service.GroqDocumentClient;
import com.clintech.demo.Service.PdfInspectionService;

@RestController
@RequestMapping("/api")
public class PdfController {

    private final GroqDocumentClient groqDocClient;
    private final PdfInspectionService pdfInspectionService;
    private final EncryptionService encryptionService;
    private final boolean groqConfigured;

    public PdfController(
            GroqDocumentClient groqDocClient,
            PdfInspectionService pdfInspectionService,
            EncryptionService encryptionService,
            @Value("${groq.api-key:}") String groqApiKey) {
        this.groqDocClient = groqDocClient;
        this.pdfInspectionService = pdfInspectionService;
        this.encryptionService = encryptionService;
        this.groqConfigured = !groqApiKey.isBlank();
    }

    @GetMapping("/test")
    public String test() {
        return "Hello, World!";
    }

    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResponse uploadDocument(
            @RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a PDF");
        }
        byte[] pdfBytes = file.getBytes();
        List<PageResult> inspectedPages = pdfInspectionService.inspect(pdfBytes);
        boolean needsOcr = inspectedPages.stream().anyMatch(PageResult::needsOcr);
        if (needsOcr && !groqConfigured) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "This PDF needs OCR, but the Groq API key is missing");
        }
        Long documentId = encryptionService.savePdf(
                10001L, pdfBytes, file.getOriginalFilename());
        List<PageResult> pages = needsOcr
                ? readScannedPages(pdfBytes, inspectedPages)
                : inspectedPages;
        var extraction = groqConfigured
                ? groqDocClient.extractClinicalFields(pages)
                : null;
        return new UploadResponse(documentId, pages, extraction);
    }

    private List<PageResult> readScannedPages(
            byte[] pdfBytes, List<PageResult> inspectedPages) throws IOException {
        List<PageResult> pages = new ArrayList<>(inspectedPages.size());
        try (PDDocument pdf = Loader.loadPDF(pdfBytes)) {
            PDFRenderer renderer = new PDFRenderer(pdf);
            for (PageResult page : inspectedPages) {
                if (!page.needsOcr()) {
                    pages.add(page);
                    continue;
                }
                var image = renderer.renderImageWithDPI(
                        page.pageNumber() - 1, 150, ImageType.RGB);
                byte[] pngBytes;
                try (var output = new ByteArrayOutputStream()) {
                    if (!ImageIO.write(image, "png", output)) {
                        throw new IOException("Could not encode PDF page as PNG");
                    }
                    pngBytes = output.toByteArray();
                } finally {
                    image.flush();
                }
                String text = groqDocClient.readImage(
                        pngBytes, MediaType.IMAGE_PNG_VALUE);
                pages.add(new PageResult(page.pageNumber(), text, true));
            }
        }

        return pages;
    }

    @GetMapping(path = "/metadata/{documentId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PdfMetadata> viewMetadata(
            @PathVariable("documentId") long documentId) throws IOException {
        DecryptedPdf document = encryptionService.decryptPdf(documentId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(document.metadata());
    }

    @GetMapping(path = "/download/{documentId}", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable("documentId") long documentId) throws IOException {
        DecryptedPdf document = encryptionService.decryptPdf(documentId);
        String disposition = ContentDisposition.attachment()
                .filename("document-" + documentId + ".pdf")
                .build()
                .toString();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(document.pdfBytes().length)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(document.pdfBytes());
    }
}