# FixFlow

### AI-assisted maintenance ticket management

FixFlow brings maintenance reporting, staff review, technician assignment, and repair tracking into one workspace. Users report problems, admins classify and assign tickets, and technicians document the outcome. Optional Gemini integration suggests classifications and helps compare new issues with past repairs.

Built as a full-stack learning and portfolio project using **React, Spring Boot, PostgreSQL, and Python FastAPI**.

[Architecture diagrams](DIAGRAMS.md) | [Demo walkthrough](DEMO.md) | [Learning guide](LEARNING_GUIDE.md)

## Features

- **Role-based workspaces** for users, admins, and technicians.
- **Ticket tracking** with search, status filters, and dashboard counts.
- **Admin review and assignment** with separate original AI suggestions and staff-reviewed classifications.
- **Resolution notes** recording the cause, repair, and completion time.
- **Gemini classification** suggesting a category, priority, and summary for human review.
- **Similar past fixes** using PostgreSQL text matching, with optional Gemini relevance ranking and explanations.
- **Graceful AI fallback** so valid tickets can still be submitted when analysis fails, and text search remains available.
- **Persistent storage** for accounts, tickets, assignments, reviews, and repair notes.

## Technology stack

| Area | Technologies |
| --- | --- |
| Frontend | React, TypeScript, Vite |
| Backend | Java, Spring Boot, Spring Security, Spring JDBC |
| Database | PostgreSQL |
| AI service | Python, FastAPI, HTTPX, Google Gemini API |
| Build and verification | Maven, npm, Python unittest, Playwright, Oxlint |

Database access uses SQL through Spring JDBC's `JdbcClient`. This project does not use Hibernate, JPA, or Lombok.

## Architecture

FixFlow uses a layered client-server architecture with a separate AI service:

1. **React** sends API requests through the Vite development proxy.
2. **Spring Boot** handles authentication, authorization, validation, and ticket operations.
3. **The repository layer** executes SQL against PostgreSQL.
4. **Python FastAPI** receives optional AI requests from Spring Boot and calls Gemini.
5. Validated results return to React through the backend.

The frontend does not receive database credentials or the Gemini API key. See the [visual guide](DIAGRAMS.md) for detailed request flows.

For a quick presentation path, see the [demo walkthrough](DEMO.md). The [learning guide](LEARNING_GUIDE.md) explains the main code concepts and where to trace each request.

## Roles and workflow

| Role | Permissions |
| --- | --- |
| User | Create reports and view their own tickets and outcomes |
| Admin | View all tickets, review classifications, and assign technicians |
| Technician | View assigned tickets, update their status, record repairs, and search eligible past assignments |

A typical workflow is: **report -> admin review -> assignment -> in progress -> resolved**.

Resolving requires cause and resolution notes. Technicians can reopen assigned tickets; previous notes are retained. Review and assignment are separate actions, and the workflow is not a strictly enforced sequence.

## Run locally

The commands below use **Windows PowerShell**. Start with Git, a JDK supporting Java 21, Maven, Node.js/npm, Python, and PostgreSQL installed. Development has used Node.js 24, Python 3.12, and PostgreSQL 18; the Java compilation target is 21.

### 1. Clone the repository

```powershell
git clone https://github.com/TharukiTV/FixFlow.git
cd FixFlow
```

### 2. Create the database

Create a PostgreSQL database named `fixflow`, using pgAdmin or SQL:

```sql
CREATE DATABASE fixflow;
```

If it already exists, use the existing database. Spring Boot initializes the schema on startup. The default connection is `localhost:5432`, database `fixflow`, username `postgres`.

### 3. Start the Java backend

In a terminal at the repository root:

```powershell
cd fixflow-backend
.\start.ps1
```

Enter the PostgreSQL password at the masked prompt. Wait for `Started FixFlowApplication`. The backend listens at **http://localhost:8080**. Spring Boot also loads local identity-provider values from `fixflow-backend/.env`.

### 4. Start the React frontend

