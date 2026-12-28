package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 공개 폼의 감사 로그 작업 종류. 제출의 목록·상세 열람은 코어의 자동 기록({@code personal-data.list}·{@code view})으로 남는다.
 */
public enum FormAuditAction implements AuditActionType {

    /** 처리 상태 변경. */
    STATUS("form.submission.status"),

    /** 파기(관리자가 직접, 또는 보유 기간이 지나서). */
    PURGE("form.submission.purge"),

    /** 답변 등록·수정. 누가, 언제, 처음인지, 문의자에게 알렸는지를 남기고 본문은 남기지 않는다(질문·답변은 보유 기간에 함께 파기된다). */
    REPLY("form.submission.reply"),

    /** 접수 목록에서 제목을 가렸다. 누가, 언제, 어느 접수인지만 남기고 제목은 남기지 않는다(목록에서 가린 까닭이 그 내용이다). */
    LIST_TITLE_HIDE("form.submission.list-title-hide"),

    /** 접수 목록에서 가린 제목을 다시 보이게 했다. 제목은 남기지 않는다. */
    LIST_TITLE_SHOW("form.submission.list-title-show"),

    /** 처리하지 않은 제출의 파기가 다가왔다고 운영 알림 메일로 알렸다. 건수와 가장 이른 파기일만 남긴다. */
    PURGE_ALERT("form.submission.purge-alert");

    private final String code;

    FormAuditAction(String code) {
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
