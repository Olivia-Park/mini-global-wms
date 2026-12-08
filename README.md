# Mini Global WMS

국내·해외 공장 창고의 재고를 관리하고, AMR(자율이동로봇)에게 이송을 지시하고 완료 보고를 받는 **미니 창고관리시스템(WMS)** 입니다.
정상 흐름보다 **연동이 실패했을 때 재고가 틀어지지 않게 하는 것**에 가장 많은 시간을 들였습니다.

`Java 21` `Spring Boot 3.5` `JdbcTemplate` `MS-SQL (T-SQL)` `REST API` `JUnit 5` `Mockito` `HTML + JavaScript`

![관리자 화면](docs/images/admin.png)

### 시연: 장애 발생 → 자동 재시도 → 확인 필요 → 재전송 → 완료 (실제 동작 녹화)

![장애 대응 시연](docs/images/demo.gif)

---

## 왜 만들었나

제조 공장의 **WMS 유지보수, 해외법인 WMS 통합, AMR–WMS 연동** 업무를 직접 이해하기 위해 만든 개인 학습 프로젝트입니다.
실무 업무를 아래처럼 작게 옮겨 구현했습니다.

| 실무 업무 | 이 프로젝트에서 구현한 것 |
| --- | --- |
| WMS 유지보수 | 입고·출고·재고·이력 관리. 모든 재고 변동은 이력(STOCK_TXN)에 남아 "언제, 누가, 왜 바뀌었나"를 추적할 수 있음 |
| 해외법인 WMS 통합 | 한국·멕시코·인도 3개 법인. 모든 데이터에 법인 코드, 시간은 UTC로 저장하고 화면에서 법인 현지 시간으로 표시 |
| AMR–WMS 연동 API | 별도 서버인 가짜 플릿 매니저(로봇 관제)와 이송 지시·완료 콜백. 재시도·중복 방지·대사 배치로 장애에 대응 |

---

## 구성

```mermaid
flowchart LR
    UI["관리자 화면<br/>(브라우저)"] -->|REST| WMS
    subgraph WMS["wms-server · 8080"]
        API["입고·출고·재고·작업 API"]
        SCH["재시도 스케줄러<br/>대사 배치"]
    end
    WMS -->|JDBC| DB[("MS-SQL<br/>MiniWms")]
    WMS -->|"이송 지시 (R-01)<br/>상태 조회 (R-02)"| FLEET["fake-fleet · 9090<br/>가짜 플릿 매니저<br/>로봇 3대 시뮬레이션"]
    FLEET -->|"진행·완료 콜백"| WMS
```

```
mini-global-wms
├─ wms-server   WMS 서버 + 관리자 화면 (resources/static/index.html)
├─ fake-fleet   가짜 AMR 플릿 매니저. 장애 모드로 일부러 실패를 만들 수 있음
├─ db           MS-SQL 스크립트 (DB·계정 생성, 테이블 7개, 초기 데이터)
└─ docs         설치 가이드, 날짜별 테스트 기록
```

**기술 선택 이유**
- **Java + Spring Boot, MS-SQL**: 제조 현장 WMS에서 많이 쓰는 조합이라 실무와 같은 환경으로 연습하기 위해 선택했습니다.
- **JPA 대신 JdbcTemplate**: 재고 예약, 동시성 처리 같은 핵심 로직을 T-SQL로 직접 작성해서, DB에서 무슨 일이 일어나는지 눈으로 확인하고 싶었습니다. 기존 WMS를 유지보수할 때도 SQL을 직접 읽고 고치는 일이 많습니다.
- **화면은 빌드 도구 없는 HTML 한 파일**: 서버만 켜면 바로 열리게 해서, 설치 없이 시연할 수 있게 했습니다.

---

## 주요 기능

### 출고 → 로봇 이송 → 완료 흐름

