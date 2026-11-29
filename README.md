# CiteWise

**A research agent for technical questions where every claim is backed by a quote that was checked against the real source text.**

Ask something like *"Kafka vs RabbitMQ for event-driven systems?"* or *"What is the current evidence on LLM hallucination detection?"*.
CiteWise plans the research, searches six free open sources in parallel, reads them, and writes a report. Then plain Java
checks every quote word-for-word against the source text and **drops any claim it cannot prove**. Sources that disagree are flagged.

> **Live demo: https://citewise-sandy.vercel.app**
> The backend runs on Render's free plan and sleeps when idle, so the first request after a pause can take about 30 seconds.
> Each visitor gets 5 reports per hour to protect the free AI quota.

## Why this is different from "ask an AI"

| | Chatbot with search | CiteWise |
|---|---|---|
| Proof | "Trust me" | Each claim shows quotes verified as **exact text in the source** (string matching in Java, not the AI's opinion) |
| Unproven claims | Shown | **Removed** before you see them |
| Conflicting sources | Smoothed over | **Flagged** with a quote from each side |
| Cost | Paid search APIs | **Free**: only allowlisted open APIs and the Groq free tier |

## How it works

```
React (Vercel)  <-- live progress (Server-Sent Events) --+
   |                                                      |
   v                                                      |
Spring Boot API (Render, Java 21)                         |
   1. Planner (AI): question -> 3-5 sub-questions         |
   2. Researchers (parallel, virtual threads):            |
        search sources -> read -> extract quoted notes ---+
   3. Writer (AI): report from the notes only; each claim cites note ids
   4. Verifier (plain Java): note exists? quote really in the source text?
        -> drop unproven claims, keep only real conflicts, score confidence
   |                         |
   v                         v
Postgres (Neon)          Redis (Upstash)
saved reports,           cached source responses
share links
```

**Sources (all free, no paid search):** Wikipedia, arXiv, OpenAlex, Hacker News (Algolia), GitHub, Stack Overflow (Stack Exchange API).

## Key decisions

| Decision | Why |
|---|---|
| Fixed pipeline; AI only plans and writes | More predictable and cheaper than a free-roaming agent, and each stage is testable alone. |
| Quotes verified in Java, not by the AI | An AI grading itself is weak proof. Matching against the fetched text is real proof. Verified twice: when a note is made and again before a claim is shown. |
| Parallel researchers on virtual threads | Sources are slow; fetching in parallel cuts report time a lot. Concurrent AI calls are capped to stay inside the free tokens-per-minute limit. |
| Allowlisted APIs only, no redirects | The server never fetches a user-supplied URL, which removes SSRF risk and keeps cost at zero. |
| Redis cache with graceful fallback | Free API limits are tight. If Redis is down the app just runs uncached; it never breaks a report. |
| SSE for progress | The user watches "planning → searching → reading → writing → verifying" instead of a 60-second spinner. |
| Saved reports + share links | Reports are stored as JSON in Postgres under a random 72-bit id, so a link shows exactly what was verified. |
| Rate limits | Per-visitor and global hourly limits protect the free AI quota on a public demo. |

## Tech

Java 21 · Spring Boot 3.5 · Spring AI (Groq, OpenAI-compatible) · Virtual threads · Postgres + Flyway · Redis ·
React 18 · Vite · Tailwind · Vitest · JUnit 5 · Testcontainers · GitHub Actions · Docker · Render · Vercel · Neon · Upstash

## Testing

- **Backend (JUnit):** every stage is tested with a fake AI model and recorded real API responses, so tests never use the
  network or a key. Highlights: the quote matcher (paraphrases, changed words and stitched quotes are rejected), the
  verifier (unknown notes, tampered text, conflicts), a test that proves sources really run in parallel, the SSRF allowlist
  (look-alike hosts, `user@host` tricks, metadata IPs), redirects refused, gzip and size limits, SSE events, rate limits.
- **Containers (CI):** real Redis and real Postgres via Testcontainers (skipped automatically where Docker is missing).
- **Frontend (Vitest):** the API/stream layer, the report view (checked quotes, safe links), the live progress panel and both pages.

```
cd backend && ./mvnw verify      # Java 21
cd frontend && npm test          # Node 22
```

## Evaluation

`EvalRunnerTest` runs 10 technical questions through the real pipeline (live sources + Groq) and writes
[docs/EVAL.md](docs/EVAL.md): how many claims the writer proposed and how many survived verification.

```
$env:CITEWISE_EVAL='true'; $env:GROQ_API_KEY='...'; cd backend; .\mvnw.cmd test -Dtest=EvalRunnerTest
```

**Measured result (10 questions, live sources and Groq free tier, 2026-11-29):** 61 of 61 claims in the final reports were
verified word-for-word against their sources, and all 10 questions completed. Full table: [docs/EVAL.md](docs/EVAL.md).

How to read this: every claim a reader sees has passed the check by design, so the 100% shows the pipeline holds together
end to end, not that the AI never makes things up. The AI's invented or altered quotes are caught earlier, when notes are
extracted: those are rejected and logged (`Rejected quote ... not found in source text`) and never reach the writer.
Report depth varies by question because the free sources cover some topics better than others (2 to 9 claims per report).

## Run locally

```
# backend (Java 21): copy backend/.env.example to backend/.env and add GROQ_API_KEY (free at console.groq.com)
cd backend && ./mvnw spring-boot:run

# frontend (Node 22)
cd frontend && npm install && npm run dev
```
Open http://localhost:5173. With no other setup it uses an in-memory cache and an in-memory H2 database.

## Settings (environment variables)

| Variable | What it does |
|---|---|
| `GROQ_API_KEY` | Groq free-tier key (required for reports). |
| `DATABASE_URL` | Neon Postgres URL (`postgresql://user:pass@host/db?sslmode=require`). Default: in-memory H2. |
| `CACHE_TYPE=redis` + `REDIS_URL` | Cache source responses in Upstash Redis. Default: in-memory cache. |
| `FRONTEND_ORIGIN` | Allowed website origin(s) for CORS, comma-separated; wildcards like `https://*.vercel.app` work. |
| `GITHUB_TOKEN`, `OPENALEX_API_KEY` | Optional; raise the free limits of those APIs. |
| `SOURCE_CACHE_TTL` | How long a cached source response lives (default `6h`). |

## Project layout

```
backend/src/main/java/com/devisri/citewise/
  source/    six source clients, allowlist, HTTP fetcher, cache (memory / Redis)
  plan/      Planner (AI)
  research/  parallel researchers, note extractor, quote matcher
  report/    Writer (AI), Verifier (Java), pipeline service
  store/     saved reports (JPA + Flyway)
  api/       REST + SSE endpoints, errors, CORS, rate limiter
frontend/src/  pages, components, live-progress hook, API layer
docs/PLAN.md   plan, decisions and step status
docs/DEPLOY.md free deployment guide (Neon + Upstash + Render + Vercel)
```
