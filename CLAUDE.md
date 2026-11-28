# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

AI面试平台 (AI Interview Platform) — an AI-powered online interview system. Three independently deployed services live in one monorepo:

| Directory | Stack | Purpose |
|---|---|---|
| `aip-frontend` | Vue 2.6 + Element UI (若依 RuoYi-Vue template) | Enterprise management UI + candidate interview UI |
| `aip-backend` | Spring Boot 2.5.15 + MyBatis + MySQL + Redis (若依 RuoYi 3.9.2) | Backend API server (port 9080) |
| `aip-agent` | Python FastAPI + DeepSeek LLM + Aliyun ASR/TTS | AI interview agent (port 8000) |

## Common Commands

### 一键启动 / 部署
```bash
# 本机开发:资源管理器里双击 start-all.bat(勿在Git Bash内运行,会误判端口)
#   自动检查/拉起 MySQL(仅检查,需管理员 net start MySQL80_2)/Redis/MinIO/后端/Agent/前端,已运行的跳过
docker compose up -d --build           # Docker一键部署(与手动启动端口冲突,二选一),见 DEPLOY.md
```

### Frontend (`aip-frontend/`)
```bash
npm install                  # install dependencies
npm run dev                  # dev server on port 80, proxies /dev-api → localhost:9080
npm run build:prod           # production build → dist/
npm run build:stage          # staging build
```
No lint or test scripts are configured.

### Backend (`aip-backend/`)
```bash
mvn clean package                              # build all modules
mvn clean package -pl ruoyi-admin -am          # build only the runnable admin module with deps
java -jar ruoyi-admin/target/ruoyi-admin.jar   # run after build
```
Entry point: `ruoyi-admin` module → `com.ruoyi.RuoYiApplication`. Java 1.8 required. No test suites exist.

### Agent (`aip-agent/`)
```bash
pip install -r requirements.txt
python main.py               # FastAPI on port 8000, auto-reload enabled
```
Requires `.env` with `DEEPSEEK_API_KEY`, `ALIYUN_API_KEY`, and `AGENT_TOKEN` (must equal backend `aip.agent.token`).

## Architecture

### Backend Module Structure (Maven multi-module)
- **ruoyi-admin** — Spring Boot entry point, controllers, config files (`application.yml`, `application-druid.yml`)
- **ruoyi-framework** — Security (JWT filter, Spring Security config), interceptors, AOP
- **ruoyi-system** — **All AIP business code** lives here, plus RuoYi system services
- **ruoyi-common** — Shared utils, base classes, annotations
- **ruoyi-quartz** — Scheduled tasks
- **ruoyi-generator** — Code generator

### AIP Business Code
All interview-domain code lives under `ruoyi-system/src/main/java/com/ruoyi/aip/`:
- `controller/manage/` — CRUD for positions, questions, sessions, dialogues, reports, knowledge docs, candidates (paths under `/aip/manage/**`)
- `controller/control/AipInterviewController.java` — Candidate-side interview flow (start, chat, end, sessions, dialogues, myReports, positions)
- `config/AipManageGuardInterceptor.java` + `AipWebMvcConfig.java` — Blocks candidate-only accounts from `/aip/manage/**`
- `domain/` — Entity classes (MyBatis) and `dto/` for request/response DTOs
- `mapper/` — MyBatis mapper interfaces; XML in `ruoyi-system/src/main/resources/mapper/aip/`
- `service/` — Service interfaces + `impl/` implementations
- `config/MinioConfig.java` — MinIO bean configuration
- `utils/MinioUtil.java` — MinIO file upload operations

### Interview Flow (the core business logic)

The main interview pipeline lives in `AipInterviewSessionServiceImpl`:

1. **Start** (`POST /api/control/start`) — Creates or resumes an `AipInterviewSession` (status=0 means in-progress; `userId` = current login). Returns session ID.
2. **Chat** (`POST /api/control/chat`) — The critical path, **NDJSON streaming** (events: `delta*` → `done` → `tts`, or `error`):
   - Sync pre-check (`assertChatable`): session active (status=0) **and owned by the current user** (IDOR guard; same check on `end`/`dialogues`) — failures return normal JSON **before** the stream starts
   - Builds `AgentChatReqDTO` (`stream=true`) with position info, target level, question bank (≤20), last 8 history messages; Redis context (`aip:interview:ctx:{sessionId}`, TTL 2h) is rebuilt from DB dialogues when expired
   - Calls agent at `${aip.agent.url}` (shared RestTemplate, connect 5s / read 150s, header `X-Agent-Token`), reads the NDJSON response line-by-line and forwards each line to the browser as it arrives (`StreamingResponseBody`)
   - On `done` event: appends AI reply to Redis + inserts the dialogue row **synchronously** (an immediate `end` → report never misses the last round); on failure rolls back the user message and emits an `error` event
   - Frontend uses `fetch` + ReadableStream to render deltas as they arrive; `isFinished` in `done` auto-ends the interview (report generation is async, see End)
3. **End** (`POST /api/control/end/{sessionId}`) — Ownership check, sets status=1, then **generates the report asynchronously** in the thread pool (endpoint returns immediately; frontend polls `myReports`). Report failure only logs — retry via report management's "regenerate".
4. **Report** — `generateReport`: loads all dialogues → POST agent `/report` → inserts `aip_interview_report` + backfills session `totalScore`. Called async from End, and synchronously from manage-side `regenerateReport` (which keeps the old report on failure).

### Agent Pipeline

