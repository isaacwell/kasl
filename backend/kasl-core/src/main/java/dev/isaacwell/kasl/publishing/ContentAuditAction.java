package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;
import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 공개 상태와 휴지통의 감사 기록 종류. 코어가 남긴다(기능 코드는 생성·수정만 자기 종류로 남긴다).
 */
@ModuleApi
public enum ContentAuditAction implements AuditActionType {

    /** 공개. */
    PUBLISH("content.publish"),

    /** 공개 해제(임시·숨김으로). */
    UNPUBLISH("content.unpublish"),

    /** 예약 공개를 걸었다. */
    SCHEDULE("content.schedule"),

    /** 예약 시각이 됐지만 설명 없는 이미지가 있어 공개하지 못했다. */
    SCHEDULE_BLOCKED("content.schedule.blocked"),

    /** 휴지통으로 이동. */
    TRASH("content.trash"),

    /** 휴지통에서 복구. */
    RESTORE("content.restore"),

    /** 영구 삭제(관리자가 직접, 또는 보관 기간이 지나서). */
    PURGE("content.purge"),

    /** 영구 삭제가 요청됐지만 확인 장치(처리 중인 신고 등)가 막아 내용을 남겨 뒀다. 풀리면 {@link #PURGE}가 남는다. */
    PURGE_HOLD("content.purge-hold"),

    /** 번역 글(임시)을 만들었다 ("번역 만들기"). */
    TRANSLATE("content.translate"),

    /** 앱을 시작할 때 저장한 적이 없는 페이지의 처음 내용을 등록했다({@link InitialContent}). */
    INITIAL("content.initial");

    private final String code;

    ContentAuditAction(String code) {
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
        return AuditCategory.CONTENT;
    }
}
