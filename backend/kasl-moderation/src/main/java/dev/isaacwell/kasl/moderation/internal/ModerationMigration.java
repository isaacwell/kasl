package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.db.ModuleMigration;

/**
 * 신고 모듈의 스키마 변경 등록. {@code META-INF/spring.factories}에 적혀 있어 {@code migrate} 모드가 빈 없이 찾는다.
 *
 * <p>
 * 변경 파일은 {@code classpath:db/kasl-moderation}, 이력 테이블은 {@code kasl.schema_history_moderation}이다. 회원 모듈의 스키마 변경이 신고 표
 * ({@code kasl.report})에 신고한 회원의 외래 키를 걸므로 회원 모듈보다 먼저 돈다.
 */
public final class ModerationMigration implements ModuleMigration {

    /** 모듈 이름. */
    public static final String NAME = "moderation";

    /** 실행 순서. 회원 모듈(50)보다 앞이다. */
    public static final int ORDER = 40;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return ORDER;
    }
}
