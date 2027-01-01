package dev.isaacwell.kasl.legal.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;
import dev.isaacwell.kasl.legal.RetentionSettingSource;

/**
 * 운영 주체의 법적 성격이 감사 로그에 남기는 작업 종류.
 */
public enum LegalAuditAction implements AuditActionType {

    /**
     * 설정 파일의 답이 마지막으로 적용한 답과 달라 새 답을 적용했다(앱이 시작할 때). {@code detail}에 질문마다 옛 값({@code *_before})과 새 값이 있다. 어긋난 데이터는 고치지
     * 않는다.
     */
    PROFILE_CHANGE("legal.profile.change", AuditCategory.SETTING),

    /**
     * 보관 기간 설정({@link RetentionSettingSource})을 처음 적용했다(앱이 처음 시작할 때, 또는 모듈을 더해 그 설정이 처음 생겼을 때). {@code detail}에 설정 이름
     * ({@code setting})과 값({@code after})이 있다. 행위자는 설정 파일이다(누가 적었는지 앱은 모른다).
     */
    RETENTION_INITIAL("legal.retention.initial", AuditCategory.SETTING),

    /**
     * 보관 기간 설정이 직전에 적용한 값과 달라 새 값을 적용했다(앱이 시작한 때부터). {@code detail}에 설정 이름({@code setting}), 옛 값({@code before}), 새 값
     * ({@code after}, 모듈을 빼 설정이 없어졌으면 {@code null})이 있다. 행위자는 설정 파일이다(누가 바꿨는지 앱은 모른다).
     */
    RETENTION_CHANGE("legal.retention.change", AuditCategory.SETTING);

    private final String code;

    private final AuditCategory category;

    LegalAuditAction(String code, AuditCategory category) {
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
