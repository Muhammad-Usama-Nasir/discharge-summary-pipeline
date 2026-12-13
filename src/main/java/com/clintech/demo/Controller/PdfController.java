package com.clintech.demo.Controller;

import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.clintech.demo.DTO.PdfMetadata;
import com.clintech.demo.DTO.UploadResponse;
import com.clintech.demo.Service.EncryptionService;
import com.clintech.demo.Service.EncryptionService.DecryptedPdf;
import com.clintech.demo.Service.GroqDocumentClient;
import com.clintech.demo.Service.PdfInspectionService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;

@RestController
@RequestMapping("/api")
public class PdfController {

    private GroqDocumentClient groqDocClient;
    private PdfInspectionService pdfInspectionService;
    private EncryptionService encryptionService;

    public PdfController(GroqDocumentClient groqDocClient, PdfInspectionService pdfInspectionService,
            EncryptionService encryptionService) {
        this.groqDocClient = groqDocClient;
        this.pdfInspectionService = pdfInspectionService;
        this.encryptionService = encryptionService;
    }

    @GetMapping("/test")
    public String test() {
        return "Hello, World!";
    }

    @SuppressWarnings("null")
    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResponse uploadDocument(@RequestParam("file") MultipartFile file) throws IOException {

        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a PDF");
        }

        byte[] bytes = file.getBytes();

        List<PdfInspectionService.PageResult> inspectedPages = pdfInspectionService.inspect(bytes);

        Long documentId = encryptionService.savePdf(10001L, bytes, file.getOriginalFilename());

        if (inspectedPages.stream().noneMatch(PdfInspectionService.PageResult::needsOcr)) {
            return new UploadResponse(documentId, inspectedPages);
        }

        List<PdfInspectionService.PageResult> results = new ArrayList<>(inspectedPages.size());

        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            PDFRenderer renderer = new PDFRenderer(pdf);

            for (PdfInspectionService.PageResult page : inspectedPages) {
                if (!page.needsOcr()) {
                    results.add(page);
                    continue;
                }

                var image = renderer.renderImageWithDPI(page.pageNumber() - 1, 200, ImageType.RGB);

                byte[] pngBytes;
                try (var output = new ByteArrayOutputStream()) {
                    ImageIO.write(image, "png", output);
                    pngBytes = output.toByteArray();
                } finally {
                    image.flush();
                }

                String text = groqDocClient.readImage(pngBytes, MediaType.IMAGE_PNG_VALUE);
                results.add(new PdfInspectionService.PageResult(page.pageNumber(), text, true));
            }
        }

        return new UploadResponse(documentId, results);
    }

    @GetMapping(path = "/metadata/{documentId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PdfMetadata> viewMetadata(@PathVariable("documentId") long documentId) throws IOException {
        DecryptedPdf document = findAndDecrypt(documentId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(document.metadata());
    }

    @GetMapping(path = "/download/{documentId}", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPdf(@PathVariable("documentId") long documentId) throws IOException {
        DecryptedPdf document = findAndDecrypt(documentId);
        String disposition = ContentDisposition.attachment().filename("document-" + documentId + ".pdf").build()
                .toString();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .contentLength(document.pdfBytes().length).header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(document.pdfBytes());
    }

    private DecryptedPdf findAndDecrypt(long documentId) throws IOException {
        try {
            return encryptionService.decryptPdf(documentId);
        } catch (NoSuchElementException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found", ex);
        }
    }

}