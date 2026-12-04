package com.jiwon.wms.master;

import com.jiwon.wms.common.WmsException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 요청에 들어온 법인·품목·로케이션이 실제로 있는지 검사하고, 없으면 404로 거부한다. (요구사항 F-03)
 *
 * 왜 DB 외래키만 믿지 않나: 외래키 위반도 막아주긴 하지만 "FK_STOCK_LOCATION 위반" 같은 오류는
 * 현업 담당자가 이해할 수 없다. 미리 검사해서 "없는 로케이션입니다: KR-ASAN / Z-99"처럼 알려준다.
 */
@Component
public class MasterDataValidator {

    private final MasterDataRepository repository;

    public MasterDataValidator(MasterDataRepository repository) {
        this.repository = repository;
    }

    public void requirePlant(String plantCode) {
        if (!repository.plantExists(plantCode)) {
            throw new WmsException(HttpStatus.NOT_FOUND, "PLANT_NOT_FOUND", "없는 법인입니다: " + plantCode);
        }
    }

    public void requireItem(String itemCode) {
        if (!repository.itemExists(itemCode)) {
            throw new WmsException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "없는 품목입니다: " + itemCode);
        }
    }

    /** 로케이션이 있으면 종류(RACK/LINE/DOCK)를 돌려준다 */
    public String requireLocation(String plantCode, String locCode) {
        return repository.findActiveLocationType(plantCode, locCode)
                .orElseThrow(() -> new WmsException(HttpStatus.NOT_FOUND, "LOCATION_NOT_FOUND",
                        "없거나 사용 중지된 로케이션입니다: " + plantCode + " / " + locCode));
    }
}
