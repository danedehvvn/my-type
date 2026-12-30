# <img width="2048" height="2048" alt="target_heart_fit_plane_logo" src="https://github.com/user-attachments/assets/0f3071d9-402a-47a7-a046-e6c34364e594" />

취향저격 (HeartBit)

> 관심사와 만남 목적을 기반으로 **1:1 소개팅**과 **다대다 미팅**을 함께 제공하는 구독형 SNS 서비스
---

## 목차

1. [서비스 개요](#1-서비스-개요)
2. [프로젝트 기본 정보](#2-프로젝트-기본-정보)
3. [주요 기능](#3-주요-기능)
4. [팀원 역할](#4-팀원-역할)
5. [기술 스택](#5-기술-스택)
6. [아키텍처](#6-아키텍처)
7. [프로젝트 구조](#7-프로젝트-구조)
8. [로컬 실행 방법](#8-로컬-실행-방법)

---

## 1. 서비스 개요

### 왜 만들었나

20~30대 청년은 연애와 새로운 인간관계를 원하지만, 실제로 연애를 하지 않는 비율은 20대 59.4%, 30대 63.2%에 이르고 가장 큰 이유는 **만남의 기회나 경로가 부족해서**(24.7%)입니다.
기존 데이팅 앱은 가벼운 만남 위주의 분위기, 가짜 프로필, 개인정보 노출 우려 때문에 이 공백을 채우지 못하고 있습니다.

### 어떻게 해결하나

| 문제 | 취향저격의 해결 방법 |
|---|---|
| 모르는 사람과 1:1로 만나는 부담 | 주선자가 여는 **다대다 미팅**으로 부담 없이 만남 |
| 원치 않는 메시지 | **매칭이 성사된 사람끼리만** 채팅 가능 |
| 허위 프로필 · 악성 회원 | 휴대폰 · 동네 · 사진 **인증**, 차단 · 신고 · 제재 |
| 미팅 품질 | **검증된 주선자**만 미팅을 개설하고, 참여자가 주선자를 평가 |

**한 줄 요약** — 내가 원하는 만남, 원하는 사람을 안전하고 편하게 선택할 수 있는 소개팅 앱

---

## 2. 프로젝트 기본 정보

| 항목 | 내용 |
|---|---|
| 프로젝트명 | 소개팅 애플리케이션 '취향저격' |
| 팀명 | HeartBit |
| 수행 기간 | 2026.11.23 ~ 2026.12.30 |
| 팀장 | 권우리 |
| 팀원 | 이대연, 김예호, 김정훈, 류희철 |
| 주 타깃 | 연애와 새로운 만남을 원하는 20~30대 청년 |

### 진행 일정

| 날짜 | 내용 |
|---|---|
| 11.23 ~ | 주제 선정, 기획서 작성 |
| 12.08 | 기능 정의서 초안 작성 |
| 12.15 ~ | MVP 개발 (WBS 기준) |
| 12.23 | 중간 발표 |
| 12.24 ~ | 추가 기능 구현 |
| 12.28 | 기획 문서 점검, 시나리오 테스트 |
| 12.30 | 최종 발표 |

---

## 3. 주요 기능

### 1차 MVP (필수 기능)

| 분류 | 기능 |
|---|---|
| 회원 | 회원가입(이메일 · 닉네임 · 전화번호 중복 확인), JWT 로그인 · 로그아웃 · 토큰 재발급, 만 19세 이상 40세 미만 나이 제한, 약관 동의, 이메일 찾기 · 비밀번호 재설정 |
| 게시판 | 소개팅 · 미팅 게시글 CRUD, 대표 사진 첨부, 검색 · 필터, 모집 마감 · 재개 · 취소, 댓글 · 답글, 좋아요 |
| 프로필 | 자기소개, 관심사 · 매력 태그, 프로필 사진, 팔로우 · 팔로잉 |
| 알림 | 신청 · 수락 · 댓글 등 이벤트 실시간 알림 (SSE) |
| 결제 · 구독 | Basic · 주선자 구독 결제 (토스페이먼츠), 여성 회원 Basic 무료 |
| 관리자 | 대시보드, 회원 관리, 신고 처리 |

### 2차 (추가 기능)

| 분류 | 기능 |
|---|---|
| 모집 | 매칭 신청 · 수락 · 거절, 성별 정원 관리, 마감 1시간 후 미응답 신청 자동 거절, 확정 모임 취소 신청 |
| 채팅 | 매칭 확정 시 채팅방 자동 생성 (미팅은 단체방, 소개팅은 1:1), 실시간 채팅 (WebSocket · STOMP), 미팅 후 1:1 매칭 요청 |
| 사용자 인증 | 휴대폰 인증, GPS 동네 인증, 셀카 사진 인증 (관리자 심사) |
| 결제 · 환급 | 유료 모임 참가비 결제, 모임 취소 시 전액 환불, 주선자 정산 (매일 09시) |
| 주선자 | 주선자 신청 · 심사 · 권한 부여, 주선자 평점 |
| 회원 안전 | 차단, 지인(연락처) 차단, 신고, 경고 · 메시지 제한 · 이용 정지 |
| 사진 | 사진 검증 · 재인코딩 후 서버 보관 |

---

## 4. 팀원 역할

| 이름 | 역할 | 담당 |
|---|---|---|
| 권우리 | 팀장 | 회원 프로필, 결제, 구독 |
| 이대연 | 부팀장 | 게시판 CRUD, 사진 첨부 |
| 김예호 | 팀원 | 회원가입, 로그인 |
| 김정훈 | 팀원 | 모집 (매칭 신청 · 수락 · 거절) |
| 류희철 | 팀원 | 메시지, 채팅, 알림 |

---

## 5. 기술 스택

### Backend
![Java](https://img.shields.io/badge/Java_25-007396?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-6DB33F?style=flat-square&logo=springsecurity&logoColor=white)
![JPA](https://img.shields.io/badge/Spring_Data_JPA-6DB33F?style=flat-square&logo=spring&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-DC382D?style=flat-square&logo=redis&logoColor=white)

| 구분 | 기술 |
|---|---|
| Language · Framework | Java 25, Spring Boot 4.1.2 |
| Data | Spring Data JPA (Hibernate ORM 7.4.13), MySQL |
| 인증 | Spring Security, JWT (JJWT 0.13.0), HttpOnly 쿠키 |
| 토큰 저장소 | Redis (Refresh 토큰, 로그아웃 토큰 블랙리스트) |
| 실시간 | Spring WebSocket (STOMP), SSE |
| Build | Maven |

### Frontend

| 구분 | 기술 |
|---|---|
| 화면 | Thymeleaf 3.1.5, HTML / CSS / JavaScript |
| 실시간 | STOMP.js 7.0.0, SockJS 1.6.1 |

### 외부 API

| API | 용도 |
|---|---|
| 토스페이먼츠 (결제 위젯 SDK v2) | 구독 · 참가비 결제 승인, 취소 · 환불 |
| 카카오 로컬 API | GPS 좌표로 동네 인증 |

### Infra · 협업 도구

| 구분 | 도구 |
|---|---|
| 배포 | Docker Compose, Jenkins, Docker Hub |
| 협업 | Git / GitHub, Notion, Google Drive, Figma |
| 개발 | IntelliJ IDEA, Postman, DataGrip, draw.io |

---

## 6. 아키텍처

<img width="810" height="439" alt="image" src="https://github.com/user-attachments/assets/79617cef-65ac-4689-937f-08d57cd01a20" />


- **요청 흐름** — 브라우저 → JWT 필터(인증) → 도메인 서비스 → MySQL / Redis / 외부 API
- **인증** — 로그인 시 Access · Refresh 토큰을 HttpOnly 쿠키로 발급, 비밀번호는 BCrypt로 저장
- **실시간** — 양방향인 채팅은 WebSocket(STOMP), 서버에서 보내기만 하는 알림은 SSE
- **동시성** — 매칭 수락, 결제 승인처럼 동시에 들어올 수 있는 요청은 비관적 락과 DB UNIQUE 제약으로 처리
- **CI/CD** — Jenkins가 약 2분마다 저장소를 확인해 새 커밋이 있으면 테스트 → Docker 이미지 빌드 · Docker Hub 푸시 → 서버의 app 컨테이너만 교체 (DB는 그대로)

---

## 7. 프로젝트 구조

```
BEJV27-2st-4TEAM
├── backend
│   └── src
│       ├── main
│       │   ├── java/com/example/backend
│       │   │   ├── client          # 외부 연동 (토스페이먼츠, 카카오 로컬, 문자 발송)
│       │   │   ├── config          # Security, WebSocket, Scheduling 설정
│       │   │   ├── controller      # REST API 컨트롤러
│       │   │   │   └── view        # Thymeleaf 화면 컨트롤러
│       │   │   ├── exception       # 전역 예외 처리
│       │   │   ├── log             # AOP 로깅
│       │   │   ├── model
│       │   │   │   ├── dto         # 요청 · 응답 DTO
│       │   │   │   ├── entity      # JPA 엔티티
│       │   │   │   ├── enums       # 상태 · 유형 enum
│       │   │   │   └── repository  # Spring Data JPA 리포지토리
│       │   │   ├── security        # JWT 발급 · 검증, 쿠키, 로그인 시도 제한
│       │   │   ├── service         # 비즈니스 로직, 스케줄러
│       │   │   └── util            # 비밀번호 · 전화번호 유틸
│       │   └── resources
│       │       ├── templates       # Thymeleaf 화면 (admin/, fragments/ 포함)
│       │       ├── static/js       # 공통 스크립트, 알림(SSE) 스크립트
│       │       ├── application.properties
│       │       └── db.properties.example
│       └── test                    # 테스트 코드
├── db
│   ├── schema.sql                  # 전체 테이블 스키마
│   └── migrations                  # 스키마 변경 SQL (날짜순)
└── docker-compose.yml
```

---

## 8. 로컬 실행 방법

### ✅ 실행 전 체크리스트

- [ ] **`JWT_SECRET` 환경 변수 설정** — 없으면 앱이 아예 안 뜹니다 (기본값 없음)
- [ ] **Redis 실행** — Refresh 토큰과 로그아웃 토큰을 Redis에 저장하므로 `localhost:6379`에 Redis가 떠 있어야 합니다
- [ ] **Docker로 실행할 사람은 프로젝트 루트에 `.env` 파일 생성** — git에 올라가지 않으므로 각자 만들어야 합니다
- [ ] **관리자 페이지를 쓸 사람은 내 계정 role을 `ADMIN`으로 변경 후 재로그인** — `/admin`은 관리자만 들어갈 수 있습니다

### 방법 1. IntelliJ로 실행 (로컬 MySQL, 포트 3306)

#### 1) DB 준비

로컬 MySQL에 `heartbit` 데이터베이스를 만들고 `db/schema.sql`을 실행합니다.
JPA 설정이 `ddl-auto=validate`라서 **테이블이 없거나 스키마가 다르면 앱이 뜨지 않습니다.**
예전에 만든 DB를 계속 쓴다면 `db/migrations`의 SQL을 날짜 순서대로 적용하세요.

#### 2) DB 접속 정보

`backend/src/main/resources/db.properties.example`을 복사해 같은 폴더에 `db.properties`로 만들고 값을 채웁니다.

```properties
db.driver=com.mysql.cj.jdbc.Driver
db.url=jdbc:mysql://localhost:3306/heartbit?serverTimezone=Asia/Seoul
db.username=root
db.password=내_로컬_MySQL_비밀번호
```

> `db.properties`는 git에 올리지 마세요.

#### 3) 환경 변수 (Run → Edit Configurations → `BackendApplication` → Environment variables)

| 변수 | 필수 | 설명 |
|---|---|---|
| `JWT_SECRET` | **필수** | JWT 서명 키. 32바이트(32자) 이상 아무 문자열. 팀원끼리 같을 필요 없음 |
| `TOSS_SECRET_KEY` | 선택 | 토스페이먼츠 시크릿 키 (결제 승인 테스트 시) |
| `TOSS_CLIENT_KEY` | 선택 | 토스페이먼츠 클라이언트 키 (결제창 띄울 때) |
| `KAKAO_REST_API_KEY` | 선택 | 카카오 REST API 키 (동네 인증 테스트 시) |
| `HEARTBIT_IMAGE_DIR` | 선택 | 업로드 사진 저장 폴더 (기본값 `./data/images`) |
| `LOGIN_IP_FAIL_LIMIT` | 선택 | IP당 로그인 실패 허용 횟수 (기본값 50) |

입력 예: `JWT_SECRET=아무거나32자이상인긴문자열;TOSS_SECRET_KEY=test_sk_...`

> 메뉴가 안 보이면 상단 실행 버튼 옆 드롭다운 → **Edit Configurations...**, 또는 왼쪽 위 `≡` → Run → Edit Configurations

> 💡 **휴대폰 인증번호는 실제 문자로 가지 않습니다.** 현재는 서버 로그에 `[SMS] to = ..., text = ...` 형태로 찍히니, 로그에서 인증번호를 확인하세요.

### 방법 2. Docker Compose로 실행 (컨테이너 MySQL, 호스트 포트 3308)

#### 1) `.env` 파일 만들기 (프로젝트 루트)

```dotenv
MYSQL_ROOT_PASSWORD=원하는_루트_비밀번호
DB_PASSWORD=원하는_앱_DB_비밀번호
JWT_SECRET=32자_이상_아무_문자열
# TAG=latest   (선택, 이미지 태그)
```

#### 2) 실행 / 종료

```bash
docker compose up -d --build   # 빌드 후 실행 (http://localhost:8080)
docker compose logs -f app     # 앱 로그 보기
docker compose down            # 종료 (DB 데이터는 유지)
docker compose down -v         # 종료 + DB 볼륨 삭제 (데이터 전부 사라짐)
```

#### 3) 주의할 점

- **처음 띄우면 DB가 비어 있습니다.** 테이블(`db/schema.sql`)만 만들어지니 회원가입부터 하세요.
- **스키마는 DB 볼륨이 처음 만들어질 때만 적용됩니다.** `schema.sql`이 바뀌었거나 DB를 초기화하고 싶으면 `docker compose down -v` 후 다시 `up` 하세요.
- **IntelliJ 앱과 컨테이너 앱이 둘 다 8080 포트**를 씁니다. 동시에 띄우지 마세요.
- **IntelliJ(로컬 3306)와 Docker(컨테이너, 3308)는 서로 다른 DB**입니다. 한쪽에서 가입한 계정은 다른 쪽에 없습니다.
- 현재 `docker-compose.yml`의 app에는 `TOSS_*` 환경 변수가 없어서 **컨테이너에서는 결제 승인이 동작하지 않습니다.**

### CI/CD (참고)

Jenkins가 약 2분마다 저장소를 확인해 새 커밋이 있으면 자동 배포합니다.

1. 테스트 실행
2. Docker 이미지 빌드 → Docker Hub 푸시
3. 서버의 app 컨테이너만 새 이미지로 교체 (DB는 그대로)

Docker Hub · `.env` 크리덴셜은 Jenkins 서버에만 등록되어 있으므로 **팀원이 따로 설정할 것은 없습니다.**
