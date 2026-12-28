package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Locale;

/**
 * 이용약관을 시행해 두어야 하는 까닭. 사이트 공개 준비와 점검 알림이 시행하기 전에 무엇이 막혀 있는지를 이것으로 알린다.
 */
@ModuleApi
public enum TermsPurpose {

    /** 시행해야 회원 가입을 받는다. */
    SIGNUP,

    /** 시행해야 비회원 댓글을 받는다. */
    GUEST,

    /** 시행해야 회원 가입과 비회원 댓글을 받는다. */
    BOTH,

    /** 물건이나 유료 서비스를 팔면 이용약관이 초기 화면의 표시 사항이다(전자상거래법 제10조 ① 5호). */
    SALES,

    /** 막힌 것은 없지만 신고·임시조치의 내용과 절차를 미리 약관에 밝혀야 한다(정보통신망법 제44조의2 ⑤). */
    TARGETS;

    /** 문구의 메시지 키에 붙는 이름(소문자). */
    public String suffix() {
        return name().toLowerCase(Locale.ROOT);
    }
}
