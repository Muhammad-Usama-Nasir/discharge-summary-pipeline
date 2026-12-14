
# Discharge Summary Pipeline

A Spring Boot application that accepts discharge-summary PDFs, extracts text and clinical fields, and securely stores the original encrypted document for later retrieval.

## Overview

The application uses Apache PDFBox to inspect PDF pages and extract selectable text. Pages identified as scanned or image-heavy are rendered and processed with Groq vision OCR. The resulting text is then sent to a Groq language model for structured extraction.

Each upload returns:

- A document ID
- Page number and extracted text for every page
- OCR status for each page
- Diagnoses, procedures, medications, and follow-up instructions
- A source page for every extracted item

## Technology

- Java 25
- Spring Boot 4.2
- Apache PDFBox 3
- Microsoft SQL Server
- Hibernate/JPA
- Groq OCR and extraction APIs
- AES-256-GCM document encryption

## Prerequisites

Before starting the application, ensure you have:

- JDK 25
- Microsoft SQL Server
- Maven (the included Maven Wrapper can be used instead)
- A writable local storage directory
- A Groq API key for OCR and model extraction

Groq credentials are optional for PDFs that contain selectable text. OCR is unavailable when `GROQ_API_KEY` is not configured.

## Database Setup

Create an application database in SQL Server, for example:

```sql
CREATE DATABASE discharge_pipeline;
```

Review and execute `database-script.sql` against the target database. The database must provide:

- An `encrypted_document` table compatible with the JPA entity
- The `spGetDocs` stored procedure used for document retrieval
- Permissions for the application login to read and write documents

The application uses `spring.jpa.hibernate.ddl-auto=validate`, so the schema must match the entity before startup.

## Configuration

Configure the production profile with environment variables. Do not store real credentials or encryption keys in source-controlled configuration files.

| Variable | Description |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | Set to `prod` for the production configuration. |
| `DB_URL` | SQL Server JDBC connection URL. |
| `DB_USERNAME` | SQL Server application login. |
| `DB_PASSWORD` | SQL Server application password. |
| `DOCUMENT_AES_KEY_B64` | Base64-encoded AES-256 key. It must decode to exactly 32 bytes. |
| `DOCUMENT_STORAGE_ROOT` | Absolute path to a writable directory for encrypted PDF files. |
| `GROQ_API_KEY` | Groq API key used for OCR and structured extraction. |
| `APP_PORT` | HTTP port. Defaults to `9005`. |

Generate a new AES key on Linux or macOS with:

```bash
openssl rand -base64 32
```

Save this key securely. The same key is required to decrypt every previously stored document.

### Windows PowerShell

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:sqlserver://localhost:1433;databaseName=discharge_pipeline;encrypt=true;trustServerCertificate=true"
$env:DB_USERNAME = "app_login"
$env:DB_PASSWORD = "replace-with-your-password"
$env:DOCUMENT_AES_KEY_B64 = "replace-with-a-base64-encoded-32-byte-key"
$env:DOCUMENT_STORAGE_ROOT = "D:\discharge-pipeline\documents"
$env:GROQ_API_KEY = "replace-with-your-groq-api-key"
$env:APP_PORT = "9005"
```

For production deployments, inject these values through the hosting platform or operating-system secrets manager rather than setting them directly in a shell script.

## Run the Application

Verify that Maven is using JDK 25:

```powershell
.\mvnw.cmd -v
```

On Linux or macOS:

```bash
./mvnw -v
```

Start the API:

```powershell
.\mvnw.cmd spring-boot:run
```

Or:

```bash
./mvnw spring-boot:run
```

The default API address is `http://localhost:9005`.

## API Endpoints

| Method | Route | Purpose |
| --- | --- | --- |
| `GET` | `/api/test` | Health check that returns `Hello, World!`. |
| `POST` | `/api/upload` | Upload a PDF and return page text and structured extraction. |
| `GET` | `/api/metadata/{documentId}` | Return metadata for an encrypted document. |
| `GET` | `/api/download/{documentId}` | Download the decrypted original PDF. |

### Test the API

```bash
curl --fail-with-body http://localhost:9005/api/test
```

Upload a PDF:

```bash
curl --fail-with-body \
  -F "file=@discharge-summary.pdf" \
  http://localhost:9005/api/upload
```

Retrieve metadata and download the document:

```bash
curl --fail-with-body http://localhost:9005/api/metadata/42
curl --fail-with-body -o document-42.pdf http://localhost:9005/api/download/42
```

Replace `42` with the `documentId` returned by the upload endpoint. In Postman, set the upload body to `form-data`, add a key named `file`, and select `File` as its type.

## Groq Models

The production configuration uses:

- OCR model: `qwen/qwen3.8-27b`
- Extraction model: `openai/gpt-oss-20b`

If the Groq key is missing:

- Text-only PDFs can still be inspected and return page text.
- Structured extraction is omitted.
- Scanned or image-heavy PDFs return HTTP `503` because OCR cannot run.

## Storage and Security

For each document, the application:

1. Constructs metadata containing the original filename, media type, size, and upload time.
2. Encrypts the metadata and PDF together with AES-256-GCM.
3. Writes the encrypted file beneath `DOCUMENT_STORAGE_ROOT`.
4. Stores the relative file path, key version, and nonce in SQL Server.

Decryption requires the matching database record, encrypted file, and encryption key. PDF files are limited to 20 MB per request and 25 MB per multipart request by the default application configuration.

## Testing

Run the test suite with:

```powershell
.\mvnw.cmd test
```

On Linux or macOS:

```bash
./mvnw test
```

## Prototype Scope

This project is intended for controlled or demonstration use. Use synthetic documents when testing. PDF pages selected for OCR and extracted document text are sent to Groq.

Before processing real patient records, add authentication and authorization, audit logging, encryption-key rotation, retention controls, and deployment-specific data protection and compliance measures.
