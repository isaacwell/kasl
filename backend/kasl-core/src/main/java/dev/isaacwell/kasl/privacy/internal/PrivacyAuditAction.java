package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 개인정보 처리자의 기록의 감사 로그 작업 종류. 요구한 사람의 이름·연락처와 넘긴 항목의 내용은 남기지 않는다.
 */
public enum PrivacyAuditAction implements AuditActionType {

    /** 정보주체 요구를 접수했다. */
    REQUEST_REGISTER("privacy.request.register"),

    /** 방문자가 홈페이지의 요구 화면에서 낸 요구를 받았다. 종류, 요구한 사람, 받은 날만 남긴다. */
    REQUEST_RECEIVE_ONLINE("privacy.request.receive-online"),

    /** 홈페이지로 받은 제출을 "요구가 아님"으로 지웠다. 사유, 종류, 받은 날. */
    REQUEST_DISMISS("privacy.request.dismiss"),

    /** 정보주체 요구를 고쳤다. */
    REQUEST_UPDATE("privacy.request.update"),

    /** 열람을 연기하고 알렸다. */
    REQUEST_DEFER("privacy.request.defer"),

    /** 요구의 결과를 정했다. */
    REQUEST_DECIDE("privacy.request.decide"),

    /** 탈퇴한 회원이 남긴 글을 정보주체 요구의 결정으로 지웠다(대상은 그 글). */
    REQUEST_CONTENT_ERASE("privacy.request.content-erase"),

    /** 본인(대리인) 확인이 되지 않아 처리하지 못한 것으로 정하고 알려 종결했다. 까닭, 요청한 날과 경로, 알린 날. */
    REQUEST_CLOSE_UNVERIFIED("privacy.request.close-unverified"),

    /** 요구의 결과를 알려 종결했다. */
    REQUEST_NOTIFY("privacy.request.notify"),

    /** 종결 뒤 사이트가 고른 보관 기간이 지난 요구를 지웠다. */
    REQUEST_PURGE("privacy.request.purge"),

    /** 유출 사고를 열었다. */
    INCIDENT_OPEN("privacy.incident.open"),

    /** 유출 사고의 기록을 고쳤다. */
    INCIDENT_UPDATE("privacy.incident.update"),

    /** 보호위원회 신고 기록을 고쳤다. */
    INCIDENT_REPORT("privacy.incident.report"),

    /** 침해사고 신고 기록을 고쳤다. */
    INCIDENT_INTRUSION_REPORT("privacy.incident.intrusion-report"),

    /** 침해사고 기록과 연결했다. 비운 침해사고 신고 값을 함께 남긴다. */
    INCIDENT_INTRUSION_LINK("privacy.incident.intrusion-link"),

    /** 직접 알림이나 홈페이지 게시를 적었다. */
    INCIDENT_NOTICE("privacy.incident.notice"),

    /** 통지문을 새로 시작했다(다음 통지문 포함). */
    INCIDENT_NOTICE_DRAFT_START("privacy.incident.notice-draft.start"),

    /** 통지문의 답이나 글을 저장했다. 바뀐 질문과 칸의 이름만 남기고 글은 남기지 않는다. */
    INCIDENT_NOTICE_DRAFT_SAVE("privacy.incident.notice-draft.save"),

    /** 통지문을 관리자 자신에게 테스트 발송했다. 정보주체에게 한 통지가 아니다. */
    INCIDENT_NOTICE_TEST_SEND("privacy.incident.notice.test-send"),

    /** 폼 제출자 메일 채널로 통지를 보냈다. 받은 제출의 참조를 남긴다. */
    INCIDENT_FORM_NOTICE_SEND("privacy.incident.form-notice.send"),

    /** 홈페이지로 새 정보주체 요구를 받았다고 운영 알림 메일로 알렸다. */
    REQUEST_NEW_ALERT("privacy.request.new-alert"),

    /** 정보주체 요구의 답할 기한이 다가왔거나 지났다고 운영 알림 메일로 알렸다. */
    REQUEST_DUE_ALERT("privacy.request.due-alert"),

    /** 유출 사고를 종결했다. */
    INCIDENT_CLOSE("privacy.incident.close"),

    /** 종결한 유출 사고를 다시 열었다. */
    INCIDENT_REOPEN("privacy.incident.reopen"),

    /** 종결 뒤 사이트가 고른 보관 기간이 지난 사고를 지웠다. */
    INCIDENT_PURGE("privacy.incident.purge"),

    /** 보호위원회·침해사고 신고를 하지 않은 사고가 있다고 운영 알림 메일로 알렸다. */
    INCIDENT_REPORT_ALERT("privacy.incident.report-alert"),

    /** 제공 기록을 대장에 적었다. */
    PROVISION_REGISTER("privacy.provision.register"),

    /** 제공 기록을 고쳤다. */
    PROVISION_UPDATE("privacy.provision.update"),

    /** 대장 행의 대상 정보주체 참조가 많아 첫 행에 다 싣지 못한 나머지(100개씩). */
    PROVISION_SUBJECTS("privacy.provision.subjects"),

    /** 묶음 구역의 명단을 다시 만들었다. */
    PROVISION_REBUILD("privacy.provision.rebuild"),

    /** 원천 기록이 파기된 대상 연결을 지웠다(종류별 건수만). */
    PROVISION_SUBJECT_PURGE("privacy.provision.subject-purge"),

    /** 대장을 내려받았다. */
    PROVISION_EXPORT("privacy.provision.export"),

    /** 제공한 날(주지 않았으면 적은 날) 뒤 사이트가 고른 보관 기간이 지난 기록을 지웠다. */
    PROVISION_PURGE("privacy.provision.purge"),

    /** 제공받는 자 목록에 적었다. 근거, 제공 방식과 사유, 동의를 받는 곳. */
    RECIPIENT_REGISTER("privacy.recipient.register"),

    /** 제공받는 자 목록의 항목을 고쳤다. 바뀐 칸 이름, 사유, 버전. */
    RECIPIENT_UPDATE("privacy.recipient.update"),

    /** 제공받는 자 목록의 항목을 끝냈다. 끝난 날과 사유. */
    RECIPIENT_END("privacy.recipient.end"),

    /** 끝난 날 뒤 기록 보관 기간이 지났고 회차가 없는 목록 항목을 지웠다. */
    RECIPIENT_PURGE("privacy.recipient.purge");

    private final String code;

    PrivacyAuditAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.PERSONAL_DATA;
    }
}
