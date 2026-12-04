/* =====================================================================
   03_seed.sql
   - 할 일: 기준정보(법인·품목·로케이션)와 초기 재고를 넣는다. (요구사항 F-01)
   - 실행: 02_schema.sql 다음에 실행. 다시 실행하면 처음 상태로 되돌린다.
   - 초기 재고도 이력(STOCK_TXN)에 "입고"로 함께 남긴다.
       재고만 넣고 이력을 안 넣으면 "이 재고는 어디서 왔지?"를 설명할 수 없어서,
       장부(STOCK)와 이력(STOCK_TXN)이 처음부터 맞아떨어지게 한다.
   ===================================================================== */
USE MiniWms;
GO

SET XACT_ABORT ON;   -- 중간에 오류가 나면 트랜잭션 전체를 자동으로 되돌림
BEGIN TRANSACTION;

/* ---------- 기존 데이터 비우기 (자식 테이블부터) ---------- */
DELETE FROM dbo.INTEGRATION_LOG;
DELETE FROM dbo.TRANSPORT_ORDER;
DELETE FROM dbo.STOCK_TXN;
DELETE FROM dbo.STOCK;
DELETE FROM dbo.LOCATION;
DELETE FROM dbo.ITEM;
DELETE FROM dbo.PLANT;

/* ---------- 법인 3곳: 한국·멕시코·인도 ---------- */
INSERT INTO dbo.PLANT (plant_code, plant_name, time_zone) VALUES
    ('KR-ASAN', N'아산 공장',        'Asia/Seoul'),
    ('MX-01',   N'Mexico Plant 1',   'America/Monterrey'),
    ('IN-01',   N'India Plant 1',    'Asia/Kolkata');

/* ---------- 품목 5개: 자동차 전장부품 예시 ---------- */
INSERT INTO dbo.ITEM (item_code, item_name, unit) VALUES
    ('WM-1001', N'와이퍼 모터 A형',      'EA'),
    ('WM-1002', N'와이퍼 모터 B형',      'EA'),
    ('PW-2001', N'파워윈도우 모터',      'EA'),
    ('WB-3001', N'와이퍼 블레이드 세트', 'BOX'),
    ('MB-4001', N'모터 브래킷',          'EA');

/* ---------- 로케이션: 법인마다 같은 구성 8곳 ----------
   CROSS JOIN = 법인 3곳 x 로케이션 8곳 = 24줄을 한 번에 만든다 */
INSERT INTO dbo.LOCATION (plant_code, loc_code, loc_type, zone)
SELECT p.plant_code, l.loc_code, l.loc_type, l.zone
  FROM dbo.PLANT AS p
 CROSS JOIN (VALUES
        ('A-01-01-01', 'RACK', N'원자재'),
        ('A-01-01-02', 'RACK', N'원자재'),
        ('A-02-01-01', 'RACK', N'원자재'),
        ('B-01-01-01', 'RACK', N'완제품'),
        ('LINE-1',     'LINE', N'생산'),
        ('LINE-2',     'LINE', N'생산'),
        ('DOCK-IN',    'DOCK', N'입고장'),
        ('DOCK-OUT',   'DOCK', N'출고장')
       ) AS l (loc_code, loc_type, zone);

/* ---------- 초기 재고 (임시 표에 모아둔 뒤 STOCK과 STOCK_TXN에 같은 내용을 넣는다) ---------- */
DECLARE @init TABLE (
    plant_code VARCHAR(10), loc_code VARCHAR(20), item_code VARCHAR(20), lot_no VARCHAR(30), qty INT
);
INSERT INTO @init VALUES
    ('KR-ASAN', 'A-01-01-01', 'WM-1001', 'L20261201-1', 120),
    ('KR-ASAN', 'A-01-01-02', 'WM-1002', 'L20261201-2',  80),
    ('KR-ASAN', 'A-02-01-01', 'PW-2001', 'L20261128-1', 200),
    ('KR-ASAN', 'B-01-01-01', 'WB-3001', 'L20261130-1',  40),
    ('MX-01',   'A-01-01-01', 'WM-1001', 'L20261125-1', 150),
    ('MX-01',   'A-02-01-01', 'MB-4001', 'L20261126-1', 500),
    ('IN-01',   'A-01-01-01', 'PW-2001', 'L20261120-1',  90),
    ('IN-01',   'A-01-01-02', 'WM-1002', 'L20261122-1',  60);

INSERT INTO dbo.STOCK (plant_code, loc_code, item_code, lot_no, qty)
SELECT plant_code, loc_code, item_code, lot_no, qty FROM @init;

INSERT INTO dbo.STOCK_TXN (plant_code, txn_type, item_code, lot_no, qty, from_loc, to_loc, created_by)
SELECT plant_code, 'RECEIPT', item_code, lot_no, qty, NULL, loc_code, N'seed' FROM @init;

COMMIT TRANSACTION;
GO

/* ---------- 확인용 조회: 결과 창에 숫자가 이렇게 나오면 성공 ---------- */
SELECT 'PLANT'    AS table_name, COUNT(*) AS row_count FROM dbo.PLANT     -- 3
UNION ALL SELECT 'ITEM',      COUNT(*) FROM dbo.ITEM                       -- 5
UNION ALL SELECT 'LOCATION',  COUNT(*) FROM dbo.LOCATION                   -- 24
UNION ALL SELECT 'STOCK',     COUNT(*) FROM dbo.STOCK                      -- 8
UNION ALL SELECT 'STOCK_TXN', COUNT(*) FROM dbo.STOCK_TXN;                 -- 8
