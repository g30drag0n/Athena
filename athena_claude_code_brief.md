# Athena — Claude Code Project Brief

**By Odyssean Labs**

## What this is

Athena helps independent consultants and fractional executives import a client's disparate data — emails, meeting transcripts, meeting minutes, Slack exports, plain text documents — and turns it into a connected, navigable knowledge graph. The graph reveals how decisions were made, who was involved, what informed those decisions, and how information flowed through the client's organization.

**Target user:** Independent consultants and fractional execs ramping up on a new client engagement. The natural moment of use is day one of a new contract, when they're handed a folder of disparate files and need to understand the client's history fast.

**Core use case:** A consultant starts a new engagement and asks "Why did this client kill Project Titan last year?" The answer is scattered across emails, meeting notes, and Slack. Athena answers that question in minutes by tracing the full decision lineage through all available communications — turning ramp-up time into a deliverable the consultant can also hand back to the client.

**The living graph concept (important framing, not a weekend build target):** A consulting engagement isn't a single upload — it evolves over weeks or months as the consultant gets more access to client data. The long-term vision is a graph that grows incrementally as new files are imported, rather than a one-time snapshot. The MVP this weekend is single-shot (upload once, generate the graph), but the schema and API should be designed so that adding more files to an *existing* project later is a natural extension, not a rewrite. See "Designing for incremental growth" below before building the schema.

---

## Technical stack

- **Frontend:** Angular 17+ (latest stable)
- **Backend:** Spring Boot 3.x, Java 17+
- **Database:** PostgreSQL
- **AI:** OpenAI API, `gpt-4o`, `response_format: json_object` mode
- **Graph visualization:** vis.js (force-directed, in-browser)
- **Payments:** Stripe Checkout (deferred — do not implement in MVP)
- **Auth:** None for MVP — project ID (UUID) based access only
- **Export:** `.cypher` file generation (string builder, no graph DB dependency)
- **Deployment target:** Azure (single Spring Boot app, single PostgreSQL instance)

---

## UI theme

**Neo-brutalist throughout — including the graph.** Drop the dark/glowing nodal aesthetic entirely. The whole frontend, including the vis.js graph itself, should follow one consistent neo-brutalist visual language: bold thick borders, raw high-contrast flat color blocks, oversized blocky typography, hard offset drop shadows (no blur, no glow), minimal-to-zero border radius, and a light or stark background rather than a dark moody one. Think exposed grid structure and an intentionally raw, unpolished "digital tool" feel rather than a soft SaaS dashboard.

Practical guidance:
- Bold, thick borders (2-4px solid, high contrast) on all panels, buttons, cards, and graph nodes — no soft shadows, no blur, no glow
- Flat, saturated color blocks for everything — sidebar, top bar, buttons, and graph nodes by entity type
- Oversized, heavy-weight typography for headers; monospace or grotesque sans for body text
- Zero or minimal border-radius across the entire app, including graph nodes — sharp corners and shapes (consider square/rectangular node shapes in vis.js rather than circles, to stay consistent with the aesthetic)
- Hard, offset drop shadows (solid color, offset 4-6px, no blur) for elevation instead of soft shadows
- Graph edges as solid bold lines with clear arrowheads — no luminescent or gradient effects
- Background can be a stark white, off-white, or single bold flat color rather than dark navy — pick one and apply it consistently across upload, status, and graph screens
- Tailwind is a fine base — override aggressively, since neo-brutalism is mostly about stripping Tailwind's default soft/rounded conventions rather than adding new ones

Node colors by entity type should stay bold and flat (not glowing) — reuse the same color assignments as before (purple/coral/blue/teal/amber) but render them as solid flat fills with thick dark borders, not soft glow effects.

---

## Database schema

Three tables only. No migrations framework needed for MVP — use `spring.jpa.hibernate.ddl-auto=create-drop` or a simple SQL init script.

**Designing for incremental growth:** Do not build multi-upload merge logic this weekend. But because Athena's long-term value is a graph that grows as a client engagement progresses, the schema below is already shaped to support that later without a rewrite — entities and relationships are keyed by `project_id` (not by a single "batch" or "upload" id), so a second upload to the same project is a natural future feature: re-run Pass 1/Pass 2 against new files, resolve new entities against existing ones by name match, and insert only what's new. Keep this in mind but do not implement it now.

