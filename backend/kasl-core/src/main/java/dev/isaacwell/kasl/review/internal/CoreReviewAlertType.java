package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;
import dev.isaacwell.kasl.security.PermissionAction;
import org.jspecify.annotations.Nullable;

/**
 * 코어가 내는 점검 알림의 종류.
 */
public enum CoreReviewAlertType implements ReviewAlertType {

    /** 끝난 달(한국 시간)의 접속기록을 아직 점검하지 않았다(다음 달에 점검한다). 계정이 하나여도 알리고, 사이트를 시작한 달에는 알리지 않는다. */
    ACCESS_REVIEW_DUE("access-review-due", "access-review"),

    /** 정기 권한 점검의 날짜가 됐거나 마지막 점검 뒤 최대 간격이 지났다. 계정이 하나뿐이면 알리지 않는다. */
    ACCOUNT_REVIEW_DUE("account-review-due", "account-review"),

    /** 장기 미사용 계정이나, 초대 링크가 만료됐는데 설정을 마치지 않은 계정이 있다. 계정이 하나뿐이면 알리지 않는다. */
    DORMANT_ACCOUNTS("dormant-accounts", "dormant-accounts"),

    /** 내부 관리계획의 이행 점검을 한 지 1년이 지났다 (R-SAFE 제4조 ④). */
    PLAN_REVIEW_DUE("plan-review-due", "plan-review-form"),

    /**
     * 가장 최근 이행 점검의 미흡 항목 가운데 조치 기한이 지났거나({@code overdue}) {@value PlanReviews#ACTION_ALERT_DAYS}일 안으로 다가온
     * 것({@code soon})이 있다. 조치 완료나 기한 변경을 기록하거나 새 점검을 저장하면 사라진다. 기한과 알림은 이 사이트의 기록 방식이고 법정 기한이 아니다.
     */
    PLAN_REVIEW_ACTION_DUE("plan-review-action-due", "plan-review"),

    /**
     * 시행 중인 내부 관리계획의 새 버전을 이 관리자가 아직 열지 않았다 (R-SAFE 제4조). 관리자 한 사람의 알림이라({@link AdminReviewAlertProvider}) 역할과 메뉴에 관계없이
     * 그 관리자에게만 보이고, 그 관리자가 읽기 화면을 열면 사라진다.
     */
    INTERNAL_PLAN_UNREAD("internal-plan-unread", "internal-plan"),

    /**
     * 최고관리자가 이 관리자의 감사 기록에 사유 확인(소명)을 요청했는데 아직 소명을 적지 않았다 (R-SAFE 제8조 ②). 관리자 한 사람의 알림이라 그 관리자에게만 보이고, 소명을 적으면 사라진다.
     */
    AUDIT_EXPLANATION_REQUESTED("audit-explanation-requested", "audit-explanations"),

    /** 시행 중이거나 시행 예정인 내부 관리계획이 없다. */
    INTERNAL_PLAN_MISSING("internal-plan-missing", "internal-plan-documents"),

    /**
     * 시행 중이거나 시행 예정인 처리방침이 없거나({@code no-current}), 비회원 댓글이나 방문자 AI를 켰는데 시행 중인 처리방침이 다루지 않아 받지 않고
     * 있다({@code *-uncovered*}). 다루는 버전이 시행 예정이면 알리지 않는다. 최고관리자에게는 사이트 공개 준비의 시행 단계가 대신 알린다.
     */
    PRIVACY_POLICY_MISSING("privacy-policy-missing", "policy-documents"),

    /**
     * 처리방침이 지금의 설정과 다르다(갱신 필요). 시행 예정인 버전이 있으면 그 버전으로 판정하므로, 고친 버전을 예약하면 사라진다. {@link #PRIVACY_POLICY_MISSING}이 다루지 않는
     * 기능을 알리는 동안에는 내지 않는다: 할 일이 같다.
     */
    PRIVACY_POLICY_OUTDATED("privacy-policy-outdated", "policy-documents"),

