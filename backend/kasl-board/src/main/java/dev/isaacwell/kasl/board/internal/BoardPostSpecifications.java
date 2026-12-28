package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.html.BodyText;
import dev.isaacwell.kasl.publishing.PublishStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.domain.Specification;

/**
 * 게시글 목록의 조건. 게시판·분류·검색어가 모두 선택이라 조건을 조립한다. 검색 패턴은 {@code SearchPattern.contains}가 만든 값이다.
 */
public final class BoardPostSpecifications {

    private static final char ESCAPE = '\\';

    private BoardPostSpecifications() {
    }

    /**
     * 공개 목록: 그 언어의 공개 글. 검색은 제목과 본문의 글자를 본다.
     *
     * @param locale
     *            언어(BCP 47)
     * @param boardSlugs
     *            조회할 게시판의 주소 이름들. 사이트 설정에 있는 게시판만 준다
     * @param categoryId
     *            분류. {@code null}이면 가리지 않는다
     * @param pattern
     *            {@code LIKE} 패턴. {@code null}이면 검색하지 않는다
     */
    public static Specification<BoardPost> published(String locale, Collection<String> boardSlugs,
            @Nullable Long categoryId, @Nullable String pattern) {
        return (root, query, builder) -> {
            fetchPlacement(root, query);
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.equal(root.get("status"), PublishStatus.PUBLISHED));
            predicates.add(builder.equal(root.get("locale"), locale));
            predicates.add(root.get("board")
                    .get("slug")
                    .in(boardSlugs));
            if (categoryId != null) {
                predicates.add(builder.equal(root.get("category")
                        .get("id"), categoryId));
            }
            if (pattern != null) {
                predicates.add(builder.or(like(builder, root.get("title"), pattern),
                        like(builder, BodyText.expression(builder, root.get("body")), pattern)));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * 관리자 목록: 휴지통에 없는 글 전부(상태를 가리지 않는다). 검색은 제목을 본다.
     *
     * @param boardId
     *            게시판. {@code null}이면 모든 게시판
     * @param locale
     *            언어(BCP 47). {@code null}이면 모든 언어. 사이트 언어에서 꺼진 언어도 받는다(꺼진 언어의 글을 찾는 필터)
     * @param pattern
     *            {@code LIKE} 패턴. {@code null}이면 검색하지 않는다
     */
    public static Specification<BoardPost> admin(@Nullable Long boardId, @Nullable String locale,
            @Nullable String pattern) {
        return (root, query, builder) -> {
            fetchPlacement(root, query);
            List<Predicate> predicates = new ArrayList<>();
            if (locale != null) {
                predicates.add(builder.equal(root.get("locale"), locale));
            }
            if (boardId != null) {
                predicates.add(builder.equal(root.get("board")
                        .get("id"), boardId));
            }
            if (pattern != null) {
                predicates.add(like(builder, root.get("title"), pattern));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** 목록의 줄마다 게시판과 분류를 따로 읽지 않게 함께 읽는다. 개수를 세는 조회에는 붙이지 않는다. */
    private static void fetchPlacement(Root<BoardPost> root, @Nullable CriteriaQuery<?> query) {
        if (query == null) {
            return;
        }
        Class<?> resultType = query.getResultType();
        if (resultType == Long.class || resultType == long.class) {
            return;
        }
        root.fetch("board", JoinType.INNER);
        root.fetch("category", JoinType.LEFT);
    }

    private static Predicate like(CriteriaBuilder builder, Expression<String> value, String pattern) {
        return builder.like(builder.lower(value), builder.lower(builder.literal(pattern)), ESCAPE);
    }
}
