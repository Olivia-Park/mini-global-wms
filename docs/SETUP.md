# 개발 환경 설치와 첫 실행 (12/3)

오늘의 완료 기준은 하나예요. **브라우저에서 `http://localhost:8080/api/health`를 열었을 때 `"db": "UP"`과 `"plantCount": 3`이 보이면 성공**이에요.

순서가 중요해요. DB가 먼저 준비돼야 서버가 접속할 수 있어서 **설치 → DB 설정 → 테이블 생성 → 서버 실행** 순서로 진행해요.

---

## 1단계. 프로그램 설치 (약 40~60분)

| 프로그램 | 무엇인가 | 왜 필요한가 |
| --- | --- | --- |
| SQL Server Developer 에디션 | 마이크로소프트의 데이터베이스. 개발용은 무료 | 공고의 MS-SQL 그 자체. 재고·이력 데이터를 저장 |
| SSMS (SQL Server Management Studio) | DB 관리 프로그램 | DB에 접속해 SQL을 실행하고 테이블을 눈으로 확인 |
| IntelliJ IDEA | Java 개발 편집기 | 코드 작성, 실행, 디버깅. Maven이 내장돼 있어서 따로 설치할 필요 없음 |
| JDK 21 | Java 실행 엔진 | Java 프로그램을 컴파일하고 실행. IntelliJ 안에서 내려받을 수 있음 |
| Git (선택, 12/7에 필요) | 코드 버전 관리 | GitHub에 프로젝트를 올릴 때 사용 |
| Postman (선택) | API 테스트 도구 | Swagger 화면으로도 충분해서 선택 사항 |

### 1-1. SQL Server 설치
1. 마이크로소프트 SQL Server 다운로드 페이지에서 **Developer** 에디션을 받아요.
   - 왜 Developer인가: 기능은 유료 Enterprise와 같고, 개발·학습 용도로는 무료예요. Express도 무료지만 인스턴스 이름이 `SQLEXPRESS`라서 접속 주소가 달라져요.
2. 설치 방식은 **기본(Basic)** 을 고르면 돼요.
3. 설치가 끝나면 화면에 나오는 **인스턴스 이름이 `MSSQLSERVER`(기본 인스턴스)** 인지 확인해요. 이게 기본 인스턴스여야 `localhost:1433`으로 접속돼요.

### 1-2. SSMS 설치
- 같은 다운로드 페이지나 SQL Server 설치 마지막 화면의 "SSMS 설치" 버튼으로 받아요.

### 1-3. IntelliJ IDEA 설치
- JetBrains 홈페이지에서 IntelliJ IDEA를 받아 설치해요. 무료로 쓸 수 있어요.

---

## 2단계. SQL Server 설정 2가지 (가장 많이 막히는 곳)

기본 설치 상태로는 **Java 프로그램이 접속할 수 없어요.** 아래 두 가지를 꼭 바꿔야 해요.

### 2-1. 아이디·비밀번호 로그인 허용 (혼합 인증 모드)
- **왜:** 기본 설치는 "Windows 로그인 사용자"만 접속을 허용해요. Java 앱은 `wms_app` 같은 아이디·비밀번호로 접속하기 때문에 이 방식을 켜야 해요.
1. SSMS 실행 → 서버 이름 `localhost`, 인증 **Windows 인증** → 연결
   - 연결할 때 인증서 오류가 나면 연결 창의 **"서버 인증서 신뢰(Trust server certificate)"** 를 체크해요. 로컬 SQL Server에는 정식 인증서가 없어서 생기는 경고예요.
2. 왼쪽 개체 탐색기의 맨 위 서버 이름 우클릭 → **속성** → **보안**
3. **SQL Server 및 Windows 인증 모드** 선택 → 확인
4. 서버 이름 우클릭 → **다시 시작**
   - 왜 재시작: 인증 모드는 서버가 켜질 때만 읽기 때문이에요.

