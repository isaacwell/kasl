package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 어떤 사람의 개인정보를 처리하는지. 개인정보를 국외로 이전하는 사이트의 처리방침이 이전의 근거를 이 값에 따라 적는다(「개인정보 보호법」 제28조의8 ①). 한 기능이 두 경우를 모두 처리하면
 * {@link PersonalDataProcessing}을 둘로 나눠 선언한다.
 */
public enum ProcessingSubjects {

    /** 이 사이트를 이용하면서 자기 정보를 낸 사람(회원, 신청한 방문자). 사이트에 접속한 때부터 사이트 이용계약이 있으므로 이전의 근거는 그 계약의 이행을 위한 처리위탁·보관(3호)이다. */
    SITE_USERS("site-users"),

    /**
     * 자기 정보를 이 사이트에 직접 내지 않은 사람(관리자가 등록한 직원·교인의 명부, 신청서에 적힌 다른 사람). 사이트 이용계약이 없어 처리방침이 계약을 근거로 적지 않고, 국외로 이전된다는 사실만
     * 적는다.
     */
    OTHER_PEOPLE("other-people");

    private final String code;

    ProcessingSubjects(String code) {
        this.code = code;
    }

    /** 처리방침의 사실에 적는 값. */
    @ModuleApi
    public String code() {
        return code;
    }
}
