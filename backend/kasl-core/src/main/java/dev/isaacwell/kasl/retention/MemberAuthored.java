package dev.isaacwell.kasl.retention;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 회원 보류가 함께 뜰, 그 회원이 쓴 이 종류의 대상. {@link HoldSnapshotSource#memberAuthored()}가 꼭 정한다: 잊은 것과 "회원이 쓰는 종류가 아님"을 구별한다.
 *
 * <ul>
 * <li>{@link #by(AuthoredFinder)}: 회원이 쓰는 종류(댓글, 회원 글, 신고). 회원 보류를 등록하면 코어가 그 회원이 보류 기간에 쓴 것을 물어 하나씩 뜬다.
 * <li>{@link #none(String)}: 회원이 쓰지 않는 종류(관리자가 쓰는 글, 관리자의 기록). 이유를 적는다.
 * </ul>
 */
public sealed interface MemberAuthored permits MemberAuthored.By, MemberAuthored.None {

    /**
     * 회원이 쓰는 종류.
     *
     * @param finder
     *            회원과 기간으로 그 회원이 쓴 대상을 찾는 것
     */
    static MemberAuthored by(AuthoredFinder finder) {
        return new By(finder);
    }

    /**
     * 회원이 쓰지 않는 종류.
     *
     * @param reason
     *            회원이 쓰지 않는 까닭(빈 글 불가)
     */
    static MemberAuthored none(String reason) {
        return new None(reason);
    }

    /**
     * 그 회원이 쓴 대상을 찾는 것.
     */
    @FunctionalInterface
    interface AuthoredFinder {

        /**
         * 그 회원이 기간 안에 쓴 대상의 id. 지금 저장돼 있는 것만(이미 지운 것은 없다).
         *
         * @param memberId
         *            회원
         * @param from
         *            이 시각부터 쓴 것(포함). 없으면 처음부터
         * @param until
         *            이 시각 전에 쓴 것(제외). 보류 등록 시각을 넘지 않는다
         */
        List<Long> authoredBy(long memberId, @Nullable Instant from, Instant until);
    }

    /**
     * 회원이 쓰는 종류.
     *
     * @param finder
     *            찾는 것
     */
    record By(AuthoredFinder finder) implements MemberAuthored {
    }

    /**
     * 회원이 쓰지 않는 종류.
     *
     * @param reason
     *            까닭
     */
    record None(String reason) implements MemberAuthored {

        /**
         * 까닭이 있는지 본다.
         */
        public None {
            if (reason.isBlank()) {
                throw new IllegalArgumentException("회원이 작성하지 않는 종류로 선언한 이유를 작성하세요");
            }
        }
    }
}
