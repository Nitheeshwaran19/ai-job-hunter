# AI Job Hunter

AI Job Hunter is a local MVP that discovers real public job postings, analyzes a truthful resume, matches jobs to candidate preferences, prepares applications, and tracks application state.

## Primitives

- PostgreSQL 17 with pgvector through Docker Compose
- Spring Boot 3.4 / Java 21 / JPA / Flyway
- Next.js 16 / React 19 / TypeScript / Tailwind CSS
- Spring Security account registration and sign-in with private per-user workspaces
- Greenhouse and Lever public APIs
- Ashby, SmartRecruiters, Workable, Remotive, Adzuna India, Jooble India, Jobicy, and Himalayas public APIs
- Manual job import for postings found on Naukri, LinkedIn, or company career pages
- Local Spring AI through Ollama for resume coaching, semantic job matching, and job summaries

## Prerequisites

- Docker Desktop
- Java 21
- Maven
- Node.js and npm

## Setup

1. Copy `C:\Users\nithe\ai-job-hunter\.env.example` to `.env`.
2. Docker uses host port `5433` in the local fallback while `.env.example` retains the default `5432`.
3. Start PostgreSQL:
   `docker compose up -d`
4. Start the backend from the `backend` directory:
   `cd backend && mvn spring-boot:run`
   Spring Boot loads the root `.env` automatically when started this way.
5. Start the frontend:
   `cd frontend && npm install && npm run dev`

## URLs

- Frontend: `http://localhost:3000`
- Health: `http://localhost:8080/api/v1/health`
- Dashboard: `http://localhost:3000/dashboard`
- Settings: `http://localhost:3000/settings`
- Jobs: `http://localhost:3000/jobs`
- Applications: `http://localhost:3000/applications`

The application tracker can record user-confirmed progress and keeps an audit history; changing a status does not submit anything to an employer.

## Accounts and privacy

Register at `/register` with your name and email. The app emails a short-lived one-time code; after verifying it, set and confirm a password of at least 12 characters. Email verification is required only during account creation, not on normal sign-in. The backend uses BCrypt password hashes, server-side sessions in HTTP-only cookies, and CSRF protection. Resume/profile/settings/application APIs require authentication, and user-specific match results and manually imported jobs are scoped to the signed-in account. Public job-board postings remain shared.

To enable registration emails, configure an SMTP provider in `.env`: `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and `MAIL_FROM`. The sender address must be permitted by your provider. For Gmail, enable 2-Step Verification and create an app password; use that app password as `MAIL_PASSWORD`, not your normal Google password. Outlook/Microsoft 365, Yahoo, Zoho, Brevo, SendGrid, Amazon SES, and other SMTP services can also be used with their provider-specific host, login, and sender settings. SMTP providers may require a verified sender, app password, API-generated SMTP credentials, or account-level SMTP access. The app does not send mail without credentials you control; never commit them or share them in chat. No separate OTP signing secret is needed. Codes expire after 10 minutes, can be resent no more than once per minute (three sends per hour per address), and allow at most five guesses. The raw code is not stored or returned by the API; OTPs and one-time registration tokens are stored as BCrypt hashes. If required SMTP settings are missing or mail delivery fails, registration reports an actionable configuration error instead of creating an unverified account.

Existing data from the old passwordless local candidate account is intentionally not assigned automatically to the first person who registers. Sign in to the new account and upload your resume again to save it privately under that account.

For deployment, serve the frontend and backend over HTTPS, set `SESSION_COOKIE_SECURE=true`, and configure `CORS_ALLOWED_ORIGINS` to the exact frontend origin. Password recovery and distributed login/request throttling are not yet included; add them before opening registration to the public internet.

Job discovery reads public ATS/job-board APIs only. Greenhouse, Lever, Ashby, SmartRecruiters, and Workable are configured from company board/account slugs. Adzuna India and Jooble India are inactive until their API credentials are configured. Jobicy's public feed is queried for India-eligible remote roles; Himalayas is queried for roles open to India or worldwide. Both are free public feeds that require source attribution, and the app links their source names while preserving each returned application URL unchanged. Himalayas listings are filtered by India eligibility and expired listings are skipped. Public APIs may rate-limit requests or change terms; the app caps Jobicy/Himalayas pagination to keep discovery bounded. Missing `job_sources` rows are seeded by Flyway and also created defensively by the discovery service. On Jobs, use **Quick import** to manually add a posting URL and details; the app does not scrape Naukri/LinkedIn or bypass CAPTCHAs.

## Local AI with Ollama

Spring AI uses the Ollama model starter. AI is enabled by default for bounded resume coaching, semantic job matching, and on-demand job summaries. Resume profile facts and scoring remain deterministic; AI suggestions do not modify the resume or invent candidate facts.

1. Install and start [Ollama](https://ollama.com/) locally.
2. Pull the configured model: `ollama pull llama3.2`.
3. `OLLAMA_BASE_URL` defaults to `http://localhost:11434` and `OLLAMA_MODEL` defaults to `llama3.2`.
4. Upload a resume to receive AI coaching suggestions alongside its deterministically extracted profile. Use **Refresh review** to reprocess a saved resume without uploading it again; use **AI job summary** on a job detail page for its summary.

