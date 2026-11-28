# CiteWise — notes for Claude

Personal portfolio project by Devi (GitHub: Devisri4), built to get SDE / Java / Full Stack roles.
The plan, decisions and step status live in [docs/PLAN.md](docs/PLAN.md) — read it first and update the
status column when a step is finished.

## How to work here
- One step at a time. Explain simply; don't add work that isn't in the plan.
- Verify before saying something works (run the build/tests and show the result).
- One commit per finished step. Tell Devi when to push; Devi pushes (gh: switch to Devisri4 first).
- Commits are authored by Devi only: NO `Co-Authored-By` or any other Claude/AI attribution line in
  commit messages or PR descriptions.
- Devi's other projects (Downloads\reposcout, Downloads\seatlock, Downloads\vehicle-store, ...) are READ-ONLY
  references: read them for style and patterns, never change any file in them.
- Free tools and free APIs only. Never commit keys — environment variables / git-ignored `.env`.
- Keep this project fully separate from any employer code.
- Reuse patterns from Devi's RepoScout (Downloads\reposcout) and SeatLock (Downloads\seatlock): Groq setup,
  Redis setup, CI layout, Docker + Render, README style. Don't copy code blindly; keep it consistent.

## Build
- Company laptop: nothing can be installed. No Node.js and no local Docker.
- Java 21 is at `C:\Java\jdk-21.0.12.1+1` (PATH default is Java 17):
  `$env:JAVA_HOME='C:\Java\jdk-21.0.12.1+1'; cd backend; .\mvnw.cmd verify`
- React build and container-based tests run in GitHub Actions CI.
