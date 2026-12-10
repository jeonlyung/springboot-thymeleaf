# 🐶 댕댕이월드 — 반려견 커뮤니티 웹

반려견 보호자를 위한 커뮤니티·중고거래·블로그 서비스 (개인 프로젝트)

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 · 빌드 | Java 17 · Gradle |
| 프레임워크 | Spring Boot 3.3.6 (Web · Security · WebFlux · Quartz · Integration) |
| 화면 | Thymeleaf + Layout Dialect · Vanilla JS (반응형) |
| DB | MariaDB · MyBatis 3 |
| 인증 | OAuth2 (Google · Naver · Kakao) + JWT 쿠키 |
| 캐시 | Redis |
| AI 연동 | ai-core (사진 → 판매글), ai-serving · OpenAI · Claude · Gemini (챗봇 · AI 비교) |

## 주요 기능

| 메뉴 | 경로 | 내용 |
|---|---|---|
| 커뮤니티 | `/board` | 카테고리 게시판, 사진 첨부, 좋아요, 댓글·답글 |
| 댕스토리 | `/gallery` | 블로그형 글, 본문 중간 사진 배치, 인기 스토리 |
| 중고장터 | `/market` | 당근 방식 거래, 관심·끌어올리기·거래 상태, 1:1 채팅, **AI 판매글 쓰기** |
| AI 비교 | `/compare` | 같은 질문을 여러 LLM 에 보내 나란히 비교 |
| 룰렛 이벤트 | `/roulette` | 응모·추첨 ([API 명세](docs/README-ROULETTE-API.md)) |
| 챗봇 | 전체 화면 위젯 | ai-core(서비스 문서 근거 답변) / ai-serving / Claude 중 선택 |
| 관리 | `/redis` | Redis 대시보드 (관리자만) |

## 실행

1. 비밀값 파일 준비: 저장소 **밖** `../value.env` 에 키를 넣는다. 필요한 키 목록은 [`value.env.example`](value.env.example)
2. IntelliJ 실행 설정의 환경변수 파일로 `$PROJECT_DIR$/../value.env` 지정 후 실행 → http://localhost:8080
3. 테스트: `./gradlew test`
4. AI 기능(챗봇·AI 판매글)을 쓰려면 [ai-core](https://github.com/jeonlyung/ai-core) 를 같이 실행 (`./run.sh` → http://localhost:8010)

> DB 비밀번호 · OAuth · JWT · API 키는 저장소에 두지 않는다. `application.yml` 에는 `${환경변수}` 이름만 있다.

## 설정으로 켜고 끄는 기능

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `MARKET_AI_ENABLED` | `false` | 중고장터 AI 판매글 쓰기 (ai-core 필요: `AI_CORE_BASE_URL`, `AI_CORE_API_KEY`) |
| `CHATBOT_ENABLED` · `CHATBOT_PROVIDER` | `true` · `openai` | 챗봇 연결 대상: `aicore`(권장, ai-core `dangdang_chat`) · `openai` · `claude` |
| `COMPARE_ENABLED` | `true` | AI 비교 (각 회사 API 키를 넣은 것만 표시) |
| `ADMIN_EMAILS` | (없음) | 관리자 이메일 (쉼표 구분) |
| `COOKIE_SECURE` | `false` | 운영(HTTPS)에서는 `true` |
| `UPLOAD_DIR` | `./uploads` | 업로드 사진 저장 위치 |
