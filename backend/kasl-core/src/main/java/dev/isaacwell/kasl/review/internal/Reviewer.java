package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;

/**
 * 점검 기록에 적는 점검자. 기록 시점의 표시 이름과 역할을 그대로 남긴다.
 */
public record Reviewer(long id, String name, String role) {

    /** 지금 로그인한 관리자로 만든다. */
    public static Reviewer of(AdminPrincipal admin) {
        return new Reviewer(admin.id(), admin.displayName(), admin.roleName());
    }
}
