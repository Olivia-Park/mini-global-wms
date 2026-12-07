package com.jiwon.wms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * WMS 서버 시작점.
 * 이 클래스를 실행하면 내장 웹서버(Tomcat)가 8080 포트로 뜬다.
 * @EnableScheduling: 재시도 스케줄러·대사 배치처럼 "정해진 간격으로 저절로 도는 작업"(@Scheduled)을 켠다.
 */
@SpringBootApplication
@EnableScheduling
public class WmsServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(WmsServerApplication.class, args);
    }
}
