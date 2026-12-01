# Recruiting and Application Management System

CSI 5324 Software Engineering I, Fall 2026, Team 3 "Five Guys" (Baylor University).

## What it does

A web system for job postings and applications. Applicants search for jobs, apply, and follow
the stage of each application. Recruiters publish job postings and move applications through
the stages. Administrators manage accounts and roles.

## How to set it up and open it

You need Java 21 (JDK), Node.js 22.12 or newer, and Git. Maven is not needed; the project
includes the Maven Wrapper.

1. Unzip the package (or `git clone https://github.com/baylor-csi5324-team3/recruiting-system.git`)
   and open a terminal in the `recruiting-system` folder.
2. Database: the team shares one PostgreSQL database on Neon. Copy `backend/.env.example`
   to `backend/.env` and fill in `DB_URL`, `DB_USER` and `DB_PASSWORD` (ask Luyu for the values;
   never commit `.env`).
3. Start the back end (keep this terminal open):

   ```bash
   cd backend
   ./mvnw spring-boot:run        # Windows: .\mvnw.cmd spring-boot:run
   ```

4. In a second terminal, start the front end:

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

5. Open http://localhost:5173 and click **Sign in**. All sample accounts use the password
   `Demo-pass-2026`:
   - applicant@example.com (applicant)
   - recruiter@example.com (recruiter)
   - admin@example.com (administrator)

## Tests

Run `./mvnw test` in `backend`. There are 160 tests. They use an in-memory test database, so no `.env` is needed.
Run `npm test` in `frontend`. There are 6 Vitest tests.

## Repository structure

```text
recruiting-system/
├── backend/                Spring Boot back end (Java 21, Maven Wrapper)
│   ├── .env.example        template for backend/.env (DB_URL, DB_USER, DB_PASSWORD)
│   └── src/
│       ├── main/java/edu/baylor/csi5324/rams/
│       │   ├── domain/     entities and enums
│       │   ├── repository/ Spring Data repositories
│       │   ├── service/    business logic
│       │   ├── web/        REST controllers
│       │   ├── config/     clock, password, login gate, sample-data seeder
│       │   └── system/     system info endpoint
│       └── test/           JUnit tests
├── frontend/               React front end (Vite, TypeScript)
│   └── src/
│       ├── features/       recruiting pages and components
│       ├── lib/            API client and helpers
│       └── test/           Vitest tests
└── docs/                   requirements, design, meeting logs, course files
```


## Deployment

- **Back end (Render):** New Blueprint from this repo; `render.yaml` creates the Docker web service `recruiting-system-backend` (free plan, Ohio). Enter `DB_URL`, `DB_USER`, `DB_PASSWORD` (Neon) in the Render dashboard. Health check: `/api/system/info`.
- **Front end (Vercel):** Import the repo, Root Directory `frontend`, build `npm run build` (framework auto-detected; TanStack Start/Nitro builds its own output). `frontend/vercel.json` forwards `/api/*` to Render; update its URL once Render shows the real service address.
- **Public URL:** https://YOUR-PROJECT.vercel.app (placeholder)
