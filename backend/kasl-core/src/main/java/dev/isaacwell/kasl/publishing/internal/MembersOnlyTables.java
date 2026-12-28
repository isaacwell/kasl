package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 회원만 보는 글을 담은 테이블과, 공개 노출 범위({@link PublicExposure}) 안에서 그 테이블을 읽는 SQL을 막는 검사.
 *
 * <p>
 * 테이블은 두 곳에서 모은다: 회원만 보는 콘텐츠 종류({@code ContentType.of(…).membersOnly(…)}, 엔티티의 테이블)와, 코어 밖의 모듈이 알리는 회원 전용
 * 대상({@link Source}: 신고 모듈이 회원 전용 신고 대상의 {@code visibility()}를 알린다). 사이트는 공개
 * API({@code ContentVisibility.membersOnly(권한 판단, 테이블, …)})로만 적는다.
 *
 * <p>
 * 검사({@link #check})는 JDBC 층({@link MembersOnlyDataSource})이 SQL을 DB로 보내기 전에 부른다. 범위 밖이면 아무것도 보지 않는다. 막으면 ERROR 로그에 종류와
 * 고치는 법을 남기고 {@link MembersOnlyExposureException}(없는 글과 같은 404)을 던진다.
 */
public final class MembersOnlyTables {

    private static final Logger log = LoggerFactory.getLogger(MembersOnlyTables.class);

    private static final String SITE_SCHEMA = "site";

    private final ObjectProvider<ContentTypes> types;

    private final ObjectProvider<Source> sources;

    private volatile @Nullable Snapshot snapshot;

    /**
     * @param types
     *            등록된 콘텐츠 종류. 처음 쓸 때 꺼낸다(데이터 소스보다 늦게 만들어진다)
     * @param sources
     *            코어 밖의 모듈이 알리는 회원 전용 대상
     */
    public MembersOnlyTables(ObjectProvider<ContentTypes> types, ObjectProvider<Source> sources) {
        this.types = types;
        this.sources = sources;
    }

    /**
     * 공개 노출 범위 안이면 SQL이 회원만 보는 글의 테이블을 가리키는지 보고, 가리키면 막는다.
     *
     * @param sql
     *            DB로 보낼 SQL
     * @throws MembersOnlyExposureException
     *             범위 안에서 회원만 보는 글의 테이블을 읽으려 할 때
     */
    public void check(String sql) {
        if (!PublicExposure.active()) {
            return;
        }
        for (Guarded entry : snapshot().guarded()) {
            if (entry.pattern()
                    .matcher(sql)
                    .find()) {
                log.error(
                        "회원만 보는 글 '{}'의 테이블({})을 공개 노출 경로(공개 API의 읽기, /api 밖의 요청, 첫 HTML, sitemap, RSS)에서 읽으려 해 막았습니다(404). "
                                + "글의 API는 /api/member/**에, 화면 주소는 MemberOnlyPages로 두고 sitemap·RSS에 넣지 않습니다. 범위 밖에서 읽어 캐시한 값을 "
                                + "공개 경로에 내지 않습니다",
                        entry.type(),
                        entry.table());
                throw new MembersOnlyExposureException(entry.type());
            }
        }
    }

    /**
     * 그 종류(콘텐츠 종류, 신고 대상)가 회원만 보는 글인지. 파일 소유자 종류가 같은 이름이면 그 파일을 공개하지 않는다.
     */
    public boolean membersOnlyType(String type) {
        return snapshot().types()
                .contains(type);
    }

    /**
     * 회원만 보는 글의 테이블과 그것을 적은 종류. 테이블이 DB에 있는지, 보관 성격 선언이 있는지 맞춰 보는 시작 검사가 읽는다.
     *
     * @return 테이블(스키마를 붙인 이름)에서 종류로
     */
    public Map<String, String> tables() {
        Map<String, String> tables = new LinkedHashMap<>();
        for (Guarded entry : snapshot().guarded()) {
            tables.put(entry.table(), entry.type());
        }
        return tables;
    }

    private Snapshot snapshot() {
        Snapshot current = snapshot;
        if (current == null) {
            List<Guarded> guarded = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            Set<String> names = new LinkedHashSet<>();
            ContentTypes registered = types.getIfAvailable();
            if (registered != null) {
                for (ContentType<?> type : registered.all()) {
                    add(guarded, seen, names, type.type(), type.visibility());
                }
            }
            sources.orderedStream()
                    .forEach(source -> source.visibilities()
                            .forEach((type, visibility) -> add(guarded, seen, names, type, visibility)));
            current = new Snapshot(List.copyOf(guarded), Set.copyOf(names));
            snapshot = current;
        }
        return current;
    }

    private static void add(List<Guarded> guarded, Set<String> seen, Set<String> names, String type,
            ContentVisibility visibility) {
        if (!visibility.membersOnly()) {
            return;
        }
        names.add(type);
        for (String table : visibility.tables()) {
            if (seen.add(table)) {
                guarded.add(new Guarded(type, table, tablePattern(table)));
            }
        }
    }

    /**
     * SQL에서 그 테이블을 가리키는 이름을 찾는 식. 스키마를 붙인 이름({@code site.notice}, 따옴표 포함)과, 기본 스키마({@code site}, 앱 계정의
     * {@code search_path})의 테이블이면 스키마 없는 이름도 찾는다. 다른 이름의 일부(열 {@code x.notice}, {@code notice_file})는 찾지 않는다.
     */
    static Pattern tablePattern(String table) {
        int dot = table.indexOf('.');
        String schema = table.substring(0, dot);
        String name = table.substring(dot + 1);
        String qualified = "\"?" + Pattern.quote(schema) + "\"?\\s*\\.\\s*\"?" + Pattern.quote(name) + "\"?";
        String bare = "\"?" + Pattern.quote(name) + "\"?";
        String body = schema.equals(SITE_SCHEMA) ? "(?:" + qualified + "|" + bare + ")" : qualified;
        return Pattern.compile("(?<![\\w$.\"])" + body + "(?![\\w$])", Pattern.CASE_INSENSITIVE);
    }

    /**
     * 코어 밖의 모듈이 회원 전용 대상을 알리는 길(코어 내부). 신고 모듈이 신고 대상의 공개 범위를 넘긴다. 사이트는 쓰지 않는다(신고 대상의 {@code visibility()}가 그 한 곳이다).
     */
    @FunctionalInterface
    public interface Source {

        /**
         * 종류 이름에서 그 공개 범위로. 누구나 보는 것이 섞여 있어도 된다(회원 전용만 쓴다).
         */
        Map<String, ContentVisibility> visibilities();
    }

    private record Guarded(String type, String table, Pattern pattern) {
    }

    private record Snapshot(List<Guarded> guarded, Set<String> types) {
    }
}