    /** 내부 관리계획이 지금의 설정과 다르다(갱신 필요). 판정은 {@link #PRIVACY_POLICY_OUTDATED}와 같다. */
    INTERNAL_PLAN_OUTDATED("internal-plan-outdated", "internal-plan-documents"),

    /** 아동용 개인정보 안내가 지금의 설정과 다르다(갱신 필요). 판정은 {@link #PRIVACY_POLICY_OUTDATED}와 같다. */
    CHILD_PRIVACY_OUTDATED("child-privacy-outdated", "policy-documents"),

    /**
     * 이용약관이 지금의 설정과 다르다(갱신 필요). 판정은 {@link #PRIVACY_POLICY_OUTDATED}와 같다. 비회원 댓글의 조항이 없어 {@link #TERMS_MISSING}이 알리는
     * 동안에는 내지 않는다: 할 일(새 버전 시행)이 같다.
     */
    TERMS_OUTDATED("terms-outdated", "terms-documents"),

    /**
     * 처리방침·아동용 안내의 초안 작성 도우미의 질문이 바뀌었다: 뜻이 바뀌어 확인이 필요한 답이 있거나, 답을 마지막으로 저장한 뒤 새 질문이 생겼다. 도우미에서 답을 확인하거나 저장하면 사라진다.
     */
    POLICY_QUESTIONS_CHANGED("policy-questions-changed", "policy-documents"),

    /** 이용약관의 도우미의 질문이 바뀌었다. 판정은 {@link #POLICY_QUESTIONS_CHANGED}와 같고, 처리방침·아동용 안내와 함께 쓰는 질문은 그 알림이 센다. */
    TERMS_QUESTIONS_CHANGED("terms-questions-changed", "terms-documents"),

    /** 내부 관리계획에만 쓰는 도우미의 질문이 바뀌었다. 판정은 {@link #POLICY_QUESTIONS_CHANGED}와 같고, 다른 문서도 쓰는 질문은 그 문서의 알림이 센다. */
    INTERNAL_PLAN_QUESTIONS_CHANGED("internal-plan-questions-changed", "internal-plan-documents"),

    /** 만 14세 미만 가입을 켰는데 시행 중이거나 시행 예정인 아동용 개인정보 안내가 없다(권장 사항이라 시작을 막지 않는다). */
    CHILD_PRIVACY_MISSING("child-privacy-missing", "policy-documents"),

    /**
     * 처리방침의 새 버전이 시행 예정이 되었거나 시행된 뒤 아동용 개인정보 안내가 맞는지 확인하지 않았다. 아동용 안내의 새 버전을 그 시행일과 같은 날이나 그 전으로 예약·시행하거나, 처리방침 화면에서
     * "확인함"을 누르거나, 처리방침의 예약이 취소되면 사라진다.
     */
    CHILD_PRIVACY_CHECK("child-privacy-check", "policy-documents"),

    /**
     * 회원 가입을 받거나 신고·임시조치를 하는 게시물을 받는데 시행 중이거나 시행 예정인 이용약관이 없거나({@code no-current-*}), 비회원 댓글을 켰는데 시행 중인 버전이 비회원이 쓴 댓글을
     * 다루지 않는다({@code guest-uncovered*}). 비회원이 쓴 댓글을 다루는 버전이 시행 예정이면 알리지 않는다. 최고관리자에게는 사이트 공개 준비의 시행 단계가 대신 알린다.
     */
    TERMS_MISSING("terms-missing", "terms-documents"),

    /**
     * 파기하지 않은 봉인 가운데 감사 로그에 남은 마지막 검증 결과가 "기록이 바뀜"인 것이 있다 (R-SAFE 제8조). 봉인 뒤에 감사 기록이 고쳐졌거나 지워졌을 수 있다. 결과는 고쳐지지 않으므로 그
     * 봉인이 보관 기간이 지나 파기될 때까지 보인다. 최고관리자에게는 봉인마다 처음 한 번 이메일도 간다.
     */
    AUDIT_SEAL_MISMATCH("audit-seal-mismatch", "audit-seals"),

