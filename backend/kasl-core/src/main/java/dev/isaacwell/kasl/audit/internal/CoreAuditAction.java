package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 코어 기반(설정 저장소, 서버 명령, 감사 로그 관리)이 남기는 작업 종류. 인증·파일 같은 다른 영역은 자기 enum을 따로 둔다.
 */
public enum CoreAuditAction implements AuditActionType {

    /** 설정 저장소의 값을 바꿨다. {@code detail}에 변경 전후 값과 사유가 있다. */
    SETTING_CHANGE("setting.change", AuditCategory.SETTING),

    /** 서버 명령을 시작했다. {@code detail}에 명령, 사유, 인자가 있다. */
    OPS_COMMAND_START("ops.command.start", AuditCategory.SYSTEM),

    /** 서버 명령이 끝났다. {@code detail}에 명령과 종료 코드가 있다. */
    OPS_COMMAND_FINISH("ops.command.finish", AuditCategory.SYSTEM),

    /** 보관 기간이 지난 감사 로그를 봉인 단위로 파기했다. {@code detail}에 봉인 순번과 지운 행 수가 있다. */
    AUDIT_PURGE("audit.purge", AuditCategory.SYSTEM),

    /** 관리자가 감사 로그를 조회했다. {@code detail}에 조회 조건과 쪽 번호가 있다. 감사 로그에는 접속지와 정보주체 참조가 들어 있어 조회도 남긴다. */
    AUDIT_VIEW("audit.view", AuditCategory.PERSONAL_DATA),

    /**
     * 봉인을 검증했다. 대상은 {@code audit-seal}이다. 행마다의 [검증]은 봉인 순번과 결과({@code detail}의 {@code result})를 남긴다. 매일 검증과 [전체 봉인 검증]은
     * 실행마다 한 행을 순번 없이 남기고, {@code detail}에 검증한 범위와 수, 결과별 수, 기록이 변경된 봉인을 적는다. 봉인 화면은 봉인마다 가장 최근 기록에서 결과를 읽는다.
     */
    AUDIT_SEAL_VERIFY("audit.seal.verify", AuditCategory.SYSTEM),

    /** 값이 다른 봉인을 최고관리자에게 이메일로 알렸다. {@code detail}에 봉인 순번과 받는 사람 수가 있다. 같은 봉인은 다시 알리지 않는다. */
    AUDIT_SEAL_MISMATCH_ALERT("audit.seal.mismatch-alert", AuditCategory.SYSTEM),

    /**
     * 실패한 스키마 변경의 뒷정리를 시작했다({@code migrate-repair}). {@code detail}에 사유와 계획(지울 실패 행과 색인)이 있다. {@code migrator} 계정이 직접
     * 남긴다.
     */
    MIGRATE_REPAIR_START("db.migrate-repair.start", AuditCategory.SYSTEM),

    /** 실패한 스키마 변경의 뒷정리가 끝났다. {@code detail}에 결과와 실제로 한 일이 있다. */
    MIGRATE_REPAIR_FINISH("db.migrate-repair.finish", AuditCategory.SYSTEM);

    private final String code;

    private final AuditCategory category;

    CoreAuditAction(String code, AuditCategory category) {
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
