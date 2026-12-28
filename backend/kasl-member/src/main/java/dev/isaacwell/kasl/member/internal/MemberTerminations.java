package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 사이트가 이용계약을 해지하는(강제 탈퇴) 절차: 먼저 정지해 사유를 알리고 회원의 의견을 받는 기간이 지난 뒤에 한다. 그 전에 하려면 기다리지 않는 사유를 남긴다. 회원 본인의 탈퇴, 만 14세 미만 확인의
 * 기한 파기, 자동 파기, 복원 뒤 다시 적용은 해지가 아니라 이 검사를 거치지 않는다.
 */
public final class MemberTerminations {

    /** 정지하고 사유를 알린 뒤 의견을 받는 기간. 법정 값이 아니다. 민법 제544조의 "상당한 기간"을 약관 초안이 30일로 적은 것이다. */
    public static final Duration OPINION_PERIOD = Duration.ofDays(30);

    private MemberTerminations() {
    }

    /**
     * 정지한 뒤 지난 날수.
     *
     * @return 정지 중이 아니면 {@code null}
     */
    static @Nullable Long suspendedDays(MemberRow member, Instant now) {
        Instant suspendedAt = member.suspendedAt();
        return suspendedAt == null
                ? null
                : Duration.between(suspendedAt, now)
                        .toDays();
    }

    /**
     * 의견을 받는 기간이 지났는지. 정지 중이 아니면 거짓이다.
     */
    static boolean opinionPeriodPassed(MemberRow member, Instant now) {
        Instant suspendedAt = member.suspendedAt();
        return suspendedAt != null && !now.isBefore(suspendedAt.plus(OPINION_PERIOD));
    }

    /**
     * 기간이 지나기 전이면 기다리지 않는 사유가 있는지, 지났으면 사유가 없는지 본다.
     *
     * @throws InvalidInputException
     *             사유가 있어야 하는데 없거나, 기간이 지나 필요하지 않은데 왔을 때
     */
    static void requireEarlyReason(MemberRow member, @Nullable String earlyReason, Instant now) {
        boolean passed = opinionPeriodPassed(member, now);
        if (!passed && earlyReason == null) {
            throw InvalidInputException.of("earlyReason", "kasl.member.error.early-termination-reason");
        }
        if (passed && earlyReason != null) {
            // 화면이 기간을 잘못 알고 있다. 적은 사유를 말없이 버리지 않는다
            throw InvalidInputException.of("earlyReason", "kasl.member.error.early-termination-reason-unneeded",
                    OPINION_PERIOD.toDays());
        }
    }
}
