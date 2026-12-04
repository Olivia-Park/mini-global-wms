/* =====================================================================
   01_create_database.sql
   - 할 일: MiniWms 데이터베이스와 앱 전용 계정(wms_app)을 만든다.
   - 실행: SSMS에서 관리자(Windows 인증)로 접속한 뒤 전체 실행(F5). 한 번만.
   - 왜 앱 전용 계정을 따로 만드나?
       관리자 계정(sa)으로 앱을 돌리면 코드 실수 하나로 테이블이 통째로 지워질 수도 있다.
       앱에는 "데이터 읽기·쓰기" 권한만 주고, 테이블 구조 변경은 사람이 관리자 계정으로 한다.
       (최소 권한 원칙 - 실무 운영 시스템도 이렇게 나눈다)
   ===================================================================== */

-- 1) 데이터베이스 생성 (이미 있으면 건너뜀)
IF DB_ID(N'MiniWms') IS NULL
    CREATE DATABASE MiniWms;
GO

-- 2) 서버 로그인 생성: SQL Server에 "들어올 수 있는" 계정
--    비밀번호는 wms-server의 application.yml(DB_PASSWORD 기본값)과 같아야 한다.
IF NOT EXISTS (SELECT 1 FROM sys.server_principals WHERE name = N'wms_app')
    CREATE LOGIN wms_app WITH PASSWORD = N'ChangeMe!2026', CHECK_POLICY = ON, DEFAULT_DATABASE = MiniWms;
GO

-- 3) DB 사용자 생성 + 권한 부여: MiniWms 안에서 "무엇을 할 수 있는지"
USE MiniWms;
GO

IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = N'wms_app')
    CREATE USER wms_app FOR LOGIN wms_app;
GO

ALTER ROLE db_datareader ADD MEMBER wms_app;  -- 모든 테이블 SELECT
ALTER ROLE db_datawriter ADD MEMBER wms_app;  -- 모든 테이블 INSERT / UPDATE / DELETE
GO

PRINT N'MiniWms 데이터베이스와 wms_app 계정 준비 완료';