```mermaid
sequenceDiagram
    participant U as 관리자 화면
    participant W as WMS
    participant D as MS-SQL
    participant F as 플릿 매니저
    U->>W: 출고 지시
    W->>D: [트랜잭션 1] 가용 재고 예약 + 작업 생성 (CREATED)
    W->>F: 이송 지시 (트랜잭션 밖에서)
    F-->>W: 202 접수
    W->>D: SENT
    F->>W: 콜백: 로봇 배정·이동 중
    W->>D: IN_PROGRESS
    F->>W: 콜백: 완료
    W->>D: [트랜잭션 2] COMPLETED + 예약 차감 + 도착지 재고 증가 + 이동 이력
```

### 이송 작업 상태

```mermaid
stateDiagram-v2
    [*] --> CREATED: 출고 지시 (재고 예약)
    CREATED --> SENT: 플릿 매니저 접수
    CREATED --> CREATED: 전송 실패 → 1·2·4초 뒤 재시도
    CREATED --> NEEDS_CHECK: 재시도 3번 모두 실패
    SENT --> IN_PROGRESS: 로봇 이동 시작
    IN_PROGRESS --> COMPLETED: 완료 보고 (또는 대사 배치가 확인)
    IN_PROGRESS --> FAILED: 로봇 실패 (예약 해제)
    SENT --> NEEDS_CHECK: 플릿 매니저가 모르는 작업
    NEEDS_CHECK --> CREATED: 사람이 재전송
    NEEDS_CHECK --> CANCELED: 사람이 취소 (예약 해제)
    COMPLETED --> [*]
    FAILED --> [*]
    CANCELED --> [*]
```

### 관리자 화면 (http://localhost:8080)
- **법인 선택**: KR-ASAN / MX-01 / IN-01. 상단 시계와 모든 시각이 그 법인의 현지 시간으로 바뀝니다.
- **재고**: 수량·예약·가용 재고. 행을 누르면 출고 지시 입력에 바로 채워집니다.
- **입고 · 출고 지시**: 품목과 로케이션을 목록에서 고릅니다. 서버 오류는 원인 문구 그대로 알림으로 보여줍니다.
- **AMR 이송 작업**: 3초마다 자동 갱신. 상태가 바뀐 행은 깜빡여서 바로 눈에 띕니다.
- **작업 상세**: 플릿 매니저와 주고받은 요청·응답을 시간순 타임라인으로 보여줍니다. "확인 필요" 작업은 여기서 재전송·취소합니다.
- **장애 모드**: 지시 접수 실패, 응답 지연, 로봇 실패, 중복 콜백, 완료 콜백 유실을 스위치로 켜고 끕니다. 시연 시나리오 버튼으로 한 번에 설정할 수 있습니다.

---

## 설계에서 신경 쓴 점

| 문제 | 해결 | 위치 |
| --- | --- | --- |
| 두 사람이 동시에 같은 재고를 출고하면 재고가 마이너스가 될 수 있음 | 조건부 UPDATE 한 문장으로 확인과 예약을 동시에: `WHERE qty - reserved_qty >= :qty`. DB에도 `reserved_qty <= qty` 제약을 걸어 이중으로 막음 | `StockRepository.reserve` |
| 재고 수량만 바뀌고 이력이 안 남는 경우 | 재고 변경과 이력 기록을 한 트랜잭션으로. 중간에 실패하면 둘 다 취소(롤백) | `ReceiptService`, `AmrCallbackService` |
| 로봇 서버가 느리면 WMS 출고 요청까지 멈춤 | 외부 호출은 트랜잭션 밖에서, 접속 2초·응답 5초 시간 제한 | `IssueController`, `FleetClient` |
| 일시적인 네트워크 오류로 작업이 실패 처리됨 | 응답 없음·5xx·429만 1·2·4초 간격으로 최대 3번 재시도. 4xx는 다시 보내도 똑같이 실패하므로 바로 "확인 필요" | `TransportDispatcher`, `TransportRetryScheduler` |
| 같은 완료 보고가 두 번 오면 재고가 두 번 이동 | 상태 조건부 UPDATE로 처음 한 번만 반영, 두 번째는 무시(멱등성) | `AmrCallbackService` |
| 완료 보고가 유실되면 작업이 영원히 "이동 중" | 10초마다 대사 배치가 오래된 작업을 플릿 매니저에 직접 물어보고 맞춤 | `ReconcileScheduler` |
| 해외 법인마다 날짜·시간이 다름 | DB에는 UTC로 저장. 작업번호 날짜는 법인 현지 날짜 (예: `T-MX-01-20261207-0001`) | `IssueService`, 화면 |
| 동시 출고 시 작업번호 중복 | 번호 발급 조회에 `UPDLOCK, HOLDLOCK` 잠금 | `TransportOrderRepository.nextOrderNo` |
| 장애 원인 추적 | 모든 연동 요청·응답을 작업번호별로 기록(INTEGRATION_LOG), 화면에서 타임라인으로 확인 | `IntegrationLogRepository` |
| DB 계정 권한 | 앱 계정은 읽기·쓰기 권한만 (테이블 삭제·변경 불가) | `db/01_create_database.sql` |

