package dev.isaacwell.kasl.outbound.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;
import org.jspecify.annotations.Nullable;

/**
 * 바깥 연결의 점검 알림 종류.
 */
public enum OutboundReviewAlertType implements ReviewAlertType {

    /** 앱 시작 때 이어 본 바깥 목적지 가운데 닿지 않은 것이 있다. 할 일은 서버에 있어 갈 화면이 없다. */
    UNREACHABLE("outbound-unreachable");

    private final String code;

    OutboundReviewAlertType(String code) {
        this.code = code;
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
        return null;
    }
}
