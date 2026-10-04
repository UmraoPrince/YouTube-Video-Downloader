# QuickFetch — one-page fast media downloader (MVP)

Paste a supported public media URL → analyze → pick quality → download. Free users get up to 480p; 720p and above are locked as Premium. No accounts, no payments, no dashboard — by design.

Three parts:

| Part | Path | What it is |
|---|---|---|
| **Backend (authoritative)** | `backend/` | Java 17 + Spring Boot 3.3 REST API. The real product backend. |
| **Frontend** | `frontend/` | React + Vite single page app. Talks only to the API. |
| **Reference runtime** | `reference/` | Node/Express port of the exact same business logic. Used for live end-to-end testing in restricted environments; also handy for local hacking. |

The frontend never enforces business rules. Quality locks, rate limits, concurrency caps, retries and file validation all happen server-side. The UI just renders what the API says.

## Prerequisites

- Java 21 + Maven (for the backend)
- Node.js 18+ (for the frontend and reference runtime)
- `yt-dlp` on PATH (`pip install yt-dlp`)
- `ffmpeg` + `ffprobe` on PATH

## 1. Run the backend (Spring Boot)

```bash
cd backend
mvn spring-boot:run
```

API comes up on `http://localhost:8080`. All tunables live in `src/main/resources/application.yml` under the `quickfetch:` prefix (free max height, worker pool size, rate limit, retention, binary paths…).

Endpoints:

```
GET  /api/v1/health
POST /api/v1/media/analyze            { "url": "https://…" }
POST /api/v1/downloads                { "mediaId", "formatId", "quality"?, "container"? }
GET  /api/v1/downloads/{jobId}
POST /api/v1/downloads/{jobId}/cancel
GET  /api/v1/downloads/{jobId}/file   (streams the finished file)
POST /api/v1/feedback                 { "jobId"?, "rating"?, "comment"? }
```

Every response uses the unified envelope: `{ "success": true, "data": … }` or `{ "success": false, "error": { "code", "message" } }`. Error codes are controlled (`INVALID_URL`, `UNSUPPORTED_PLATFORM`, `PREMIUM_REQUIRED`, `RATE_LIMITED`, `TOO_MANY_ACTIVE_DOWNLOADS`, `JOB_EXPIRED`, …) and mapped to sensible HTTP statuses.

Unit tests cover the critical business rules:

```bash
cd backend && mvn test
```

(Covers access policy, SSRF-safe URL validation, platform detection, format normalization, job state machine transitions, filename sanitization, concurrency policy.)

## 2. Run the frontend (React + Vite)

```bash
cd frontend
npm install
npm run dev          # http://localhost:5173
```

Point it at whichever backend you like:

```bash
VITE_API_BASE=http://localhost:8080 npm run dev     # Spring Boot
VITE_API_BASE=http://localhost:8787 npm run dev     # reference runtime
```

Production build: `npm run build` → `dist/`.

UI states are an explicit machine (`IDLE → ANALYZING → READY → STARTING_DOWNLOAD → DOWNLOADING → PROCESSING → COMPLETED | ERROR | CANCELLED`). Polling stops on every terminal state, duplicate clicks are guarded, and premium rows are rendered disabled with a badge — but the *real* gate is the backend rejecting them with `PREMIUM_REQUIRED`.

## 3. Reference runtime (Node)

Same business logic as the Java backend, mirrored module-for-module, so the flow can be exercised without Maven:

```bash
cd reference
npm install
PORT=8787 node src/server.js
```

Env overrides: `QF_STORAGE_DIR`, `QF_FREE_MAX_HEIGHT`, `QF_YTDLP`, `QF_FFMPEG`, `QF_FFPROBE`.

### Offline E2E test harness

The sandbox has no internet, so `test/fake-ytdlp.sh` emulates yt-dlp (realistic `-J` JSON, simulated progress lines, real ffmpeg-generated output files, plus `fake-private` / `fake-404` failure markers). With it, the full acceptance matrix was verified live:

- valid URL → formats listed, premium flags correct (≤480 free, ≥720 locked)
- invalid URL → `INVALID_URL`; SSRF targets (loopback/private IPs) blocked
- private/404 content → `PRIVATE_CONTENT` / `CONTENT_UNAVAILABLE`
- requesting 720p as FREE → rejected `PREMIUM_REQUIRED` even if the client tampers with the request
- unknown/tampered `formatId` → `FORMAT_UNAVAILABLE`
- second concurrent download past the per-client cap → `TOO_MANY_ACTIVE_DOWNLOADS`
- cancel mid-download → `CANCELLED`, process tree killed
- completed job → file streams with `Content-Disposition`, then expires after retention → `JOB_EXPIRED` (HTTP 410)
- rapid repeated analyzes → `RATE_LIMITED`
- restart with stale active jobs → marked `FAILED` on startup, orphaned dirs removed

## Architecture notes

- **Layering:** controller → service → policy → extractor/processor → repository. Controllers stay thin; services own orchestration; policies are pure functions of config.
- **Safe process execution:** yt-dlp/ffmpeg are always spawned with explicit argument arrays (never shell strings), hard timeouts, and drain-on-daemon-thread I/O. Format IDs are regex-validated before reaching argv.
- **SSRF guard:** URLs must be http(s), resolve via DNS, and the resolved address must not be loopback/site-local/link-local/multicast.
- **State machines:** both the job (`QUEUED→DOWNLOADING→PROCESSING→COMPLETED/FAILED/CANCELLED/EXPIRED`) and the UI have guarded transition tables; illegal transitions are impossible, not just discouraged.
- **In-memory stores** keep the MVP dependency-free; the repository interfaces are the swap point for a real database later.
- **Progress is real:** parsed from yt-dlp's own stdout, never faked. Indeterminate stages report `-1` and the UI shows a pulsing bar instead of invented percentages.

## Legal

Intended for publicly available, user-authorized content only. No DRM circumvention, no login-wall bypass, no CAPTCHA evasion. Unsupported platforms are refused outright.
