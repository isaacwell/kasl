package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.AuthorDisclosure;
import dev.isaacwell.kasl.moderation.MeasureGround;
import dev.isaacwell.kasl.moderation.ReportMeasureContext;
import dev.isaacwell.kasl.moderation.ReportReason;
import dev.isaacwell.kasl.moderation.internal.Reports.AuthorMail;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 신고 조치의 다시 적용 기록에 넣는 값. 신고한 사람, 글쓴이, 신고 내용, 처리 메모는 넣지 않는다.
 *
 * @param reason
 *            신고 사유. 처리하면서 불법촬영물등으로 표시한 신고면 불법촬영물등이다
 * @param until
 *            임시조치가 끝나는 시각. 임시조치가 아니면 {@code null}
 * @param authorNotice
 *            차단한 사실을 글쓴이에게 알렸는지. 삭제이거나 기록에 없으면 {@code null}
 * @param ground
 *            조치의 출처
 * @param automatic
 *            접수에 따라 자동으로 한 조치인지
 * @param disclosure
 *            게시자에게 알려도 되는 범위
 * @param legalBasis
 *            법적 요청의 근거. 없으면 {@code null}
 */
public record MeasureRecord(ReportReason reason, @Nullable Instant until, @Nullable AuthorMail authorNotice,
        MeasureGround ground, boolean automatic, AuthorDisclosure disclosure, @Nullable String legalBasis) {

    /**
     * 지금 한 조치의 기록.
     */
    static MeasureRecord of(ReportReason reason, ReportMeasureContext context, @Nullable AuthorMail authorNotice) {
        return new MeasureRecord(reason, context.until(), authorNotice, context.ground(), context.automatic(), context
                .disclosure(),
                context.legalBasis()
                        .orElse(null));
    }

    /**
     * 기록을 읽는다. 모르는 값은 없는 것으로 본다.
     *
     * <p>
     * 0.1.x의 기록에는 출처와 게시자에게 알려도 되는 범위가 없다. 불법촬영물등이 아닌 조치에서 게시자에게 알리지 않은 것({@code NOT_SENT})은 알리지 않기로 한 법적 요청뿐이었으므로 그
     * 기록은 법적 요청으로 읽고, 나머지는 신고에 따른 조치로 읽는다.
     */
    public static MeasureRecord read(Map<String, ? extends @Nullable Object> payload) {
        ReportReason reason = value(ReportReason.class, payload.get("reason"), ReportReason.OTHER);
        AuthorMail authorNotice = value(AuthorMail.class, payload.get("authorNotice"), null);
        boolean illegal = reason == ReportReason.ILLEGAL_FILMING;
        boolean notNotified = !illegal && authorNotice == AuthorMail.NOT_SENT;
        MeasureGround ground = value(MeasureGround.class, payload.get("ground"), notNotified
                ? MeasureGround.LEGAL_REQUEST
                : MeasureGround.REPORT);
        AuthorDisclosure known = notNotified ? AuthorDisclosure.NOT_NOTIFIED : AuthorDisclosure.DISCLOSED;
        AuthorDisclosure disclosure = value(AuthorDisclosure.class, payload.get("disclosure"), illegal
                ? AuthorDisclosure.HIDDEN_FACT_ONLY
                : known);
        return new MeasureRecord(reason, instant(payload.get("until")), authorNotice, ground, Boolean.TRUE.equals(
                payload.get("automatic")), disclosure,
                payload.get("legalBasis") instanceof String basis
                        ? basis
                        : null);
    }

    /** 기록에 저장할 값. */
    Map<String, @Nullable Object> toPayload() {
        Map<String, @Nullable Object> payload = new LinkedHashMap<>();
        payload.put("reason", reason.name());
        payload.put("until", until == null ? null : until.toString());
        if (authorNotice != null) {
            payload.put("authorNotice", authorNotice.name());
        }
        payload.put("ground", ground.name());
        payload.put("automatic", automatic);
        payload.put("disclosure", disclosure.name());
        if (legalBasis != null) {
            payload.put("legalBasis", legalBasis);
        }
        return payload;
    }

    /**
     * 다시 적용할 때 기능에 전달할 내용.
     *
     * @param pendingIllegalFilming
     *            복원한 DB에 그 글의 처리 중인 불법촬영물등 신고가 있는지
     */
    ReportMeasureContext replayContext(boolean pendingIllegalFilming) {
        return ReportMeasureContext.of(ground, reason, reason == ReportReason.ILLEGAL_FILMING, automatic,
                pendingIllegalFilming ? AuthorDisclosure.HIDDEN_FACT_ONLY : disclosure, until, true, legalBasis);
    }

    private static @Nullable Instant instant(@Nullable Object stored) {
        try {
            return stored instanceof String text ? Instant.parse(text) : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static <E extends Enum<E>, D extends @Nullable E> D value(Class<E> type, @Nullable Object stored,
            D missing) {
        for (E known : type.getEnumConstants()) {
            if (known.name()
                    .equals(stored)) {
                @SuppressWarnings("unchecked")
                D found = (D) known;
                return found;
            }
        }
        return missing;
    }
}
