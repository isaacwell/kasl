package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 회원 모듈의 다시 적용 처리기: 복원한 DB에 백업 뒤의 파기(탈퇴), 정지, "만 14세 미만 확인됨" 표시와 되돌리기, 동의 철회, 이용약관 재동의의 취소, 로그인 수단의 닫는 변경, 이용·제공 내역 통지의
 * 거부와 그 철회를 다시 적용한다. 여러 번 실행해도 결과가 같다.
 */
public final class MemberReplayHandlers {

    private MemberReplayHandlers() {
    }

    /**
     * 회원 파기({@code member.destroy})의 처리기.
     */
    public static ReplayHandler destroy(MemberAdminService admin) {
        return handler(MemberWithdrawals.REPLAY_DESTROY, record -> {
            Long id = memberId(record);
            if (id == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아닙니다");
            }
            MemberContentChoice choice = MemberContentChoice.DELETE.name()
                    .equals(record.payload()
                            .get("choice")) ? MemberContentChoice.DELETE : MemberContentChoice.KEEP;
            return admin.destroyForReplay(id, choice, record.at())
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("이미 없는 회원이거나 이 기록 뒤에 가입한 회원입니다");
        });
    }

    /**
     * 회원 정지({@code member.suspend})의 처리기. 끝 시각이 있는 기록은 기간을 정한 정지다: 예약까지 되살려 끝 시각에 풀리게 하고, 이미 끝난 기간이면 정지하지 않는다. 끝 시각을 읽을
     * 수 없으면 기간 없이 정지한다("더 닫힌 쪽").
     */
    public static ReplayHandler suspend(MemberAdminService admin, MemberScheduledSuspensions suspensions) {
        return handler(MemberAdminService.REPLAY_SUSPEND, record -> {
            Long id = memberId(record);
            if (id == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아닙니다");
            }
            if (record.payload()
                    .containsKey("endsAt")) {
                Instant startsAt = instant(record, "startsAt");
                Instant endsAt = instant(record, "endsAt");
                if (startsAt == null || endsAt == null || !endsAt.isAfter(startsAt) || !(record.payload()
                        .get("source") instanceof String source) || !(record.payload()
                                .get("requestId") instanceof Number requestId)) {
                    return admin.suspendForReplay(id)
                            ? ReplayResult.appliedClosed("정지 기간을 읽을 수 없어 기간 없이 정지함. 관리자가 확인해 해제")
                            : ReplayResult.skipped("없거나 활성 상태가 아닌 회원입니다");
                }
                return switch (suspensions.startForReplay(id, startsAt, endsAt, source, requestId.longValue())) {
                    case APPLIED -> ReplayResult.applied();
                    case OVER -> ReplayResult.skipped("정지 기간이 이미 끝났습니다");
                    case NOTHING -> ReplayResult.skipped("없는 회원이거나 이미 적용한 정지입니다");
                };
            }
            boolean suspended = admin.suspendForReplay(id);
            // 기간 없는 정지는 앞의 기간 정지를 이어받는다. 그 기간의 끝이 이 정지를 풀지 않게 한다
            boolean detached = suspensions.endStartedForReplay(id, record.at());
            return suspended || detached
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("없거나 활성 상태가 아닌 회원입니다");
        });
    }