In a second terminal at the repository root:

```powershell
cd fixflow-frontend
npm.cmd ci --cache ../.npm-cache
npm.cmd run dev
```

Open **http://localhost:5173** to use FixFlow.

### 5. Start the optional AI service

In a third terminal at the repository root:

```powershell
cd fixflow-ai-service
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\start.ps1
```

Enter a Gemini API key at the masked prompt. The service listens at **http://127.0.0.1:8000**; its interactive API documentation is at `/docs`.

Keep each service terminal open. Do not start a second copy on the same port. If AI is unavailable, ticket submission may wait for the bounded analysis request before saving without a suggestion. Restarting Spring Boot clears login sessions but preserves database records.

### 6. Configure identity and test accounts

Follow [Authentication with Choreo Identity (Asgardeo)](#authentication-with-choreo-identity-asgardeo) to configure sign-in and create the USER, ADMIN, and TECHNICIAN test accounts.

## Configuration

Spring Boot loads `fixflow-backend/.env` when present. The startup scripts prompt for the database password and Gemini key; never put those secrets in source files.

| Variable | Service | Purpose |
| --- | --- | --- |
| `DB_URL` | Spring Boot | PostgreSQL JDBC URL; defaults to `jdbc:postgresql://localhost:5432/fixflow` |
| `DB_USERNAME` | Spring Boot | Database user; defaults to `postgres` |
| `DB_PASSWORD` | Spring Boot | Database password supplied by the startup prompt |
| `AI_SERVICE_URL` | Spring Boot | Python address; defaults to `http://127.0.0.1:8000` |
| `IDP_ISSUER_URI` | Spring Boot | Choreo Identity OIDC issuer |
| `IDP_CLIENT_ID` | Spring Boot | Confidential OIDC client ID |
| `IDP_CLIENT_SECRET` | Spring Boot | Confidential OIDC client secret, stored only in ignored `.env` |
| `FRONTEND_URL` | Spring Boot | Frontend origin for redirects and credentialed CORS |
| `IDP_ROLE_CLAIM` | Spring Boot | OIDC role claim name; defaults to `roles` |
| `GEMINI_API_KEY` | Python | Gemini credential supplied by the startup prompt |
| `GEMINI_MODEL` | Python | Model override; choose one available to your API project |
| `AI_MODE` | Python | Defaults to `gemini`; `demo` produces labelled sample classifications and disables Gemini ranking |

Never commit real passwords or API keys. Local dependencies, database files, environment files, and build output are excluded by `.gitignore`.

## Authentication with Choreo Identity (Asgardeo)

FixFlow uses OpenID Connect authorization-code login through Choreo Identity. Spring Security validates the provider response and keeps the authenticated user in a server-side session; the browser receives an HttpOnly session cookie. React loads `/api/auth/me` with credentials and sends a CSRF token from `/api/auth/csrf` with write requests. The Vite `/api` proxy keeps local API calls convenient, and the backend also allows credentialed CORS from the configured frontend origin.

The `roles` claim maps `fixflow-user`, `fixflow-admin`, and `fixflow-technician` to the local USER, ADMIN, and TECHNICIAN roles. If more than one recognized role is present, the backend chooses ADMIN, then TECHNICIAN, then USER because the current user table stores one role. Unknown or missing roles do not grant access. The backend refreshes that local role on each login and still enforces role and record access on every protected API request; hiding controls in React is only a usability measure.

On first login, the OIDC `sub` is stored as the external subject. Existing email-keyed users and their ticket references are linked only when the provider asserts `email_verified=true` and the email matches. An unverified email collision is denied. The schema migration adds a nullable unique external-subject column and makes `password_hash` nullable without changing existing email keys or ticket relationships.

### Provider console setup

1. Create a **Custom application** in Choreo Identity and configure it for OpenID Connect as a confidential client.
2. Set its redirect URI to `http://localhost:8080/login/oauth2/code/asgardeo`.
3. Enable the authorization-code grant and `client_secret_basic` authentication. Configure the `openid`, `profile`, `email`, and `roles` scopes, and map assigned roles to the `roles` claim in both the ID token and access token.
4. Create the provider roles `fixflow-user`, `fixflow-admin`, and `fixflow-technician`. Assign each test user exactly one role and give every user a unique email address.
5. Copy `fixflow-backend/.env.example` to `fixflow-backend/.env` if the local file does not exist. Fill in the client values locally; do not commit `.env` or paste the client secret into chat.

Example local configuration (placeholders only):

```dotenv
IDP_ISSUER_URI=https://your-tenant.example
IDP_CLIENT_ID=your-client-id
IDP_CLIENT_SECRET=your-client-secret
FRONTEND_URL=http://localhost:5173
IDP_ROLE_CLAIM=roles
```

Restart Spring Boot after changing the file. Start Vite and open `http://localhost:5173`; sign-in redirects through the backend at `http://localhost:8080`. Use `fixflow.user` to check the user report workspace, `fixflow.admin` to check review and assignment controls, and `fixflow.technician` to check assigned-ticket updates. Local logout clears the Spring session and returns to the frontend. The session cookie remains HttpOnly and SameSite=Lax for local OIDC navigation.

## How the AI features work

**Classification:** Gemini suggests a category, priority, and summary. Successful previews are cached in the login session for ten minutes. Submitting unchanged text during that window reuses the preview. Admin review is stored separately from the original suggestion.

**Past-fix comparison:** PostgreSQL supplies up to five text matches and twenty recent resolved tickets assigned to the technician. After deduplication, Gemini ranks up to five relevant candidates and explains the similarities. Returned IDs and explanations are validated; displayed repair notes come from the database. Access is checked again after the provider request.

This is a bounded candidate search, not a semantic search of every historical ticket. Similarity does not prove the same cause. Comparison results are not saved.

AI requests send report content, and for comparisons the candidate repair notes, to Google and may consume API quota. Temporary failures have capped retries within a twenty-second provider budget. Quota exhaustion, outages, or invalid responses produce errors or labelled text fallback rather than fabricated AI results.

## Project structure

```text
FixFlow/
|-- fixflow-frontend/      React UI, API client, browser tests
|-- fixflow-backend/       Java controllers, security, SQL repository
|-- fixflow-ai-service/    FastAPI endpoints, Gemini adapter, Python tests
|-- README.md             Project overview and local setup
|-- DIAGRAMS.md           Architecture and workflow diagrams
|-- DEMO.md               Presentation walkthrough
|-- LEARNING_GUIDE.md     Detailed lessons and troubleshooting
```

## Verification

Frontend checks, run inside `fixflow-frontend`:

```powershell
npm.cmd run build
npm.cmd run lint
npm.cmd run test:e2e
```

The Playwright configuration uses Microsoft Edge. Browser tests use mocked API responses.

Python checks, run inside `fixflow-ai-service`:

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
.\.venv\Scripts\python.exe -m unittest discover -s tests -v
```

Python tests simulate Gemini responses without consuming quota.

**AI evaluation:** [fixflow-ai-service/evaluation](fixflow-ai-service/evaluation/README.md) scores the classifier on a labelled test set (precision, recall, F1, CRITICAL recall) and compares Gemini with a locally trained TF-IDF + logistic regression baseline.

The older backend smoke scripts under `fixflow-backend/tests` depend on the removed password-registration/login endpoints and are retained only as historical examples. They are not runnable against current OIDC authentication. Use the Playwright tests for mocked auth and the Choreo Identity test users above for provider-backed checks. Do not run data-creating tests against your main database.

## Scope and future work

FixFlow is a local portfolio application, not a production deployment. It uses OIDC-backed session authentication, CSRF protection, and backend access checks. Provider-side logout, notifications, and a complete ticket audit history are not implemented.

Potential next steps include a full activity history, deployment hardening, and an explicitly permissioned shared repair knowledge base. Current technician searches remain limited to their assigned records.
