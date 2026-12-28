package dev.isaacwell.kasl.db;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 사이트의 DB 역할 이름.
 *
 * <p>
 * 역할은 PostgreSQL 인스턴스(클러스터) 전체의 이름이라, 한 인스턴스에 KASL 사이트를 여럿 두려면 사이트마다 이름이 달라야 한다. 이름은 기본 이름
 * ({@code migrator}·{@code app}·{@code backup}·{@code ops}) 앞에 사이트가 정한 접두어를 붙인 것이다({@code kasl.db.role-prefix}, 예:
 * {@code demo_} → {@code demo_app}). 접두어를 비우면(기본) 기본 이름 그대로다.
 *
 * <p>
 * 같은 값을 쓰는 곳: 부트스트랩 SQL({@code SET kasl.role_prefix}), 스키마 변경 파일의 Flyway 자리표시자({@link #placeholders()}), 스키마 변경 실행기
 * ({@link KaslMigrator}), 권한 검사({@link SchemaInspector}), 서버 도구의 {@code DB_ROLE_PREFIX}(site.conf).
 *
 * @param prefix
 *            역할 이름의 접두어. 비우거나, 소문자로 시작해 밑줄로 끝나는 40자 이하의 소문자·숫자·밑줄
 */
public record DbRoles(String prefix) {

    /** 접두어의 모양. 서버 도구({@code common.sh})와 부트스트랩 SQL이 같은 규칙으로 본다. */
    public static final Pattern PREFIX = Pattern.compile("^([a-z][a-z0-9_]{0,38}_)?$");

    /** 스키마 변경 파일에서 {@code migrator} 역할의 이름을 가리키는 Flyway 자리표시자({@code ${migrator_role}}). */
    public static final String MIGRATOR_PLACEHOLDER = "migrator_role";

    /** 스키마 변경 파일에서 {@code app} 역할의 이름을 가리키는 Flyway 자리표시자({@code ${app_role}}). */
    public static final String APP_PLACEHOLDER = "app_role";

    /** 스키마 변경 파일에서 {@code backup} 역할의 이름을 가리키는 Flyway 자리표시자({@code ${backup_role}}). */
    public static final String BACKUP_PLACEHOLDER = "backup_role";

    /** 스키마 변경 파일에서 {@code ops} 역할의 이름을 가리키는 Flyway 자리표시자({@code ${ops_role}}). */
    public static final String OPS_PLACEHOLDER = "ops_role";

    /** 부트스트랩 SQL이 접두어를 읽는 세션 설정 이름. */
    public static final String BOOTSTRAP_SETTING = "kasl.role_prefix";

    /**
     * 값을 검증한다.
     */
    public DbRoles {
        if (!PREFIX.matcher(prefix)
                .matches()) {
            throw new IllegalArgumentException(
                    "DB 역할 이름의 접두어는 비우거나, 소문자로 시작해 밑줄(_)로 끝나는 40자 이하의 소문자·숫자·밑줄입니다: " + prefix);
        }
    }

    /**
     * 접두어 없는 기본 이름.
     */
    public static DbRoles defaults() {
        return new DbRoles("");
    }

    /** 스키마 소유자. 스키마 변경 단계에서만 쓴다. */
    public String migrator() {
        return prefix + KaslSchema.ROLE_MIGRATOR;
    }

    /** 앱 실행 계정. */
    public String app() {
        return prefix + KaslSchema.ROLE_APP;
    }

    /** 덤프 전용 읽기 계정. */
    public String backup() {
        return prefix + KaslSchema.ROLE_BACKUP;
    }

    /** 운영자가 직접 접속할 때 쓰는 계정. */
    public String ops() {
        return prefix + KaslSchema.ROLE_OPS;
    }

    /** 네 역할의 이름. */
    public List<String> all() {
        return List.of(migrator(), app(), backup(), ops());
    }

    /**
     * 스키마 변경 파일의 Flyway 자리표시자와 값. 파일은 역할 이름을 직접 쓰지 않고 {@code GRANT … TO ${app_role}}처럼 쓴다.
     */
    public Map<String, String> placeholders() {
        return Map.of(MIGRATOR_PLACEHOLDER, migrator(), APP_PLACEHOLDER, app(), BACKUP_PLACEHOLDER, backup(),
                OPS_PLACEHOLDER, ops());
    }

    /**
     * 부트스트랩 SQL 앞에 붙여 실행하는 문장. 부트스트랩 SQL은 이 세션 설정에서 접두어를 읽는다(없으면 기본 이름).
     */
    public String bootstrapPreamble() {
        return "SET " + BOOTSTRAP_SETTING + " = '" + prefix + "';\n";
    }
}