    /**
     * 12월 1일부터 다음 해 1월 31일까지(한국 시간), 그 해(12월이면 다음 해)의 공휴일을 확인하지 않았다. 법정 공휴일과 대체공휴일은 KASL이 넣지만 선거일과 임시공휴일은 규칙으로 만들 수 없어
     * 최고관리자가 더한다. 휴일 화면에서 [확인함]을 누르거나 기간이 지나면 사라진다.
     */
    HOLIDAYS_CHECK_DUE("holidays-check-due", "holidays"),

    /** 서버의 전체 검사에서 탐지가 있었다. */
    MALWARE_DETECTED("malware-detected", "malware-scan"),

    /** 전체 검사나 서명 업데이트가 26시간 넘게 성공하지 않았다 (R-SAFE 제9조). */
    MALWARE_SCAN_STALE("malware-scan-stale", "malware-scan"),

    /**
     * 서버 작업(백업, 감사 반출, 서버 접속기록 내보내기, {@code clamd} 복구)이 실패했거나 늦거나 결과가 없다 (R-SAFE 제8·11조). 바로 갈 화면이 없어 링크가 없고, 알림의 글이
     * 서버에서 {@code server-check}를 실행해 확인하라고 안내한다.
     */
    HOST_JOB_PROBLEM("host-job-problem", null),

    /**
     * 운영자 정기 작업(매월 서버 접속기록 점검, 매년 복원 연습)이 밀렸거나 마지막 결과가 "문제 있음"이거나 기록이 없다 (R-SAFE 제8조 ②·제11조). 서버에서 하는 일이라 바로 갈 화면이 없고,
     * 알림의 글이 운영 담당자에게 알리라고 안내한다.
     */
    OPERATOR_TASK_DUE("operator-task-due", null),

    /**
     * 운영 환경의 이 인스턴스가 예약 작업을 끄고 있고({@code kasl.scheduling.enabled=false}) 어느 인스턴스도 최근 15분 동안 예약 작업을 돌리지 않았다. 서버의 설정이라 바로
     * 갈 화면이 없다.
     */
    SCHEDULING_STOPPED("scheduling-stopped", null),

    /**
     * 개인정보를 다루는 관리자 가운데 교육 기록이 없거나({@code first-needed}, 첫 교육의 기한을 날수로 정했으면 {@code first-soon}·{@code first-overdue}.
     * 계정을 만든 지 오래되어 기록이 파기되었을 수 있으면 {@code no-record}) 다음 정기 교육의 기한이 한 달 안이거나({@code soon}) 지난({@code overdue}) 사람이 있다
     * (R-PIPA 제28조 ②). 그 사람을 교육받은 관리자로 기록하면 사라진다.
     */
    PRIVACY_TRAINING_DUE("privacy-training-due", "privacy-training"),

    /**
     * 개인정보 이용·제공 내역 통지(보호법 제20조의2): 이 사이트가 개인정보를 보관하는 사람이 5만 명 이상인데 올해 대상인지 답하지 않았거나({@code target-unanswered}), 대상인데
     * 통지 기록이 없거나 ({@code never-noticed}), 마지막 통지일부터 1년이 지났다({@code interval-passed}).
     */
    USAGE_NOTICE_DUE("usage-notice-due", "usage-notices"),

    /**
     * 손해배상책임 보장(보호법 제39조의7): 운영 주체의 법적 성격 질문 5가 대상인데 이행했는지 답한 기록이 보관되어 있지 않거나({@code never-recorded}), 가장 최근 답이 "아직 하지
     * 않음"이거나({@code not-yet}), "했음"으로 답한 뒤 1년이 지났다({@code interval-passed}).
     */
    DAMAGE_GUARANTEE_DUE("damage-guarantee-due", "legal-profile"),

    /**
     * 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3): 운영 주체의 법적 성격 질문 6이 지정·신고 대상인데 이행했는지 답한 기록이 보관되어 있지 않거나
     * ({@code never-recorded}), 가장 최근 답이 "아직 하지 않음"이다({@code not-yet}).
     */
    CISO_REPORT_DUE("ciso-report-due", "legal-profile"),

