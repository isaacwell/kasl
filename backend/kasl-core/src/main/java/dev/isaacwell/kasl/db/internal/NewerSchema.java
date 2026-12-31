package dev.isaacwell.kasl.db.internal;

import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.ModuleMigration;
import dev.isaacwell.kasl.db.SqlFragment;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.api.MigrationVersion;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * DB의 스키마가 이 앱보다 새 버전인지 이력 테이블로 판단한다. 새 버전이 스키마를 변경한 뒤 이전 버전의 앱이 다시 시작하는 경우(되돌리기, 배포 중의 재부팅)를 구분하는 데 사용한다.
 *
 * <p>
 * 코어, 선택 모듈, 사이트가 이력 테이블을 따로 사용하므로 이력마다 본다. 적용에 성공한 버전 가운데 이 앱의 클래스패스에 있는 가장 큰 버전보다 큰 것이 있으면 새 버전이다. 클래스패스에 없더라도 더 작은
 * 버전은 새 버전으로 보지 않는다(파일을 삭제했거나 다른 브랜치의 DB다).
 *
 * <p>
 * 이력에 새 버전이 있어도 그 묶음이 테이블을 만드는 스키마만 새 버전으로 본다: 코어는 KASL의 세 스키마, 선택 모듈은 자기 테이블을 두는 스키마 하나, 사이트는 {@code site}. 이 앱에 등록되지
 * 않은 모듈의 이력 테이블은 새 버전으로 보지 않는다. 새 버전이 모듈을 추가한 것인지, 사이트가 모듈을 제거하고 테이블을 남긴 것인지 이력만으로 구분할 수 없다.
 */
public final class NewerSchema {

    private static final Pattern FILE = Pattern.compile("V(.+?)__.*\\.sql");

    private NewerSchema() {
    }

    /**
     * 새 버전의 이력이 있는 묶음 하나.
     *
     * @param historyTable
     *            이력 테이블(스키마를 붙인 이름)
     * @param versions
     *            이 앱에 없는 새 버전
     * @param schemas
     *            그 묶음이 테이블을 만드는 스키마
     */
    public record Stage(String historyTable, List<String> versions, Set<String> schemas) {
    }

    /**
     * 새 버전의 이력이 있는 묶음. DB의 스키마가 이 앱과 같은 버전이면 비어 있다.
     *
     * @param jdbcClient
     *            DB. {@code app} 계정도 이력 테이블을 읽을 수 있다
     * @param modules
     *            이 앱에 등록된 선택 모듈
     */
    public static List<Stage> find(JdbcClient jdbcClient, List<ModuleMigration> modules) {
        List<Stage> found = new ArrayList<>();
        find(jdbcClient, KaslSchema.CORE_LOCATION, KaslSchema.KASL, KaslSchema.CORE_HISTORY_TABLE,
                Set.of(KaslSchema.KASL, KaslSchema.KASL_AUDIT, KaslSchema.KASL_RETAINED)).ifPresent(found::add);
        for (ModuleMigration module : modules) {
            find(jdbcClient, module.location(), module.schema(), module.historyTable(), Set.of(module.schema()))
                    .ifPresent(found::add);
        }
        find(jdbcClient, KaslSchema.SITE_LOCATION, KaslSchema.SITE, KaslSchema.SITE_HISTORY_TABLE,
                Set.of(KaslSchema.SITE)).ifPresent(found::add);
        return found;
    }

    private static Optional<Stage> find(JdbcClient jdbcClient, String location, String schema, String historyTable,
            Set<String> schemas) {
        Optional<MigrationVersion> latest = versions(location).stream()
                .max(MigrationVersion::compareTo);
        String name = schema + "." + historyTable;
        String table = SqlFragment.quoteIdentifier(schema) + "." + SqlFragment.quoteIdentifier(historyTable);
        if (latest.isEmpty() || !exists(jdbcClient, table)) {
            return Optional.empty();
        }
        List<String> newer = jdbcClient.sql("""
                SELECT version FROM %s WHERE success AND version IS NOT NULL ORDER BY installed_rank
                """.formatted(table))
                .query(String.class)
                .list()
                .stream()
                .filter(Objects::nonNull)
                .filter(version -> MigrationVersion.fromVersion(version)
                        .compareTo(latest.get()) > 0)
                .toList();
        return newer.isEmpty() ? Optional.empty() : Optional.of(new Stage(name, newer, schemas));
    }

    private static boolean exists(JdbcClient jdbcClient, String table) {
        return jdbcClient.sql("SELECT pg_catalog.to_regclass(:table) IS NOT NULL")
                .param("table", table)
                .query(Boolean.class)
                .single();
    }

    /** 클래스패스에 있는 스키마 변경 파일의 버전. */
    private static Set<MigrationVersion> versions(String location) {
        Set<MigrationVersion> versions = new TreeSet<>();
        try {
            for (Resource resource : new PathMatchingResourcePatternResolver(NewerSchema.class.getClassLoader())
                    .getResources("classpath*:" + location + "/**/V*__*.sql")) {
                String file = resource.getFilename();
                Matcher matcher = FILE.matcher(file == null ? "" : file);
                if (matcher.matches()) {
                    versions.add(MigrationVersion.fromVersion(matcher.group(1)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("스키마 변경 파일을 찾을 수 없습니다: " + location, e);
        }
        return versions;
    }
}
