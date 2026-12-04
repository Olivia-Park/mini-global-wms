/* =====================================================================
   02_schema.sql
   - 할 일: 요구사항 정의서 6장(ERD)의 테이블 7개를 만든다.
   - 실행: SSMS에서 관리자로 접속, 전체 실행(F5).
   - 다시 실행해도 된다: 기존 테이블을 지우고 새로 만든다. (데이터도 지워지니 주의)
   - 시간 컬럼은 모두 UTC로 저장한다 (요구사항 N-07). SYSUTCDATETIME() = 현재 UTC 시각
   ===================================================================== */
USE MiniWms;
GO

/* ---------- 0) 기존 테이블 정리: 다른 테이블이 참조하는 쪽(부모)을 나중에 지운다 ---------- */
DROP TABLE IF EXISTS dbo.INTEGRATION_LOG;
DROP TABLE IF EXISTS dbo.TRANSPORT_ORDER;
DROP TABLE IF EXISTS dbo.STOCK_TXN;
DROP TABLE IF EXISTS dbo.STOCK;
DROP TABLE IF EXISTS dbo.LOCATION;
DROP TABLE IF EXISTS dbo.ITEM;
DROP TABLE IF EXISTS dbo.PLANT;
GO

/* ---------- ① PLANT: 법인·공장 ---------- */
CREATE TABLE dbo.PLANT (
    plant_code  VARCHAR(10)   NOT NULL,
    plant_name  NVARCHAR(50)  NOT NULL,   -- NVARCHAR: 한글 등 다국어 저장
    time_zone   VARCHAR(40)   NOT NULL,   -- 예) Asia/Seoul. 화면에서 현지 시간 표시용
    CONSTRAINT PK_PLANT PRIMARY KEY (plant_code)
);

/* ---------- ② ITEM: 품목 ---------- */
CREATE TABLE dbo.ITEM (
    item_code   VARCHAR(20)   NOT NULL,
    item_name   NVARCHAR(100) NOT NULL,
    unit        VARCHAR(10)   NOT NULL CONSTRAINT DF_ITEM_unit DEFAULT ('EA'),
    CONSTRAINT PK_ITEM PRIMARY KEY (item_code)
);

/* ---------- ③ LOCATION: 보관 위치 ----------
   법인마다 같은 로케이션 코드(예: LINE-1)가 있을 수 있어서 (법인 + 코드)를 묶어 기본키로 쓴다. */
CREATE TABLE dbo.LOCATION (
    plant_code  VARCHAR(10)   NOT NULL,
    loc_code    VARCHAR(20)   NOT NULL,
    loc_type    VARCHAR(10)   NOT NULL,   -- RACK(보관) / LINE(생산 라인) / DOCK(입출고장)
    zone        NVARCHAR(20)  NULL,
    active      BIT           NOT NULL CONSTRAINT DF_LOCATION_active DEFAULT (1),
    CONSTRAINT PK_LOCATION PRIMARY KEY (plant_code, loc_code),
    CONSTRAINT FK_LOCATION_PLANT FOREIGN KEY (plant_code) REFERENCES dbo.PLANT (plant_code),
    CONSTRAINT CK_LOCATION_type CHECK (loc_type IN ('RACK', 'LINE', 'DOCK'))
);

/* ---------- ④ STOCK: 현재 재고 ----------
   (법인 + 로케이션 + 품목 + 로트) 조합당 한 줄.
   가용 재고 = qty - reserved_qty. 출고 지시 때는 reserved_qty만 올리고, 로봇 완료 때 qty를 옮긴다. */
CREATE TABLE dbo.STOCK (
    stock_id      BIGINT IDENTITY(1,1) NOT NULL,
    plant_code    VARCHAR(10)  NOT NULL,
    loc_code      VARCHAR(20)  NOT NULL,
    item_code     VARCHAR(20)  NOT NULL,
    lot_no        VARCHAR(30)  NOT NULL,
    qty           INT          NOT NULL CONSTRAINT DF_STOCK_qty DEFAULT (0),
    reserved_qty  INT          NOT NULL CONSTRAINT DF_STOCK_reserved DEFAULT (0),
    updated_at    DATETIME2(3) NOT NULL CONSTRAINT DF_STOCK_updated DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_STOCK PRIMARY KEY (stock_id),
    CONSTRAINT UQ_STOCK_key UNIQUE (plant_code, loc_code, item_code, lot_no),
    CONSTRAINT FK_STOCK_LOCATION FOREIGN KEY (plant_code, loc_code) REFERENCES dbo.LOCATION (plant_code, loc_code),
    CONSTRAINT FK_STOCK_ITEM FOREIGN KEY (item_code) REFERENCES dbo.ITEM (item_code),
    -- 요구사항 N-02: 코드에 실수가 있어도 DB가 마지막 방어선이 되어 음수 재고를 막는다
    CONSTRAINT CK_STOCK_qty CHECK (qty >= 0),
    CONSTRAINT CK_STOCK_reserved CHECK (reserved_qty >= 0 AND reserved_qty <= qty)
);

/* ---------- ⑤ STOCK_TXN: 재고 변동 이력 ----------
   재고가 바뀔 때마다 한 줄씩 쌓인다. 수정·삭제하지 않고 쌓기만 한다(원인 추적용). */
