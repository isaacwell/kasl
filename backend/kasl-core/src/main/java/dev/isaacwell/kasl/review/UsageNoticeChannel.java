package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이 사이트가 직접 보내는 개인정보 이용·제공 내역 통지의 경로 (개인정보 보호법 제20조의2). 선택 모듈이 빈으로 등록한다(회원 모듈의 {@code member-mail}). 통지 화면이 등록된 경로마다
 * 보내기 화면으로 가는 링크를 보인다. 경로는 메일을 발송 대기에 넣기 전에 {@link UsageNotices#recordSent}로 통지 기록을 남긴다(같은 통지가 두 번 나가는 것을 거기서 막는다).
 */
@ModuleApi
public interface UsageNoticeChannel {

    /**
     * 경로 이름(예: {@code member-mail}). 통지 기록의 {@code channel}에 남는다.
     */
    String key();

    /**
     * 화면에 보일 이름의 메시지 키.
     */
    String labelKey();

    /**
     * 관리자 화면의 보내기 화면 주소 끝. 화면은 {@code /privacy/usage-notices/<path>}다.
     */
    String path();
}
