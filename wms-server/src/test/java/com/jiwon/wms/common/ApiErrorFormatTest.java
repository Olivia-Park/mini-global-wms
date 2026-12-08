package com.jiwon.wms.common;

import com.jiwon.wms.issue.IssueController;
import com.jiwon.wms.issue.IssueService;
import com.jiwon.wms.receipt.ReceiptController;
import com.jiwon.wms.receipt.ReceiptService;
import com.jiwon.wms.transport.TransportDispatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 오류 응답이 항상 같은 형식 {"code", "message"}로 나가는지 검사 (요구사항 N-09).
 * @WebMvcTest: DB 없이 웹 계층(컨트롤러 + 오류 처리기)만 띄워서 HTTP 요청을 흉내 낸다.
 */
@WebMvcTest(controllers = {ReceiptController.class, IssueController.class})
class ApiErrorFormatTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ReceiptService receiptService;
    @MockitoBean
    private IssueService issueService;
    @MockitoBean
    private TransportDispatcher dispatcher;

    @Test
    @DisplayName("수량 0 입고 → 400 INVALID_INPUT, 어떤 칸이 왜 틀렸는지 메시지에 포함")
    void invalidInput() throws Exception {
        mvc.perform(post("/api/receipts").contentType(MediaType.APPLICATION_JSON).content("""
                        {"plantCode":"KR-ASAN","itemCode":"WM-1001","lotNo":"L1","qty":0,"locCode":"A-01-01-01"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message", containsString("qty")));
    }

    @Test
    @DisplayName("JSON 형식이 깨지면 400 INVALID_JSON")
    void brokenJson() throws Exception {
        mvc.perform(post("/api/receipts").contentType(MediaType.APPLICATION_JSON).content("{\"qty\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));
    }

    @Test
    @DisplayName("업무 규칙 위반(재고 부족)은 서비스가 정한 상태코드·오류코드 그대로 409")
    void businessRuleViolation() throws Exception {
        when(issueService.createOrder(any())).thenThrow(
                new WmsException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "가용 재고 5개, 요청 10개"));

        mvc.perform(post("/api/issues").contentType(MediaType.APPLICATION_JSON).content("""
                        {"plantCode":"KR-ASAN","itemCode":"WM-1001","lotNo":"L1","qty":10,
                         "fromLoc":"A-01-01-01","toLoc":"LINE-1"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.message").value("가용 재고 5개, 요청 10개"));
    }
}
