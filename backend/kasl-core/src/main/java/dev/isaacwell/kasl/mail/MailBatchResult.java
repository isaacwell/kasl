package dev.isaacwell.kasl.mail;

/**
 * 한 번에 여러 사람에게 보낸 메일의 결과({@link MailOutbox#batchResult}). 누구인지는 들어 있지 않다.
 *
 * @param pending
 *            아직 전송되지 않아 순서를 기다리거나 다시 시도하는 수(길어도 {@link MailOutbox#BATCH_RETRY_LIMIT})
 * @param sent
 *            메일 서버가 받은 수
 * @param failed
 *            끝내 전송하지 못한 수
 */
public record MailBatchResult(int pending, int sent, int failed) {
}
