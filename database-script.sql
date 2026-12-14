

CREATE TABLE dbo.encrypted_document (
    id BIGINT IDENTITY(1,1) NOT NULL,
    patient_id bigint not null,
    key_version INT NOT NULL,
    nonce VARBINARY(12) NOT NULL,
    file_path VARCHAR(255) NOT NULL,
    created_at DATETIME NOT NULL default getdate()
)

drop table encrypted_document

select * from encrypted_document


alter procedure spGetDocs @document_id varchar(40)
as begin
select id, patient_id, key_version, nonce, 'D:\Usama\Usama\clintech-docs\' + file_path as file_path, created_at
 from encrypted_document where id = @document_id
end