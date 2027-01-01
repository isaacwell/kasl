package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.ModuleMigration;

/** 모의 결제의 테이블({@code db/kasl-commerce-mock}). {@code META-INF/spring.factories}에 등록되어 있다. */
public final class MockMigration implements ModuleMigration {

    /** 실행 순서. 주문·결제 테이블 뒤. */
    public static final int ORDER = 340;

    @Override
    public String name() {
        return "commerce_mock";
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public String location() {
        return KaslSchema.CORE_LOCATION + "-commerce-mock";
    }
}
