package dev.isaacwell.kasl.web;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 옛 주소 리다이렉트 규칙 하나.
 *
 * @param id
 *            규칙의 id
 * @param oldPath
 *            옛 경로(언어 접두어와 쿼리 없이, 퍼센트 인코딩을 푼 글자)
 * @param newPath
 *            새 경로(사이트 안의 경로)
 * @param prefix
 *            접두 규칙인지. 참이면 옛 경로 아래의 모든 주소를 새 경로 아래의 같은 뒷부분으로 보낸다
 * @param source
 *            누가 넣었는지: {@code admin}(관리자 화면)이나 자동으로 넣은 기능의 이름({@code board} 등)
 * @param note
 *            메모. 없으면 {@code null}
 * @param createdBy
 *            넣은 관리자 계정의 id. 서버 명령이나 예약 작업이 넣었으면 {@code null}
 * @param createdAt
 *            넣은 시각
 */
public record RedirectRule(long id, String oldPath, String newPath, boolean prefix, String source,
        @Nullable String note, @Nullable Long createdBy, Instant createdAt) {
}
