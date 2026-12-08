# 12/5 작업 테스트: 출고 지시와 AMR 연동

**완료 기준:** 출고 지시 한 번으로 **예약 → 로봇 배정 → 완료 → 재고 이동**이 자동으로 이어지고, 아래 8개 테스트가 기대 결과대로 나오면 완료예요.

## 준비
1. IntelliJ에서 **두 서버 모두 재시작**해요. 실행 창의 탭(WmsServerApplication, FakeFleetApplication)을 하나씩 눌러 🔄 Rerun 하면 돼요.
   - **왜 둘 다:** 이번에는 WMS와 플릿 매니저 양쪽 코드가 모두 바뀌었어요.
2. 브라우저 탭 두 개를 열어요.
   - WMS Swagger: `http://localhost:8080/swagger-ui.html`
   - 플릿 매니저 Swagger: `http://localhost:9090/swagger-ui.html`

---

## 테스트 1. 출고 전 재고 확인
- WMS **재고 → GET /api/stocks** → `plant`: `KR-ASAN`, `item`: `WM-1001`
- **기대 결과:** `A-01-01-01 / L20261201-1` 줄이 `qty: 120`, `reservedQty: 0`, `availableQty: 120`
- 이 숫자를 기억해 두세요. 테스트 2~4에서 어떻게 바뀌는지 볼 거예요.

## 테스트 2. 출고 지시 (A-04, F-04)
- WMS **출고 → POST /api/issues** → 아래 본문 → Execute
```json
{
  "plantCode": "KR-ASAN",
  "itemCode": "WM-1001",
  "lotNo": "L20261201-1",
  "qty": 20,
  "fromLoc": "A-01-01-01",
  "toLoc": "LINE-2"
}
```
- **기대 결과:** **201**, `orderNo: "T-KR-ASAN-오늘날짜-0001"`, `status: "SENT"`
  - 작업번호는 **법인 현지 날짜**로 만들어지고, 순번은 날짜마다 0001부터 다시 시작해요. 테스트 6·7에서 쓰니 이 번호를 복사해 두세요.
- **곧바로** 테스트 1을 다시 실행해요 → `reservedQty: 20`, `availableQty: 100`, **qty는 그대로 120**
- **확인하는 것:** 지시 순간에는 재고를 빼지 않고 **예약**만 해요. 물건은 아직 선반에 있으니까요.

## 테스트 3. 로봇 진행 지켜보기 (A-05, F-10)
- WMS **AMR 이송 작업 → GET /api/transport-orders** → `plant`: `KR-ASAN` → 2~3초 간격으로 여러 번 Execute
- **기대 결과:** 상태가 이렇게 바뀌어요.
  - 지시 직후: `SENT`
  - 약 2초 뒤: `IN_PROGRESS`, `robotId: "AMR-01"`
  - 약 7초 뒤: `COMPLETED`, `completedAt`에 시각이 생김
- IntelliJ의 **FakeFleetApplication 콘솔**에서도 `로봇 배정: AMR-01 출발` → `도착·하역 완료` → `콜백 전송 성공 ... APPLIED` 로그가 차례로 찍혀요.
- **확인하는 것:** WMS는 지시만 보내고 기다리지 않아요. 결과는 로봇 쪽이 나중에 콜백으로 알려줘요(비동기).

## 테스트 4. 완료 후 재고 이동 확인 (F-06, 트랜잭션 2)
- 테스트 1을 다시 실행해요.
- **기대 결과**
  - `A-01-01-01 / L20261201-1`: `qty: 100`, `reservedQty: 0`
  - `LINE-2 / L20261201-1`: `qty: 20` (새 줄)
- **이력 → GET /api/stock-txns** (`plant`: `KR-ASAN`, `item`: `WM-1001`)
  - 맨 위에 `txnType: "MOVE"`, `fromLoc: A-01-01-01`, `toLoc: LINE-2`, `orderNo: T-KR-ASAN-...`, `createdBy: "AMR:AMR-01"`
- **확인하는 것:** 로봇이 완료를 보고한 순간, 상태 변경 + 출발지 차감 + 도착지 증가 + 이력 기록이 하나의 트랜잭션으로 함께 처리됐어요. 이력의 `orderNo`로 "어떤 작업 때문에 움직였는지"까지 거슬러 올라갈 수 있어요.

## 테스트 5. 재고 부족 거부 (F-05)
- 테스트 2 본문에서 `"qty": 1000`으로 바꿔 Execute
- **기대 결과:** **409**, `INSUFFICIENT_STOCK`, "가용 재고 100개, 요청 1000개"
- 테스트 3을 다시 실행해 보면 새 작업이 생기지 **않았어요**. 예약에 실패하면 작업도 만들지 않아요.

