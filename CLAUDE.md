# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

Personal project: a Spring Boot 3.3.6 (Java 17) server-rendered app using Thymeleaf, MyBatis + MariaDB, Redis, and OAuth2/JWT auth. Package root: `com.project.springboot_thymeleaf`.

## Common commands

```bash
./gradlew bootRun                       # run the app (localhost:8080)
./gradlew build                         # full build (compiles, tests, packages jar)
./gradlew test                          # run all tests
./gradlew test --tests "RedisFailSafeTest"          # run a single test class
./gradlew test --tests "*.RedisFailSafeTest.dashboardRendersWithDefaultsWhenRedisIsUnavailable"  # single test method
./gradlew clean --refresh-dependencies  # nuke Gradle cache (used by fix-jwt-import.sh when IntelliJ can't resolve jjwt)
```

There is no separate lint task configured; rely on `test`/`build` to catch issues.

### Required environment/config before running locally

`application.yml` pulls secrets from env vars / system properties that have no defaults in-repo:
- `JWT_SECRET` — JWT 서명 키 (필수). 없거나 64바이트 미만이거나 예전에 공개됐던 키면 `JwtProperties` 가 기동을 막는다. 생성: `openssl rand -hex 64`. 로컬은 `../value.env` (IntelliJ 실행 설정이 읽음). 절대 yml·코드에 값을 적지 말 것. 테스트(`SpringbootThymeleafApplicationTests`)는 매번 무작위 키를 넣는다.
- `DB_ID`, `DB_PASSWORD` — MariaDB (`jdbc:mariadb://localhost:3306/dangdang_db`)
- `GOOGLE_CLIENT_ID`/`GOOGLE_SECRET_KEY`, `NAVER_CLIENT_ID`/`NAVER_SECRET_KEY`, `KAKAO_CLIENT_ID`/`KAKAO_SECRET_KEY` — OAuth2 login providers
- Redis expected at `localhost:6379` (no password by default)
- `-Djasypt.password=...` — decrypts any `ENC(...)` values in config (see `JasyptConfig`); falls back to `default_key` if unset

The app is designed to boot and serve pages even when Redis is down — see "Redis fail-safe" below.

## Architecture

### Package layout

- `biz/<feature>/` — vertical feature slices, each with `dto/`, `mapper/` (MyBatis interfaces), `service/` + `service/impl/`, `web/` (controllers). Current features: `login` (OAuth2 login/session) and `roulette` (event/roulette game).
- `global/` — cross-cutting concerns: `security` (Spring Security + JWT + Jasypt), `config`, `interceptor`, `exception`, `aop`, `sftp`, `batch`, `message`, `constatns` (sic — `Constants.java` lives under this misspelled package).

### Request flow / auth model

- Stateless-leaning JWT auth layered on top of Spring Security OAuth2 login (`SecurityConfig`): OAuth2 login (Google/Naver/Kakao) succeeds via `OAuth2AuthenticationSuccessHandler`, which issues JWTs; `JwtAuthenticationFilter` runs before `UsernamePasswordAuthenticationFilter` to authenticate subsequent requests from the JWT.
- `CustomOAuth2User` (in `biz/login/dto`) is the principal type; controllers pull the user via `@AuthenticationPrincipal Object principal` and cast to `CustomOAuth2User` to get the email/usrId (see `RouletteApiController.extractUsrId`).
- `SecurityConfig` permits `/`, `/login/**`, `/oauth2/**`, `/css|js|images/**`, `/redis/**`, `/actuator/**`; everything else requires authentication.
- `CustomInterceptor` adds a secondary check: any controller whose package contains `.api` (i.e. `biz/**/web` classes under an `api`-named package, or more precisely those matched by `packageName.contains(".api")`) must send a non-blank `Authorization` header or it 401s at the interceptor level — this is in addition to, not instead of, Spring Security.
- `RefreshTokenService` persists refresh tokens in Redis but swallows Redis errors (see below).

### Redis fail-safe pattern

