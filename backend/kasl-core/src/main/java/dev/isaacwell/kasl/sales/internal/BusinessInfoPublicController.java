package dev.isaacwell.kasl.sales.internal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사업자 정보의 공개 API. 모든 공개 페이지의 첫 HTML에 같은 응답이 실려({@link BusinessInfoLayoutData}) 화면은 이 API를 따로 부르지 않는다. 판매하는 사이트에만 등록한다.
 */
@RestController
public class BusinessInfoPublicController {

    /** 공개 API의 주소. */
    public static final String PATH = "/api/public/business-info";

    private final BusinessInfo info;

    /**
     * @param info
     *            사업자 정보
     */
    public BusinessInfoPublicController(BusinessInfo info) {
        this.info = info;
    }

    /** 방문자에게 표시하는 사업자 정보. */
    @GetMapping(PATH)
    public PublicBusinessInfoView publicBusinessInfo() {
        return new PublicBusinessInfoView(info.notice()
                .orElse(null));
    }
}