```sql
CREATE TABLE project (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  name VARCHAR(255),
  status VARCHAR(50) NOT NULL DEFAULT 'UPLOADED', -- UPLOADED | PROCESSING | COMPLETE | FAILED
  created_at TIMESTAMP DEFAULT now(),
  updated_at TIMESTAMP DEFAULT now(), -- bumped on each future incremental import
  user_id VARCHAR(255)
);

CREATE TABLE entity (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  project_id UUID REFERENCES project(id),
  type VARCHAR(50) NOT NULL, -- PERSON | DECISION | TOPIC | MEETING | DOCUMENT
  name VARCHAR(500) NOT NULL,
  description TEXT,
  source_ref TEXT,
  metadata JSONB,
  created_at TIMESTAMP DEFAULT now() -- supports a future "added on" timeline view
);

CREATE TABLE relationship (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  project_id UUID REFERENCES project(id),
  source_id UUID REFERENCES entity(id),
  target_id UUID REFERENCES entity(id),
  type VARCHAR(100) NOT NULL, -- ATTENDED | MADE | DISCUSSED_IN | PRECEDED | INFORMED | RESPONSIBLE_FOR | ESCALATED_TO
  evidence TEXT,
  confidence FLOAT,
  created_at TIMESTAMP DEFAULT now()
);
```

For MVP, `created_at` on entity/relationship is just good practice — it costs nothing now and is what a future timeline/versioning feature would key off of. Do not build the timeline view this weekend.

---

## API endpoints

```
POST   /api/projects              -- multipart upload, returns { projectId }
GET    /api/projects/{id}         -- returns { id, name, status, createdAt }
GET    /api/projects/{id}/graph   -- returns { entities: [...], relationships: [...] }
GET    /api/projects/{id}/cypher  -- returns .cypher file download
```

Stripe endpoint is deferred. Do not implement it in the MVP.

---

## Processing pipeline (most important part)

Processing runs `@Async` after file upload. The HTTP response returns immediately with a project ID. The frontend polls `/api/projects/{id}` every 3 seconds until status is `COMPLETE` or `FAILED`.

### Step 1 — File parsing

Accept `.txt`, `.pdf`, `.eml`, `.mbox` files. For MVP, prioritize `.txt` and `.pdf`. Extract raw text content. Store files on disk at `/uploads/{projectId}/`. Do not store file contents in the database.

### Step 2 — Pass 1: Entity extraction

Send the raw text to OpenAI with `response_format: { type: "json_object" }`. Extract all entities of these types:

- `PERSON` — individuals mentioned by name
- `DECISION` — explicit or implicit decisions made
- `TOPIC` — subjects, issues, themes discussed
- `MEETING` — meetings, calls, syncs referenced
- `DOCUMENT` — memos, reports, files referenced

Expected JSON output from Pass 1:

```json
{
  "entities": [
    {
      "type": "PERSON",
      "name": "Sarah Chen",
      "description": "VP of Engineering",
      "source_ref": "email thread Oct 4"
    }
  ]
}
```

### Step 3 — Pass 2: Relationship extraction

Send the original text plus the extracted entity list back to OpenAI. Ask it to identify relationships between entities using these relationship types:

- `ATTENDED` — person attended meeting
- `MADE` — person made decision
- `DISCUSSED_IN` — topic or decision discussed in meeting
- `PRECEDED` — meeting or event preceded a decision
- `INFORMED` — document or topic informed a decision
- `RESPONSIBLE_FOR` — person responsible for document or topic
- `ESCALATED_TO` — decision or topic escalated to a person

Expected JSON output from Pass 2:

```json
{
  "relationships": [
    {
      "source_name": "Sarah Chen",
      "target_name": "Kill Project Titan",
      "type": "MADE",
      "evidence": "Sarah Chen wrote 'we agreed to wind down Titan' in the Oct 4 email.",
      "confidence": 0.91
    }
  ]
}
```

### Step 4 — Entity resolution

After Pass 1, deduplicate entities by name before saving. Simple exact-match plus lowercase normalization for MVP. The AI should handle obvious name variations during extraction (e.g. "Sarah" vs "Sarah Chen") — instruct it to do so in the prompt.

### Step 5 — Persist and mark complete