    /** 역할에 배정되지 않은 메뉴가 있다. 목록은 {@code /api/admin/dashboard/unassigned-menus}가 준다. */
    UNASSIGNED_MENUS("unassigned-menus", "roles"),

    /** 예약 시각이 됐지만 공개하지 못한 글이 있다. */
    SCHEDULED_PUBLISH_BLOCKED("scheduled-publish-blocked", "blocked-schedules"),

    /** 처리하지 않은 폼 제출(접수, 처리 중)의 파기가 7일 안으로 다가왔다. 보유 기간이 지나면 처리하지 않았어도 지워진다. */
    FORM_PURGE_SOON("form-purge-soon", "forms"),

    /** 만료가 7일 안으로 다가온 자동 삭제 보류가 있다. 끝나면 그 대상은 다음 실행부터 평소처럼 지워진다. */
    RETENTION_HOLD_EXPIRING("retention-hold-expiring", "retention-holds"),

    /** 백업에서 복원해 백업 뒤에 등록하거나 연장한 법적 보류가 사라졌을 수 있다. 자동 삭제를 쉬는 며칠 안에 다시 등록한다. 그 기간이 끝나면 사라진다. */
    RETENTION_HOLD_RESTORED("retention-hold-restored", "retention-holds"),

    /**
     * 운영 주체의 법적 성격이 영리가 아닌데 근거가 법령상 보존 의무(형사소송법 제215조의2의 보전요청)인 살아 있는 자동 삭제 보류가 있다. 보전요청의 상대는 영리 목적의 정보통신서비스 제공자다. 지금
     * 상태에서 셈한다.
     */
    RETENTION_PRESERVATION_NOT_COMMERCIAL("retention-preservation-not-commercial", "retention-holds"),

    /**
     * 정보주체 요구에 답할 기한(받은 날부터 10일, 시행령 제41조 ④ 등)이 3일 안으로 다가왔거나({@code soon}) 지났다({@code overdue}). 자동 삭제 보류 중에 받은 열람 요구도
     * 여기에 든다({@code hold-soon}, {@code hold-overdue}: 최고관리자만 결정한다). 결과를 알리고 종결하면 사라진다.
     */
    PRIVACY_REQUEST_DUE("privacy-request-due", "privacy-requests"),

    /** 1년 넘게 종결하지 않은 정보주체 요구가 있다. 처리를 마쳤으면 결과 통지를 적어 종결해야 보관 기간이 시작한다. */
    PRIVACY_REQUEST_LONG_OPEN("privacy-request-long-open", "privacy-requests"),

    /**
     * 홈페이지의 요구 화면으로 받고 본인 확인을 아직 적지 않은 요구가 있다. 기한 알림은 사흘 전부터라, 받은 날부터 할 일 목록에 보이게 한다. 본인 확인을 적거나 "요구가 아님"으로 지우면 사라진다.
     */
    PRIVACY_REQUEST_ONLINE_NEW("privacy-request-online-new", "privacy-requests"),

    /**
     * 유출 사고의 통지 기한(안 때부터 72시간)이 다가왔거나({@code soon}) 지났다({@code overdue}). 통지 이메일의 전송이 늦어지거나({@code mail-delayed})
     * 실패했다({@code mail-failed}) (시행령 제39조 ①).
     */
    PRIVACY_INCIDENT_NOTICE_DUE("privacy-incident-notice-due", "privacy-incidents"),

    /** 유출 사고의 신고가 필요한데 아직 하지 않았다({@code pending}, {@code overdue}) (보호법 제34조 ④, 시행령 제40조 ①). */
    PRIVACY_INCIDENT_REPORT_PENDING("privacy-incident-report-pending", "privacy-incidents"),

    /** 외부의 불법 접근으로 보이는 사고의 침해사고 신고를 아직 하지 않았다({@code pending}, {@code overdue}) (정보통신망법 제48조의3). */
    PRIVACY_INCIDENT_INTRUSION_REPORT_PENDING("privacy-incident-intrusion-report-pending", "privacy-incidents"),

