package com.jiwon.fleet;

import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 장애 모드 설정 (R-03). 실제 현장에서 일어나는 연동 장애를 일부러 일으켜서
 * WMS의 재시도·멱등성·대사가 제대로 동작하는지 확인하고 시연하기 위한 장치.
 *
 * 여러 스레드(지시 접수, 로봇 시뮬레이터)가 동시에 읽으므로 volatile로 둔다:
 * 한 스레드가 값을 바꾸면 다른 스레드가 바로 새 값을 보게 해 준다.
 */
@Component
public class ChaosSettings {

    /** 이송 지시를 500 오류로 거부할 확률(%) → WMS 재시도 확인 */
    private volatile int acceptFailRate = 0;
    /** 이송 지시 응답을 늦추는 시간(ms) → WMS 타임아웃 확인 (WMS 응답 대기 한도는 5초) */
    private volatile long acceptDelayMs = 0;
    /** 로봇이 이동 중 실패할 확률(%) → FAILED 처리와 예약 해제 확인 */
    private volatile int robotFailRate = 0;
    /** 같은 콜백을 두 번 보낼지 → WMS 중복 무시(멱등성) 확인 */
    private volatile boolean duplicateCallbacks = false;
    /** 완료 콜백을 보내지 않을지(유실) → WMS 대사 배치 확인 */
    private volatile boolean dropCompletedCallback = false;

    public boolean shouldFailAccept() {
        return roll(acceptFailRate);
    }

    public boolean shouldRobotFail() {
        return roll(robotFailRate);
    }

    private static boolean roll(int percent) {
        return percent > 0 && ThreadLocalRandom.current().nextInt(100) < percent;
    }

    /** 들어온 값만 바꾼다 (null이면 그대로) */
    public void apply(ChaosRequest req) {
        if (req.acceptFailRate() != null) acceptFailRate = clamp(req.acceptFailRate());
        if (req.acceptDelayMs() != null) acceptDelayMs = Math.max(0, Math.min(req.acceptDelayMs(), 30000));
        if (req.robotFailRate() != null) robotFailRate = clamp(req.robotFailRate());
        if (req.duplicateCallbacks() != null) duplicateCallbacks = req.duplicateCallbacks();
        if (req.dropCompletedCallback() != null) dropCompletedCallback = req.dropCompletedCallback();
    }

    public void reset() {
        acceptFailRate = 0;
        acceptDelayMs = 0;
        robotFailRate = 0;
        duplicateCallbacks = false;
        dropCompletedCallback = false;
    }

    public ChaosRequest snapshot() {
        return new ChaosRequest(acceptFailRate, acceptDelayMs, robotFailRate, duplicateCallbacks, dropCompletedCallback);
    }

    private static int clamp(int percent) {
        return Math.max(0, Math.min(percent, 100));
    }

    public long acceptDelayMs() {
        return acceptDelayMs;
    }

    public boolean duplicateCallbacks() {
        return duplicateCallbacks;
    }

    public boolean dropCompletedCallback() {
        return dropCompletedCallback;
    }

    /** 장애 모드 설정 요청·응답 형식. 모든 칸이 선택 사항 */
    public record ChaosRequest(Integer acceptFailRate, Long acceptDelayMs, Integer robotFailRate,
                               Boolean duplicateCallbacks, Boolean dropCompletedCallback) {
    }
}
