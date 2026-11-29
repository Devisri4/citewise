# CiteWise — Plan

CiteWise is a research agent for technical questions ("Kafka vs RabbitMQ for event-driven systems?",
"What is the current evidence on LLM hallucination detection?"). It plans the research, searches free
open sources, reads them, and writes a report where **every claim is backed by a quote that was checked
against the real source text.**

## How it differs from RepoScout

| | RepoScout | CiteWise |
|---|---|---|
| Works on | One GitHub repo | Many outside sources |
| Agent pattern | Tool-calling loop | **Planner -> parallel researchers -> writer -> verifier** (multi-step pipeline) |
| Proof | File links checked | Quotes checked word-for-word in the source text; conflicting sources flagged |
| New skills | — | Parallel work (virtual threads), caching (Redis), streaming progress (SSE), SSRF-safe fetching |

## Free sources only (no paid web search)

| Source | Good for |
|---|---|
| Wikipedia API | Background, definitions |
| arXiv API | Research papers |
| OpenAlex / Semantic Scholar API | Paper search, citation counts |
| Hacker News (Algolia) API | Developer opinions and experience |
| GitHub API | Real projects, popularity |
| Stack Exchange API | Practical problems and answers |

Only these APIs are called — the agent never fetches arbitrary URLs (prevents SSRF, keeps it free).

## Architecture

```
React (Vercel) <-- live progress (Server-Sent Events) --+
   |                                                    |
   v                                                    |
Spring Boot API (Render)                                |
   1. Planner (AI): question -> 3-5 sub-questions       |
   2. Researchers (parallel, virtual threads):          |
      search sources -> read -> extract quoted notes ---+
   3. Writer (AI): report from notes only, each claim cites a note
   4. Verifier (plain Java): quote really in source? claim cites a note?
      -> drop unproven claims, flag sources that disagree
   |                     |
   v                     v
Postgres (Neon)      Redis (Upstash)
saved reports,       cached source responses,
share links          rate limits
```

## Key decisions (interview talking points)

| Decision | Why |
|---|---|
| Fixed pipeline, AI only in planner and writer | More predictable and cheaper than a free-roaming agent; easy to test each stage. |
| Quotes verified in Java, not by the AI | An AI checking itself is weak proof; string matching against fetched text is real proof. |
| Parallel researchers on virtual threads | Sources are slow; parallel fetching cuts report time a lot. Java 21 feature worth showing. |
| Redis cache for source responses | Free API limits are tight; the same question twice shouldn't hit them again. |
| SSE for progress | The user watches "planning -> searching arXiv -> writing" instead of a spinner for 60 seconds. |
| Allowlisted APIs only | No SSRF risk, no paid search, predictable costs (zero). |
| Groq free tier | Same as RepoScout; key from environment only. |

## Build steps

| # | Step | Done when | Status |
|---|---|---|---|
| 1 | Repo, Spring Boot + React skeletons, CI | Build green in CI | Done (CI green) |
| 2 | Source clients (Wikipedia, arXiv, OpenAlex, HN, GitHub, Stack Exchange), allowlist, Redis cache | Unit tests with recorded responses pass | Done (50 tests, live-checked against all six APIs) |
| 3 | Planner: question -> sub-questions (AI, structured output) | Tests pass | Built (see PlannerTest) |
| 4 | Parallel researchers: search, read, extract quoted notes | Tests pass | Built (parallelism proven by test) |
| 5 | Writer + verifier: cited report, quote check, drop unproven claims, flag conflicts | Real report via HTTP | Built; fake-AI tests pass. Live report needs GROQ_API_KEY |
| 6 | SSE progress + Postgres saved reports with share links | Works via HTTP | Built; MockMvc tests pass (SSE, share links, limits) |
| 7 | React UI: question box, live progress, report with sources and confidence | Works in the browser | Built; Vitest runs in CI |
| 8 | Rate limit, deploy (Neon + Upstash + Render + Vercel), README, screenshots, small eval (10 questions, % claims verified) | Live demo link | Done. Live at https://citewise-sandy.vercel.app (backend on Render, Neon Postgres, Upstash Redis). Eval: 61 of 61 claims verified over 10 questions (docs/EVAL.md). Report screenshot in the README. |

Done when a question on the live site produces a report in which every shown claim links to a quote that
really exists in its source, and the README reports the measured verified-claim rate.