---

## 테스트

테스트는 두 가지로 나눴습니다.

**1. 자동 단위 테스트 (JUnit 5 + Mockito, 26개, 약 4초)**
DB와 플릿 매니저를 가짜 객체로 바꿔 끼우고, 핵심 업무 규칙만 빠르게 검사합니다. 코드를 고칠 때마다 돌려서 규칙이 깨지지 않았는지 확인합니다.

| 테스트 | 검사하는 규칙 |
| --- | --- |
| `TransportDispatcherTest` | 202 → 전송 완료 / 5xx·429·응답 없음 → 재시도 / 재시도 소진·4xx → 확인 필요 |
| `TransportRetrySchedulerTest` | 재시도 간격 1·2·4초(지수 백오프), 전송 기록 없는 작업 15초 뒤 재전송 |
| `AmrCallbackServiceTest` | 같은 완료 보고가 두 번 와도 재고는 한 번만 이동, 실패 시 예약 해제 |
| `TransportAdminServiceTest` | 재전송·취소는 확인 필요 상태에서만 허용 |
| `IssueServiceTest` | 재고 부족 메시지, 출고 규칙, 작업번호에 법인 현지 날짜 사용 (실제로 겪은 버그의 재발 방지) |
| `ApiErrorFormatTest` | 오류 응답이 항상 `{code, message}` 형식 (웹 계층 테스트) |

실행: IntelliJ에서 `wms-server/src/test/java` 우클릭 → 테스트 실행, 또는 `mvn test`

**2. 시나리오 테스트 (실제 서버 + MS-SQL)**
DB 잠금, 트랜잭션, 서버 간 통신처럼 가짜 객체로는 확인할 수 없는 부분은 두 서버와 DB를 실제로 띄우고 API를 호출해 확인했습니다. 날짜별로 기록했습니다.

| 문서 | 내용 | 결과 |
| --- | --- | --- |
| [DAY2_TEST.md](docs/DAY2_TEST.md) | 입고, 재고 조회, 이력, 입력 검증, 트랜잭션 롤백 | 7개 통과 |
| [DAY3_TEST.md](docs/DAY3_TEST.md) | 출고 → 로봇 이송 → 완료, 오류 케이스 7가지 | 통과 |
| [DAY4_TEST.md](docs/DAY4_TEST.md) | 장애 대비: 재시도, 재시도 소진, 재전송, 취소, 콜백 유실, 중복 콜백, 로봇 실패, 시간 초과, 동시 출고 10건 | 10개 통과 |
| [DAY5_TEST.md](docs/DAY5_TEST.md) | 관리자 화면: 정상 출고, 장애 시나리오(다운·재전송·취소·완료 보고 유실), 입고, 오류 알림 | 8개 통과 |