Resume text is sent to the configured Ollama endpoint; the default is local. Configuring a remote endpoint shares resume text with that endpoint's operator. If Ollama or the model is unavailable, the app keeps deterministic analysis and reports the fallback on the Resume page.

Discovery prioritizes recognized Indian metro hubs ahead of India-wide locations, India-eligible remote postings, and other locations. City-only results from Indian hubs and state-only locations count as India when `INDIA_JOBS_ONLY=true`; set `INDIA_LOCATION_BOOST=false` to turn off India-first ordering. The Adzuna India and Jooble India providers require `ADZUNA_APP_ID`, `ADZUNA_APP_KEY`, and `JOOBLE_IN_API_KEY`; without these, city-based onsite/hybrid API results are unavailable. Jobicy and Himalayas primarily supply India-eligible remote jobs. Board lists can be changed through `GREENHOUSE_BOARDS`, `LEVER_SITES`, `ASHBY_BOARDS`, `SMARTRECRUITERS_COMPANIES`, and `WORKABLE_ACCOUNTS`.

The Jobs search suggests matching titles, companies, and locations as you type. Search handles case-insensitive partial text and common spelling mistakes using PostgreSQL trigram matching; expired postings are excluded. Suggestions are based on postings visible to the signed-in user and require at least two characters.

## API Groups

- Resume: `/api/v1/resumes/upload`, `/api/v1/resumes/master`, `POST /api/v1/resumes/master/analyze`
- Accounts: `POST /api/v1/auth/register` (send verification code), `POST /api/v1/auth/register/verify`, `POST /api/v1/auth/register/complete`, `POST /api/v1/auth/login`, `GET /api/v1/auth/me`, `POST /api/v1/auth/logout`
- Profile: `/api/v1/profile`
- Job discovery: `/api/v1/jobs/discover`, `/api/v1/jobs`, `/api/v1/jobs/{id}`
- AI job summary: `POST /api/v1/jobs/{id}/ai-summary`
- Job search suggestions: `GET /api/v1/jobs/suggestions?q=software`
- Manual job import: `POST /api/v1/jobs/import`
- Matching: `/api/v1/matching/run`
- Applications: `/api/v1/applications/prepare/{jobId}`, `/api/v1/applications`, `/api/v1/applications/{id}`, `PATCH /api/v1/applications/{id}/status`
- Dashboard: `/api/v1/dashboard`
- Settings: `/api/v1/settings`
- Scheduler: `/api/v1/scheduler/run-now`

Application status updates accept a JSON body such as `{"status":"APPLIED","details":"Submitted manually on the employer site."}`. Supported transitions are validated and recorded as application events.

Manual job imports accept `title`, `company`, `location`, `workMode`, `compensationText`, `applyUrl`, `description`, and `source` (`NAUKRI`, `LINKEDIN`, `CAREER_PAGE`, or `CUSTOM`). Re-importing a job with the same company/title/location returns the existing job rather than adding a duplicate.

## Constraints

The application never adds unverified resume skills or experience. External applications are prepared only; the system does not bypass CAPTCHAs or anti-bot controls and does not guess missing application answers.
