package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 개인정보 노출 예방이 감사 로그에 남기는 작업 종류. 찾은 값은 남기지 않고 종류·등급·건수만 남긴다.
 */
enum ExposureAuditAction implements AuditActionType {

    /** 노출 경고를 보고 그대로 올렸다. 대상은 그 글, {@code detail}에 종류·등급·건수가 있다. */
    WRITE_CONFIRM("exposure.write-confirm", AuditCategory.CONTENT),

    /** 노출 점검 목록에서 글을 가렸다. */
    HIDE("exposure.hide", AuditCategory.CONTENT),

    /** 가린 글을 되돌렸다. {@code detail}에 되돌린 내용을 다시 검사한 결과(처리를 마쳤는지, 남은 종류·등급·건수)가 있다. */
    UNHIDE("exposure.unhide", AuditCategory.CONTENT),

    /** 숨긴 글을 노출 점검 화면에서 지웠다(관리 화면이 없는 종류). {@code detail}에 관리자가 적은 사유가 있다. */
    DELETE("exposure.delete", AuditCategory.CONTENT),

    /**
     * 작성자가 가린 글을 고쳤다. 바로 다시 검사하고 관리자의 확인을 기다린다. {@code detail}에 다시 검사한 결과(종류·등급·건수)가 있다. 고치기 전 원문은 남기지 않는다.
     */
    AUTHOR_EDIT("exposure.author-edit", AuditCategory.CONTENT),

    /** 작성자가 고친 가린 글을 확인하고, 고친 것이 충분하지 않아 다시 고치게 가린 채로 두었다. 처리 기한은 늘지 않는다. */
    KEEP_HIDDEN("exposure.keep-hidden", AuditCategory.CONTENT),

    /**
     * 숨긴 글의 처리를 기한 안에 정하지 않았다. 밤마다의 점검이 숨길 때마다 한 번만 남긴다. {@code detail}에 숨긴 때와 기한이 있다.
     */
    HIDE_OVERDUE("exposure.hide-overdue", AuditCategory.CONTENT),

    /** "문제없음"으로 처리했다. {@code detail}에 관리자가 적은 이유가 있다. */
    DISMISS("exposure.dismiss", AuditCategory.CONTENT),

    /** 허용 값을 더했다. {@code detail}에 설명, 가린 값, 값의 키 있는 해시가 있다. 원문은 남기지 않는다. */
    ALLOW_ADD("exposure.allow.add", AuditCategory.SETTING),

    /** 허용 값을 지웠다. {@code detail}에 가린 값이 있다. */
    ALLOW_REMOVE("exposure.allow.remove", AuditCategory.SETTING);

    private final String code;

    private final AuditCategory category;

    ExposureAuditAction(String code, AuditCategory category) {
        this.code = code;
        this.category = category;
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
        return category;
    }
}
