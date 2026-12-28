package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 코어가 자동으로 남기는 개인정보 열람 기록의 작업 종류. 접속기록의 "수행 업무"에 해당한다.
 *
 * <p>
 * 대상의 종류({@code target_type})는 메뉴 키(한 메뉴에 화면이 여럿이면 {@code PersonalDataMenu#auditTarget()}이 정한 종류)이고,
 * {@code subject_ref}에 화면에 나온 정보주체의 참조가 쉼표로 이어져 들어간다.
 */
public enum PersonalDataAuditAction implements AuditActionType {

    /** 목록 조회. 요청(쪽)마다 한 행이다. */
    LIST("personal-data.list"),

    /** 상세 열람. */
    VIEW("personal-data.view"),

    /** 내려받기. {@code detail.reason}에 사유가 있다 (안전성 확보조치 기준 제8조 ②, 제12조). */
    EXPORT("personal-data.export");

    private final String code;

    PersonalDataAuditAction(String code) {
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
