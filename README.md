# Athena MVP

Backend (Spring Boot 3.5, Java 17) + Frontend (Angular 18) implementing the
spec in [athena_claude_code_brief.md](athena_claude_code_brief.md).

## Running the backend

```
cd backend
DB_URL=jdbc:postgresql://<host>:5432/<db> DB_USER=<user> DB_PASSWORD=<pass> OPENAI_API_KEY=<key> ./mvnw spring-boot:run
```

Required environment variables:
- `DB_URL`, `DB_USER`, `DB_PASSWORD` — PostgreSQL connection (schema is created automatically via `ddl-auto=create-drop`)
- `OPENAI_API_KEY` — OpenAI API key (uses `gpt-4o`)

Optional:
- `UPLOAD_DIR` — where uploaded files are stored on disk (defaults to `./uploads`)

Runs on `http://localhost:8080`.

## Running the frontend

```
cd frontend
npm install
npx ng serve
```

Runs on `http://localhost:4200` (CORS on the backend is configured for this origin).

## Notes

- No auth: projects are accessed by UUID only, as specified.
- Stripe and incremental ("living graph") re-import are intentionally not implemented — deferred per the brief.
- `.txt`/`.eml`/`.mbox` are read as plain text; `.pdf` is parsed with PDFBox.