### 2-2. TCP/IP 접속 켜기
- **왜:** Java 드라이버는 네트워크(TCP/IP, 1433 포트)로 접속하는데, Developer 에디션은 기본값이 꺼져 있어요.
1. 윈도우 시작 메뉴에서 **SQL Server Configuration Manager**(SQL Server 구성 관리자)를 검색해 실행
   - 시작 메뉴에서 안 보이면 `C:\Windows\SysWOW64\` 폴더 안의 `SQLServerManager16.msc`처럼 숫자가 붙은 파일을 실행해요. 숫자는 설치한 SQL Server 버전에 따라 달라요.
2. **SQL Server 네트워크 구성 → MSSQLSERVER에 대한 프로토콜 → TCP/IP** 를 더블클릭 → **사용: 예**
3. 왼쪽 **SQL Server 서비스 → SQL Server (MSSQLSERVER)** 우클릭 → **다시 시작**

---

## 3단계. DB와 테이블 만들기 (SSMS)

SSMS에서 **Windows 인증(관리자)** 으로 접속한 상태에서, `db` 폴더의 파일을 순서대로 열어 실행(F5)해요.

| 순서 | 파일 | 하는 일 | 성공하면 |
| --- | --- | --- | --- |
| 1 | `01_create_database.sql` | MiniWms DB와 앱 전용 계정 `wms_app` 생성 | 메시지 창에 "준비 완료" |
| 2 | `02_schema.sql` | 테이블 7개 생성 | "테이블 7개 생성 완료" |
| 3 | `03_seed.sql` | 법인 3곳, 품목 5개, 로케이션 24곳, 초기 재고 8건 | 결과 창에 3 / 5 / 24 / 8 / 8 |

- **왜 관리자로 실행하나:** 테이블을 만들고 지우는 건 관리자 권한이 필요해요. 앱 계정(`wms_app`)은 데이터 읽기·쓰기만 할 수 있게 일부러 제한했어요.
- **확인:** 개체 탐색기에서 `데이터베이스 → MiniWms → 테이블`을 펼쳐 7개가 보이면 돼요. (안 보이면 우클릭 → 새로 고침)
- **비밀번호를 바꾸고 싶다면:** `01_create_database.sql`의 `ChangeMe!2026`과 `wms-server/src/main/resources/application.yml`의 `password` 기본값을 **같은 값으로** 바꿔요.

---

## 4단계. 프로젝트 열기 (IntelliJ)

1. 압축을 `C:\dev\mini-global-wms`처럼 **한글과 공백이 없는 경로**에 풀어요.
   - 왜: 일부 도구가 한글·공백이 들어간 경로에서 오류를 내는 경우가 있어서예요.
2. IntelliJ → **Open** → `mini-global-wms` 폴더 안의 **`pom.xml`** 선택 → **Open as Project**
   - 왜 pom.xml: 이 파일이 "이 폴더는 Maven 프로젝트이고, wms-server와 fake-fleet 두 모듈로 되어 있다"는 설명서예요.
3. JDK 지정: **File → Project Structure → Project → SDK**
   - JDK 21이 없으면 **Download JDK → 버전 21, Eclipse Temurin** 선택
4. 오른쪽 아래에 진행 표시줄이 끝날 때까지 기다려요.
   - 이때 IntelliJ가 인터넷에서 Spring Boot 같은 라이브러리를 내려받아요(Maven). 처음 한 번은 몇 분 걸려요.

---

## 5단계. 서버 실행과 확인

### 5-1. WMS 서버
1. `wms-server/src/main/java/com/jiwon/wms/WmsServerApplication.java` 열기
2. `main` 옆의 초록색 ▶ 버튼 → **Run**
3. 아래 콘솔에 `Tomcat started on port 8080`이 보이면 서버가 켜진 거예요.

### 5-2. 가짜 플릿 매니저
1. `fake-fleet/src/main/java/com/jiwon/fleet/FakeFleetApplication.java` 열기 → ▶ Run
2. 콘솔에 `Tomcat started on port 9090`

### 5-3. 브라우저로 확인
| 주소 | 기대 결과 | 확인하는 것 |
| --- | --- | --- |
| http://localhost:8080/api/health | `"db": "UP"`, `"plantCount": 3` | WMS 서버가 MS-SQL에 접속됨 |
| http://localhost:8080/api/plants | 법인 3곳 목록(JSON) | A-01 API와 F-01 기준정보 |
| http://localhost:8080/swagger-ui.html | API 문서 화면 | 면접관이 API를 눌러볼 화면 |
| http://localhost:9090/fleet/health | `{"fleet":"UP"}` | 플릿 매니저가 켜짐 |

---

## 막혔을 때

| 증상 | 원인 | 해결 |
| --- | --- | --- |
| `/api/health`에서 `"db": "DOWN"`, 내용에 `Connection refused` / `TCP/IP connection ... failed` | TCP/IP가 꺼져 있거나 서비스를 재시작하지 않음 | 2-2단계 다시 확인 후 서비스 재시작 |
| `Login failed for user 'wms_app'` | 혼합 인증 모드가 꺼져 있음, 또는 비밀번호 불일치 | 2-1단계 확인, 비밀번호 두 곳이 같은지 확인 |
| `Cannot open database "MiniWms"` | 01 스크립트를 실행하지 않음 | 3단계의 01번 실행 |
| `Invalid object name 'dbo.PLANT'` | 02, 03 스크립트를 실행하지 않음 | 3단계의 02, 03번 실행 |
| `Port 8080 was already in use` | 다른 프로그램(또는 이미 켜둔 서버)이 8080 사용 중 | IntelliJ 아래쪽 실행 창에서 이미 켜진 서버를 ■ 정지 |
| 코드에 빨간 줄이 가득함 | 라이브러리를 아직 못 내려받음 | 오른쪽 Maven 탭 → 🔄 Reload All Maven Projects |
| `release version 21 not supported` | 프로젝트 JDK가 21이 아님 | 4단계의 3번 다시 |

오류 메시지를 그대로 복사해서 보내주면 원인을 같이 찾을게요.
