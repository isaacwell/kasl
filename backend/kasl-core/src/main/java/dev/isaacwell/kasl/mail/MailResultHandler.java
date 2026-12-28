package dev.isaacwell.kasl.mail;

/**
 * 링크가 든 메일의 발송 결과를 받는 곳 ({@link MailOutbox#sendLink}). 실패하면 부른 쪽이 토큰을 버린다.
 *
 * <p>
 * 요청 처리가 끝난 뒤 다른 스레드에서 불린다. 트랜잭션도 요청 정보도 없으므로 필요한 값은 미리 담아 둔다.
 */
@FunctionalInterface
public interface MailResultHandler {

    /**
     * 발송이 끝났다.
     *
     * @param sent
     *            보냈으면 참, 다시 시도하고도 못 보냈으면 거짓
     */
    void handle(boolean sent);
}
