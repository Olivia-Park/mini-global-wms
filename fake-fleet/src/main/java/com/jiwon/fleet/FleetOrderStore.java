package com.jiwon.fleet;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 작업 보관소. 여러 요청(WMS의 지시, 로봇 시뮬레이터)이 동시에 접근하므로
 * 동시 접근에 안전한 ConcurrentHashMap을 쓴다.
 */
@Component
public class FleetOrderStore {

    private final ConcurrentHashMap<String, FleetOrder> orders = new ConcurrentHashMap<>();

    /** 처음 보는 작업번호면 저장하고 null, 이미 있으면 기존 작업을 돌려준다 (중복 지시 판별용) */
    public FleetOrder putIfAbsent(FleetOrder order) {
        return orders.putIfAbsent(order.orderNo(), order);
    }

    public Optional<FleetOrder> find(String orderNo) {
        return Optional.ofNullable(orders.get(orderNo));
    }

    public FleetOrder updateStatus(String orderNo, String status, String robotId) {
        return orders.computeIfPresent(orderNo, (no, old) -> old.withStatus(status, robotId));
    }

    public Collection<FleetOrder> all() {
        return orders.values();
    }
}