Save all entities and relationships to PostgreSQL. Update project status to `COMPLETE`. On any unrecoverable error, set status to `FAILED` and log the exception.

---

## OpenAI prompt guidance

Use the system prompt to enforce strict JSON output. The user prompt should include:

- Clear entity type definitions with examples
- Instruction to normalize names (prefer full names over nicknames)
- Instruction to extract implicit decisions, not just explicit ones
- Instruction to include source references (which email, which meeting) when inferable
- Instruction to assign confidence scores between 0.0 and 1.0 based on how clearly the relationship is stated

Use `gpt-4o` with `temperature: 0` for deterministic extraction. Set `max_tokens` high enough to handle large documents — 4000 minimum for Pass 1, 4000 for Pass 2.

---

## Frontend screens

### 1. Upload screen

- Neo-brutalist styling: bold borders, flat color blocks, sharp corners, hard offset shadows
- Drag-and-drop file upload zone (`.txt`, `.pdf`, `.eml`, `.mbox`)
- Project name input field
- "Analyze" button
- Bold, oversized header treatment consistent with the neo-brutalist theme — no background animation needed

### 2. Processing screen

- Same neo-brutalist theme
- Animated status indicator (pulsing node or spinner that fits the theme)
- Status text cycling through: "Parsing documents…", "Extracting entities…", "Mapping relationships…", "Building graph…"
- Polls `GET /api/projects/{id}` every 3 seconds
- Auto-navigates to graph view on `COMPLETE`, shows error state on `FAILED`

### 3. Graph viewer

Three-panel layout:

**Left sidebar (260px):**
- Search/filter input
- Entity type filter chips (color-coded: purple = PERSON, coral = DECISION, blue = TOPIC, teal = MEETING, amber = DOCUMENT)
- Scrollable entity list

**Center canvas:**
- vis.js force-directed graph
- Node color and size by entity type
- Bold solid-line edges with clear directional arrows
- Click node to select and populate detail panel
- Zoom and pan enabled

**Right detail panel (220px, appears on node selection):**
- Entity name and type
- Description
- Related entities list
- Evidence quote (the exact text that supports the relationship)
- Confidence score bar

**Top bar:**
- Project name
- Status badge
- "Export .cypher" download button

---

## Graph visualization config (vis.js)

```javascript
const options = {
  nodes: {
    shape: 'box',          // square/rectangular nodes, not circles — fits neo-brutalist aesthetic
    size: 22,
    margin: 10,
    font: { color: '#111111', size: 13, face: 'monospace', bold: true },
    borderWidth: 3,
    borderWidthSelected: 4,
    shapeProperties: { borderRadius: 0 },  // hard square corners, no rounding
    shadow: { enabled: true, color: '#000000', size: 0, x: 5, y: 5 }  // hard offset shadow, no blur
  },
  edges: {
    arrows: { to: { enabled: true, scaleFactor: 0.8 } },
    color: { color: '#111111', highlight: '#111111', opacity: 1 },  // solid bold black, no gradient/glow
    width: 2.5,
    smooth: false  // straight bold lines, not soft curves
  },
  physics: {
    stabilization: { iterations: 150 },
    barnesHut: { gravitationalConstant: -8000, springLength: 140 }
  },
  interaction: {
    hover: true,
    tooltipDelay: 200
  }
};
```

Node colors by entity type — solid flat fills with thick dark borders, no glow:
- `PERSON` → `#7F77DD` (purple)
- `DECISION` → `#D85A30` (coral)
- `TOPIC` → `#378ADD` (blue)
- `MEETING` → `#1D9E75` (teal)
- `DOCUMENT` → `#EF9F27` (amber)

---

## .cypher export format

Simple string builder. No Neo4j dependency. Output format:

```cypher
// Athena by Odyssean Labs — Project: {name}
// Generated: {timestamp}

// Entities
CREATE (e_{id}:{TYPE} {name: "{name}", description: "{description}"});

// Relationships
MATCH (a {name: "{source_name}"}), (b {name: "{target_name}"})
CREATE (a)-[:{TYPE} {evidence: "{evidence}", confidence: {confidence}}]->(b);
```

---

## Key constraints

