package dev.isaacwell.kasl.auth.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 등록한 패스키 하나("내 패스키" 화면).
 *
 * @param id
 *            패스키 id({@code admin_credential.id})
 * @param name
 *            붙인 이름(예: "내 휴대폰")
 * @param createdAt
 *            등록한 시각
 * @param lastUsedAt
 *            마지막으로 쓴 시각
 * @param suspended
 *            일시 중지했는지
 * @param synced
 *            여러 기기에 동기화될 수 있는 패스키인지(iCloud, Google 등). 아니면 기기 고정 키다
 * @param current
 *            지금 세션을 만든 패스키인지
 */
public record AdminPasskey(long id, String name, @Nullable Instant createdAt, @Nullable Instant lastUsedAt,
        boolean suspended, boolean synced, boolean current) {
}