Defined in `aip-agent/app/api.py`. **All routes require header `X-Agent-Token` matching env `AGENT_TOKEN`** (when set; backend sends `${aip.agent.token}` — the two values must match).

| Endpoint | Called by | Purpose |
|---|---|---|
| `POST /api/agent/chat` | backend chat | Orchestrates ASR → RAG → LLM → TTS (all failures degrade gracefully). `stream=true` → NDJSON: LLM stays in JSON mode while `aiReply` is extracted incrementally from deltas (`_extract_ai_reply`); events `delta*` → `done` → `tts` |
| `POST /api/agent/report` | backend end/regenerate | Whole-interview structured report (1 retry on failure) |
| `POST /api/agent/index` | knowledge doc add/edit (async) | Download → parse → chunk → embed → store in `aip_doc_chunk` |
| `POST /api/agent/purge` | knowledge doc delete | Remove a document's vector chunks |

Chat step details:
1. **ASR** (`asr_service.py`) — If `audioUrl` provided, downloads from MinIO via httpx, transcribes with Aliyun DashScope `qwen3-asr-flash-realtime` (also extracts voice features: speed/pauses/fillers/emotion)
2. **RAG** (`rag_service.py`) — Embeds the question (`text-embedding-v2`), cosine TopK over the position's chunks (`RAG_TOP_K`/`RAG_THRESHOLD` in `.env`). Chunk vectors are **L2-normalized and cached in memory per position** (NumPy dot-product scoring; cache cleared on index/purge) — no per-turn full-table JSON reload
3. **LLM** (`llm_service.py`) — Calls DeepSeek (`deepseek-chat`) with structured system prompt from `prompts.py`. Forces JSON output with `response_format={"type": "json_object"}`. Returns `aiReply`, `isFinished`, `turnScore`
4. **TTS** (`tts_service.py`) — Converts AI reply to speech via Aliyun DashScope `qwen3-tts-flash-realtime`, returns Base64-encoded WAV

Schemas in `app/schemas.py`. Prompt design in `app/prompts.py` — the interviewer **system prompt is static per position** (`{position_name}`, `{level_name}` 1-4 → 实习生/初级/中级/高级, `{question_bank}`) so DeepSeek's automatic prefix cache covers system+history; volatile per-turn data (knowledge base, voice features) rides in the current user message as `【系统附注】…---候选人回答---`. The report prompt is one-shot (`{question_bank}`, `{voice_features}`).

### Frontend Structure

RuoYi-Vue admin template (Vue 2 + Element UI + Vuex + Vue Router in history mode).

- **API layer**: `src/api/aip/` — mirrors backend CRUD endpoints. All use `src/utils/request.js` (Axios with JWT token injection, duplicate-submit prevention, error code mapping)
- **Business views**: `src/views/aip/` — position, question, session, dialogue, report, doc, candidate (manage side), myreport + InterviewChat (candidate side)
- **InterviewChat** (`src/views/aip/InterviewChat/index.vue`) — Fully wired to `/api/control/*`: session sidebar, message bubbles, **streamed AI replies** (fetch + NDJSON reader, text appears as tokens arrive — no artificial typewriter), voice input (webm → 24kHz WAV → MinIO), TTS playback (separate `tts` event). On end/`isFinished` it polls `myReports` for the async-generated report and opens `ReportDetail`
- **ReportDetail** (`src/components/ReportDetail/`) — Shared report dialog (radar/highlights/weaknesses), used by InterviewChat and myreport
- **Auth**: JWT token stored via js-cookie, route guards in `src/permission.js`, permission directive `v-hasPermi`
- **Dynamic routing**: Routes loaded from backend based on user roles/permissions

Environment files: `.env.development` sets `VUE_APP_BASE_API=/dev-api`, `.env.production` uses `/prod-api`.

## Key Integration Points
- Frontend proxies `VUE_APP_BASE_API` to backend at `localhost:9080` (configured in `vue.config.js`)
- Backend calls agent at `${aip.agent.url}` (`application.yml`, default `http://127.0.0.1:8000/api/agent/chat`) with header `X-Agent-Token` = `${aip.agent.token}`; agent verifies against env `AGENT_TOKEN` (`aip-agent/.env`) — **the two token values must match**
- Candidate endpoints `/api/control/**` enforce session ownership (`session.userId == login user`); `/aip/manage/**` rejects candidate-only accounts via `AipManageGuardInterceptor`
- File storage uses MinIO (config in `application.yml` under `minio:`)
- Backend uses Redis for JWT token management and interview history caching (`aip:interview:ctx:{sessionId}`)
- Auth uses JWT tokens (header: `Authorization`, 30-min expiry)
- Database password from env var `AIP_DB_PWD` (defaults to `123456`; JDBC URL includes `allowPublicKeyRetrieval=true` — required for MySQL 8 caching_sha2 with `useSSL=false`, do not remove)

## Conventions
- Backend follows RuoYi naming: `listXxx`, `getXxx`, `addXxx`, `editXxx`, `removeXxx` for controller methods; `selectXxxList`, `insertXxx`, `updateXxx`, `deleteXxxByIds` for mappers
- Frontend API modules follow pattern: `listXxx(query)`, `getXxx(id)`, `addXxx(data)`, `updateXxx(data)`, `delXxx(id)`
- MyBatis XML mappers live alongside Java code in `ruoyi-system/src/main/resources/mapper/aip/`
- AIP database tables prefixed with `aip_` (e.g., `aip_interview_session`, `aip_position`, `aip_question`)
- Agent services wrap blocking SDK calls (DashScope) in async executors
