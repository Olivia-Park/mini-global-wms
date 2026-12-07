# Mini Global WMS

국내·해외 공장 창고의 재고를 관리하고, AMR(자율이동로봇)에게 이송을 지시하고 결과를 받는 미니 창고관리시스템(WMS)입니다.

> 진행 중 (12/6 분량까지: 입고·재고·이력, 출고·AMR 연동, 장애 대비)

## 왜 만들었나
제조 공장의 WMS 유지보수, 해외법인 WMS 통합, AMR–WMS 연동 업무를 직접 이해하기 위해 만들었습니다.

| 실무 업무 | 이 프로젝트에서 구현하는 것 |
| --- | --- |
| WMS 유지보수 | 입고·출고·재고·이력 관리, 오류 원인을 추적할 수 있는 이력 테이블 |
| 해외법인 WMS 통합 | 모든 데이터에 법인 코드(KR-ASAN, MX-01, IN-01), 시간은 UTC 저장 |
| AMR 연동 API | 별도 서버인 가짜 플릿 매니저와 이송 지시·완료 콜백, 장애 대응(재시도·멱등성·대사) |

## 구성
```
mini-global-wms
├─ wms-server   WMS 서버 (Java 21, Spring Boot 3.5, JdbcTemplate, MS-SQL) · 8080
├─ fake-fleet   가짜 AMR 플릿 매니저 (Spring Boot) · 9090
├─ db           MS-SQL 스크립트 (DB 생성, 테이블 7개, 초기 데이터)
└─ docs         설치·실행 가이드
```

## 실행 방법
[docs/SETUP.md](docs/SETUP.md)를 따라 하면 됩니다. 요약:
1. SQL Server에서 `db/01 → 02 → 03` 스크립트 순서대로 실행
2. IntelliJ에서 루트 `pom.xml`을 프로젝트로 열기
3. `WmsServerApplication`, `FakeFleetApplication` 실행
4. http://localhost:8080/api/health 에서 `"db": "UP"` 확인

## 진행 현황
- [x] 12/3 프로젝트 뼈대, 테이블 7개, 기준정보(F-01), 법인 목록 API(A-01), 공통 오류 형식(N-09)
- [x] 12/4 입고·재고 조회·이력 API(A-02, A-03, A-07), 트랜잭션(N-01), 입력 검증(F-03) — 테스트: [docs/DAY2_TEST.md](docs/DAY2_TEST.md)
- [x] 12/5 출고 지시·재고 예약(A-04), 이송 작업 조회(A-05), AMR 콜백(A-06), 가짜 플릿 매니저(R-01, R-02), 연동 로그 — 테스트: [docs/DAY3_TEST.md](docs/DAY3_TEST.md)
- [x] 12/6 장애 대비: 자동 재시도(1·2·4초), 대사 배치, 재전송·취소(A-08), 작업별 연동 로그, 플릿 매니저 장애 모드(R-03) — 테스트: [docs/DAY4_TEST.md](docs/DAY4_TEST.md)
- [ ] 12/7 관리자 화면, 시연 GIF

## 다음 단계 (범위에서 뺀 것)
- 로그인·권한, SAP 연동, 피킹 경로 최적화, 다국어 화면
- Spring Boot 4.x 업그레이드 (3.5는 2026년 6월 오픈소스 지원 종료)
