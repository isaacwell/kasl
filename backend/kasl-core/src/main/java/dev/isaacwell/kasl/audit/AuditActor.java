package dev.isaacwell.kasl.audit;

import org.jspecify.annotations.Nullable;

/**
 * 감사 기록의 행위자.
 *
 * @param type
 *            종류
 * @param id
 *            계정 id. 시스템이면 {@code null}
 * @param name
 *            기록 시점의 표시 이름(관리자 아이디, 예약 작업 이름 등). 계정이 나중에 지워져도 누가 했는지 남게 함께 저장한다
 */
public record AuditActor(AuditActorType type, @Nullable Long id, @Nullable String name) {

    /**
     * 이름 없는 시스템 행위자.
     */
    public static AuditActor system() {
        return new AuditActor(AuditActorType.SYSTEM, null, null);
    }

    /**
     * 이름을 붙인 시스템 행위자(예: {@code kasl-cmd}, 예약 작업 이름).
     */
    public static AuditActor system(String name) {
        return new AuditActor(AuditActorType.SYSTEM, null, name);
    }

    /**
     * 관리자 계정.
     */
    public static AuditActor admin(long id, String name) {
        return new AuditActor(AuditActorType.ADMIN, id, name);
    }

    /**
     * 회원 계정.
     */
    public static AuditActor member(long id, @Nullable String name) {
        return new AuditActor(AuditActorType.MEMBER, id, name);
    }
}
