package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.ModuleMigration;
import org.springframework.util.ClassUtils;

/**
 * 댓글 모듈의 스키마 변경 등록. {@code META-INF/spring.factories}에 적혀 있어 {@code migrate} 모드가 빈 없이 찾는다.
 */
public final class CommentMigrations {

    private CommentMigrations() {
    }

    /**
     * 댓글 테이블({@code db/kasl-comment}, 이력 {@code kasl.schema_history_comment}). 코어 테이블만 가리키므로 회원·게시판 모듈과 순서가 상관없지만 그 뒤에
     * 둔다.
     */
    public static final class Comment implements ModuleMigration {

        /** 실행 순서. */
        public static final int ORDER = 300;

        @Override
        public String name() {
            return "comment";
        }

        @Override
        public int order() {
            return ORDER;
        }
    }

    /**
     * 회원 연결({@code db/kasl-comment-member}, 이력 {@code kasl.schema_history_comment_member}). {@code kasl.member}와
     * {@code kasl.comment}를 가리키므로 둘 다 만든 뒤에 돌고, 회원 모듈이 클래스패스에 있을 때만 적용한다.
     */
    public static final class CommentMember implements ModuleMigration {

        /** 실행 순서. 댓글 테이블 뒤. */
        public static final int ORDER = 310;

        /** 회원 모듈이 있는지 알아보는 클래스. */
        static final String MEMBER_CLASS = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration";

        @Override
        public String name() {
            return "comment_member";
        }

        @Override
        public int order() {
            return ORDER;
        }

        @Override
        public String location() {
            return KaslSchema.CORE_LOCATION + "-comment-member";
        }

        @Override
        public boolean enabled() {
            return ClassUtils.isPresent(MEMBER_CLASS, CommentMigrations.class.getClassLoader());
        }
    }
}
