# CiteWise

A research agent for technical questions. It plans the research, searches free open sources
(Wikipedia, arXiv, OpenAlex, Hacker News, GitHub, Stack Exchange), reads them, and writes a report where
**every claim is backed by a quote that was checked word-for-word against the real source text.**

> Work in progress. See [docs/PLAN.md](docs/PLAN.md) for the design and build steps.

## Stack
Java 21 + Spring Boot 3 (virtual threads) · React + Vite · Postgres · Redis · Groq (free tier)

## Run locally
```
# backend (Java 21)
cd backend && ./mvnw spring-boot:run

# frontend (Node 22)
cd frontend && npm install && npm run dev
```
Open http://localhost:5173. Keys (later steps) go in `backend/.env`, which is git-ignored.