- Single Spring Boot app — no microservices, no message queues, no caching layer
- Files stored on disk, not in the database
- `@Async` for processing — no external job runner
- OpenAI is the only AI dependency
- vis.js is the only graph visualization dependency
- No user accounts — UUID-based project access only
- No Stripe in MVP
- Keep all code readable and straightforward — no over-engineering
- Error handling: log and mark project as `FAILED`, do not crash the app

---

## Weekend build order

**Day 1 — backend pipeline:**
1. Spring Boot project setup (Spring Web, Spring Data JPA, Async, PostgreSQL driver)
2. Database schema and JPA entities
3. File upload endpoint and disk storage
4. OpenAI service — Pass 1 entity extraction with prompt tuning
5. OpenAI service — Pass 2 relationship extraction with prompt tuning
6. Entity resolution and persistence
7. Status polling endpoint
8. Graph data endpoint
9. Cypher export endpoint

**Day 2 — frontend:**
1. Angular project setup with neo-brutalist theme
2. Upload screen with animated background
3. Status polling screen
4. vis.js graph viewer wired to `/api/projects/{id}/graph`
5. Sidebar entity filtering
6. Node click → detail panel with evidence
7. Export button wired to `/api/projects/{id}/cypher`

---

## Pricing (implement after MVP)

- **Free tier:** 2 projects, 50 entity limit, no export — sized to let a consultant fully evaluate on one real client engagement
- **Personal:** $20/month, unlimited projects, full Cypher export, all entity types — fits a consultant juggling multiple client engagements at once
- Payment via Stripe Checkout — deferred to post-MVP

---

## Post-MVP features (do not build this weekend)

### Incremental graph growth ("living graph")

The long-term differentiator for Athena is that a consultant's graph grows with the engagement rather than being a one-time snapshot. Once the single-shot MVP is proven:

- Allow additional file uploads to an *existing* project, not just new projects
- Re-run Pass 1/Pass 2 against new files only, then resolve extracted entities against the existing project's entity list (not just within the new batch) before inserting
- Consider a simple "added on {date}" indicator in the graph UI so a consultant can see what's new since their last import
- A full timeline/version view (seeing the graph as of a past date) is a further-out feature — the `created_at` columns in the MVP schema exist to make this possible later without a migration

This is a meaningful engineering lift (matching new mentions against existing nodes reliably is harder than first-pass dedup) and should be its own dedicated build session, not bundled into early post-MVP work like Stripe or document generation.

### Document generation

After the graph is working and extraction quality is proven, add a third OpenAI pass that generates structured documents from the extracted entities, relationships, and evidence already in the database. No new data collection required — this is purely a generation layer over existing graph data.

**Document types to support:**

- **Decision record** — formal write-up of a single DECISION node: what was decided, who made it, what informed it, what alternatives were considered. Triggered by selecting a DECISION node in the graph and clicking "Generate Decision Record."
- **Project post-mortem** — full narrative summary of a project's key decisions, turning points, and participants pulled from the complete graph.
- **Onboarding brief** — "everything you need to know about this project" summary auto-generated for a new hire or incoming team member.
- **Audit trail report** — compliance-friendly document tracing a decision lineage with timestamped evidence citations.

**Why this matters commercially:**

The knowledge graph requires the user to explore it. A generated document is something a consultant can email to the client, drop into a deliverable, or attach to a status report. It makes Athena's value tangible and shareable without requiring the client to learn a new tool — and it turns ramp-up work the consultant was already doing into something they can bill for or hand over as a polished artifact. This significantly increases word of mouth and justifies the $20/month price point on its own.

**Implementation notes when ready:**

- Add a `POST /api/projects/{id}/documents` endpoint that accepts a `type` and optional `entityId` (for decision-scoped documents)
- Add a `document` table: `id`, `project_id`, `entity_id` (nullable), `type`, `content` (TEXT), `created_at`
- Output formats: Markdown (default), PDF via a simple rendering library
- Export as `.md` or `.pdf` download — fits the existing export pattern
- Do not build this until extraction quality is consistently good enough to trust a generated document. A bad auto-generated post-mortem is worse than none.

---

## Future integration note

Athena is being built as a standalone validation of the AI extraction pipeline under the Odyssean Labs brand. Once extraction quality is proven, it will be integrated into Hermes (Odyssean Labs' supply chain intelligence platform) as a communications and decision intelligence layer. Keep the extraction service loosely coupled so it can be extracted as a shared library or microservice later.