CREATE TABLE dbo.STOCK_TXN (
    txn_id      BIGINT IDENTITY(1,1) NOT NULL,
    plant_code  VARCHAR(10)   NOT NULL,
    txn_type    VARCHAR(10)   NOT NULL,   -- RECEIPT(입고) / MOVE(이동·출고) / ADJUST(조정)
    item_code   VARCHAR(20)   NOT NULL,
    lot_no      VARCHAR(30)   NOT NULL,
    qty         INT           NOT NULL,   -- ADJUST는 음수일 수 있음
    from_loc    VARCHAR(20)   NULL,       -- 입고는 출발지가 없음
    to_loc      VARCHAR(20)   NULL,
    order_no    VARCHAR(30)   NULL,       -- 어떤 이송 작업 때문에 생긴 변동인지
    created_by  NVARCHAR(50)  NOT NULL,
    created_at  DATETIME2(3)  NOT NULL CONSTRAINT DF_TXN_created DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_STOCK_TXN PRIMARY KEY (txn_id),
    CONSTRAINT FK_TXN_PLANT FOREIGN KEY (plant_code) REFERENCES dbo.PLANT (plant_code),
    CONSTRAINT FK_TXN_ITEM FOREIGN KEY (item_code) REFERENCES dbo.ITEM (item_code),
    CONSTRAINT CK_TXN_type CHECK (txn_type IN ('RECEIPT', 'MOVE', 'ADJUST'))
);
-- 화면에서 "이 법인·품목의 이력을 최신순으로" 자주 조회하므로 인덱스를 만든다
CREATE INDEX IX_TXN_plant_item_time ON dbo.STOCK_TXN (plant_code, item_code, created_at DESC);

/* ---------- ⑥ TRANSPORT_ORDER: AMR 이송 작업 ----------
   order_no가 멱등성의 기준이다. 같은 order_no의 같은 보고는 두 번 처리하지 않는다. */
CREATE TABLE dbo.TRANSPORT_ORDER (
    order_no      VARCHAR(30)   NOT NULL,
    plant_code    VARCHAR(10)   NOT NULL,
    item_code     VARCHAR(20)   NOT NULL,
    lot_no        VARCHAR(30)   NOT NULL,
    qty           INT           NOT NULL,
    from_loc      VARCHAR(20)   NOT NULL,
    to_loc        VARCHAR(20)   NOT NULL,
    status        VARCHAR(20)   NOT NULL CONSTRAINT DF_TO_status DEFAULT ('CREATED'),
    robot_id      VARCHAR(20)   NULL,
    retry_count   INT           NOT NULL CONSTRAINT DF_TO_retry DEFAULT (0),
    last_error    NVARCHAR(200) NULL,
    created_at    DATETIME2(3)  NOT NULL CONSTRAINT DF_TO_created DEFAULT (SYSUTCDATETIME()),
    sent_at       DATETIME2(3)  NULL,
    completed_at  DATETIME2(3)  NULL,
    updated_at    DATETIME2(3)  NOT NULL CONSTRAINT DF_TO_updated DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_TRANSPORT_ORDER PRIMARY KEY (order_no),
    CONSTRAINT FK_TO_PLANT FOREIGN KEY (plant_code) REFERENCES dbo.PLANT (plant_code),
    CONSTRAINT FK_TO_ITEM FOREIGN KEY (item_code) REFERENCES dbo.ITEM (item_code),
    CONSTRAINT FK_TO_FROM_LOC FOREIGN KEY (plant_code, from_loc) REFERENCES dbo.LOCATION (plant_code, loc_code),
    CONSTRAINT FK_TO_TO_LOC FOREIGN KEY (plant_code, to_loc) REFERENCES dbo.LOCATION (plant_code, loc_code),
    CONSTRAINT CK_TO_qty CHECK (qty > 0),
    CONSTRAINT CK_TO_status CHECK (status IN
        ('CREATED', 'SENT', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'NEEDS_CHECK', 'CANCELED'))
);
-- 화면의 작업 목록(법인 + 상태)과 대사 배치(진행 중 작업 찾기)가 쓰는 인덱스
CREATE INDEX IX_TO_plant_status ON dbo.TRANSPORT_ORDER (plant_code, status, created_at DESC);

/* ---------- ⑦ INTEGRATION_LOG: 연동 로그 ----------
   order_no에 외래키를 걸지 않는다: 잘못된 작업번호로 온 요청도 "왔다는 사실"은 남겨야 원인을 찾을 수 있기 때문 */
CREATE TABLE dbo.INTEGRATION_LOG (
    log_id         BIGINT IDENTITY(1,1) NOT NULL,
    order_no       VARCHAR(30)    NULL,
    direction      VARCHAR(10)    NOT NULL,   -- OUTBOUND(WMS→로봇) / INBOUND(로봇→WMS)
    endpoint       VARCHAR(100)   NOT NULL,
    request_body   NVARCHAR(MAX)  NULL,
    response_body  NVARCHAR(MAX)  NULL,
    http_status    INT            NULL,       -- 응답이 아예 없었으면(타임아웃) NULL
    duration_ms    INT            NULL,
    created_at     DATETIME2(3)   NOT NULL CONSTRAINT DF_LOG_created DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_INTEGRATION_LOG PRIMARY KEY (log_id),
    CONSTRAINT CK_LOG_direction CHECK (direction IN ('OUTBOUND', 'INBOUND'))
);
CREATE INDEX IX_LOG_order ON dbo.INTEGRATION_LOG (order_no, created_at);
GO

PRINT N'테이블 7개 생성 완료';
