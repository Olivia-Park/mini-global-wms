package com.jiwon.wms.plant;

/**
 * 법인·공장 (PLANT 테이블 한 줄).
 * timeZone은 화면에서 현지 시간을 보여줄 때 쓴다. (요구사항 N-07)
 */
public record Plant(String plantCode, String plantName, String timeZone) {
}
