package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.core.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 그 기능에 꼭 필요한 동의 항목에 지금 버전으로 동의하지 않았다(403, {@code code}는 {@value #CODE}). 응답의 {@code item}에 항목의 이름이 실린다. 화면은 내 정보의 동의
 * 화면으로 안내한다. 로그인이나 다른 기능은 막지 않는다(개인정보 보호법 제22조 ⑤).
 */
public final class MemberConsentRequiredException extends ApiException {

    /** 응답의 {@code code}. */
    public static final String CODE = "consent-required";

    private static final long serialVersionUID = 1L;

    private final String item;

    /**
     * @param item
     *            동의가 필요한 항목의 이름
     */
    public MemberConsentRequiredException(String item) {
        super(HttpStatus.FORBIDDEN, CODE, "kasl.member.error.consent-required");
        this.item = item;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("item", item);
    }
}
