package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;

/**
 * AI 모듈이 내놓는 점검 알림.
 */
public enum AiReviewAlertType implements ReviewAlertType {

    /** 끄기 스위치로 AI를 멈춰 둔 상태다. 사유는 {@code on}. */
    PAUSED("ai-paused", "site-settings"),

    /**
     * 그 키가 공급자의 사용 한도에 닿아 그 키를 쓰는 쪽의 AI가 멈췄다(최근 하루 안의 마지막 결과가 한도 거절). 사유는 {@code admin}(관리자 기능)이나 {@code visitor}(방문자
     * AI). 공급자의 콘솔에서 한도를 올리거나 다음 기간을 기다린다.
     */
    QUOTA("ai-quota", "ai-usage"),

    /**
     * 오늘(한국 시간) 방문자 AI가 사이트 전체 하루 질문 수에 닿아 더 받지 않는다. 사유는 {@code reached}. 날이 바뀌면 사라진다. 한도는 사이트 설정에서 바꾼다.
     */
    VISITOR_SITE_LIMIT("ai-visitor-site-limit", "site-settings");

    private final String code;

    private final String link;

    AiReviewAlertType(String code, String link) {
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
