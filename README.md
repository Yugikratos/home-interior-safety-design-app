# Home Interior & Safety Design App

[![CI](https://github.com/Yugikratos/home-interior-safety-design-app/actions/workflows/ci.yml/badge.svg)](https://github.com/Yugikratos/home-interior-safety-design-app/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

**Upload a floor plan, get rooms detected, arrange furniture, and see live safety and walkability scores for every room.**

Planning a room layout usually means guessing whether there is enough clearance to move around, whether an exit path is blocked, and whether furniture is crammed together. This full-stack app turns a blueprint image into a working floor plan: an OpenCV service proposes room boundaries with a confidence score, the user refines them, and a Spring Boot API scores each room layout on a grid with A* pathfinding, human spacing rules and wall alignment. It can auto-arrange a room from templates or search several candidate layouts and keep the best one, then produces suggestions, a safety checklist and a printable summary. All "intelligence" is deterministic geometry, not an ML model, so every score is explainable.

## Architecture

```mermaid
flowchart LR
    U["Browser"] --> FE["React + TypeScript SPA<br/>(Vite, nginx)"]
    FE -->|"REST + JWT bearer token"| API["Spring Boot API<br/>Spring Security, JWT filter,<br/>auth rate limiting"]

    subgraph Backend["Spring Boot services"]
        direction TB
        API --> PS["ProjectService<br/>projects, rooms, furniture, uploads"]
        API --> LS["LayoutScoringService<br/>24x24 grid, A* exit path,<br/>spacing, alignment,<br/>multi-candidate auto-arrange"]
        API --> SS["Safety + Suggestion services"]
    end

    PS --> DB[("PostgreSQL<br/>users, projects, rooms, furniture")]
    PS --> FS[("Local blueprint storage<br/>PDF / PNG / JPG, 10 MB max")]
    API -->|"multipart image"| BP["Blueprint processor<br/>FastAPI + OpenCV<br/>Canny, Hough lines, contours"]
    BP -->|"room boxes + confidence"| API
```

All four services run together with `docker compose up --build`.

## Screenshots

| Blueprint with detected rooms | Interactive furniture editing | Room score and safety checklist |
|---|---|---|
| ![Blueprint layout](assets/blueprint-layout.png) | ![Furniture editing](assets/furniture-editing.png) | ![Suggestions and safety](assets/suggestions-safety.png) |

*Placeholders: screenshots still to be captured (see [Sample Screenshots](#11-sample-screenshots) for the full list and how to capture them).*

## Engineering decisions

- **Hough-line wall detection.** The blueprint processor runs Canny edges, then probabilistic Hough lines, merges near-parallel segments within 12 px into single walls, and closes gaps morphologically before finding enclosed contours. This copes with hand-drawn or scanned plans where wall strokes are broken.
- **Confidence scoring for detected rooms.** Each candidate contour gets a score from rectangularity (55%), relative area (30%) and corner count (15%), bounded to 0.35-0.98. Candidates are sorted by confidence and near-duplicates (over 60% overlap) are dropped, so the UI can show the most plausible rooms first and let the user correct the rest.
- **A* walkability scoring.** Each room is rasterised to a 24x24 occupancy grid from its furniture. A* (with distance-to-wall as the heuristic) searches for a path from the room centre to any edge. A blocked path drops the safety score and raises a warning; a long, winding path lowers the movement-flow score.
- **Multi-candidate auto-arrange.** Auto-arrange scores the current layout plus several candidate placements of the room's furniture types (seeded from the room type when the room is empty) with the same scoring function, and persists the highest-scoring one, so arranging never makes a room worse.
- **Percent-based coordinates.** Rooms are stored relative to the blueprint image and furniture relative to its room, so layouts survive resizing and re-rendering.
- **Ownership checks on every resource.** Every project-scoped endpoint, including rooms and furniture, resolves through the authenticated user, and other users' resources return 404 rather than 403.

## Tests

| Component | Framework | What is covered |
|---|---|---|
| `backend/` | JUnit 5, MockMvc, H2 | Auth and validation, project ownership, uploads, layout scoring, A* blocked/clear exit paths, overlap penalties, auto-arrange seeding and bounds, optimizer never worsening a layout, JWT issuing/expiry/tampering |
| `frontend/` | Vitest | Layout utilities: clamping, grid snapping, edge snapping, overlap ratio, furniture bounds |
| `blueprint-processor/` | pytest | Line merging, confidence scoring, duplicate suppression, endpoint validation, room detection on a synthetic floor plan |

GitHub Actions runs all three on every push and pull request (`.github/workflows/ci.yml`).

## 1. Overview

### 1.1 What This App Does

- Registers and authenticates users with JWT.
- Lets each user manage their own interior design projects.
- Stores blueprint uploads locally.
- Generates layout-aware design suggestions and safety recommendations.
- Displays rooms in a polished 2D SVG layout with furniture placeholders and safety markers.
- Lets users trace new rooms directly from PNG/JPG blueprints.
- Supports manual blueprint mapping for image blueprints.
- Provides an OpenCV blueprint processing service with edge detection, Hough line wall detection, enclosed contour filtering, and confidence scoring.
- Supports interactive furniture placement inside mapped rooms.
- Lets users drag, resize, rotate, and delete furniture items with persisted percentage coordinates.
- Auto-arranges furniture by scoring multiple candidate layouts and choosing the strongest option.
- Scores each mapped room layout in real time from room-grid occupancy, A* pathfinding, human spacing, wall alignment, movement flow, and safety.
- Generates house-level layout suggestions across room relationships.
- Keeps unmapped rooms visible in a fallback area when only some rooms are mapped.
- Provides a printable browser summary for project handoff.

### 1.2 Phase 3 Scope

- Included: React web app, Spring Boot API, PostgreSQL, JWT auth, local uploads, OpenCV-based room detection for PNG/JPG blueprints, manual room tracing, manual blueprint mapping, interactive furniture layout editing, spatial layout optimization, live room-grid scoring, A* center-to-exit pathfinding, human spacing rules, house-level relationship checks, spatially aware suggestions, layout-based safety checks, 2D visualization, printable summary.
- Not included: AI models, ML training, door/window detection, 3D visualization, mobile app, cloud file storage, PDF auto-detection.

## 2. Architecture

### 2.1 Tech Stack

- Frontend: React + Vite + TypeScript
- Backend: Spring Boot + Java 17
- Blueprint processor: Python + FastAPI + OpenCV
- Database: PostgreSQL
- Auth: JWT
- Runtime: Docker Compose

### 2.2 Repository Structure

```text
frontend/              React app
frontend/src/pages     Login, register, dashboard, project detail
frontend/src/components UI components and project widgets
backend/               Spring Boot API
backend/src/main/java  Controllers, services, repositories, models
backend/src/test       Backend integration tests
blueprint-processor/   FastAPI OpenCV room detection service
docker-compose.yml     Postgres, backend, frontend, and blueprint processor services
.env.example           Example environment configuration
```

## 3. Setup

### 3.1 Prerequisites

- Docker and Docker Compose
- Java 17+
- Maven 3.9+
- Node.js 20+

### 3.2 Environment

Copy `.env.example` to `.env` and adjust values if needed.

```powershell
Copy-Item .env.example .env
```

No default user is seeded. Open the frontend, choose `Register`, and create an account before logging in.

## 4. Running The App

### 4.1 Docker

```powershell
docker compose up -d
```

Use this command for normal runs after the images have already been built.

Rebuild after code or dependency changes:

```powershell
docker compose up --build -d
```

Services:

- Frontend: http://localhost:5173
- Backend: http://localhost:8080
- PostgreSQL: localhost:5432
- Blueprint processor: http://localhost:8000

Check running containers:

```powershell
docker compose ps
```

Stop the app:

```powershell
docker compose down
```

### 4.2 Local Development

Start PostgreSQL:

```powershell
docker compose up postgres
```

Start the blueprint processor locally through Docker when developing backend integration:

```powershell
docker compose up blueprint-processor
```

Start backend:

```powershell
cd backend
mvn spring-boot:run
```

Start frontend:

```powershell
cd frontend
npm install
npm run dev
```

Frontend npm commands use `frontend/package.json`. If you are at the repo root, either `cd frontend` first or use `npm --prefix frontend run dev`.

## 5. Features

### 5.1 Project Workflow

- Create, edit, delete, and view projects.
- Upload one blueprint per project.
- Add, edit, and delete rooms.
- Save design preferences.
- View layout-aware suggestions and safety recommendations.
- Auto-detect likely room rectangles from uploaded PNG/JPG blueprints.
- Trace new rooms directly from uploaded PNG/JPG blueprints.
- Map room rectangles over uploaded PNG/JPG blueprints.
- Refine mapped rooms with drag, resize handles, snapping, alignment guides, and soft overlap warnings.
- Add or auto-arrange furniture in selected mapped rooms, then adjust furniture with drag, resize, rotate, and delete controls.
- Review live room scores for space utilization, spacing accuracy, wall alignment, movement flow, and path safety while editing furniture.
- Print a project summary from the browser.

### 5.2 Frontend UX

- Sidebar navigation: Dashboard, Projects, Logout.
- Dashboard: project cards, active project count, loading states, create/edit/delete actions.
- Project detail workspace: fixed sidebar, sticky top header, left mapping tools, central blueprint canvas, right rooms panel, results below canvas, setup forms at the bottom.
- Rooms: card layout with type, dimensions, and actions.
- Suggestions: grouped by room with visual furniture chips, room-size logic, placed-furniture context, and explanation text.
- Safety: grouped by Fire, Smoke Detection, Exit Path, and Electrical Safety with High/Medium/Low priorities and layout-aware warnings.
- 2D layout: mapped rooms align over the faint blueprint image; unmapped rooms render in a fallback area with dashed borders and `Not mapped` labels.
- Layout helper: mapped and unmapped room lists show above the layout, and unmapped rooms include a `Map this room` action.
- Auto detection: click `Auto Detect Rooms` to call the Python OpenCV service. It uses Canny edges, Hough line wall detection, enclosed contour filtering, and confidence scoring. Detected rectangles are saved as editable mapped rooms named `Detected Room N`.
- Blueprint tracing: draw a rectangle over a PNG/JPG blueprint, enter room details, and create a room with saved mapping coordinates.
- Blueprint mapping: map existing rooms over PNG/JPG blueprints and reuse saved percentage coordinates in the 2D layout.
- Mapping precision: mapped room coordinates use the exact rendered blueprint image bounds, not the surrounding canvas.
- Room editing: mapped rooms can be selected, dragged, resized from corners, snapped to grid/edges, and persisted.
- Furniture editing: selected mapped rooms expose an Add Furniture panel for Bed, Sofa, Table, Wardrobe, and TV unit. Furniture can be auto-arranged, selected, dragged within room bounds, resized, rotated, deleted, and reloaded from the backend.
- Spatial intelligence: selected mapped rooms show a debounced live score card backed by room-grid occupancy, A* pathfinding, human spacing rules, overlap checks, wall alignment, layout optimization, and structured improvement suggestions.
- Export summary: browser print support with project details, rooms, preferences, suggestions, safety checklist, and printable layout.

## 6. API Reference

All project APIs require a JWT bearer token. Missing or invalid tokens return `401`; authenticated users can only access their own projects.

### 6.1 Auth

- `POST /auth/register` - create an account and return a JWT session.
- `POST /auth/login` - authenticate and return a JWT session.

### 6.2 Projects

- `GET /projects`
- `POST /projects`
- `GET /projects/{id}`
- `PUT /projects/{id}`
- `DELETE /projects/{id}`

### 6.3 Project Resources

- `POST /projects/{id}/blueprint`
- `GET /projects/{id}/blueprint/file`
- `POST /projects/{id}/blueprint/detect`
- `GET /projects/{id}/rooms`
- `POST /projects/{id}/rooms`
- `PUT /projects/{id}/rooms/{roomId}`
- `DELETE /projects/{id}/rooms/{roomId}`
- `POST /projects/{id}/rooms/{roomId}/furniture`
- `PUT /projects/{id}/rooms/{roomId}/furniture/{furnitureId}`
- `DELETE /projects/{id}/rooms/{roomId}/furniture/{furnitureId}`
- `POST /projects/{id}/rooms/{roomId}/furniture/auto-arrange`
- `GET /projects/{id}/rooms/{roomId}/layout-score`
- `POST /projects/{id}/rooms/{roomId}/layout-optimize`
- `GET /projects/{id}/layout-suggestions`
- `GET /projects/{id}/preferences`
- `POST /projects/{id}/preferences`
- `GET /projects/{id}/suggestions`
- `GET /projects/{id}/safety`

## 7. Validation And Storage

### 7.1 Validation Rules

- Blueprint uploads support PDF, PNG, JPG, and JPEG only.
- Auto detection supports PNG and JPG only.
- Maximum blueprint upload size is 10MB.
- Room length and width must be greater than zero.
- Manual room mapping stores optional `mapX`, `mapY`, `mapWidth`, and `mapHeight` percentage coordinates relative to the rendered blueprint image.
- Rooms without mapping still appear in the 2D layout using automatic fallback placement.
- Furniture stores `xPercent`, `yPercent`, `widthPercent`, `heightPercent`, and `rotationAngle` relative to its room.
- Furniture is constrained to remain inside room bounds.
- Auto Arrange replaces the selected room's furniture with a room-type-specific starter layout.
- Layout scoring returns `overallScore`, `space`, `spacing`, `alignment`, `safety`, unused-space percentage, and structured `warning`, `improve`, or `suggestion` messages.
- Spatial scoring divides each room into a 24x24 grid, marks furniture as obstacles, and runs A* from room center to a boundary exit.
- Layout optimization generates multiple candidate furniture layouts, scores them, and persists the best layout.
- Safety checks include smoke detector coverage, extinguisher placement, A* exit path clearance, furniture overlap, human spacing, movement flow, and overcrowding.
- Supported room types: Bedroom, Living room, Kitchen, Bathroom, Dining room.
- Supported styles: Modern, Minimal, Classic, Industrial.
- Supported budgets: Low, Medium, High.

### 7.2 File Storage

Uploaded blueprint files are stored under `backend/uploads` when running locally and in the `backend_uploads` Docker volume when running through Docker Compose.

## 8. Verification

### 8.1 Backend

```powershell
cd backend
mvn test
```

Blueprint processor:

```powershell
cd blueprint-processor
python -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements-dev.txt
python -m pytest
```

If Maven is not installed locally:

```powershell
cd backend
docker run --rm -v ${PWD}:/app -w /app maven:3.9.9-eclipse-temurin-17 mvn test
```

### 8.2 Frontend

Run frontend commands from the `frontend/` directory:

```powershell
cd frontend
npm install
npm test
npm run build
npm audit --audit-level=moderate
```

Equivalent build command from the repo root:

```powershell
npm --prefix frontend run build
```

### 8.3 Docker

```powershell
docker compose up --build -d
docker compose ps
```

Expected checks:

- Frontend responds at `http://localhost:5173`.
- Backend health responds at `http://localhost:8080/health` with `{"status":"ok"}`.
- Unauthenticated `GET /projects` returns `401`.
- `npm audit --audit-level=moderate` reports no moderate-or-higher vulnerabilities.

## 9. Production Checklist

The stack ships with production hardening enabled by default. Before deploying:

- Set `JWT_SECRET` to a unique random value of at least 32 characters (`openssl rand -base64 48`). The backend refuses to start with a shorter secret and logs a warning if the development default is still in use.
- Set `FRONTEND_ORIGIN` to the deployed frontend URL(s), comma-separated. CORS only allows the configured origins.
- Set `SPRING_JPA_HIBERNATE_DDL_AUTO=validate` once the schema is stable so the app never mutates the production schema (consider adopting Flyway migrations as a follow-up).
- Serve traffic over HTTPS behind a reverse proxy; the backend already emits HSTS, referrer-policy, and content-type protection headers, and the frontend nginx adds SPA security headers, gzip, and immutable asset caching.
- Auth endpoints are rate limited per client IP (default 30 requests/minute, configurable via `AUTH_RATE_LIMIT_PER_MINUTE`; set `0` to disable).
- Uploads are validated by extension, content type, and file magic bytes; the blueprint processor additionally caps payloads at 10MB and image dimensions at 8000px.
- All containers run as non-root users, restart automatically (`unless-stopped`), and have healthchecks. PostgreSQL and the blueprint processor are bound to `127.0.0.1` only.
- Migration note: if your `backend_uploads` volume predates the non-root images, fix its ownership once with `docker compose exec -u root backend chown -R appuser:appuser /app/uploads` (otherwise uploads fail with `AccessDeniedException`). Fresh volumes get correct ownership automatically.
- Calls from the backend to the blueprint processor use a shared HTTP client with 5s connect / 30s read timeouts, so a stalled processor cannot exhaust request threads.
- The backend shuts down gracefully (20s drain window) and returns sanitized error responses for unexpected failures while logging the full stack trace server-side.

## 10. Demo Flow

Register -> Login -> Create Project -> Upload Blueprint -> Auto Detect Rooms or Trace Rooms From Blueprint -> Refine Room Position With Drag/Resize -> Add Furniture or Auto Arrange -> Drag/Resize/Rotate Furniture -> Watch Spatial Room Score and Live Suggestions -> Save Preferences -> Generate Suggestions -> View Safety Recommendations -> View 2D Layout -> Print Summary.

## 11. Sample Screenshots

Screenshots can be added under the `assets/` folder after running the Phase 3 walkthrough.

### Dashboard

![Dashboard](assets/dashboard.png)

### Project Detail

![Project Detail](assets/project-detail.png)

### Blueprint Preview With 2D Layout

![Blueprint Layout](assets/blueprint-layout.png)

### Partial Mapping Fallback Layout

![Partial Mapping Layout](assets/partial-mapping-layout.png)

### Manual Blueprint Mapping

![Manual Mapping](assets/manual-mapping.png)

### Interactive Furniture Layout Editing

![Furniture Editing](assets/furniture-editing.png)

### Trace Rooms From Blueprint

![Blueprint Tracing](assets/blueprint-tracing.png)

### Phase 3 Result Dashboard

![Result Dashboard](assets/result-dashboard.png)

### Suggestions And Safety Checklist

![Suggestions Safety](assets/suggestions-safety.png)

### Printable Summary

![Printable Summary](assets/print-summary.png)

### How To Capture Screenshots

- Run the app with `docker compose up -d`.
- Open `http://localhost:5173`.
- Register or log in.
- Create a sample project.
- Upload a sample blueprint.
- Click `Auto Detect Rooms` on a PNG/JPG blueprint, or use Trace new room.
- Draw room rectangles in Manual Blueprint Mapping.
- Use `Map this room` from the 2D layout for any unmapped rooms.
- Select a mapped room and add furniture or click `Auto Arrange` from the Add Furniture panel.
- Move or resize furniture and capture the live Room Score card and issue highlights.
- Drag, resize, rotate, and delete furniture items to capture the interactive layout editor.
- Save preferences.
- Generate suggestions.
- Open each page and save screenshots into `/assets`.

Screenshots are intentionally not generated automatically because they depend on local browser rendering and sample blueprint data.

## License

[MIT](LICENSE)
