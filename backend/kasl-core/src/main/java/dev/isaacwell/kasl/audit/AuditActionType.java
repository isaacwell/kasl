package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.audit.internal.CoreAuditAction;

/**
 * 감사 로그에 남기는 작업 종류.
 *
 * <p>
 * 코어의 enum({@link CoreAuditAction})과 선택 모듈·사이트의 enum이 구현한다. DB에는 {@link #code()}만 저장하므로 코드는 한 번 정하면 바꾸지 않는다. 표시 이름은 메시지
 * 키로 두어 조회 화면이 언어에 맞게 보여 준다.
 */
public interface AuditActionType {

    /**
     * DB에 저장하는 코드. 소문자와 점으로 쓴다(예: {@code setting.change}, {@code notice.publish}). 사이트의 코드는 코어와 겹치지 않게 기능 이름으로 시작한다.
     */
    String code();

    /**
     * 표시 이름의 메시지 키(예: {@code kasl.audit.action.setting.change}).
     */
    String messageKey();

    /**
     * 분류.
     */
    AuditCategory category();

    /**
     * 행위자가 관리자가 아니어도 IP 주소와 User-Agent를 남기는 작업인지. 기본은 {@code false}다.
     *
     * <p>
     * 관리자가 한 일에는 늘 남는다(접속기록의 접속지). 회원과 비회원이 한 일에는 남기지 않는다: 감사 로그는 3년 동안 남고, 회원·비회원의 접속지를 그만큼 보관할 근거가 없다. 관리자 계정에 대한 시도와
     * 차단한 접속처럼 접속지가 있어야 보안 대응을 할 수 있는 코어의 작업만 {@code true}를 돌려준다. {@code true}로 바꾸면 개인정보 처리방침에도 그 사실을 적어야 한다.
     */
    default boolean keepsClientInfoOfNonAdmins() {
        return false;
    }
}
