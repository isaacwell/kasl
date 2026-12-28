package dev.isaacwell.kasl.legal.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;
import org.jspecify.annotations.Nullable;

/**
 * 기관의 법적 성격이 내는 점검 알림.
 */
public enum LegalReviewAlertType implements ReviewAlertType {

    /**
     * 기관의 종류가 영리인데 질문 6이 "정보통신서비스 제공자 아님"이다. 정보통신망법 제2조 ① 3호와 어긋날 수 있어 설정이 바뀔 때까지 늘 뜬다(막지 않는다).
     */
    COMMERCIAL_CISO_NOT_PROVIDER("commercial-ciso-not-provider", "legal-profile");

    private final String code;

    private final String link;

    LegalReviewAlertType(String code, String link) {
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
    public @Nullable String link() {
        return link;
    }
}