## 테스트 6. 같은 완료 보고가 또 와도 한 번만 반영 (F-12, N-04)
- WMS **AMR 이송 작업 → POST /api/amr/callbacks** → 아래 본문의 `orderNo`를 **테스트 2에서 받은 작업번호**로 바꿔서 Execute
```json
{
  "orderNo": "테스트 2에서 받은 작업번호",
  "robotId": "AMR-01",
  "status": "COMPLETED"
}
```
- **기대 결과:** **200**, `result: "IGNORED"`
- 테스트 1을 다시 실행해도 숫자가 **그대로**예요 (A-01-01-01은 100, LINE-2는 20).
- **확인하는 것:** 실제 현장에서는 네트워크 재시도 때문에 같은 보고가 두 번 오는 일이 흔해요. 이미 끝난 작업이면 재고를 다시 옮기지 않고, 오류 대신 "잘 받았다(200)"로 답해서 로봇 쪽이 같은 보고를 반복하지 않게 해요.

## 테스트 7. 로봇 쪽이 꺼져 있을 때 (NEEDS_CHECK)
1. IntelliJ에서 **FakeFleetApplication을 정지(■)** 해요.
2. 테스트 2 본문에서 `"qty": 10`으로 바꿔 출고 지시
3. **기대 결과:** **201**, `status: "NEEDS_CHECK"`
   - 테스트 3으로 보면 `lastError`에 "플릿 매니저 응답 없음: ..." 이유가 남아 있어요.
   - 테스트 1로 보면 `reservedQty: 10`. 예약은 **유지**돼요. 지시가 실제로 전달됐는지 확실하지 않아서, 사람이 확인하기 전까지 재고를 묶어두는 거예요.
4. 이번에는 사람이 "이 작업은 취소"라고 판단했다고 치고, **POST /api/amr/callbacks**로 실패 처리를 보내요. `orderNo`는 2번 응답에 나온 작업번호예요. (못 찾으면 GET /api/transport-orders에서 `status`: `NEEDS_CHECK`로 조회)
```json
{
  "orderNo": "2번에서 받은 작업번호",
  "status": "FAILED",
  "message": "플릿 매니저 중단으로 수동 실패 처리"
}
```
5. **기대 결과:** `result: "APPLIED"`, 작업 상태 `FAILED`, 재고 `reservedQty: 0`. 예약이 풀렸어요.
6. **FakeFleetApplication을 다시 실행(▶)** 해 두세요.
- 12/6에는 이 상황을 자동으로 처리해요. 3번 재시도한 뒤에도 안 되면 NEEDS_CHECK로 바꾸고, 화면에서 재전송할 수 있게 만들어요.

## 테스트 8. 연동 로그 확인 (N-06)
SSMS에서 새 쿼리로 실행해요.
```sql
USE MiniWms;
SELECT log_id, order_no, direction, endpoint, http_status, duration_ms, response_body, created_at
  FROM dbo.INTEGRATION_LOG
 ORDER BY log_id;
```
- **기대 결과**
  - 테스트 2의 작업: `OUTBOUND`(202) → `INBOUND` IN_PROGRESS(200) → `INBOUND` COMPLETED(200) → 테스트 6의 `INBOUND`(200, IGNORED)
  - 테스트 7의 작업: `OUTBOUND`인데 `http_status`가 **NULL**, `response_body`가 `ERROR: ...` → 응답 자체를 못 받았다는 뜻
- **확인하는 것:** 장애가 나면 작업번호 하나로 "언제 무엇을 보냈고 무엇을 받았는지"를 시간순으로 볼 수 있어요. 실제 유지보수 업무에서 가장 먼저 여는 게 이런 로그예요.

---

## 다 끝나면: 두 번째 커밋
IntelliJ에서 `Ctrl + K` → 변경 파일 전체 체크 → 메시지 `12/5: 출고 지시·재고 예약, AMR 이송 지시·콜백, 연동 로그` → 커밋

## 막히면
| 증상 | 원인과 해결 |
| --- | --- |
| 출고 지시가 계속 `NEEDS_CHECK` | 플릿 매니저가 꺼져 있거나 재시작 전이에요. FakeFleetApplication 콘솔에 `Tomcat started on port 9090`이 있는지 확인 |
| 상태가 `SENT`에서 안 바뀜 | 플릿 매니저 콘솔에 `콜백 전송 실패`가 있는지 확인. WMS가 꺼져 있으면 콜백을 못 받아요 |
| 완료 콜백이 500 | WMS 콘솔의 빨간 오류를 캡처해서 보내주세요 |
| 콜백이 404 `ORDER_NOT_FOUND` | 작업번호가 틀렸어요. 번호는 실행한 날의 날짜로 만들어지니 GET /api/transport-orders에서 실제 번호를 확인 |
| 작업번호 날짜가 하루 다름 | 정상일 수 있어요. 법인의 현지 날짜를 쓰기 때문이에요 (KR-ASAN은 한국 날짜) |
