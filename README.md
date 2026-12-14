Discharge Summary Pipeline
A Spring Boot API that turns discharge-summary PDFs into structured JSON with page references. It reads digital text with Apache PDFBox, uses Groq vision OCR for pages flagged as scanned or image-heavy, and sends the page text to GPT-OSS 20B on Groq for structured extraction. The API also stores an encrypted copy of the original PDF and its metadata.
What it returns
- Page text in the original document order, with the page number and whether OCR was needed
- Documented diagnoses, completed procedures, discharge medications, and follow-up instructions
- A sourcePage for each extracted item and a documentId for retrieving the original PDF and its metadata
Prerequisites
- JDK 25 and the Maven Wrapper included in this repository
- A running Microsoft SQL Server instance and a SQL login for the application database
- A directory writable by the Spring Boot process
- A Groq API key for OCR and structured extraction
Clone the repository and confirm Maven is using JDK 25:
git clone https://github.com/Muhammad-Usama-Nasir/discharge-summary-pipeline.git
Set-Location discharge-summary-pipeline
.\mvnw.cmd -v
On Linux or macOS, use ./mvnw -v.
1. Initialize SQL Server
1. Create an application database, such as discharge_pipeline.
2. Run the schema script against that database before starting Spring Boot. It should create dbo.encrypted_document and the stored procedures used by the repository, including spGetDocs.
3. Grant the application login the permissions it needs to save and retrieve documents. Use the same database name in DB_URL.
Open the schema script in SQL Server Management Studio, select the application database, and execute it. You can also run it from the repository root with sqlcmd:
sqlcmd -S "localhost,1433" -d "discharge_pipeline" -U "setup_login" -b -i ".\sql\schema.sql"
This command assumes the script is saved as sql/schema.sql. Use your actual script path if it differs. Hibernate uses ddl-auto=validate, so the schema must already exist at startup.
2. Configure environment variables
application-prod.properties reads these settings from the application's environment. Keep real passwords, API keys, and encryption keys outside Git.
Variable	Value
SPRING_PROFILES_ACTIVE	prod for the production configuration or dev for local development. The commands below use prod.
DB_URL	SQL Server JDBC URL for the application database.
DB_USERNAME	SQL Server application login.
DB_PASSWORD	Password for the application login.
DOCUMENT_AES_KEY_B64	Base64-encoded AES key that decodes to exactly 32 bytes. Use the original key when restoring existing encrypted documents.
DOCUMENT_STORAGE_ROOT	Absolute path to a writable directory for encrypted documents.
GROQ_API_KEY	Enables OCR and structured extraction. With an empty key, text-only PDFs can still return page text and uploads that require OCR return HTTP 503.
APP_PORT	HTTP port. Defaults to 9005.


The configured Groq models are qwen/qwen3.8-27b for OCR and openai/gpt-oss-20b for structured extraction.
Example on Windows
Run these commands in the same PowerShell session that will start the app. Replace the SQL Server hostname and login. The example JDBC URL expects a SQL Server certificate trusted by your JDK.
$env:SPRING_PROFILES_ACTIVE = 'prod'
$env:DB_URL = 'jdbc:sqlserver://sql.example.com:1433;databaseName=discharge_pipeline;encrypt=true;trustServerCertificate=false'
$env:DB_USERNAME = 'app_login'
$env:DOCUMENT_STORAGE_ROOT = 'D:\discharge-pipeline\documents'
$env:APP_PORT = '9005'

$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'SQL Server password' -AsSecureString)).Password
$env:DOCUMENT_AES_KEY_B64 = [System.Net.NetworkCredential]::new('', (Read-Host 'Base64 AES key' -AsSecureString)).Password
$env:GROQ_API_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Groq API key' -AsSecureString)).Password
For a new installation on Linux or macOS, you can generate a key with openssl rand -base64 32. Save the generated key securely and reuse it on subsequent starts. When deploying, set the variables in the service or hosting platform that runs Java.
3. Start the API
.\mvnw.cmd spring-boot:run
On Linux or macOS, run ./mvnw spring-boot:run. With the default port and no custom context path, the API listens at http://localhost:9005.
Try it with a synthetic PDF
Method	Route	Purpose
GET	/api/test	Check that the app responds.
POST	/api/upload	Upload a PDF with multipart field file and return its document ID, page text, and extraction.
GET	/api/metadata/{documentId}	Return the original PDF metadata as JSON.
GET	/api/download/{documentId}	Download the decrypted original PDF.


curl.exe --fail-with-body http://localhost:9005/api/test
curl.exe --fail-with-body -F "file=@synthetic-discharge-summary.pdf" http://localhost:9005/api/upload
Replace 42 with the documentId returned by the upload:
curl.exe --fail-with-body http://localhost:9005/api/metadata/42
curl.exe --fail-with-body -o document-42.pdf http://localhost:9005/api/download/42
On Linux or macOS, use curl in place of curl.exe. In Postman, set the upload body to form-data, add a key named file, change its type to File, and select your PDF.
Storage and demo scope
The original PDF and its metadata are encrypted together with AES-256-GCM. The encrypted file lives under DOCUMENT_STORAGE_ROOT. SQL Server holds the relative path, key version, and per-document nonce. Restoring an existing document requires the encrypted file, its database record, and the matching AES key.

Use synthetic documents for this prototype. Pages selected for OCR and document text used for extraction are sent to Groq. The prototype produces extraction results for review and requires access controls before deployment with real patient records.