동시 출고 테스트: 가용 재고 60개에 10개씩 출고 10건을 동시에 보냈을 때, 작업번호 중복 없이 6건 성공, 4건은 재고 부족(409), 예약 합계는 정확히 60개였습니다.
수십 번의 출고와 일부러 일으킨 장애 뒤에도 로트별 처음 수량과 현재 위치별 수량 합계가 정확히 일치했습니다.

---

## 실행 방법

준비물: JDK 21, SQL Server (Developer 또는 Express), IntelliJ IDEA. 자세한 설치 과정은 [docs/SETUP.md](docs/SETUP.md)에 있습니다.

1. SQL Server에서 `db/01_create_database.sql` → `02_schema.sql` → `03_seed.sql` 순서로 실행
2. IntelliJ에서 루트 `pom.xml`을 프로젝트로 열기
3. `WmsServerApplication`(8080), `FakeFleetApplication`(9090) 실행
4. 브라우저에서 http://localhost:8080 (관리자 화면), http://localhost:8080/swagger-ui.html (API 문서)

> DB 비밀번호는 로컬 개발용 기본값입니다. 다른 환경에서는 환경변수 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`로 바꿔서 실행합니다.

### API 목록

| 구분 | 메서드 · 주소 | 설명 |
| --- | --- | --- |
| 기준정보 | `GET /api/plants` · `GET /api/items` · `GET /api/locations?plant=` | 법인(시간대 포함), 품목, 로케이션 |
| 재고 | `GET /api/stocks?plant=&loc=&item=` | 수량·예약·가용 재고 |
| 입고 | `POST /api/receipts` | 재고 증가 + 이력 (한 트랜잭션) |
| 출고 | `POST /api/issues` | 재고 예약 + 이송 작업 생성 + 플릿 매니저 지시 |
| 이력 | `GET /api/stock-txns?plant=&item=&limit=` | 재고 변동 이력 |
| 이송 작업 | `GET /api/transport-orders?plant=&status=` · `GET /{orderNo}` · `GET /{orderNo}/logs` | 목록, 상세, 작업별 연동 로그 |
| 조치 | `POST /api/transport-orders/{orderNo}/resend` · `/cancel` | 확인 필요 작업 재전송·취소 |
| AMR 콜백 | `POST /api/amr/callbacks` | 플릿 매니저 → WMS 진행·완료·실패 보고 |
| 장애 모드 | `GET·POST /api/admin/fleet-chaos` · `POST /reset` | 화면 → WMS → 플릿 매니저 중계 |
| 상태 | `GET /api/health` | 서버·DB 연결 확인 |

오류는 모두 같은 형식으로 응답합니다: `{"code": "INSUFFICIENT_STOCK", "message": "가용 재고 5개, 요청 10개"}`

---

## 진행 기록

- [x] 12/3 프로젝트 뼈대, 테이블 7개, 기준정보, 법인 API, 공통 오류 형식
- [x] 12/4 입고·재고·이력 API, 트랜잭션, 입력 검증
- [x] 12/5 출고·재고 예약, 이송 작업, AMR 콜백, 가짜 플릿 매니저, 연동 로그
- [x] 12/6 장애 대비: 자동 재시도, 대사 배치, 재전송·취소, 장애 모드
- [x] 12/7 관리자 화면, 기준정보 API, 장애 모드 중계 API — 테스트: [docs/DAY5_TEST.md](docs/DAY5_TEST.md)
- [x] 12/8 GitHub 공개, 화면 캡처·시연 GIF, 자동 단위 테스트 26개(JUnit 5 + Mockito)

## 다음 단계 (이번 범위에서 뺀 것)
- 로그인·권한 (작업자 / 관리자 구분)
- DB까지 포함한 자동 통합 테스트 — Testcontainers로 테스트용 MS-SQL을 띄워 동시 출고·트랜잭션 검증
- SAP 등 ERP 연동, 피킹 경로 최적화, 다국어 화면
- 같은 기능의 C#(.NET) 버전 비교 구현
- Spring Boot 4.x 업그레이드 (3.5는 2026년 6월 오픈소스 지원 종료)
