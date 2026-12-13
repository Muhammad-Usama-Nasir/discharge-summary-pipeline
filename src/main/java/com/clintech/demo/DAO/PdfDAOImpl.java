package com.clintech.demo.DAO;

import com.clintech.demo.DTO.EncryptedDocument;
import com.clintech.demo.Database.DBOperations;
import com.clintech.demo.Database.StoredProcedureParameters;

import java.util.List;

import org.springframework.stereotype.Repository;

@Repository
public class PdfDAOImpl implements PdfDAO {

    private DBOperations db;

    public PdfDAOImpl(DBOperations db) {
        this.db = db;
    }

    @Override
    public EncryptedDocument saveEncryptedDocument(EncryptedDocument document) {
        return (EncryptedDocument) db.persistEntity(document);
    }

    @Override
    public EncryptedDocument findEncryptedDocument(long documentId) {
        List<StoredProcedureParameters> parameters = List
                .of(new StoredProcedureParameters("document_id", documentId, Long.class));
        List<EncryptedDocument> data = db.StoredProcedureQuery("spGetDocs", EncryptedDocument.class, parameters);
        return data.isEmpty() ? null : data.get(0);
    }
}
