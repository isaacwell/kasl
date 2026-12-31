package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 자동 삭제 보류의 감사 로그 작업 종류. 대상의 종류와 id, 까닭, 근거 번호, 만료일을 남긴다. 대상의 내용은 남기지 않는다.
 */
public enum RetentionHoldAuditAction implements AuditActionType {

    /** 보류 등록. */
    REGISTER("retention.hold.register"),

    /** 만료일 변경(연장). */
    EXTEND("retention.hold.extend"),

    /** 만료 전 해제. */
    RELEASE("retention.hold.release"),

    /** 만료가 다가온 보류가 있다고 운영 알림 메일로 알렸다. 건수와 가장 이른 만료일만 남긴다. */
    EXPIRY_ALERT("retention.hold.expiry-alert"),

    /** 백업에서 복원한 뒤 사라진 보류를 다시 등록하라고 운영 알림 메일로 알렸다. 기한만 남긴다. */
    RESTORED_ALERT("retention.hold.restored-alert"),

    /** 이 앱보다 새 버전의 스키마에 보관 성격 선언이 없는 테이블이 있다고 운영자에게 이메일로 알렸다. {@code detail}에 테이블과 받는 사람 수가 있다. */
    NEWER_SCHEMA_ALERT("retention.newer-schema-alert"),

    /**
     * 보류가 끝나(해제, 만료) 그 보류를 걸 때 뜬 사본을 지웠다. 종류별 건수와 파일의 결과(지움, 이미 없음)를 남긴다. 파기 기록에 든다. 내용은 남기지 않는다.
     */
    SNAPSHOT_DESTROY("retention.hold.snapshot-destroy"),

    /**
     * 끝난 지 7일이 지나고 남은 일이 없는 보류의 기록을 매시 작업이 지웠다. 보류마다 한 건이고, 근거와 문서 번호, 끝난 때와 까닭, 본인 통지와 수사기관 통보의 기록을 옮겨 담는다. 파기 기록에 든다.
     */
    PURGE("retention.hold.purge"),

    /** 최고관리자가 보류를 걸 때 뜬 사본을 열어 봤다. 어느 보류의 어느 대상인지와 칸 수만 남긴다. */
    VIEW_SNAPSHOT("retention.hold.view-snapshot"),

    /**
     * 최고관리자가 사본의 파일 하나를 풀어 봤다. 어느 보류의 어느 대상인지, 파일의 SHA-256과 연 사유만 남긴다. 열람 제한 사본은 사유가 꼭 있다.
     */
    VIEW_SNAPSHOT_FILE("retention.hold.view-snapshot-file"),

    /**
     * 최고관리자가 수사기관 제출용으로 보류의 사본 전체를 내보냈다. 사본 수, 파일 수, 사유만 남긴다. 내용은 남기지 않는다. 내려받기 자체는 개인정보 내려받기 기록에도 남는다.
     */
    EXPORT_SNAPSHOT("retention.hold.export-snapshot"),

    /** 본인 통지의 기록(수사기관의 답, 통지해도 된다는 확인, 통지 기록)을 고쳤다. 적은 글은 남기지 않고 무엇이 적혔는지만 남긴다. */
    NOTICE_RECORD("retention.hold.notice-record"),

    /** 화면에서 보류 대상 본인에게 통지 메일을 보냈다. 받는 주소는 남기지 않는다. */
    NOTICE_SEND("retention.hold.notice-send"),

    /** 보류 대상 본인의 열람 요구를 받은 날을 적었다. */
    ACCESS_REQUEST("retention.hold.access-request"),

    /** 보전조치의 결과를 수사기관에 통보한 날과 메모를 적었다(형사소송법 제215조의2 ⑤). 통보한 날과 메모를 적었는지만 남기고 메모의 글은 남기지 않는다. */
    AGENCY_NOTICE("retention.hold.agency-notice"),

    /** 수사기관에 자료를 넘긴 기록을 적었다. 영장·임의제출, 열람에서 보일지와 그 근거, 고른 까닭을 남긴다. 넘긴 항목의 내용은 남기지 않는다. */
    PROVISION("retention.hold.provision"),

    /** 근거가 "기타"인 보류가 걸린 대상을 관리자가 까닭을 적고 직접 영구 삭제했다. 법적 근거의 보류는 걸 때 사본을 떠 두어 까닭을 받지 않는다. */
    ADMIN_DELETE("retention.hold.admin-delete");

    private final String code;

    RetentionHoldAuditAction(String code) {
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
