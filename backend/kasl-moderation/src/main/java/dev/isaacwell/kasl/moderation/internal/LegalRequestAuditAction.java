package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 기관 등의 게시물 삭제 요청과 저작권 게시중단의 감사 기록. 요청서 내용과 연락처는 넣지 않는다: 근거, 대상, 사건의 종류와 날짜만 남긴다.
 */
public enum LegalRequestAuditAction implements AuditActionType {

    /** 요청 등록(근거, 요청 내용, 대상, 가렸는지). */
    CREATE("legal-request.create", AuditCategory.CONTENT),

    /** 요청의 사건(이의신청, 결과, 통보, 제출, 해제 명령, 확정 통지, 철회, 삭제, 되돌림 등). */
    EVENT("legal-request.event", AuditCategory.CONTENT),

    /** 정보 제공 명령에 낼 작성자 정보를 봄(저작권법 제103조의3). 사유를 남긴다. */
    AUTHOR_INFO("legal-request.author-info", AuditCategory.PERSONAL_DATA),

    /** 권리주장자·재개 요청자의 연락처를 봄. */
    CONTACT_VIEW("legal-request.contact-view", AuditCategory.PERSONAL_DATA),

    /** 보관 기간이 지난 요청자 연락처와 요청서 사본의 파기(건수만). */
    CONTACT_PURGE("legal-request.contact-purge", AuditCategory.PERSONAL_DATA),

    /** 보관 기간이 지난 처리 경과 기록의 파기(건수만). */
    RECORD_PURGE("legal-request.record-purge", AuditCategory.PERSONAL_DATA),

    /** 받은 서류(요청서·재개 요청서·소명 자료)를 올림(종류와 암호화 보관 번호. 내용은 암호화 보관의 기록에). */
    FILE_ADD("legal-request.file-add", AuditCategory.PERSONAL_DATA),

    /** 분쟁·소송으로 보관 기간이 지나도 지우지 않게 붙잡아 둠과 그 해제(이유, 다시 확인할 날). */
    RETENTION_HOLD("legal-request.retention-hold", AuditCategory.PERSONAL_DATA),

    /** 계정 정지 통지와 예약(저작권법 제133조의2 ③, 시행령 제72조의3 ④). */
    SUSPENSION("legal-request.suspension", AuditCategory.CONTENT),

    /** 저작권 게시중단 요청의 글 일부를 새 요청으로 나눔(옮긴 글, 새 요청의 번호, 새 요청에도 건 자동 삭제 보류). */
    SPLIT("legal-request.split", AuditCategory.CONTENT),

    /** 저작권 게시중단: 복제·전송 중단(저작권법 제103조 ②). */
    COPYRIGHT_STOP("copyright.stop", AuditCategory.CONTENT),

    /** 저작권 게시중단: 중단 통보(시행령 제41조). */
    COPYRIGHT_NOTICE("copyright.notice", AuditCategory.CONTENT),

    /** 저작권 게시중단: 재개 요청을 받음(시행령 제42조). */
    COPYRIGHT_RESUME_REQUEST("copyright.resume-request", AuditCategory.CONTENT),

    /** 저작권 게시중단: 재개 판단(시행령 제43조). */
    COPYRIGHT_RESUME_DECISION("copyright.resume-decision", AuditCategory.CONTENT),

    /** 저작권 게시중단: 재개예정일에 재개함(제103조 ③). */
    COPYRIGHT_RESUME("copyright.resume", AuditCategory.CONTENT),

    /** 저작권 게시중단: 소송 제기 통보를 받아 재개하지 않음(제103조 ③ 단서). */
    COPYRIGHT_SUIT("copyright.suit", AuditCategory.CONTENT);

    private final String code;

    private final AuditCategory category;

    LegalRequestAuditAction(String code, AuditCategory category) {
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
