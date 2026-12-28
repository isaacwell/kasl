package dev.isaacwell.kasl.mail;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Set;

/**
 * 묶음의 메일을 끝내 전송하지 못한 주소({@link MailOutbox#batchFailures}).
 *
 * @param forgotten
 *            발송 대기의 행을 지워 누구에게 전송하지 못했는지 이제 알 수 없는지
 * @param failed
 *            끝내 전송하지 못한 주소
 * @param unknown
 *            이 묶음에서 찾지 못한 주소. 메일을 넣은 뒤에 바뀐 주소다
 * @param unmatched
 *            끝내 전송하지 못했지만 물은 주소 가운데 맞는 것이 없는 메일의 수
 */
@ModuleApi
public record MailBatchFailures(boolean forgotten, Set<String> failed, Set<String> unknown, int unmatched) {

    /**
     * 주소를 고칠 수 없게 복사한다.
     */
    public MailBatchFailures {
        failed = Set.copyOf(failed);
        unknown = Set.copyOf(unknown);
    }

    /** 기록에 주소가 남지 않게 한다. */
    @Override
    public String toString() {
        return "MailBatchFailures[failed=" + failed.size() + ", unknown=" + unknown.size() + ", unmatched=" + unmatched
                + "]";
    }
}
