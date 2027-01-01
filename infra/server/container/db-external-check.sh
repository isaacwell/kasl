#!/bin/bash
# db-external-check.sh — DBA가 운영하는 PostgreSQL이 KASL의 조건을 갖췄는지 본다 (PostgreSQL 이미지 안에서 실행, 아무것도 바꾸지 않는다)
# kasl-db-check가 부른다. docs/site-guide/external-postgresql.md "DBA가 갖출 것"
#
# 환경: KASL_SITE, PGHOST, PGPORT, PGDATABASE, PGSSLMODE, (verify-*면) PGSSLROOTCERT, KASL_CHECK_ROLES(공백으로 나눈 역할의 종류:
#       app migrator backup), KASL_DB_ROLE_PREFIX(역할 이름의 접두어, site.conf의 DB_ROLE_PREFIX. 비우면 접두어 없는 이름)
# 비밀 값: /run/kasl/secrets/role-<역할의 종류> (그 역할의 비밀번호)
# 출력: 한 줄에 하나씩 "[확인] …", "[경고] …", "[문제] …". 문제가 있으면 1로 끝난다. 비밀번호와 데이터는 찍지 않는다.
set -uo pipefail

site="${KASL_SITE:?}"
prefix="${KASL_DB_ROLE_PREFIX:-}"
problems=0
if [[ -n "$prefix" && ! "$prefix" =~ ^[a-z][a-z0-9_]{0,38}_$ ]]; then
    printf '[문제] 역할 이름의 접두어(DB_ROLE_PREFIX)의 형식이 올바르지 않습니다: %s\n' "$prefix"
    exit 1
fi
export PGCONNECT_TIMEOUT="${PGCONNECT_TIMEOUT:-10}"

say() {
    case "$1" in
        ok) printf '[확인] %s\n' "$2" ;;
        warn) printf '[경고] %s\n' "$2" ;;
        *)
            printf '[문제] %s\n' "$2"
            problems=$((problems + 1))
            ;;
    esac
}

# 역할(종류)로 접속해 SQL을 실행한다. 결과의 각 줄은 "ok|warn|bad<TAB>설명"이다
run_as() {
    local role="$prefix$1" sql="$2" file="/run/kasl/secrets/role-$1"
    [[ -r "$file" ]] || {
        say bad "$role: 비밀번호 secret이 없습니다"
        return 1
    }
    PGPASSWORD="$(cat "$file")" PGUSER="$role" psql --no-psqlrc --quiet --tuples-only --no-align \
        --field-separator=$'\t' --set ON_ERROR_STOP=1 --command "$sql" 2>&1
}

report() {
    local role="$1" output="$2" code="$3" kind message
    if ((code != 0)); then
        # 접속 오류에는 주소와 이유만 들어간다(비밀번호는 들어가지 않는다)
        say bad "$role 역할로 접속하지 못했습니다: $(tr '\n' ' ' <<<"$output" | head -c 300)"
        return
    fi
    while IFS=$'\t' read -r kind message; do
        [[ -n "$kind" ]] || continue
        say "$kind" "$message"
    done <<<"$output"
}

# --- app: 연결, 버전, 인코딩, 권한 ---------------------------------------------------
read -r -d '' app_sql <<'SQL'
SELECT CASE WHEN s.ssl THEN 'ok' ELSE 'bad' END,
       'app: TLS ' || CASE WHEN s.ssl THEN s.version || ' ' || s.cipher ELSE '없음(암호화되지 않은 연결)' END
  FROM pg_catalog.pg_stat_ssl s WHERE s.pid = pg_catalog.pg_backend_pid()
UNION ALL
SELECT CASE WHEN v BETWEEN 180000 AND 189999 THEN 'ok' WHEN v >= 190000 THEN 'warn' ELSE 'bad' END,
       'PostgreSQL ' || pg_catalog.current_setting('server_version')
       || CASE WHEN v < 180000 THEN ' (18 이상이어야 합니다)' WHEN v >= 190000 THEN ' (KASL은 18에서 테스트했습니다)' ELSE '' END
  FROM (SELECT pg_catalog.current_setting('server_version_num')::int AS v) x
