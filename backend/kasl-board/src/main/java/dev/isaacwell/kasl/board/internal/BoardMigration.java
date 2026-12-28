package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.db.ModuleMigration;

/**
 * 기본 게시판의 스키마 변경 등록. {@code META-INF/spring.factories}에 적혀 있어 {@code migrate} 모드가 빈 없이 찾는다.
 *
 * <p>
 * 변경 파일은 {@code classpath:db/kasl-board}, 이력 테이블은 {@code kasl.schema_history_board}다.
 */
public final class BoardMigration implements ModuleMigration {

    /** 모듈 이름. */
    public static final String NAME = "board";

    /** 실행 순서. 다른 모듈의 테이블을 참조하지 않으므로 앞쪽 값이다. */
    public static final int ORDER = 100;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return ORDER;
    }
}