    /** 신고를 "아직 안 함"으로 둔 침해사고 기록이 있다(정보통신망법 제48조의3 ①의 24시간). 신고를 기록하면 사라진다. */
    INTRUSION_INCIDENT_REPORT_PENDING("intrusion-incident-report-pending", "intrusion-incidents"),

    /**
     * 신고한 뒤의 일이 남은 침해사고 기록이 있다: 이용자 통지({@code notice}), 피해구제 사항 제출({@code relief}, 기한이 지났으면 {@code relief-overdue}, 다른
     * 신고로 갈음해 기한을 세지 않으면 {@code relief-undated}).
     */
    INTRUSION_INCIDENT_FOLLOW_UP("intrusion-incident-follow-up", "intrusion-incidents"),

    /** 끝난(해제·만료) 자동 삭제 보류 가운데 본인에게 알릴 것으로 정했는데 통지 기록이 없는 것이 있다. 보류 상세에서 통지 기록을 적으면 사라진다. */
    RETENTION_NOTICE_AFTER_END("retention-notice-after-end", "retention-holds"),

    /**
     * 살아 있는 자동 삭제 보류 가운데 비밀유지 요청이 없다고 골라 지금 본인에게 알릴 수 있는데 통지 기록이 없는 것이 있다. 보류 상세에서 통지 기록을 적거나 통지를 보내면 사라진다. 끝난 보류는
     * {@link #RETENTION_NOTICE_AFTER_END}가 센다.
     */
    RETENTION_NOTICE_MISSING("retention-notice-missing", "retention-holds"),

    /**
     * 웹 접근성 인증의 만료가 60일 안으로 다가왔거나(사유 {@code expiring}) 지났다({@code expired}). 만료되면 공개 화면에서 마크가 빠진다. 갱신 심사는 만료일 전에 신청해야
     * 한다.
     */
    ACCESSIBILITY_MARK_EXPIRING("accessibility-mark-expiring", "accessibility-mark"),

    /**
     * 이미지 설명 요청이 남은 글이 있다. 콘텐츠 종류마다 하나이고, 그 종류의 메뉴를 고칠 수 있는 관리자도 본다(조회만 하는 관리자는 설명을 입력할 수 없다). 설명을 입력하면 사라진다.
     */
    IMAGE_DESCRIPTION_REQUESTED("image-description-requested", "image-descriptions") {

        @Override
        public PermissionAction menuAction() {
            return PermissionAction.UPDATE;
        }
    },

    /** 이미지 슬롯의 정의가 바뀌어 사본을 다시 만들어야 한다. */
    IMAGE_SLOTS_CHANGED("image-slots-changed", "image-slots"),

    /** 국내 IP 목록을 쓸 수 없거나 갱신이 늦어지고 있다. */
    KR_IP_LIST_DELAYED("kr-ip-list-delayed", "access-rules"),

    /**
     * 관리자 화면의 전용 허용이 7일 안에 모두 만료되거나({@code soon}) 만료로 풀렸다({@code ended}). 전용 허용이 하나도 없으면 다른 IP에서도 관리자 화면에 들어올 수 있다.
     */
    ADMIN_ALLOW_ONLY_ENDING("admin-allow-only-ending", "access-rules"),

    /**
     * 삭제했거나 비공개로 바꾼 파일을 캐시({@code cache})나 디스크({@code disk})에서 한 시간 넘게 지우지 못하고 있다. 서버의 설정이라 바로 갈 화면이 없다.
     */
    FILE_PURGE_STUCK("file-purge-stuck", null),

    /**
     * 권장 값보다 느슨한 설정이 있다. 시작을 막지 않는 설정이라 여기서 알린다. 설정 파일에서 바꾸는 값이라 바로 갈 화면이 없다({@code config-file}은 화면이 그리지 않는 이름이다).
     */
    LOOSE_SETTINGS("loose-settings", "config-file");

    private final String code;

    private final @Nullable String link;

    CoreReviewAlertType(String code, @Nullable String link) {
        this.code = code;
        this.link = link;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.review.alert." + code;
    }

    @Override
    public @Nullable String link() {
        return link;
    }
}
