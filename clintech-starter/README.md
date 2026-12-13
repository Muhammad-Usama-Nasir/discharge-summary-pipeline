# ClinTech demo starter

Copy this folder into the root of the Spring Boot project, next to pom.xml or build.gradle. Run the following from inside the copied folder in macOS Terminal with zsh.

```zsh
read -rs 'GROQ_API_KEY?Paste your Groq API key (input hidden): '
export GROQ_API_KEY
printf '\n'
python3 extract.py samples/complete.txt
python3 extract.py samples/missing-date.txt
```

Expected first output is READY_FOR_REVIEW with an empty missing_fields list. Expected second output is NEEDS_REVIEW with discharge_date in missing_fields and a null discharge_date. Both results are drafts and require a clinician's approval. The starter uses fictional notes only.

## Continue in another chat

I have an existing Spring Boot project. This starter uses Python to call Groq's openai/gpt-oss-20b model with a JSON schema and report missing fields. Connect it to Spring Boot using my actual package and build file. The next milestone is PDFBox on a synthetic searchable PDF, passing its extracted text to the Python script. After that, add manual approval and a browser bot that fills a mock form only after approval. Show one successful run and one run where a missing field blocks filing. Use synthetic documents throughout.
