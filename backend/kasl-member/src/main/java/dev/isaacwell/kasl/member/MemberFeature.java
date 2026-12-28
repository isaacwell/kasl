package dev.isaacwell.kasl.member;

/**
 * 회원 모듈이 코어에 등록하는 이름들과 공개 화면의 주소.
 */
public final class MemberFeature {

    /** 회원 관리 메뉴의 키("개인정보 처리" 메뉴). */
    public static final String MENU = "members";

    /** 감사 기록의 대상 종류, 정보주체 참조의 머리({@code member:<id>}). */
    public static final String MEMBER_TYPE = "member";

    /** 비밀번호 재설정 링크가 가리키는 공개 화면의 경로. */
    public static final String RESET_PASSWORD_PAGE = "/member/reset-password";

    /** 초대 링크가 가리키는 공개 화면의 경로. */
    public static final String INVITE_PAGE = "/member/invite";

    /** 개인정보 이용·제공 내역 통지 메일의 "이 통지를 받지 않기" 링크가 가리키는 공개 화면의 경로. */
    public static final String USAGE_NOTICE_PAGE = "/member/usage-notice";

    /** 이용약관의 공개 화면. 정지·해지를 알리는 메일이 링크로 넣는다. */
    public static final String TERMS_PAGE = "/terms";

    /** 내 정보 화면. */
    public static final String ME_PAGE = "/member/me";

    /** 내 정보의 "문의와 기록" 탭(개인정보 제공 기록을 보는 곳). 이용·제공 내역 통지 메일이 고르면 링크로 넣는다. */
    public static final String ME_RECORDS_PAGE = ME_PAGE + "?tab=records";

    /**
     * 로그인 화면의 경로. 회원 공개 화면은 {@code /api/member/**}의 응답이 401이면 이 화면으로 보내고, 돌아올 주소를 쿼리 {@link #LOGIN_NEXT_PARAMETER}에
     * 싣는다.
     */
    public static final String LOGIN_PAGE = "/member/login";

    /** 로그인한 뒤 돌아갈 주소(사이트 안의 경로)를 싣는 쿼리 이름. */
    public static final String LOGIN_NEXT_PARAMETER = "next";

    /**
     * 소셜 로그인 제공자가 사용자를 돌려보내는 공개 화면의 경로(뒤에 {@code /<제공자>}가 붙는다). 화면은 쿼리의 {@code code}·{@code state}를 회원 API에 보낸다.
     */
    public static final String SOCIAL_CALLBACK_PAGE = "/member/social/callback";

    private MemberFeature() {
    }

    /**
     * 정보주체 참조를 만든다. 감사 로그에는 이메일이 아니라 이 값만 남는다.
     */
    public static String subjectRef(long memberId) {
        return MEMBER_TYPE + ":" + memberId;
    }
}
