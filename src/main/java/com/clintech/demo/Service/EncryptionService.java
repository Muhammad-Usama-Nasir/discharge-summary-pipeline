package com.clintech.demo.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.NoSuchElementException;
import java.util.UUID;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.clintech.demo.DAO.PdfDAO;
import com.clintech.demo.DTO.EncryptedDocument;
import com.clintech.demo.DTO.PdfMetadata;

import tools.jackson.databind.json.JsonMapper;

@Service
public class EncryptionService {

    private static final int KEY_VERSION = 1;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JsonMapper jsonMapper;
    private final SecretKey key;
    private final Path storageRoot;
    private PdfDAO pdfDAO;

    public EncryptionService(EntityManager entityManager, JsonMapper jsonMapper,
            @Value("${document.encryption.key}") String base64Key, PdfDAO pdfDAO,
            @Value("${document.storage.root}") String storageRoot) {

        byte[] keyBytes = Base64.getDecoder().decode(base64Key.trim());
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException("DOCUMENT_AES_KEY_B64 must decode to exactly 32 bytes");
        }

        this.key = new SecretKeySpec(keyBytes, "AES");
        this.pdfDAO = pdfDAO;
        this.jsonMapper = jsonMapper;
        this.storageRoot = Path.of(storageRoot).toAbsolutePath().normalize();
    }

    public Long savePdf(long patientId, byte[] pdfBytes, String originalFilename) {
        var metadata = new PdfMetadata(originalFilename, "application/pdf", pdfBytes.length, Instant.now().toString());

        byte[] metadataJson = jsonMapper.writeValueAsBytes(metadata);

        byte[] payload = ByteBuffer.allocate(Integer.BYTES + metadataJson.length + pdfBytes.length)
                .putInt(metadataJson.length).put(metadataJson).put(pdfBytes).array();

        byte[] nonce = new byte[12];
        RANDOM.nextBytes(nonce);

        byte[] ciphertext;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(documentAad(KEY_VERSION));
            ciphertext = cipher.doFinal(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not encrypt the PDF", ex);
        }

        String filePath = writeEncryptedFile(patientId, ciphertext);

        EncryptedDocument saved = pdfDAO.saveEncryptedDocument(new EncryptedDocument(KEY_VERSION, nonce, filePath));

        return saved.getId();

    }

    private String writeEncryptedFile(long patientId, byte[] ciphertext) {
        if (patientId <= 0) {
            throw new IllegalArgumentException("Patient ID must be positive");
        }

        String patientFolder = Long.toString(patientId);
        String filename = UUID.randomUUID() + ".enc";

        Path patientDirectory = storageRoot.resolve(patientFolder);
        Path target = patientDirectory.resolve(filename);

        try {
            Files.createDirectories(patientDirectory);
            Path temp = Files.createTempFile(patientDirectory, ".upload-", ".tmp");

            try {
                Files.write(temp, ciphertext);
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }

            return patientFolder + "/" + filename;
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not store the encrypted PDF", ex);
        }
    }

    public record DecryptedPdf(PdfMetadata metadata, byte[] pdfBytes) {
    }

    public DecryptedPdf decryptPdf(long documentId) throws IOException {
        EncryptedDocument document = pdfDAO.findEncryptedDocument(documentId);

        int keyVersion = document.getKeyVersion();
        if (keyVersion != KEY_VERSION) {
            throw new IllegalStateException("No encryption key configured for version " + keyVersion);
        }

        Path root = storageRoot.toRealPath();
        Path file = root.resolve(document.getFile_path()).normalize();

        if (!file.startsWith(root)) {
            throw new IllegalStateException("Invalid document storage path");
        }

        file = file.toRealPath();
        if (!file.startsWith(root)) {
            throw new IllegalStateException("Document resolves outside storage");
        }

        byte[] ciphertext = Files.readAllBytes(file);
        byte[] plaintext;

        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, document.getNonce()));

            cipher.updateAAD(documentAad(keyVersion));
            plaintext = cipher.doFinal(ciphertext);
        } catch (AEADBadTagException ex) {
            throw new IllegalStateException("Document authentication failed. Check the key, nonce, AAD, and file.", ex);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not decrypt the PDF", ex);
        }

        ByteBuffer payload = ByteBuffer.wrap(plaintext);

        if (payload.remaining() < Integer.BYTES) {
            throw new IllegalStateException("Invalid document payload");
        }

        int metadataLength = payload.getInt();
        if (metadataLength <= 0 || metadataLength >= payload.remaining()) {
            throw new IllegalStateException("Invalid document metadata length");
        }

        byte[] metadataJson = new byte[metadataLength];
        payload.get(metadataJson);

        byte[] pdfBytes = new byte[payload.remaining()];
        payload.get(pdfBytes);

        PdfMetadata metadata = jsonMapper.readValue(metadataJson, PdfMetadata.class);
        return new DecryptedPdf(metadata, pdfBytes);
    }

    private static byte[] documentAad(int keyVersion) {
        return ("clintech:encrypted-document:pdf:v" + keyVersion).getBytes(StandardCharsets.UTF_8);
    }
}