Redis is treated as non-critical: if it's unreachable, features degrade instead of throwing. `RefreshTokenService.save/get` and `RedisHealthController.dashboard` catch Redis exceptions and return safe defaults (empty list, `dbSize=0`, `pingResult="FAIL"`) rather than propagating. When touching Redis-backed code, preserve this behavior — `RedisFailSafeTest` asserts on it directly by mocking `RedisConnectionFactory`/`RedisTemplate` to throw and checking the fallback values.

### MyBatis / DB layer

- Mapper XML lives in `src/main/resources/mapper/<feature>/*.xml`; Java mapper interfaces live in `biz/<feature>/mapper/`. `mybatis.mapper-locations` is `classpath:mapper/**/*.xml`, `map-underscore-to-camel-case: true`.
- `CustomMapperInterceptor` (MyBatis `Interceptor` on `StatementHandler.prepare`) logs every SQL statement's execution time; large SQL bodies (>1000 chars) log length only, not full text.
- DDL for the roulette feature is checked into `src/main/resources/mapper/ddl/` (`TB_RLT_SCHEMA.sql`, `TB_RLT_DML.sql`, migration scripts) — treat these as the source of truth for the roulette tables' shape when writing new mapper SQL.

### Roulette feature (most actively developed area)

Two parallel API surfaces exist, documented in detail in `docs/README-ROULETTE-API.md`:
- `RouletteApiController` at `/api/roulette` and `/api/v1/roulette` — the primary, currently-used API (init, raffle-info, raffle-join, draw, target-check). Backed by real MariaDB data via `RouletteMapper`/`RouletteServiceImpl` (no longer a stub for these endpoints).
- `RouletteEvmApiController` at `/api/v1/evm` — external "CXM" integration endpoints (IF-CX-047 event-list, IF-CX-049 prize-list), still stubbed pending real downstream integration.

Response shape convention for roulette DTOs: `{ resultCode, resultMsg, resultData: { isSuccess, errMsg, <listField>: [...] } }`. Boolean-ish result fields are transmitted as the strings `"1"`/`"0"` (e.g. `isWinning`, `isTarget`), not JSON booleans — follow this when adding new roulette response fields.

