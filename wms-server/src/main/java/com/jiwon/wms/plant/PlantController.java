package com.jiwon.wms.plant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * A-01 법인 목록 API. 관리자 화면 상단의 법인 선택 목록에 쓰인다. (요구사항 F-01, F-14)
 */
@RestController
@RequestMapping("/api/plants")
public class PlantController {

    private final PlantRepository plantRepository;

    public PlantController(PlantRepository plantRepository) {
        this.plantRepository = plantRepository;
    }

    @GetMapping
    public List<Plant> list() {
        return plantRepository.findAll();
    }
}
