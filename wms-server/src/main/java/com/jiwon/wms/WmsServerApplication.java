package com.jiwon.wms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * WMS 서버 시작점.
 * 이 클래스를 실행하면 내장 웹서버(Tomcat)가 8080 포트로 뜬다.
 */
@SpringBootApplication
public class WmsServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(WmsServerApplication.class, args);
    }
}
