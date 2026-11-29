# CiteWise

**A research agent for technical questions where every claim is backed by a quote checked against the real source text.**

It plans the research, searches six free sources in parallel (Wikipedia, arXiv, OpenAlex, Hacker News, GitHub, Stack Overflow),
and writes a report. Then plain Java checks every quote word-for-word against the source and **drops any claim it cannot prove**.

> **Live demo: https://citewise-sandy.vercel.app**
> Free hosting: the first request after a pause can take about 30 seconds. Limit: 5 reports per visitor per hour.

![A CiteWise report with verified claims, checked quotes and a share link](docs/screenshots/report.png)

## How it works

```
React (Vercel) <-- live progress (SSE) --+
      |                                  |
Spring Boot API (Render, Java 21)        |
  1. Planner (AI): question -> sub-questions
  2. Researchers (parallel, virtual threads): search -> read -> quoted notes
  3. Writer (AI): report from the notes only
  4. Verifier (Java): is each quote really in the source? drop it if not
      |                    |
Postgres (Neon)      Redis (Upstash)
saved reports        cached sources
```

## Key decisions

- **Fixed pipeline, AI only plans and writes:** predictable, cheap and testable stage by stage.
- **Quotes verified in Java, not by the AI:** exact matching against the fetched text, checked twice.
- **Parallel researchers on virtual threads**, with AI calls capped to fit the free rate limit.
- **Allowlisted APIs only, no redirects:** the server never fetches a user-supplied URL (no SSRF).
- **Redis cache that fails safe**, saved reports with share links, and rate limits to protect the free quota.

## Tech

Java 21 · Spring Boot 3.5 · Spring AI (Groq) · Postgres + Flyway · Redis · React 18 · Vite · Tailwind · JUnit 5 ·
Testcontainers · Vitest · GitHub Actions · Docker · Render · Vercel · Neon · Upstash

## Testing and results

- 123 backend tests with a fake AI model and recorded API responses (no network, no key), plus frontend tests and CI.
- **Evaluation:** 10 real questions, **61 of 61 claims verified** word-for-word ([docs/EVAL.md](docs/EVAL.md)).
  Unproven claims are removed by design, so this shows the pipeline works end to end; invented quotes are rejected earlier, when notes are extracted.

## Run locally

```
# backend (Java 21): copy backend/.env.example to backend/.env and add GROQ_API_KEY (free at console.groq.com)
cd backend && ./mvnw spring-boot:run

# frontend (Node 22)
cd frontend && npm install && npm run dev
```
Open http://localhost:5173. Deploy your own copy for free: [docs/DEPLOY.md](docs/DEPLOY.md).