`RouletteApiController` resolves `eventId`/`usrId` from the authenticated principal when not supplied on the request body (`resolveRequestContext`, overloaded per DTO type — there's no shared interface for these req DTOs, hence the repeated overloads).

`RouletteServiceImpl.pickPrizeByWeight` implements weighted-random prize selection using each prize's `winningRate` as an integer weight; ticket decrement and draw-history insert happen inside the same `@Transactional` method (`drawEvent`) after target/ticket-balance checks.

### Frontend

Server-rendered Thymeleaf templates under `src/main/resources/templates/`, using `thymeleaf-layout-dialect` with a shared `common/layout.html` + `common/fragments/`. No frontend build step — plain JS in `static/js/` (`app.js`, `common.js`) and plain CSS per page in `static/css/`.

### Chatbot (ai-serving 연동)

- `biz/chatbot/` — 모든 페이지 우하단 플로팅 위젯(`templates/common/fragments/chatbot.html`, `static/js/chatbot.js`, `static/css/chatbot.css`; `layout.html` 에서 include).
- 브라우저 → `POST /chatbot/chat`(SSE) → `ChatbotService`(WebClient) → ai-serving 라우터 `/v1/chat/completions`. 대화 이력은 브라우저(sessionStorage)가 보유, 서버는 무상태. system 프롬프트는 서버가 붙이고 클라이언트의 system role 은 버린다.
- 컨트롤러 패키지에 `.api` 를 넣지 말 것(`CustomInterceptor` 가 Authorization 헤더를 요구). `/chatbot/**` 는 permitAll + IP 당 분당 제한(`ChatRateLimiter`).
- 설정(env): `AI_SERVING_BASE_URL`(기본 `http://localhost:8000/v1`), `AI_SERVING_API_KEY`(라우터 `ROUTER_API_KEYS` 중 하나), `AI_SERVING_MODEL`(기본 `answer`), `CHATBOT_ENABLED`.
- 로컬 확인: ai-serving 에서 `make mock-up` → 이 앱 `./gradlew bootRun`. 사용자 대화 내용은 로그에 남기지 않는다.

### AI 답변 비교 (ChatHub 방식)

- `biz/compare/` — 메뉴 "AI 비교"(`/compare`). ChatHub 형 화면: 왼쪽 사이드바(All-In-One + 대상별 모델 목록), 가운데 패널 격자(1·2·3·4분할), 아래 분할 선택 + 입력. 화면은 `templates/compare/compare.html`, `static/js/compare.js`, `static/css/compare.css`. 이 화면에서는 푸터·챗봇 플로팅 버튼을 CSS(`body:has(.ch-app)`)로 숨긴다.
- **패널 = 연결 대상(target) + 모델.** 같은 대상의 다른 모델끼리도 비교 가능. 브라우저 → `POST /compare/chat` `{question, panels:[{id:p1..p4, target, model, history}]}` (SSE 하나) → `CompareServiceImpl.run` 이 패널별 호출을 `Flux.merge` 로 동시에 돌리고 이벤트마다 `panel` 을 붙여 섞어 보낸다. 이벤트: `start` / `delta` / `done`(ttftMs·totalMs·chars) / `error`. 한 패널이 실패해도 그 패널의 `error` 만 나가고 스트림은 계속된다. 요청 자체 오류(400/429/503)는 `event:error` 한 건.
- **외부 LLM 은 키만 넣으면 동작:** 키가 있는 대상은 `GET /compare/targets` 때 각 회사의 모델 목록 API(`{base}/models`, Claude 는 `/v1/models`)를 조회해(`model-cache-minutes` 캐시) `model-include`/`model-exclude` 로 채팅 모델만 남기고 `preferred-models` 순으로 기본 모델을 고른다. 401/403 이면 '키 인증 실패'로 사용 불가, 그 외 조회 실패면 `preferred-models` 로 대체. Gemini 의 `models/` 접두어는 떼어 낸다. `*_MODEL` env 는 특정 모델로 고정할 때만.
- 대상은 `compare.targets` (yml) 로만 정한다. 연결 방식 2종: `provider: openai`(OpenAI·Gemini OpenAI 호환 주소·ai-serving·vLLM·Ollama → `OpenAiCompatStreamClient`), `provider: claude`(`ClaudeStreamClient`). 키가 없으면 `unavailableReason()` 으로 화면에 '🔑 `key-env` 설정 필요' 안내가 뜨고 호출하지 않는다. 요청 모델은 조회된 목록 안의 것만 허용. 잘못된/중복 id 는 기동 시 경고 후 무시(앱 기동은 막지 않음).
- 외부 유료 API 를 부르므로 `/compare/**` 는 permitAll 에 넣지 않는다(로그인 필요). 레이트리밋은 사용자(principal)당 분당 `compare.rate-limit-per-minute`.
- 대화 이력은 브라우저 메모리에만(패널별). 분할·패널별 모델 선택은 sessionStorage. 서버는 이력을 정리만 한다: role 은 user/assistant 만, 같은 role 연속은 합침(실패한 질문 뒤 user 연속 대비), 최근 `max-history` 개, 첫 메시지는 user.
- 주의: anthropic-java 3.3.0 의 `MessageCreateParams` 에는 temperature 가 없어서 Claude 대상엔 `temperature` 설정이 적용되지 않는다. OpenAI 최신 모델은 `max-tokens-field: max_completion_tokens` 필요. `preferred-models` 의 모델명은 작성 시점 추정이라 실제 목록에 없으면 목록의 첫 모델이 기본이 된다.
- 설정(env): `OPENAI_API_KEY`, `ANTHROPIC_API_KEY`, `GEMINI_API_KEY` (선택: `OPENAI_MODEL`·`COMPARE_CLAUDE_MODEL`·`GEMINI_MODEL`, `*_BASE_URL`). 자체 LLM 은 챗봇과 같은 `AI_SERVING_BASE_URL`/`AI_SERVING_API_KEY` (+`COMPARE_SELF_MODEL`).
