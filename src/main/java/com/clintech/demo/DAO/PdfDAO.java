package com.clintech.demo.DAO;

import com.clintech.demo.DTO.EncryptedDocument;

public interface PdfDAO {

    EncryptedDocument saveEncryptedDocument(EncryptedDocument document);

    EncryptedDocument findEncryptedDocument(long documentId);
}