UNION ALL
SELECT CASE WHEN pg_catalog.pg_encoding_to_char(d.encoding) = 'UTF8' THEN 'ok' ELSE 'bad' END,
       'DB ' || d.datname || ': 인코딩 ' || pg_catalog.pg_encoding_to_char(d.encoding)
  FROM pg_catalog.pg_database d WHERE d.datname = pg_catalog.current_database()
UNION ALL
SELECT CASE WHEN d.datlocprovider = 'b' AND d.datlocale = 'C.UTF-8' THEN 'ok' ELSE 'warn' END,
       'DB 로캘: ' || CASE d.datlocprovider WHEN 'b' THEN 'builtin' WHEN 'i' THEN 'icu' ELSE 'libc' END
       || ' ' || coalesce(d.datlocale, d.datcollate)
       || CASE WHEN d.datlocprovider = 'b' AND d.datlocale = 'C.UTF-8' THEN ''
               ELSE ' (KASL은 builtin C.UTF-8에서 테스트했습니다. 정렬 순서가 다를 수 있습니다)' END
  FROM pg_catalog.pg_database d WHERE d.datname = pg_catalog.current_database()
UNION ALL
SELECT CASE WHEN r.rolsuper OR r.rolcreaterole OR r.rolcreatedb OR r.rolreplication OR r.rolbypassrls
            THEN 'bad' ELSE 'ok' END,
       'app: 특권 없음(superuser, CREATEROLE, CREATEDB, REPLICATION, BYPASSRLS)'
       || CASE WHEN r.rolsuper OR r.rolcreaterole OR r.rolcreatedb OR r.rolreplication OR r.rolbypassrls
               THEN '이 아닙니다' ELSE '' END
  FROM pg_catalog.pg_roles r WHERE r.rolname = current_user
UNION ALL
SELECT CASE WHEN count(*) = 0 THEN 'ok' ELSE 'bad' END,
       'app: 다른 역할의 권한을 받지 않았습니다' || CASE WHEN count(*) = 0 THEN ''
           ELSE ' (받은 역할: ' || string_agg(g.rolname, ', ') || ')' END
  FROM pg_catalog.pg_auth_members m
  JOIN pg_catalog.pg_roles g ON g.oid = m.roleid
 WHERE m.member = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
UNION ALL
SELECT CASE WHEN c OR t THEN 'bad' ELSE 'ok' END,
       'app: DB에 CREATE·TEMPORARY 권한이 없습니다' || CASE WHEN c OR t THEN '(있습니다. bootstrap.sql의 2번)' ELSE '' END
  FROM (SELECT pg_catalog.has_database_privilege(current_database(), 'CREATE') AS c,
               pg_catalog.has_database_privilege(current_database(), 'TEMPORARY') AS t) x
UNION ALL
SELECT CASE WHEN count(*) = 0 THEN 'ok' ELSE 'bad' END,
       'app: 객체를 만들 수 있는 스키마가 없습니다' || CASE WHEN count(*) = 0 THEN ''
           ELSE ' (있습니다: ' || string_agg(n.nspname, ', ') || ')' END
  FROM pg_catalog.pg_namespace n
 WHERE pg_catalog.has_schema_privilege(n.oid, 'CREATE')
UNION ALL
SELECT CASE WHEN count(*) FILTER (WHERE pg_catalog.pg_get_userbyid(n.nspowner) = '@PREFIX@migrator') = 4 THEN 'ok' ELSE 'bad' END,
       '스키마 kasl, kasl_audit, site, kasl_retained: @PREFIX@migrator 소유 '
       || count(*) FILTER (WHERE pg_catalog.pg_get_userbyid(n.nspowner) = '@PREFIX@migrator') || '/4'
  FROM pg_catalog.pg_namespace n WHERE n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained')
