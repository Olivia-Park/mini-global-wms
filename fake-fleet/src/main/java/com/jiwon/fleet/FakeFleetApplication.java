package com.jiwon.fleet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 가짜 플릿 매니저 시작점 (9090 포트).
 * 실제 공장에서는 로봇 회사가 제공하는 관제 소프트웨어가 이 자리에 있다.
 * WMS와 별도 서버로 띄워서, 두 시스템이 네트워크로 대화하는 실제 구조를 재현한다.
 */
@SpringBootApplication
public class FakeFleetApplication {

    public static void main(String[] args) {
        SpringApplication.run(FakeFleetApplication.class, args);
    }
}
