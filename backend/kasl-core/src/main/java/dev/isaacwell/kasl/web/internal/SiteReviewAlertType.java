package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;

/**
 * 사이트 설정에서 나오는 점검 알림의 종류.
 */
public enum SiteReviewAlertType implements ReviewAlertType {

    /** AI 크롤러 설정을 바꿨는데 앞단(CDN·WAF)에 반영했다는 확인이 아직 없다. */
    AI_CRAWLERS_EDGE_PENDING("ai-crawlers-edge-pending", "site-settings");

    private final String code;

    private final String link;

    SiteReviewAlertType(String code, String link) {
        this.code = code;
        this.link = link;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.review.alert." + code;
    }

    @Override
    public String link() {
        return link;
    }
}
