package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;

/** 판매하는 사이트의 점검 알림. */
public enum SalesReviewAlertType implements ReviewAlertType {

    /** 방문자에게 표시할 사업자 정보가 비었거나({@code missing}) 통신판매업 신고를 아직 하지 않았다({@code not-reported}). */
    BUSINESS_INFO_MISSING("business-info-missing", "business-info");

    private final String code;

    private final String link;

    SalesReviewAlertType(String code, String link) {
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
