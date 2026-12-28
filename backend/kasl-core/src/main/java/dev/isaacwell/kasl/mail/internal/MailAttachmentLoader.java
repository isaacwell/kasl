package dev.isaacwell.kasl.mail.internal;

import dev.isaacwell.kasl.mail.MailAttachment;
import java.io.UncheckedIOException;
import java.util.Optional;

/**
 * 발송 대기에 번호로 둔 첨부를 보낼 때 푸는 수단. 기본 구현은 암호화 보관({@code FileVault})이다.
 */
@FunctionalInterface
public interface MailAttachmentLoader {

    /**
     * 보관 번호의 파일을 풀어 붙일 파일로 만든다. 풀 때마다 감사 로그에 남긴다.
     *
     * @param vaultId
     *            암호화 보관의 번호
     * @param mailKind
     *            메일 종류(감사 로그에 적는다)
     * @return 붙일 파일. 없거나 파기했으면 빈 값(메일을 실패로 끝낸다)
     * @throws UncheckedIOException
     *             파기하지 않은 파일을 지금 읽지 못했을 때(디스크 오류 등). 메일을 나중에 다시 시도한다
     */
    Optional<MailAttachment> load(long vaultId, String mailKind);
}
