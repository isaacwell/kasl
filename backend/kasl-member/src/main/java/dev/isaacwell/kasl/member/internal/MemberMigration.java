package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.db.ModuleMigration;

/**
 * 회원 모듈의 스키마 변경 등록. {@code META-INF/spring.factories}에 적혀 있어 {@code migrate} 모드가 빈 없이 찾는다.
 *
 * <p>
 * 변경 파일은 {@code classpath:db/kasl-member}, 이력 테이블은 {@code kasl.schema_history_member}다.
 */
public final class MemberMigration implements ModuleMigration {

    /** 모듈 이름. */
    public static final String NAME = "member";

    /** 실행 순서. 회원 콘텐츠를 가진 다른 모듈이 회원 테이블을 참조할 수 있게 게시판보다 앞에 둔다. */
    public static final int ORDER = 50;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return ORDER;
    }
}
