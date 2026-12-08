package com.jiwon.wms.master;

import com.jiwon.wms.master.MasterDataRepository.Item;
import com.jiwon.wms.master.MasterDataRepository.Location;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 기준정보 조회 API. 관리자 화면에서 품목·로케이션을 직접 타이핑하지 않고 목록에서 고르게 한다.
 * (오타로 인한 404를 화면 단계에서 미리 막는 효과)
 */
@Tag(name = "기준정보")
@RestController
public class MasterDataController {

    private final MasterDataRepository repository;
    private final MasterDataValidator validator;

    public MasterDataController(MasterDataRepository repository, MasterDataValidator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    @Operation(summary = "품목 목록")
    @GetMapping("/api/items")
    public List<Item> items() {
        return repository.findItems();
    }

    @Operation(summary = "로케이션 목록", description = "법인 필수. 사용 중인 로케이션만")
    @GetMapping("/api/locations")
    public List<Location> locations(@RequestParam("plant") String plant) {
        validator.requirePlant(plant);
        return repository.findActiveLocations(plant);
    }
}