UNION ALL
SELECT CASE WHEN count(*) FILTER (WHERE NOT r.rolsuper) = 4 THEN 'ok' ELSE 'bad' END,
       '역할 @PREFIX@migrator, @PREFIX@app, @PREFIX@backup, @PREFIX@ops: ' || count(*) || '/4'
       || CASE WHEN bool_or(r.rolsuper) THEN ' (superuser인 것이 있습니다)' ELSE '' END
  FROM pg_catalog.pg_roles r WHERE r.rolname IN ('@PREFIX@migrator', '@PREFIX@app', '@PREFIX@backup', '@PREFIX@ops')
UNION ALL
SELECT CASE WHEN count(*) = 0 THEN 'ok' ELSE 'bad' END,
       '@PREFIX@ops: 보존 스키마(kasl_retained)를 읽지 못합니다' || CASE WHEN count(*) = 0 THEN ''
           ELSE '가 아닙니다(' || string_agg(x.why, ', ') || '. 현재 버전의 bootstrap.sql을 다시 실행하세요)' END
  FROM (SELECT 'pg_read_all_data를 받았습니다' AS why
          FROM pg_catalog.pg_roles r
         WHERE r.rolname = '@PREFIX@ops' AND pg_catalog.pg_has_role(r.oid, 'pg_read_all_data', 'MEMBER')
        UNION ALL
        SELECT 'kasl_retained의 USAGE가 있습니다'
          FROM pg_catalog.pg_roles r
          JOIN pg_catalog.pg_namespace n ON n.nspname = 'kasl_retained'
         WHERE r.rolname = '@PREFIX@ops' AND pg_catalog.has_schema_privilege(r.oid, n.oid, 'USAGE')) x
UNION ALL
SELECT CASE WHEN count(*) = 0 THEN 'ok' ELSE 'bad' END,
       '@PREFIX@ops: 데이터를 수정할 수 없습니다(읽기만)' || CASE WHEN count(*) = 0 THEN ''
           ELSE '가 아닙니다(' || count(*) || '개에 쓰기 권한이 있습니다: ' || min(x.name) || ' 등. 현재 버전의 bootstrap.sql을 다시 실행하세요)' END
  FROM (SELECT n.nspname || '.' || c.relname AS name
          FROM pg_catalog.pg_roles r
         CROSS JOIN pg_catalog.pg_class c
          JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
         WHERE r.rolname = '@PREFIX@ops' AND n.nspname IN ('kasl', 'kasl_audit', 'site')
           AND CASE WHEN c.relkind = 'S' THEN pg_catalog.has_sequence_privilege(r.oid, c.oid, 'USAGE, UPDATE')
                    WHEN c.relkind IN ('r', 'p', 'v', 'm', 'f')
                    THEN pg_catalog.has_table_privilege(r.oid, c.oid, 'INSERT, UPDATE, DELETE, TRUNCATE')
                         OR pg_catalog.has_any_column_privilege(r.oid, c.oid, 'INSERT, UPDATE')
                    ELSE false END) x
UNION ALL
SELECT 'ok', 'app: 연결 수 한도 ' || CASE WHEN r.rolconnlimit < 0 THEN '없음' ELSE r.rolconnlimit::text END
       || ', 서버 max_connections ' || pg_catalog.current_setting('max_connections')
  FROM pg_catalog.pg_roles r WHERE r.rolname = current_user
UNION ALL
SELECT 'ok', 'DB 기본 시간대: ' || pg_catalog.current_setting('TimeZone') || ' (앱은 연결마다 UTC로 설정합니다)'
UNION ALL
SELECT CASE WHEN count(*) > 0 THEN 'ok' ELSE 'warn' END,
       CASE WHEN count(*) > 0 THEN 'pgaudit 확장이 이 DB에 있습니다(@PREFIX@ops 역할의 기록은 DBA가 확인합니다)'
            ELSE 'pgaudit 확장이 이 DB에 없습니다: 운영자(@PREFIX@ops)의 DB 작업 기록은 DBA의 접근 기록으로 대신합니다' END
  FROM pg_catalog.pg_extension WHERE extname = 'pgaudit'
