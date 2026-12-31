package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.review.ReviewAlertType;
import org.jspecify.annotations.Nullable;

/**
 * 신고 기능의 점검 알림 종류.
 */
public enum ReportReviewAlertType implements ReviewAlertType {

    /** 처리를 기다리는 신고가 있다. */
    OPEN("report-open"),

    /** 바로 차단했거나 판단할 때까지 차단해 둔 신고(불법촬영물 등)가 관리자의 판단을 기다린다. */
    URGENT("report-urgent"),

    /** 불법촬영물 등 신고를 바로 막지 않았다: 비회원 신고의 자동 차단 상한을 넘었거나, 관리자가 이미 판단한 글이거나, 차단하지 않고 알리기로 한 종류다. 지체 없이 확인해야 한다. */
    AUTO_BLOCK_SKIPPED("report-auto-block-skipped"),

    /**
     * 불법촬영물 등 신고를 접수하면서 차단하지 않고 알리기로 한 종류가 있는데 운영 알림 메일을 받는 사람이 없다. 그동안은 접수하면서 바로 차단한다.
     */
    ALERT_RECIPIENT_UNSET("report-alert-recipient-unset"),

    /** 기능이 준 게시 위치의 전체 주소가 허용한 호스트의 주소가 아니라 위치 없이 접수한 신고가 있다. */
    LOCATION_REJECTED("report-location-rejected"),

    /** 조치에 대한 게시자의 의견이 회신을 기다린다. */
    OBJECTION_OPEN("report-objection-open"),

    /** 임시조치 기간이 끝났는데 삭제하거나 풀지 않았다. */
    MEASURE_EXPIRED("report-measure-expired"),

    /** 임시조치 기간이 3일 안에 끝난다. 끝나도 저절로 풀리지 않으므로 미리 정하게 한다. */
    MEASURE_EXPIRING("report-measure-expiring"),

    /** 정식 신고의 처리 결과를 알릴 기한(14일)이 3일 안이거나 지났다. */
    NOTICE_DUE("report-notice-due"),

    /** 삭제 요청을 받고 7일이 지나도록 처리하지 않아 내용을 보존 중인 신고가 있다. 처리가 끝나기 전에는 저절로 지워지지 않는다. */
    DELETE_HOLD_STALE("report-delete-hold-stale"),

    /** 판단을 기다린 지 오래된 신고가 있다: 불법촬영물 등은 24시간, 그 밖의 사유는 3일. */
    OVERDUE("report-overdue"),

    /** 기관 등의 요청에서 사이트가 지킬 기한(결과 통보, 정보 제출, 중단 통보, 계정 정지 통지)이 3일 안이거나 지났다. */
    LEGAL_REQUEST_DUE("legal-request-due", LegalRequests.LINK),

    /** 이의신청 기간이 오늘로 끝나 내일 지워질 선관위 "삭제" 요청이 있다. */
    ELECTION_DELETE_TOMORROW("legal-request-election-delete", LegalRequests.LINK),

    /** 백업에서 복원해 이의신청 기간을 새로 재는 선관위 "삭제" 요청이 있다. 사라진 이의신청을 다시 적게 한다. */
    ELECTION_RESTORED("legal-request-election-restored", LegalRequests.LINK),

    /** 이의신청 결과를 7일 넘게 기다리는 선관위 요청이 있다. */
    ELECTION_OBJECTION_WAITING("legal-request-objection-waiting", LegalRequests.LINK),

    /** 재개 요청을 받아 판단을 기다리는 저작권 게시중단이 있다(받은 날부터 3일, 시행령 제43조 ①). */
    COPYRIGHT_RESUME_DECISION_DUE("copyright-resume-decision-due", LegalRequests.LINK),

    /** 내일 재개하는 저작권 게시중단이 있다. */
    COPYRIGHT_RESUME_TOMORROW("copyright-resume-tomorrow", LegalRequests.LINK),

    /** 백업에서 복원해, 재개예정일에 다시 공개하기 전에 권리주장자의 소송 제기 통보를 확인해야 하는 저작권 게시중단이 있다. */
    COPYRIGHT_RESUME_RESTORED("copyright-resume-restored", LegalRequests.LINK),

    /** 재개 요청이 없거나 불인정이라 삭제할지 유지할지 정할 게시중단, 다시 확인할 날이 된 유지가 있다. */
    COPYRIGHT_DISPOSITION("copyright-no-resume", LegalRequests.LINK),

    /** 저작권 수령인을 공지하지 않았다(저작권법 제103조 ④). */
    COPYRIGHT_AGENT_UNSET("copyright-agent-unset", "site-settings"),

    /** 분쟁·소송으로 붙잡아 둔 기관 요청 기록의 다시 확인할 날이 됐다. */
    LEGAL_REQUEST_RETENTION_REVIEW("legal-request-retention-review", LegalRequests.LINK),

    /** 백업에서 복원해 보류가 사라졌을 수 있는 기관 요청 기록이 있다. 기한 안에 보류를 다시 설정하지 않으면 지워진다. */
    LEGAL_REQUEST_HOLD_RESTORED("legal-request-hold-restored", LegalRequests.LINK);

    private final String code;

    private final String link;

    ReportReviewAlertType(String code) {
        this(code, ReportLookup.MENU);
    }

    ReportReviewAlertType(String code, String link) {
        this.code = code;
        this.link = link;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.report.review." + code;
    }

    @Override
    public String link() {
        return link;
    }

    /**
     * 신고의 기한 알림은 신고 메뉴의 담당자도 본다. 기한 안에 처리할 사람이 담당자이기 때문이다.
     */
    @Override
    public @Nullable String menu() {
        return ReportLookup.MENU;
    }
}
