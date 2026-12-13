package com.clintech.demo.DTO;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "encrypted_document", schema = "dbo")
public class EncryptedDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "key_version", nullable = false)
    private int keyVersion;

    @Column(nullable = false, columnDefinition = "varbinary(12)")
    private byte[] nonce;

    private String file_path;

    public EncryptedDocument(int keyVersion, byte[] nonce, String file_path) {
        this.keyVersion = keyVersion;
        this.nonce = nonce;
        this.file_path = file_path;
    }

    protected EncryptedDocument() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public int getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(int keyVersion) {
        this.keyVersion = keyVersion;
    }

    public byte[] getNonce() {
        return nonce;
    }

    public void setNonce(byte[] nonce) {
        this.nonce = nonce;
    }

    public String getFile_path() {
        return file_path;
    }

    public void setFile_path(String file_path) {
        this.file_path = file_path;
    }

}