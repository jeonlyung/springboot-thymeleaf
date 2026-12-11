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

1. IntelliJ 에서 실행 → http://localhost:8080
2. 테스트: `./gradlew test`
3. AI 기능(챗봇·AI 판매글)은 [ai-core](https://github.com/jeonlyung/ai-core) 를 같이 실행 (`./run.sh` → http://localhost:8010)