    /**
     * 마무리: 보호자의 동의를 기다리는 "만 14세 미만 확인됨" 계정의 기한을 새로 잡는다. 표시가 백업에 들어 있어 다시 적용할 기록이 없는 계정도 백업 뒤에 동의했을 수 있으므로 함께 한다.
     */
    public static ReplayFinisher guardianDeadlines(MemberGuardians guardians) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "member-guardian-deadlines";
            }

            @Override
            public void finish(ReplayReport report) {
                guardians.renewRequiredAfterRestore();
            }
        };
    }

    /**
     * 마무리: 장기 미이용 회원과 승인을 기다리는 신청의 자동 파기를 백업에 든 옛 날짜로 하지 않게 한다
     * ({@link MemberRepository#renewPurgeDeadlinesAfterRestore}).
     */
    public static ReplayFinisher purgeDeadlines(MemberRepository members, Clock clock) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "member-purge-deadlines";
            }

            @Override
            public void finish(ReplayReport report) {
                members.renewPurgeDeadlinesAfterRestore(clock.instant());
            }
        };
    }

    /**
     * "만 14세 미만 확인됨" 표시({@code member.under-14.mark})의 처리기. 다시 표시한 계정의 기한은 {@link #guardianDeadlines}가 새로 잡는다. 기한을 읽을 수
     * 없으면 정지로 닫는다("더 닫힌 쪽").
     */
    public static ReplayHandler under14Mark(MemberAdminService admin) {
        return handler(MemberAdminService.REPLAY_UNDER_14_MARK, record -> {
            Long id = memberId(record);
            if (id == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아닙니다");
            }
            Instant deadline = instant(record, "deadline");
            if (deadline == null) {
                return admin.suspendForReplay(id)
                        ? ReplayResult.appliedClosed("기한을 읽을 수 없어 회원을 정지함. 관리자가 다시 표시")
                        : ReplayResult.skipped("없거나 활성 상태가 아닌 회원입니다");
            }
            return admin.markUnder14ForReplay(id, deadline)
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("없거나 활성 상태가 아니거나 아동 가입 회원입니다");
        });
    }

    /**
     * "만 14세 미만 확인됨" 되돌리기({@code member.under-14.revert})의 처리기.
     */
    public static ReplayHandler under14Revert(MemberAdminService admin) {
        return handler(MemberAdminService.REPLAY_UNDER_14_REVERT, record -> {
            Long id = memberId(record);
            if (id == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아닙니다");
            }
            return admin.revertUnder14ForReplay(id)
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("없거나 보호자 동의 필요 상태가 아닌 회원입니다");
        });
    }

    /**
     * 동의 철회({@code member.consent.withdraw})의 처리기.
     */
    public static ReplayHandler consentWithdraw(MemberAccounts accounts) {
        return handler(MemberAccounts.REPLAY_CONSENT_WITHDRAW, record -> {
            Long id = memberId(record);
            Object item = record.payload()
                    .get("item");
            if (id == null || !(item instanceof String key)) {
                return ReplayResult.skipped("회원의 id가 숫자가 아니거나 동의 항목의 이름이 없습니다");
            }
            return accounts.withdrawConsentForReplay(id, key)
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("철회할 동의가 없습니다");
        });
    }

    /**
     * 이용약관 재동의의 취소({@code member.terms.agree-cancel})의 처리기.
     */
    public static ReplayHandler termsCancel(MemberAdminService admin) {
        return handler(MemberAdminService.REPLAY_TERMS_CANCEL, record -> {
            Long id = memberId(record);
            if (id == null || !(record.payload()
                    .get("termsVersion") instanceof Number termsVersion)) {
                return ReplayResult.skipped("회원의 id가 숫자가 아니거나 취소한 약관 버전이 없습니다");
            }
            return admin.cancelTermsForReplay(id, termsVersion.intValue(), record.at())
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("없는 회원이거나 취소할 재동의가 남아 있지 않습니다");
        });
    }

    /**
     * 로그인 수단의 닫는 변경({@code member.credential.close})의 처리기.
     */
    public static ReplayHandler credentialClose(MemberAccounts accounts) {
        return handler(MemberAccounts.REPLAY_CREDENTIAL_CLOSE, record -> {
            Long id = memberId(record);
            if (id == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아닙니다");
            }
            return switch (accounts.closeCredentialForReplay(id, record.payload(), record.at())) {
                case APPLIED -> ReplayResult.applied();
                case SUSPENDED -> ReplayResult.appliedClosed("이메일 변경은 되돌릴 수 없어 회원을 정지함. 본인 확인 뒤 관리자가 해제");
                case NOTHING -> ReplayResult.skipped("없는 회원이거나 이미 닫힌 로그인 수단");
                case UNREADABLE -> ReplayResult.skipped("기록의 값을 읽을 수 없습니다");
            };
        });
    }

    /**
     * 이용·제공 내역 통지 거부({@code member.usage-notice.refuse})의 처리기. 복원 뒤 거부한 회원에게 통지가 다시 가지 않게 거부를 다시 적는다.
     *
     * @param notices
     *            통지 기능. 없으면(처리방침·메일 기능이 없는 사이트) 건너뛴다
     */
    public static ReplayHandler usageNoticeRefuse(Supplier<@Nullable MemberUsageNotices> notices) {
        return handler(MemberUsageNotices.REPLAY_REFUSE, record -> {
            Long id = memberId(record);
            MemberUsageNotices found = notices.get();
            if (id == null || found == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아니거나 통지 기능이 없습니다");
            }
            MemberUsageNoticeRefusalMethod method;
            LocalDate receivedOn;
            try {
                method = MemberUsageNoticeRefusalMethod.valueOf(String.valueOf(record.payload()
                        .get("method")));
                receivedOn = record.payload()
                        .get("receivedOn") instanceof String text ? LocalDate.parse(text) : null;
            } catch (IllegalArgumentException | DateTimeParseException e) {
                return ReplayResult.skipped("기록의 값을 읽을 수 없습니다");
            }
            return found.refuseForReplay(id, method, receivedOn, record.at())
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("없는 회원이거나 이미 거부한 상태입니다");
        });
    }

    /**
     * 이용·제공 내역 통지 거부의 철회({@code member.usage-notice.accept})의 처리기. 거부를 철회한 회원이 복원으로 다시 빠지지 않게 한다.
     *
     * @param notices
     *            통지 기능. 없으면 건너뛴다
     */
    public static ReplayHandler usageNoticeAccept(Supplier<@Nullable MemberUsageNotices> notices) {
        return handler(MemberUsageNotices.REPLAY_ACCEPT, record -> {
            Long id = memberId(record);
            MemberUsageNotices found = notices.get();
            if (id == null || found == null) {
                return ReplayResult.skipped("회원의 id가 숫자가 아니거나 통지 기능이 없습니다");
            }
            return found.acceptForReplay(id)
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("없는 회원이거나 거부하지 않은 상태입니다");
        });
    }

    private static @Nullable Instant instant(ReplayRecord record, String name) {
        try {
            return record.payload()
                    .get(name) instanceof String text ? Instant.parse(text) : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static @Nullable Long memberId(ReplayRecord record) {
        try {
            return Long.valueOf(record.target()
                    .id());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ReplayHandler handler(String kind, Function<ReplayRecord, ReplayResult> apply) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return kind;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                return apply.apply(record);
            }
        };
    }
}
