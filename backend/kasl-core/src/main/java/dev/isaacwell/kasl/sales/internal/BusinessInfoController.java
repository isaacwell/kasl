package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사업자 정보의 관리 API. 최고관리자 전용이다: 모든 공개 페이지에 보이는 법적 표시라 처리방침에 적는 값과 같은 권한에 둔다. 판매하는 사이트에만 등록한다.
 */
@RestController
@SuperAdminOnly
public class BusinessInfoController {

    /** 관리 API의 주소. */
    public static final String PATH = "/api/admin/business-info";

    private final BusinessInfo info;

    /**
     * @param info
     *            사업자 정보
     */
    public BusinessInfoController(BusinessInfo info) {
        this.info = info;
    }

    /** 지금 값. */
    @GetMapping(PATH)
    BusinessInfoView businessInfo() {
        return info.view();
    }

    /** 값을 저장한다. 공개 화면에 바로 보인다. 화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 409다. */
    @PutMapping(PATH)
    BusinessInfoView saveBusinessInfo(@Valid @RequestBody BusinessInfoUpdateRequest request) {
        return info.update(request);
    }
}
