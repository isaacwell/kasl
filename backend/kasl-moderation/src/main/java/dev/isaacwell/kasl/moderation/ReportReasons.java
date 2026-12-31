package dev.isaacwell.kasl.moderation;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 신고 대상의 종류가 받는 신고 사유. {@link ReportTarget#reasons()}가 돌려준다. 방문자·회원의 신고 접수와 신고 화면의 선택 목록에 적용하고, 관리자가 대신 등록하는 요청과 직접
 * 조치에는 적용하지 않는다.
 *
 * <p>
 * 불법촬영물등({@link ReportReason#ILLEGAL_FILMING})과 권리침해({@link ReportReason#RIGHTS_INFRINGEMENT})는 제외할 수 없다: 두 사유는 법이 신고와
 * 삭제요청을 정한 것이라(전기통신사업법 제22조의5 ①, 정보통신망법 제44조의2 ①) 제외하면 피해자가 신고할 곳이 없어진다. 불법촬영물등 신고 한 건으로 서비스 단위가 중단되는 종류는
 * {@link IllegalFilmingIntake#alertOnReceipt}를 사용한다.
 */
public final class ReportReasons {

    private static final Set<ReportReason> REQUIRED = Set.of(ReportReason.ILLEGAL_FILMING,
            ReportReason.RIGHTS_INFRINGEMENT);

    private static final ReportReasons ALL = new ReportReasons(List.of(ReportReason.values()), null);

    private final List<ReportReason> accepted;

    private final @Nullable String exceptReason;

    private ReportReasons(List<ReportReason> accepted, @Nullable String exceptReason) {
        this.accepted = accepted;
        this.exceptReason = exceptReason;
    }

    /**
     * 모든 사유를 받는다.
     */
    public static ReportReasons all() {
        return ALL;
    }

    /**
     * 일부 사유를 받지 않는다. 신고 화면에는 제외한 사유 대신 어디로 알려야 하는지 안내해야 한다(신고 화면의 {@code otherReasonGuide}).
     *
     * @param why
     *            제외하는 이유와 그 문제를 대신 받는 경로(코드를 읽는 사람용, 화면에 나가지 않는다). 예: "사이트 전체에 관한 문제는 문의로 받는다"
     * @param excluded
     *            받지 않을 사유
     * @throws IllegalArgumentException
     *             이유가 비었거나, 제외할 사유가 없거나, 제외할 수 없는 사유가 있을 때. 신고 대상을 확인하는 시작 단계에서 드러난다
     */
    public static ReportReasons except(String why, ReportReason... excluded) {
        if (why.isBlank()) {
            throw new IllegalArgumentException("신고 사유를 제외하는 이유와 대신 받는 경로를 적어야 합니다");
        }
        Set<ReportReason> removed = Set.copyOf(Arrays.asList(excluded));
        if (removed.isEmpty()) {
            throw new IllegalArgumentException("제외할 신고 사유가 없습니다. 모든 사유를 받으면 ReportReasons.all()을 사용하세요");
        }
        for (ReportReason reason : REQUIRED) {
            if (removed.contains(reason)) {
                throw new IllegalArgumentException("신고 사유 " + reason
                        + "은(는) 제외할 수 없습니다. 법이 신고와 삭제요청을 정한 사유입니다(전기통신사업법 제22조의5, 정보통신망법 제44조의2)");
            }
        }
        return new ReportReasons(Arrays.stream(ReportReason.values())
                .filter(reason -> !removed.contains(reason))
                .toList(), why);
    }

    /**
     * 받는 사유(화면에 표시하는 순서).
     */
    public List<ReportReason> accepted() {
        return accepted;
    }

    /**
     * 이 사유의 신고를 받는지.
     */
    public boolean accepts(ReportReason reason) {
        return accepted.contains(reason);
    }

    /**
     * 일부 사유를 제외한 이유. 모두 받으면 {@code null}이다.
     */
    public @Nullable String exceptReason() {
        return exceptReason;
    }
}
