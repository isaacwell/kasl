package dev.isaacwell.kasl.forms.internal;

import java.util.Locale;

/**
 * 관리자가 폼 제출을 직접 파기하는 까닭. 기본값이 없고 꼭 고른다. 감사 로그 {@code form.submission.purge}의 {@code reason}에 {@link #code()}로 남고 파기 기록의
 * "파기 사유·근거"가 된다.
 */
public enum FormPurgeCause {

    /** 정보주체의 삭제 요구(개인정보 보호법 제36조 ①, 시행령 제43조 ③: 지체 없이 파기). */
    DATA_SUBJECT_REQUEST,

    /** 처리 목적을 이뤄 더 둘 까닭이 없다(계약 없이 끝난 상담 등, 법 제21조 ①). */
    PURPOSE_ACHIEVED,

    /** 그 밖의 까닭. 까닭의 글이 꼭 있다. */
    OTHER;

    /**
     * 감사 기록과 파기 기록에 남기는 이름({@code manual-data-subject-request} 등). 자동 파기의 {@code expired}와 구별된다.
     */
    public String code() {
        return "manual-" + name().toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }
}
