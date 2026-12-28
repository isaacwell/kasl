package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.internal.Reports.AuthorMail;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 신고 조치의 다시 적용 처리기. 기능은 처리기를 따로 등록하지 않고 {@code ReportTarget}의 {@code blockForReplay}·{@code removeForReplay}만 맞춘다.
 */
public final class ReportReplayHandlers {

    private ReportReplayHandlers() {
    }

    /**
     * 신고 조치로 막은 글({@code report.block})의 처리기.
     */
    public static ReplayHandler block(Reports reports) {
        return handler(Reports.REPLAY_BLOCK, record -> {
            Long id = targetId(record);
            if (id == null) {
                return ReplayResult.skipped("글의 id가 숫자가 아닙니다");
            }
            Instant until;
            try {
                until = record.payload()
                        .get("until") instanceof String text ? Instant.parse(text) : null;
            } catch (DateTimeParseException e) {
                until = null;
            }
            String reason = record.payload()
                    .get("reason") instanceof String text ? text : null;
            return reports.blockForReplay(record.target()
                    .type(), id, reason, until, authorNotice(record))
                            ? ReplayResult.applied()
                            : ReplayResult.skipped("등록되지 않은 종류이거나 없는 글, 이미 막힌 글");
        });
    }

    /**
     * 신고 조치로 지운 글({@code report.remove})의 처리기.
     */
    public static ReplayHandler remove(Reports reports) {
        return handler(Reports.REPLAY_REMOVE, record -> {
            Long id = targetId(record);
            if (id == null) {
                return ReplayResult.skipped("글의 id가 숫자가 아닙니다");
            }
            String reason = record.payload()
                    .get("reason") instanceof String text ? text : null;
            return reports.removeForReplay(record.target()
                    .type(), id, reason) ? ReplayResult.applied() : ReplayResult.skipped("등록되지 않은 종류이거나 없는 글, 이미 지운 글");
        });
    }

    /**
     * 마무리: 이의신청을 기다리는 선관위 "삭제" 요청의 글을 백업에 든 옛 기한으로 지우지 않게 한다({@link LegalRequests#renewObjectionAfterRestore}).
     */
    public static ReplayFinisher objectionDeadlines(LegalRequests legalRequests) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "legal-request-objection-deadlines";
            }

            @Override
            public void finish(ReplayReport report) {
                legalRequests.renewObjectionAfterRestore();
            }
        };
    }

    /**
     * 마무리: 재개예정일을 기다리는 저작권 게시중단을 표시해, 사라진 소송 제기 통보를 관리자가 확인하게 한다({@link LegalRequests#markResumesAfterRestore}).
     */
    public static ReplayFinisher copyrightResumes(LegalRequests legalRequests) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "legal-request-copyright-resumes";
            }

            @Override
            public void finish(ReplayReport report) {
                legalRequests.markResumesAfterRestore();
            }
        };
    }

    private static @Nullable AuthorMail authorNotice(ReplayRecord record) {
        Object stored = record.payload()
                .get("authorNotice");
        for (AuthorMail notice : AuthorMail.values()) {
            if (notice.name()
                    .equals(stored)) {
                return notice;
            }
        }
        return null;
    }

    private static @Nullable Long targetId(ReplayRecord record) {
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
