package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.core.BaseEntity;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.internal.SearchSql;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetFinder;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 등록 화면의 대상 찾기. 영역·모듈·사이트가 등록한 종류는 종류에 묶인 {@link RetentionHoldTargetSearch}로 찾고, 콘텐츠 종류는 그 테이블의 제목 열로 찾는다. 찾기 없는 종류는
 * 공개 API로 만들 수 없고, 찾기가 실제로 도는지는 시작할 때 본다({@link #verifySearches}). 화면은 번호를 직접 받지 않는다. 다른 화면도 같은 찾기를 쓴다
 * ({@link RetentionHoldTargetFinder}).
 */
public class RetentionHoldTargets implements RetentionHoldTargetFinder {

    private static final String CONTENT_STATUS = "kasl.retention.target.content.";

    private final RetentionHoldOperations holds;

    private final Supplier<List<ContentType<?>>> contentTypes;

    private final JdbcClient jdbcClient;

    /**
     * @param holds
     *            자동 삭제 보류(등록된 종류)
     * @param contentTypes
     *            콘텐츠 종류. 쓸 때마다 꺼낸다
     * @param jdbcClient
     *            콘텐츠 테이블을 읽는다
     */
    public RetentionHoldTargets(RetentionHoldOperations holds, Supplier<List<ContentType<?>>> contentTypes,
            JdbcClient jdbcClient) {
        this.holds = holds;
        this.contentTypes = contentTypes;
        this.jdbcClient = jdbcClient;
    }

    @Override
    public PageResponse<RetentionHoldCandidate> search(String type, String query, PageRequestParams page) {
        RetentionHoldType known = searchableType(type).orElseThrow(NotFoundException::new);
        return searchOf(known).search(RetentionHoldTargetSearch.checked(query), page);
    }

    /**
     * 종류마다의 찾기가 실제 DB에서 도는지 본다. 웹 앱이 시작할 때 부른다.
     *
     * @throws IllegalStateException
     *             돌지 않거나 읽는 열이 맞지 않는 찾기가 있을 때
     */
    public void verifySearches() {
        for (RetentionHoldType type : holds.types()) {
            try {
                type.search()
                        .ifPresent(RetentionHoldTargetSearch::verify);
            } catch (IllegalStateException e) {
                throw new IllegalStateException("자동 삭제 보류의 종류 " + type.type()
                        + "의 대상 찾기(RetentionHoldTargetSearch)를 사용할 수 없습니다. " + e.getMessage(), e);
            }
        }
    }

    /**
     * 등록한 종류의 이름이 겹치지 않는지 본다. 겹치면 하나만 쓰여 다른 종류의 보류가 지켜지지 않는다.
     *
     * @param registered
     *            영역·모듈·사이트가 등록한 종류
     * @throws IllegalStateException
     *             이름이 겹치거나 코어가 쓰는 이름일 때
     */
    public static void requireDistinctTypes(List<RetentionHoldType> registered) {
        Set<String> types = new HashSet<>(Set.of(RetentionHoldOperations.ACCESS_LOG_TYPE));
        for (RetentionHoldType type : registered) {
            if (!types.add(type.type())) {
                throw new IllegalStateException("같은 이름의 자동 삭제 보류 종류가 두 번 등록됐거나 KASL이 사용하는 이름입니다: " + type.type()
                        + ". RetentionHoldType 빈마다 다른 이름을 사용하세요");
            }
        }
    }

    @Override
    public boolean searchable(String type) {
        return searchableType(type).isPresent();
    }

    @Override
    public boolean requiresReauth(String type) {
        return searchableType(type).filter(known -> known.reauth() == HoldTargetReauth.REQUIRED)
                .isPresent();
    }

    @Override
    public Optional<RetentionHoldCandidate> find(String type, long id) {
        if (id < 1) {
            return Optional.empty();
        }
        return searchableType(type).flatMap(known -> searchOf(known).find(id));
    }

    /** 찾을 수 있는 보류 종류: 찾기가 묶인 종류나 콘텐츠 종류. 접속 로그처럼 대상으로 정하지 않는 종류는 뺀다. */
    private Optional<RetentionHoldType> searchableType(String type) {
        return holds.types()
                .stream()
                .filter(candidate -> candidate.type()
                        .equals(type))
                .filter(candidate -> candidate.search()
                        .isPresent()
                        || content(type).isPresent())
                .findFirst();
    }

    private RetentionHoldTargetSearch searchOf(RetentionHoldType type) {
        return type.search()
                .orElseGet(() -> new ContentSearch(jdbcClient, content(type.type()).orElseThrow(
                        NotFoundException::new)));
    }

    private Optional<ContentType<?>> content(String type) {
        return contentTypes.get()
                .stream()
                .filter(content -> content.type()
                        .equals(type))
                .findFirst();
    }

    /** 콘텐츠 종류의 찾기: 제목 열로 찾고 만든 날과 공개 상태를 보인다. 글쓴이는 관리자라 보이지 않는다. */
    private static final class ContentSearch implements RetentionHoldTargetSearch {

        private final SearchSql sql;

        ContentSearch(JdbcClient jdbcClient, ContentType<?> content) {
            // 테이블과 열의 이름은 등록할 때 형식을 검사했다(ContentType)
            SqlFragment title = SqlFragment.identifier(content.titleColumn());
            SqlFragment created = BaseEntity.class.isAssignableFrom(content.entityClass())
                    ? SqlFragment.of("t.created_at")
                    : SqlFragment.of("CAST(NULL AS date)");
            this.sql = new SearchSql(jdbcClient, SqlFragment.format("""
                    SELECT t.id, t.%1$s AS label, %2$s AS date, %3$s AS status
                      FROM %4$s t
                     WHERE t.%1$s ILIKE :pattern ESCAPE '\\' OR t.id = :id
                    """, title, created, status(content), SqlFragment.identifier(content.table())), Set.of("status"));
        }

        private static SqlFragment status(ContentType<?> content) {
            SqlFragment own = content.publishable()
                    ? SqlFragment.of("'" + CONTENT_STATUS + "' || t.status")
                    : SqlFragment.of("CAST(NULL AS text)");
            return content.trashable()
                    ? SqlFragment.format("CASE WHEN t.deleted_at IS NOT NULL THEN '" + CONTENT_STATUS
                            + "TRASHED' ELSE %s END", own)
                    : own;
        }

        @Override
        public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
            return sql.page(Map.of("pattern", SearchSql.containing(query), "id", SearchSql.idOf(query)), page,
                    (result, row) -> read(result));
        }

        @Override
        public Optional<RetentionHoldCandidate> find(long id) {
            return sql.find(id, Map.of("pattern", SearchSql.containing(String.valueOf(id)), "id", id),
                    (result, row) -> read(result));
        }

        private static RetentionHoldCandidate read(ResultSet result) throws SQLException {
            String label = result.getString("label");
            return new RetentionHoldCandidate(result.getLong("id"), label == null ? "" : label, null,
                    SearchSql.date(result), result.getString("status"), null);
        }
    }
}
