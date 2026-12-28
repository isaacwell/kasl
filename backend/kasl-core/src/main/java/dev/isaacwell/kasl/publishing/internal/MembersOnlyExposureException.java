package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 공개 노출 범위에서 회원만 보는 글의 테이블을 읽으려 했다 ({@link MembersOnlyTables}). 방문자에게는 없는 글과 같은 404로 답한다(글이 있는지 드러내지 않는다). 고치는 법은 막을 때
 * ERROR 로그에 남긴다.
 */
public final class MembersOnlyExposureException extends NotFoundException {

    private static final long serialVersionUID = 1L;

    private final String type;

    /**
     * @param type
     *            막은 콘텐츠 종류
     */
    public MembersOnlyExposureException(String type) {
        this.type = type;
    }

    /** 막은 콘텐츠 종류. */
    public String type() {
        return type;
    }

    /**
     * 예외나 그 원인 사슬에 이 예외가 있으면 돌려준다(JPA가 감싸 던진 경우).
     */
    public static Optional<MembersOnlyExposureException> find(Throwable thrown) {
        @Nullable
        Throwable current = thrown;
        while (current != null) {
            if (current instanceof MembersOnlyExposureException found) {
                return Optional.of(found);
            }
            current = current.getCause();
        }
        return Optional.empty();
    }
}
