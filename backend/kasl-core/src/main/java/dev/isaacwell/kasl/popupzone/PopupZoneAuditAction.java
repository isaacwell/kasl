package dev.isaacwell.kasl.popupzone;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 팝업존 공지의 감사 로그 작업 종류. 삭제(휴지통)·복구·영구 삭제는 코어의 휴지통이 {@code content.*}로 남긴다.
 */
enum PopupZoneAuditAction implements AuditActionType {

    /** 공지 등록. */
    CREATE("popup-zone.create"),

    /** 공지 수정(게시 기간, 위치, 내용). */
    UPDATE("popup-zone.update"),

    /** 순서 바꾸기. */
    REORDER("popup-zone.reorder");

    private final String code;

    PopupZoneAuditAction(String code) {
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
