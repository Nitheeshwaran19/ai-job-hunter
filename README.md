# AI Job Hunter

AI Job Hunter is a local MVP that discovers real public job postings, analyzes a truthful resume, matches jobs to candidate preferences, prepares applications, and tracks application state.

## Primitives

- PostgreSQL 17 with pgvector through Docker Compose
- Spring Boot 3.4 / Java 21 / JPA / Flyway
- Next.js 16 / React 19 / TypeScript / Tailwind CSS
- Greenhouse and Lever public APIs
- Ashby, SmartRecruiters, Workable, Remotive, Adzuna India, and Jooble India APIs
- Manual job import for postings found on Naukri, LinkedIn, or company career pages
- Optional local Ollama via configuration; no paid API is required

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
4. Start the backend:
   `cd backend && mvn spring-boot:run`
5. Start the frontend:
   `cd frontend && npm install && npm run dev`

## URLs

- Frontend: `http://localhost:3000`
- Health: `http://localhost:8080/api/v1/health`
- Dashboard: `http://localhost:3000/dashboard`
- Settings: `http://localhost:3000/settings`
- Jobs: `http://localhost:3000/jobs`
- Applications: `http://localhost:3000/applications`

The shared navigation shows backend/database connectivity on every route. The application tracker can record user-confirmed progress and keeps an audit history; changing a status does not submit anything to an employer.

Job discovery reads public ATS/job-board APIs only. Greenhouse, Lever, Ashby, SmartRecruiters, Workable, and Remotive are configured from company board/account slugs. Adzuna India and Jooble India are inactive until their API credentials are configured. Missing `job_sources` rows are seeded by Flyway and also created defensively by the discovery service. On Jobs, use **Quick import** to manually add a posting URL and details; the app does not scrape Naukri/LinkedIn or bypass CAPTCHAs.

Discovery defaults prioritize India locations when match scores tie. Set `INDIA_LOCATION_BOOST=false` to turn that ordering off, or `INDIA_JOBS_ONLY=true` to filter out non-India, non-Worldwide/APAC results. Add optional keys as `ADZUNA_APP_ID`, `ADZUNA_APP_KEY`, and `JOOBLE_IN_API_KEY`. Board lists can be changed through `GREENHOUSE_BOARDS`, `LEVER_SITES`, `ASHBY_BOARDS`, `SMARTRECRUITERS_COMPANIES`, and `WORKABLE_ACCOUNTS`.

## API Groups

- Resume: `/api/v1/resumes/upload`, `/api/v1/resumes/master`
- Profile: `/api/v1/profile`
- Job discovery: `/api/v1/jobs/discover`, `/api/v1/jobs`, `/api/v1/jobs/{id}`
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
