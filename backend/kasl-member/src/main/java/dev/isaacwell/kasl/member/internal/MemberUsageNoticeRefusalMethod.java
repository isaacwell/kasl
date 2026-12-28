package dev.isaacwell.kasl.member.internal;

/**
 * 개인정보 이용·제공 내역 통지의 거부를 받은 방법. 시행령 제15조의3 ② 1호는 거부한 정보주체를 통지에서 빼게 하지만 거부의 방법은 정하지 않았다. 그래서 어떤 방법으로 받은 거부도 따르고, 관리자가 대신
 * 적은 것은 받은 방법과 날을 함께 남긴다.
 */
public enum MemberUsageNoticeRefusalMethod {

    /** 회원이 로그인해 내 정보에서 골랐다. */
    SELF,

    /** 통지 메일의 "이 통지를 받지 않기" 링크로 골랐다. */
    MAIL_LINK,

    /** 전화로 받아 관리자가 적었다. */
    PHONE,

    /** 서면(우편·팩스 등)으로 받아 관리자가 적었다. */
    PAPER,

    /** 통지 메일에 답장으로 받아 관리자가 적었다. */
    EMAIL_REPLY,

    /** 방문해 밝힌 것을 관리자가 적었다. */
    VISIT,

    /** 그 밖의 방법. 관리자가 설명을 함께 적는다. */
    OTHER;

    /** 관리자가 대신 적을 때 고를 수 있는 방법인지. 본인이 직접 고르는 두 방법({@link #SELF}, {@link #MAIL_LINK})은 관리자가 고를 수 없다. */
    public boolean proxy() {
        return this != SELF && this != MAIL_LINK;
    }
}
