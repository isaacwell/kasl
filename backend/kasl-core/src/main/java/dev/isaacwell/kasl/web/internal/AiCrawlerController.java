package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.security.SuperAdminOnly;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 크롤러 설정의 상태와 [반영 완료].
 *
 * <p>
 * 값을 바꾸는 일은 사이트 설정 API({@code PUT /api/admin/settings/kasl.seo.ai-crawlers}, 재인증·사유 필요)가 한다. 여기는 "앞단 설정 반영 대기"를 보여 주고
 * 푸는 자리다. [반영 완료]는 보안 상태를 바꾸지 않고 알림을 닫을 뿐이라 재인증을 요구하지 않는다.
 */
@RestController
public class AiCrawlerController {

    /** 상태를 받는 주소. */
    public static final String STATUS_PATH = "/api/admin/settings/ai-crawlers/status";

    /** [반영 완료]의 주소. */
    public static final String CONFIRM_PATH = "/api/admin/settings/ai-crawlers/confirm";

    private final AiCrawlerSync sync;

    /**
     * @param sync
     *            AI 크롤러 설정과 앞단 반영 대기
     */
    public AiCrawlerController(AiCrawlerSync sync) {
        this.sync = sync;
    }

    /** 지금 적용되는 값, 앞단 맞추기를 켰는지와 반영 대기 여부. */
    @GetMapping(STATUS_PATH)
    @SuperAdminOnly
    AiCrawlerStatus status() {
        return sync.status();
    }

    /** [반영 완료]: 대기를 풀고 감사 로그에 남긴다. 기다리는 것이 없으면 그대로 답한다. */
    @PostMapping(CONFIRM_PATH)
    @SuperAdminOnly
    AiCrawlerStatus confirm() {
        return sync.confirm();
    }
}
