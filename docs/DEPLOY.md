# Deploying CiteWise for free

Four free services. Do them in this order; each takes a few minutes. Never paste keys into the repo: they only go into
the dashboards below.

## 1. Neon (Postgres)
1. neon.tech -> create a project `citewise`.
2. Copy the **connection string** (`postgresql://user:password@host/db?sslmode=require`). This is `DATABASE_URL`.
3. Nothing else: Flyway creates the `report` table when the backend first starts.

## 2. Upstash (Redis)
1. upstash.com -> create a Redis database (free plan), pick the region closest to Render (Singapore).
2. Copy the **Redis URL** that starts with `rediss://` (TLS). This is `REDIS_URL`.

## 3. Groq (AI)
1. console.groq.com -> API keys -> create a key. This is `GROQ_API_KEY`.

## 4. Render (backend)
1. render.com -> **New -> Blueprint** -> pick the `citewise` GitHub repo. It reads `render.yaml`.
2. Fill the asked values: `GROQ_API_KEY`, `DATABASE_URL`, `REDIS_URL`, and for now put `FRONTEND_ORIGIN` = `https://placeholder.vercel.app`.
   (`GITHUB_TOKEN` and `OPENALEX_API_KEY` are optional.)
3. Wait for the deploy. Check `https://<your-service>.onrender.com/actuator/health` -> `{"status":"UP"}`.
4. The free plan sleeps when idle; the first request after a pause takes about 30 seconds. The web page pings the server on load to wake it.

## 5. Vercel (frontend)
1. vercel.com -> **Add New Project** -> the same repo -> **Root Directory: `frontend`**. Framework: Vite.
2. Environment variable: `VITE_API_URL` = your Render URL (no trailing slash).
3. Deploy. `frontend/vercel.json` makes share links like `/r/<id>` work.
4. Back in Render, change `FRONTEND_ORIGIN` to your real Vercel URL (add `,https://*.vercel.app` to allow preview deployments) and redeploy.

## 6. Check it works
1. Open the Vercel URL, ask *"Kafka vs RabbitMQ for event-driven systems?"*, watch the progress, open a few checked quotes.
2. Click **Copy share link**, open it in a private window: the same report appears.
3. Put the live link in the README and in `docs/PLAN.md`.

## 7. Run the evaluation and fill in the README
```
$env:CITEWISE_EVAL='true'; $env:GROQ_API_KEY='<your key>'; cd backend; .\mvnw.cmd test -Dtest=EvalRunnerTest
```
It takes about 5 to 10 minutes (it pauses between questions for the free AI limit). Copy the headline from `docs/EVAL.md`
into the README's "Measured verified-claim rate". Take 2 or 3 screenshots (home, live progress, a report with an opened quote)
and add them to the README.

## Troubleshooting
| Symptom | Likely cause |
|---|---|
| Page says "Lost the connection" | Server is waking up (wait 30 s and retry) or `VITE_API_URL` is wrong. |
| Browser console shows a CORS error | `FRONTEND_ORIGIN` on Render does not match the Vercel URL exactly. |
| "The server's AI key was rejected" | `GROQ_API_KEY` missing or wrong on Render. |
| "daily limit has been reached" | Groq's free daily quota is used up; try later. |
| Reports have no share link | `DATABASE_URL` is wrong; check the Render logs for "Could not save report". |
