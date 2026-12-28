package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Optional;

/**
 * 보류 대상 본인에게 보내는 통지의 받는 사람을 찾는 쪽. 보류의 대상 종류를 가진 기능이 빈으로 등록한다(회원 모듈: {@code member}. 회원의 이메일이나, 보류를 건 뒤 탈퇴한 회원은 보류 시점
 * 사본의 이메일). 등록하지 않은 종류의 보류는 화면에서 통지를 보낼 수 없다.
 */
@ModuleApi
public interface RetentionNoticeRecipient {

    /**
     * 맡는 대상 종류.
     */
    String type();

    /**
     * 그 대상의 받는 사람. 찾지 못하면 비어 있다.
     */
    Optional<Recipient> recipient(long targetId);

    /**
     * 받는 사람.
     *
     * @param email
     *            이메일 주소
     * @param locale
     *            메일의 언어(BCP 47). 모르면 빈 글자(사이트의 기본 언어)
     */
    record Recipient(String email, String locale) {
    }
}
