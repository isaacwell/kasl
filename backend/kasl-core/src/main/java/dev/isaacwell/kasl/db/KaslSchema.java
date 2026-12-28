package dev.isaacwell.kasl.db;

import java.util.List;

/**
 * 모든 사이트에서 같은 DB 스키마 이름과 역할의 기본 이름.
 *
 * <p>
 * 스키마 이름은 사이트마다 바꾸지 않으므로 스크립트와 문서가 사이트마다 같다. 사이트 구분은 DB 이름(사이트 코드)으로 한다.
 */
public final class KaslSchema {

    /** 코어와 선택 모듈의 테이블이 있는 스키마. */
    public static final String KASL = "kasl";

    /** 감사 로그, 봉인, 점검 기록이 있는 스키마. {@code app}은 열을 지정한 INSERT와 SELECT만 할 수 있다. */
    public static final String KASL_AUDIT = "kasl_audit";

    /** 사이트 기능의 테이블이 있는 스키마. JPA의 기본 스키마다. */
    public static final String SITE = "site";

    /**
     * 보존 스키마. 영장·법원 명령이나 법령상 보존 의무로 보류를 걸 때 뜬 사본을 운영 데이터와 따로 둔다(개인정보 보호법 제21조 ③). {@code app}은 읽기·쓰기, {@code backup}은
     * 읽기만 하고, {@code ops}(운영자 직접 접속)는 권한이 없다. 부트스트랩 SQL이 만든다.
     */
    public static final String KASL_RETAINED = "kasl_retained";

    /**
     * 스키마 소유자의 기본 이름. 스키마 변경 단계에서만 쓴다. 사이트가 역할 이름의 접두어({@code kasl.db.role-prefix})를 정하면 그 접두어를 붙인 이름이 실제
     * 이름이다({@link DbRoles}).
     */
    public static final String ROLE_MIGRATOR = "migrator";

    /** 앱 실행 계정의 기본 이름. 객체를 만들 수 없다. */
    public static final String ROLE_APP = "app";

    /** 덤프 전용 읽기 계정의 기본 이름. */
    public static final String ROLE_BACKUP = "backup";

    /** 운영자가 직접 접속할 때 쓰는 계정의 기본 이름. */
    public static final String ROLE_OPS = "ops";

    /**
     * 역할과 스키마를 처음 만드는 SQL의 클래스패스 위치. DB를 만든 직후 superuser가 한 번 실행한다. 사이트 설치 스크립트와 테스트가 같은 파일을 쓴다.
     */
    public static final String BOOTSTRAP_SQL = "db/bootstrap/bootstrap.sql";

    /** 코어 스키마 변경 파일의 클래스패스 위치. */
    public static final String CORE_LOCATION = "db/kasl";

    /** 코어 스키마 변경의 이력 테이블({@code kasl} 스키마). */
    public static final String CORE_HISTORY_TABLE = "schema_history";

    /** 사이트 스키마 변경 파일의 클래스패스 위치. */
    public static final String SITE_LOCATION = "db/site";

    /** 사이트 스키마 변경의 이력 테이블({@code site} 스키마). */
    public static final String SITE_HISTORY_TABLE = "flyway_schema_history";

    /**
     * 덤프에서 빼는 테이블의 목록({@code kasl} 스키마). 여기에 적힌 테이블은 {@code backup} 역할이 읽지 못하고 덤프에 행이 담기지 않는다. 스키마 변경 파일이 SQL 함수
     * {@link #BACKUP_EXCLUDE_FUNCTION}으로만 넣는다.
     */
    public static final String BACKUP_EXCLUSION_TABLE = "backup_exclusion";

    /**
     * 테이블 하나를 덤프에서 빼는 SQL 함수. 스키마 변경 파일에서 {@code SELECT kasl.backup_exclude('site.visit_token');}처럼 부른다. 잃어도 되는 일회성
     * 데이터(세션, 일회용 토큰, 횟수 제한 카운터)에만 쓴다.
     */
    public static final String BACKUP_EXCLUDE_FUNCTION = "kasl.backup_exclude";

    /**
     * 덤프에서 꼭 빠져 있어야 하는 테이블(스키마 이름 포함): 관리자 세션. 세션 id가 평문으로 있어, {@code backup}이 읽을 수 있으면 살아 있는 세션을 가져갈 수 있다. 이 테이블이
     * 목록({@link #BACKUP_EXCLUSION_TABLE})에서 빠지면 {@link SchemaInspector}가 위반으로 잡는다.
     */
    public static final List<String> BACKUP_UNREADABLE_TABLES = List.of("kasl.spring_session",
            "kasl.spring_session_attributes");

    private KaslSchema() {
    }
}