UNION ALL
SELECT 'ok', CASE WHEN pg_catalog.to_regclass('kasl.schema_history') IS NULL
                  THEN '스키마 변경 전입니다(첫 배포의 migrate가 스키마를 만듭니다)'
                  ELSE '스키마 변경 이력이 있습니다' END
SQL
# 접두어는 위에서 모양을 확인했다(소문자·숫자·밑줄뿐이라 SQL 글자 안에 그대로 넣어도 된다)
app_sql="${app_sql//@PREFIX@/$prefix}"

# --- backup: 읽기 범위 --------------------------------------------------------
# 네 스키마(보존 스키마 kasl_retained 포함)를 읽되 모든 테이블을 읽는 역할(pg_read_all_data)은 갖지 않고, 관리자 세션 테이블은 읽지 못한다.
# 테이블마다의 권한은 부트스트랩 SQL의 기본 권한과 스키마 변경이 준다(스키마 변경 전이면 테이블이 없다)
read -r -d '' backup_sql <<'SQL'
SELECT CASE WHEN count(*) = 4 THEN 'ok' ELSE 'bad' END,
       '@PREFIX@backup: 스키마 kasl, kasl_audit, site, kasl_retained를 읽을 수 있습니다(USAGE) ' || count(*) || '/4'
  FROM pg_catalog.pg_namespace n
 WHERE n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained') AND pg_catalog.has_schema_privilege(n.oid, 'USAGE')
UNION ALL
SELECT CASE WHEN m THEN 'bad' ELSE 'ok' END,
       '@PREFIX@backup: pg_read_all_data를 받지 않았습니다'
       || CASE WHEN m THEN '가 아닙니다(로그인 상태 테이블 spring_session까지 읽습니다. 현재 버전의 bootstrap.sql을 다시 실행하세요)' ELSE '' END
  FROM (SELECT pg_catalog.pg_has_role('pg_read_all_data', 'MEMBER') AS m) x
UNION ALL
SELECT CASE WHEN count(*) = 0 THEN 'ok' ELSE 'bad' END,
       '@PREFIX@backup: 관리자 로그인 상태 테이블(spring_session)을 읽지 못합니다' || CASE WHEN count(*) = 0 THEN ''
           ELSE '가 아닙니다(읽을 수 있는 테이블: ' || string_agg(c.relname, ', ') || ')' END
  FROM pg_catalog.pg_class c
  JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = 'kasl' AND c.relname IN ('spring_session', 'spring_session_attributes')
   AND pg_catalog.has_any_column_privilege(c.oid, 'SELECT')
SQL
backup_sql="${backup_sql//@PREFIX@/$prefix}"

for role in ${KASL_CHECK_ROLES:-app}; do
    case "$role" in
        app)
            output="$(run_as app "$app_sql")"
            report app "$output" $?
            ;;
        migrator)
            output="$(run_as migrator "SELECT CASE WHEN count(*) = 4 THEN 'ok' ELSE 'bad' END, '${prefix}migrator: 네 스키마(kasl, kasl_audit, site, kasl_retained)에 객체를 만들 수 있습니다 ' || count(*) || '/4' FROM pg_catalog.pg_namespace n WHERE n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained') AND pg_catalog.has_schema_privilege(n.oid, 'CREATE')")"
            report migrator "$output" $?
            ;;
        backup)
            output="$(run_as backup "$backup_sql")"
            report backup "$output" $?
            ;;
        *) say bad "모르는 역할: $role" ;;
    esac
done

printf '외부 DB(%s:%s/%s, sslmode=%s): 문제 %d건\n' "${PGHOST:-?}" "${PGPORT:-?}" "$site" "${PGSSLMODE:-?}" "$problems"
((problems == 0))
