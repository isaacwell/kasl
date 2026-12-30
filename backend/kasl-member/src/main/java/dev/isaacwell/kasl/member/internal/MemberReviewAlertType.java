package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;
import dev.isaacwell.kasl.security.PermissionAction;
import org.jspecify.annotations.Nullable;

/**
 * 회원 모듈의 점검 알림 종류.
 */
public enum MemberReviewAlertType implements ReviewAlertType {

    /**
     * 승인을 기다리는 가입 신청이 있다. 30일 안에 처리하지 않으면 자동으로 파기된다. 회원 메뉴의 수정 권한이 있는 담당자도 승인할 수 있으므로 담당자의 대시보드에도 보인다.
     */
    APPROVAL_PENDING("member-approval-pending") {

        @Override
        public @Nullable String menu() {
            return MemberFeature.MENU;
        }

        @Override
        public PermissionAction menuAction() {
            return PermissionAction.UPDATE;
        }
    },

    /** 탈퇴 회원 콘텐츠의 야간 정리가 실패했다. 다음 날 다시 시도한다. */
    CONTENT_PURGE_FAILED("member-content-purge-failed"),

    /** 장기 미이용 파기의 때가 됐지만 처리 중인 신고의 당사자라 파기를 미룬 회원이 있다. 신고가 끝나면 파기된다. */
    PURGE_HELD_REPORT("member-purge-held-report"),

    /** 장기 미이용 기간이 지나도록 이용하지 않은 정지 회원이 있다. 자동으로 파기하지 않으므로 정지를 풀거나 탈퇴 처리한다. */
    SUSPENDED_DORMANT("member-suspended-dormant"),

    /**
     * 회원 사실이 민감정보인 사이트인데 별도 동의가 없는 회원이 있다. 운영 주체의 법적 성격이 "예"로 바뀌기 전에 가입한 회원이다. 동의를 다시 받을지, 그 회원의 정보를 어떻게 처리할지 정한다.
     */
    SENSITIVE_CONSENT_MISSING("member-sensitive-consent-missing");

    private final String code;

    private final String link;

    MemberReviewAlertType(String code) {
        this(code, MemberFeature.MENU);
    }

    MemberReviewAlertType(String code, String link) {
        this.code = code;
        this.link = link;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.member.review." + code;
    }

    @Override
    public String link() {
        return link;
    }
}
