package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.ModuleMigration;
import org.springframework.util.ClassUtils;

/**
 * 주문·결제 모듈의 스키마 변경 두 묶음. {@code META-INF/spring.factories}에 등록되어 있다.
 */
public final class CommerceMigrations {

    private CommerceMigrations() {
    }

    /** 주문·결제 테이블({@code db/kasl-commerce}, 이력 {@code kasl.schema_history_commerce}). 다른 모듈의 테이블을 참조하지 않는다. */
    public static final class Commerce implements ModuleMigration {

        /** 실행 순서. */
        public static final int ORDER = 320;

        @Override
        public String name() {
            return "commerce";
        }

        @Override
        public int order() {
            return ORDER;
        }
    }

    /**
     * 주문과 회원의 연결({@code db/kasl-commerce-member}, 이력 {@code kasl.schema_history_commerce_member}). {@code kasl.member}를
     * 참조하므로 회원 모듈이 클래스패스에 있을 때만 적용한다.
     */
    public static final class CommerceMember implements ModuleMigration {

        /** 실행 순서. 주문 테이블 뒤. */
        public static final int ORDER = 330;

        /** 회원 모듈이 있는지 확인하는 클래스. */
        static final String MEMBER_CLASS = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration";

        @Override
        public String name() {
            return "commerce_member";
        }

        @Override
        public int order() {
            return ORDER;
        }

        @Override
        public String location() {
            return KaslSchema.CORE_LOCATION + "-commerce-member";
        }

        @Override
        public boolean enabled() {
            return ClassUtils.isPresent(MEMBER_CLASS, CommerceMigrations.class.getClassLoader());
        }
    }
}
