# PostgreSQL 의존 목록

KASL은 PostgreSQL 18만 사용합니다. 다른 DBMS(Oracle, Tibero, CUBRID, MySQL 등)는 지원하지 않습니다. 이 문서는 다른 DBMS로 옮길 때 **변경되는 범위를 볼 수 있게** PostgreSQL에 기대는 곳을 모두 정리한 목록입니다. 이식 계획이 아닙니다.

숫자는 운영 코드(`backend/*/src/main`, 데모 사이트, 사이트 템플릿)만 센 것입니다. 테스트 코드는 "테스트 기반" 항목에 따로 기재했습니다. 아래 "부록: 파일 목록"은 `PostgresDependenciesTest`(`tools/kasl-repo-tools`)가 코드와 대조합니다(아래 "목록을 최신으로 유지하는 장치"). 본문의 수는 조사한 때의 값이라 부록보다 늦을 수 있습니다.

분류:

- **(a) 대응물이 있음**: 대부분의 DBMS에 같은 기능이 있어 문장을 변경하면 됩니다.
- **(b) 다시 설계**: 대응물이 없거나 의미가 달라, 보안·운영 성질을 지키려면 구조를 다시 정해야 합니다.
- **(c) 운영만**: 앱 코드가 아니라 서버의 도구·절차입니다. DB를 따로 운영하는 곳이면 대부분 그쪽 몫이 됩니다.

다른 DBMS에 대한 설명은 확인하지 않은 것이 많습니다. "(미확인)"은 기억에 기대 작성한 것입니다. 옮기기 전에 대상 DBMS의 버전에서 다시 확인합니다.

## 요약

| 영역 | 규모(근거) | 분류 |
| --- | --- | --- |
| 1. 스키마 변경 SQL(DDL) | 모듈마다 `V1` 하나와 코어의 `V2`~`V4`, 게시판의 `V2`~`V4`, 데모 사이트의 기능별 파일: `timestamptz`, `IDENTITY`, 부분 색인, `jsonb`, `bytea`, `inet` 1, GIN 식 색인 1 | 대부분 (a), 부분 색인·`inet`·배열은 (b) |
| 2. 부트스트랩과 권한 | `bootstrap.sql`(역할 4개, 스키마 4개(보존 스키마 `kasl_retained` 포함), `ALTER DEFAULT PRIVILEGES`(`app`·`ops`·`backup`), `TEMPORARY` 회수, 카탈로그에서 센 스키마마다 `ops`의 읽기와 쓰기 권한 회수(`pg_namespace` 순회), 역할별 `search_path`), 덤프에서 제외하는 테이블(`kasl.backup_exclude`, `MAINTAIN` 권한), 감사 테이블의 열 단위 INSERT 권한 | (b) |
| 3. 감사 봉인·파기 | `SECURITY DEFINER` PL/pgSQL 함수(`db/kasl/V1__core.sql`), `LOCK TABLE … EXCLUSIVE`, `jsonb_build_array`·`sha256`으로 만든 봉인 형식 1, SQLSTATE `55P03` 재시도 | (b) |
| 4. Java의 직접 SQL | 코어·모듈의 `*.internal` 저장소 클래스, `kasl-test`, 데모: `RETURNING`, `ON CONFLICT`, `LIMIT/OFFSET`, `::` 형변환, 행 잠금, 카탈로그, `jsonb`, `inet`, `ILIKE`, `FILTER`, 배열, advisory lock, `SKIP LOCKED`(파일별로는 부록) | 대부분 (a), advisory lock·`inet` 연산은 (b) |
| 5. JPA·Hibernate | 방언 자동 선택, `GenerationType.IDENTITY`, `@SQLRestriction("deleted_at is null")`, JPQL, 비관적 잠금 | (a) |
| 6. 스키마 변경 실행기 | `KaslMigrator`(트랜잭션 DDL 전제, `lock_timeout`·`statement_timeout`, `CONCURRENTLY` 처리와 INVALID 색인 복구), `SchemaInspector`(카탈로그 검사), squawk, `flyway-database-postgresql` | (b) |
| 7. Spring Session·ShedLock | `kasl.spring_session*`(PostgreSQL용 스키마를 옮김), `kasl.shedlock`(`usingDbTime()`) | (a) |
| 8. 오류 코드 | `getSQLState()` 1곳(`55P03`), Spring 예외 변환(`DuplicateKeyException` 등), PL/pgSQL `ERRCODE '22023'`, 주문·결제 트리거의 `23001`·`23502`·`23514` | (a) |
| 9. 시각·정렬·문자 | DB `timezone=UTC`, Hibernate `jdbc.time_zone=UTC`, `--locale-provider=builtin --locale=C.UTF-8`, `LIKE … ESCAPE '\'` | (a), 정렬 결과는 확인 필요 |
| 10. 테스트 기반 | `KaslPostgres`(`postgres:18` Testcontainers), `KaslTestDatabase`, `RowLockRace`(카탈로그로 잠금 대기 관찰), 직접 SQL을 작성하는 테스트 파일, `CONCURRENTLY` 테스트 모듈 | (b) |
| 11. 운영 도구 | `pg_dump`·`pg_restore`·`psql`(백업, 복원, 업그레이드 기준선), pgaudit DB 이미지, Quadlet의 DB 유닛(`initdb` 인자, `pg_isready`, `hba_file`·`ident_file`), 개발용 DB 컨테이너 | (c) |

두 DBMS를 함께 지원하면 스키마 변경 파일, 직접 SQL, 테스트 기반이 둘이 되고 모든 변경을 두 곳에서 검증해야 합니다. 옮긴 뒤에는 실제 서버 E2E, 업그레이드 테스트, 보안 검토(감사 보호·권한)를 다시 해야 합니다.

## 1. 스키마 변경 SQL (DDL)

위치: 모듈마다 처음 하나(`backend/kasl-core/src/main/resources/db/kasl/V1__core.sql`, `kasl-moderation`·`kasl-member`·`kasl-board`·`kasl-ai`·`kasl-comment`·`kasl-comment-member`(위치 `db/kasl-comment-member`, 모듈은 `kasl-comment`)·`kasl-commerce`·`kasl-commerce-member`(위치 `db/kasl-commerce-member`, 모듈은 `kasl-commerce`)·`kasl-commerce-mock`의 `V1`). 첫 릴리스 뒤의 변경은 `V2`부터 새 파일로 추가합니다(목록은 부록). 코어 `V1`에는 덤프에서 제외하는 테이블의 목록과 함수 `kasl.backup_exclude`(`MAINTAIN` 권한, plpgsql, `regclass`. 회원 `V1`이 그 함수를 호출합니다)와 감사 스키마의 열 단위 GRANT가 있습니다. 데모 사이트의 샘플마다 하나(`db/example-post`·`db/example-ordered`·`db/example-page`·`db/member-post`·`db/open-post`·`db/sample-order`·`db/club-profile`·`db/club-grade`·`db/partner-visit`의 `V1`부터), 부트스트랩 `db/bootstrap/bootstrap.sql`. 사이트 템플릿(`tools/kasl-new-site/src/main/site-template`)에는 SQL이 없습니다(`db/site/README.md`만). 업그레이드 테스트의 샘플 데이터 `scripts/upgrade/seed.sql`은 11번에 포함했습니다.

| 항목 | 사용하는 곳 | 분류 | 다른 DBMS에서 |
| --- | --- | --- | --- |
| `timestamptz` | 모든 파일 | (a) | Oracle·Tibero `TIMESTAMP WITH TIME ZONE`, MySQL은 `DATETIME(6)`에 UTC로 저장(`TIMESTAMP`는 2038년 한계). 모든 시각을 UTC로 다루므로(9번) 의미는 지켜집니다 |
| `text`, `varchar(n)` | 거의 모든 파일 | (a) | Oracle `VARCHAR2(4000 BYTE/CHAR)`·`CLOB`. **Oracle·Tibero는 빈 문자열이 NULL입니다**: `NOT NULL` 열에 `''`를 저장하는 곳, `<> ''` 같은 CHECK가 깨집니다(전수 확인 필요) |
| `bigint GENERATED ALWAYS AS IDENTITY` | 모든 파일(63곳) | (a) | Oracle 12c+·MySQL `AUTO_INCREMENT`. `ALWAYS`(앱이 id를 넣지 못함)는 감사 테이블에서 보안 성질입니다: MySQL에는 없어 열 권한으로 대신합니다. Tibero·CUBRID의 IDENTITY 지원은 (미확인) |
| `boolean` | 5개 파일 | (a) | Oracle 23ai 전과 Tibero는 없음 → `NUMBER(1)` + CHECK. JPA는 변환기로 |
| `bytea` | 코어·회원(해시, 비밀 값, 패스키 공개키) | (a) | `BLOB`·`RAW(n)`·`VARBINARY` |
| `jsonb` | 코어(감사 `detail`, 설정 값, 폼 제출, 처리방침), 주문·결제(정기 결제의 환급 계산 내역), 모의 결제(환급 내역) | (a) | Oracle 21c+ `JSON`, MySQL `JSON`. 연산자(`->>`, `@>`)는 4번 |
| `inet` | 코어(감사 로그 `ip`) | (b) | 대응 타입이 거의 없습니다. 주소를 문자열이나 16바이트로 두고 범위 포함(`<<=`)은 앱이나 시작·끝 값 비교로 변경합니다. 감사 봉인 형식이 `host(ip)/masklen(ip)`를 사용합니다(3번) |
| `text[]` + `<@` CHECK | `kasl-core`(`report.illegal_kinds`) | (b) | 배열 타입이 없는 곳이 많습니다. 자식 테이블이나 구분자 문자열 |
| 부분 색인(`CREATE INDEX … WHERE`) | 63개(고유 색인 포함) | (b) | **고유 부분 색인이 "휴지통이 아닌 것 중 slug 고유" 같은 규칙을 만듭니다.** Oracle·Tibero는 `CASE` 식 함수 색인(NULL은 색인에 안 들어감)으로, MySQL은 생성 열 + 고유 색인으로 흉내 냅니다. CUBRID는 (미확인) |
| GIN 식 색인 `string_to_array(subject_ref, ',')` | 코어(`audit_log_subject_refs_ix`. 제공 대장의 `text[]` 열과 GIN 색인은 자식 표 `privacy_provision_subject`와 B-tree 색인으로 변경했습니다) | (b) | 정보주체 참조를 자식 테이블로 나누거나 전문 검색 색인. 조회(`AuditLog.find`)도 함께 변경됩니다 |
| `CHECK … NOT VALID` 후 `VALIDATE` | 게시판 `V2`·`V3`(`board_post_body_text_ck`). 합친 `V1`에는 없습니다(최종 모양으로 작성합니다). 릴리스 뒤에 이미 있는 테이블에 제약을 걸 때 사용합니다(잠금을 피하는 작성법) | (a) | Oracle `ENABLE NOVALIDATE`. MySQL에는 없음 → 그냥 추가(잠금 규칙은 6번) |
| `CHECK (col IN (…))` | 약 90개 | (a) | 표준. MySQL 8.0.16 전에는 무시됨 |
| 스키마를 넘는 외래 키(`site` → `kasl`) | 데모 사이트의 회원 글 등 | (a) | Oracle은 스키마 = 사용자라 `REFERENCES` 권한을 따로 줍니다. MySQL은 DB를 넘는 FK가 됩니다 |
| 데이터 형변환 `::` | 2개 파일 | (a) | `CAST(… AS …)` |
| `IF NOT EXISTS`, `DO $$ … $$` | 부트스트랩 | (a) | PL/SQL 익명 블록 등 |
| 트리거(`BEFORE INSERT OR UPDATE`, plpgsql) | 게시판(`V2`): 검색용으로 태그를 제외한 본문 `kasl.board_post.body_text`를 채웁니다 | (a) | 행 트리거. 정규식은 Oracle·MySQL `REGEXP_REPLACE`(`BodyText.sql`과 같은 식) |
| 주문·결제 기록의 변경과 삭제를 거부하는 트리거(plpgsql), 누적 환급액을 계산하는 트리거 | 주문·결제(`V1`): 주문의 상태 전이, 계약 내용과 동의의 불변, 결제·환급 금액의 상한을 DB에서 지킵니다. 파기하는 트랜잭션만 `SET LOCAL kasl.commerce_purge = 'on'`으로 삭제할 수 있고(`current_setting`으로 확인), 누적 환급액의 직접 수정은 `pg_trigger_depth()`로 구분해 거부합니다. 구매자의 동의를 확인할 때와 결제를 확정할 때 `FOR SHARE`로 행을 잠급니다 | (b) | 행 트리거와 `RAISE_APPLICATION_ERROR`(Oracle), `SIGNAL`(MySQL). 사용자 설정값은 Oracle 애플리케이션 컨텍스트, MySQL 사용자 변수로 대신합니다. `pg_trigger_depth()`는 대응 함수가 없어 별도의 표시가 필요합니다. Oracle은 같은 테이블을 조회하는 행 트리거가 오류(mutating table)이므로 확인이 필요합니다 |
| 행 수준 보안(RLS), `LISTEN/NOTIFY`, 시퀀스 직접 사용, `generate_series`, `DISTINCT ON` | **없음** | — | — |
| `CREATE INDEX CONCURRENTLY` | 게시판 `V4`(모든 게시판의 공개 목록 색인). 합친 `V1`은 빈 DB에 처음 만드는 테이블이라 일반 색인으로 만듭니다. 규칙상 릴리스 뒤에 이미 있는 테이블에 색인을 추가할 때 사용합니다 | (b) | 6번 |

옮길 때는 파일을 하나씩 변경하기보다 모듈마다 새 DBMS용 `V1`을 새로 작성하는 편이 낫습니다(릴리스 전에 모듈마다 `V1`로 합쳐 둔 것과 같은 모양).

## 2. 부트스트랩과 권한

`bootstrap.sql`과 감사 테이블의 권한.

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| 역할 `migrator`·`app`·`backup`·`ops`, 스키마 `kasl`·`kasl_audit`·`site`·`kasl_retained`를 한 DB 안에 | (b) | Oracle·Tibero는 스키마 = 사용자: 네 스키마는 로그인하지 않는 사용자 넷, `migrator`는 그 넷에 DDL을 하는 권한이 있는 사용자가 됩니다. MySQL은 스키마 = DB(같은 서버라 한 트랜잭션이 세 DB를 다룰 수 있습니다) |
| `ALTER DEFAULT PRIVILEGES`(새 테이블에 `app` 권한과 `backup`·`ops`의 읽기 권한 자동) | (b) | 대응물이 거의 없습니다. 스키마 변경 파일마다 `GRANT`를 적고, `SchemaInspector`의 "권한이 빠진 테이블" 검사로 차단합니다 |
| 함수 기본 실행 권한(PUBLIC) 회수 | (a) | Oracle·MySQL은 기본이 실행 권한 없음 |
| DB의 `TEMPORARY` 회수, 모든 스키마에서 `CREATE` 회수 | (a) | Oracle `CREATE TABLE` 등 시스템 권한을 부여하지 않음, MySQL `CREATE TEMPORARY TABLES`를 부여하지 않음 |
| 감사 테이블의 **열 단위 INSERT**(`occurred_at`·`id` 제외), SELECT만 | (a) | Oracle·MySQL 모두 열 단위 `INSERT` 권한이 있습니다. 대응 확인 필요: CUBRID (미확인) |
| 스키마별 기본 권한과 `GRANT … ON ALL TABLES IN SCHEMA`(`ops`는 보존 스키마를 제외한 스키마의 SELECT만. `backup`은 기본 권한의 SELECT와 덤프에서 제외하는 테이블의 `MAINTAIN`). `pg_read_all_data`는 사용하지 않습니다 | (a) | Oracle·Tibero는 스키마(사용자)별 권한이나 테이블별 권한(`SELECT ANY TABLE`은 보존 스키마까지 열어 사용할 수 없습니다), MySQL DB별 `SELECT` |
| `ALTER ROLE app SET search_path = site` | (a) | Oracle `ALTER SESSION SET CURRENT_SCHEMA`(로그인 트리거나 연결 초기 SQL), MySQL 기본 DB. JDBC의 `currentSchema=site`도 함께 |

## 3. 감사 봉인·파기

`db/kasl/V1__core.sql`의 `kasl_audit.seal_hash`·`seal`·`verify_seal`·`purge`·`purge_review_records`(점검 기록의 종류와 기간을 받아 종류별 하한을 강제합니다). 호출은 `AuditSeals`, `ReviewRecordRepository`, `infra/server/restore`(복원 뒤 `verify_seal`).

이 영역이 **이식에서 가장 무겁습니다.** 보안 성질(앱이 탈취돼도 감사 기록을 수정하거나 최근 기록을 삭제할 수 없습니다)을 DB 기능으로 지키기 때문입니다.

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| `SECURITY DEFINER` + `SET search_path = pg_catalog, kasl_audit, pg_temp` | (b) | Oracle·Tibero 정의자 권한 PL/SQL(`AUTHID DEFINER`, 기본값)은 이름 해석이 소유자 기준이라 `search_path` 공격이 없습니다. MySQL `SQL SECURITY DEFINER` 프로시저. CUBRID는 저장 프로시저가 Java 기반이라 (미확인) 다시 설계. `SchemaInspector`의 검사도 변경됩니다 |
| 봉인 상한을 정하는 `LOCK TABLE … IN EXCLUSIVE MODE`(쓰기 트랜잭션이 끝나기를 기다리고 읽기는 차단하지 않음) | (b) | Oracle에는 같은 잠금 모드가 있습니다. **MySQL `LOCK TABLES`는 열린 트랜잭션을 암묵적으로 커밋하고 의미가 달라 그대로 사용할 수 없습니다**: 상한을 정하는 방법을 다시 설계해야 합니다(차단 요소) |
| 함수 안의 `set_config('lock_timeout', …, true)`, 함수에 건 `SET lock_timeout` | (b) | Oracle `LOCK TABLE … WAIT n`, MySQL `innodb_lock_wait_timeout` 세션 값 |
| 봉인 형식 1: `jsonb_build_array(…)::text`, `to_char(… 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"')`, `host(ip)/masklen(ip)`, `sha256`, `convert_to` | (b) | 바이트가 같은 직렬화를 다른 DBMS에서 만들기 어렵습니다. **새 형식 버전(2)을 만들고**, 옮기기 전 기록은 PostgreSQL에서 마지막으로 검증한 결과와 내보낸 파일(감사 기록 보관 버킷)로 갈음합니다. 해시는 Oracle `STANDARD_HASH`, MySQL `SHA2` |
| `purge`의 3년 하한과 `purge_review_records`의 종류별 하한을 함수 안에서 강제, 기준 시각 DB `now()` | (a) | 대응 함수로 옮깁니다(`SYSTIMESTAMP`, `NOW(6)`) |
| `FOR SHARE` / `FOR UPDATE OF s`(검증과 파기의 경합) | (a) | Oracle에는 `FOR SHARE`가 없습니다 → `FOR UPDATE`로(검증끼리도 줄을 섭니다) |
| 재시도 신호 SQLSTATE `55P03`(`AuditSeals.LOCK_NOT_AVAILABLE`) | (a) | Oracle `ORA-30006`/`ORA-00054`, MySQL 1205. 8번 |

## 4. Java의 직접 SQL

`JdbcClient`(문장 약 460개), `PreparedStatement` 6곳, 네이티브 쿼리 1곳(`BoardPostRepository`). 파일별 표현은 부록에 있습니다.

| 표현 | 파일 수 | 분류 | 다른 DBMS에서 |
| --- | --- | --- | --- |
| `INSERT … RETURNING` | 28 | (a) | 한 행이면 JDBC `getGeneratedKeys`(대부분의 드라이버). Oracle `RETURNING INTO`(여러 행은 PL/SQL), SQL Server `OUTPUT`, MySQL은 없음(MariaDB는 있음) → 다시 SELECT. `UPDATE … RETURNING`으로 "바꾼 행을 받는" 곳은 `SELECT … FOR UPDATE` 후 `UPDATE`로 나눕니다. `DELETE … RETURNING`으로 삭제한 행을 받는 곳(업로드 차단 알림 `UploadBlockAlerts`)도 같은 트랜잭션의 `SELECT … FOR UPDATE` 후 `DELETE`로 나눕니다. `WITH … AS (UPDATE … RETURNING …) UPDATE`로 두 표를 한 문장에서 수정하는 곳(메일 결과를 묶음에 세는 `MailOutboxRepository`)도 같은 트랜잭션의 두 문장으로 나눕니다 |
| `ON CONFLICT DO NOTHING / DO UPDATE` | 28 | (a) | `MERGE`(Oracle, Tibero, SQL Server, CUBRID (미확인)), MySQL `INSERT … ON DUPLICATE KEY UPDATE`/`INSERT IGNORE`. 부분 고유 색인을 대상으로 한 `ON CONFLICT (…) WHERE …`는 1번의 흉내와 함께 변경됩니다 |
| `LIMIT`/`OFFSET` | 26 | (a) | Oracle 12c+ `OFFSET … FETCH FIRST n ROWS ONLY`. MySQL·CUBRID는 그대로 |
| `::` 형변환(`?::jsonb`, `::text`, `::regclass`) | 14 | (a) | `CAST`. `regclass`는 카탈로그 조회라 아래 줄 |
| `FOR UPDATE` / `FOR SHARE` / `FOR NO KEY UPDATE` | 13 | (a) | `FOR UPDATE`는 표준. `FOR SHARE`·`NO KEY`는 Oracle에 없어 `FOR UPDATE`로 |
| 시스템 카탈로그(`pg_catalog.*`, `to_regclass`, `has_*_privilege`) | 8 (`KaslMigrator`, `SchemaInspector`, `ContentTables`, `MemberPurgeInspector`, `ImagingGate`, `AiUsageRepository` 등) | (b) | `information_schema`(일부 표준)이나 각 DBMS의 사전(`ALL_TABLES`, `ALL_TAB_PRIVS`). 권한 검사는 DBMS마다 새로 작성합니다 |
| `jsonb` 값과 연산 | 9 | (a) | `JSON` 타입과 `JSON_VALUE`. 읽고 쓰는 곳 대부분은 문자열로 저장하고 조회합니다. 값으로 거르는 곳은 1:1 문의의 링크 다시 받기(`FormSubmissionRepository.findAnsweredByEmail`: `lower(field_values ->> :field) = :email`)와 정보주체 찾기(`FormSubmissionSubjects`: 폼의 항목 종류를 `jsonb_to_recordset`으로 넘겨 항목마다 거릅니다. Oracle·MySQL은 `JSON_TABLE`) 둘입니다 |
| `inet`과 `<<=`(IP 범위 포함), `host()` | 4 (`IpAccessRuleRepository`, `AccessAnomalyQueries`, `AuditLog`, `AuditExporter`) | (b) | 1번과 함께 표현을 변경합니다. 범위 비교를 앱(`IpAccess`)으로 옮기는 것이 단순합니다 |
| 정규식 연산자 `~`(직접 SQL) | 2 (`SealedColumnRows`: 암호화한 값에서 키의 지문을 추출해 셈, `MemberPepperRotation`: 저장한 비밀번호에서 페퍼의 지문을 추출해 셈) | (a) | Oracle·MySQL `REGEXP_LIKE`. 모양을 `LIKE`와 길이로 좁혀도 됩니다 |
| `ILIKE` | 18 | (a) | `lower(…) LIKE lower(…)`. 사이트 코드의 JPQL은 이미 이 형태입니다(`SearchPattern`) |
| 집계 `FILTER (WHERE …)` | 9 | (a) | `SUM(CASE WHEN … THEN 1 END)` |
| 배열(`ANY(?)`, `ARRAY[…]`, `unnest`, `string_to_array … @>`, `text[]` 열의 `&&`·`@>`) | 6 | (a)~(b) | `IN (…)` 펼치기, 임시 표. 정보주체 참조 검색은 1번 GIN 색인과 함께 다시 설계 |
| `interval` 인자·연산 | 4 | (a) | 앱에서 시각을 계산해 넘기거나 `NUMTODSINTERVAL`, `DATE_ADD` |
| advisory lock(`pg_advisory_xact_lock`, `pg_try_advisory_lock`/`unlock`) | 6 (`InitialContents`: 처음 내용을 앱 하나만 저장하기, `AiUsageRepository`: 관리자 하루 요청 수 줄 세우기, `ImagingGate`: 세션 잠금, `ReviewRecordRepository`: 이행 점검 조치 기록과 이용·제공 내역 통지 보내기 줄 세우기, `Reports`: 같은 글의 신고 접수와 처리 줄 세우기, `MemberUploadRepository`: 같은 단체의 용량으로 집계하는 업로드 줄 세우기) | (b) | Oracle `DBMS_LOCK`(권한 필요), MySQL `GET_LOCK`. 없으면 잠금 전용 행을 `FOR UPDATE`로. 세션 잠금은 연결 풀과의 관계를 다시 확인합니다 |
| `FOR UPDATE SKIP LOCKED`(작업 큐) | 3 (`FileRepository`, `FilePurgeJobs`, `SealedColumnRows`: 마스터 키를 변경한 뒤 다시 암호화할 행) | (a) | Oracle·MySQL 8 있음. Tibero (미확인), CUBRID 없음(미확인) → ShedLock이 이미 한 인스턴스만 돌게 하므로 `SKIP LOCKED` 없이도 동작은 합니다 |
| `LOCK TABLE` | 2 (`ImageSlotState`, `ExposureRepository`: 같은 허용 값을 동시에 추가하는 것을 막음) | (a)~(b) | Oracle 같음, MySQL은 3번과 같은 문제 |
| 세션 설정(`SET lock_timeout`, `statement_timeout`) | 2 (`KaslMigrator`, `SchemaInspector`) | (b) | 6번 |
| 함수 호출 `kasl_audit.seal(…)` 등 | 2 | (b) | 3번 |
| `RLS`, `LISTEN/NOTIFY`, `generate_series`, `DISTINCT ON`, `clock_timestamp` | **없음** | — | — |

문장이 거의 모두 짧은 CRUD라서 표현마다 기계적으로 변경할 수 있습니다. 비용은 변경하는 일보다 **각 문장의 동시성 의미(잠금, 충돌 처리)가 같은지 확인하는 일**에 듭니다. 같은 파일을 두 DBMS용으로 나누려면 저장소 클래스 뒤에 DBMS별 구현을 두는 구조가 필요합니다: 직접 SQL을 `*.internal` 저장소 클래스에 모아 두는 규칙(아래 "목록을 최신으로 유지하는 장치")이 그 준비입니다.

## 5. JPA·Hibernate

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| 방언: 설정하지 않음(드라이버가 보고한 DB로 Hibernate가 선택합니다) | (a) | Oracle·MySQL·CUBRID는 Hibernate(또는 community dialects)에 방언이 있습니다. **Tibero는 공식 방언이 없습니다**(미확인, Oracle 방언으로 실행할 수 있다는 사례가 있음) |
| `GenerationType.IDENTITY`(`BaseEntity` 등) | (a) | 1번 IDENTITY와 함께 |
| `@SQLRestriction("deleted_at is null")`(휴지통, 엔티티 4개와 사이트 규칙) | (a) | 표준 SQL 조각 |
| JPQL `@Query`, Specification, `LockModeType.PESSIMISTIC_*` | (a) | 방언이 변환합니다 |
| `hibernate.default_schema=site`, `ddl-auto=none`, `jdbc.time_zone=UTC` | (a) | 그대로 |

## 6. 스키마 변경 실행기와 검사

`KaslMigrator`, `SchemaInspector`, `MigrationRepairPlan`, `migrate-repair` 모드, `./kasl-repo check schema-sql`(squawk), `kasl-devtools`의 `squawk.toml`.

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| **트랜잭션 DDL 전제**: 파일 하나가 실패하면 그 파일의 DDL이 모두 롤백되고 이력 행도 남지 않습니다 | (b) | Oracle·Tibero·MySQL은 DDL이 자동 커밋합니다. 실패하면 파일의 앞부분만 적용된 채 남습니다. "파일 하나에 DDL 하나" 규칙과 수동 복구 절차가 필요합니다(차단 요소는 아니지만 운영 절차가 변경됩니다) |
| 연결마다 `SET lock_timeout`·`statement_timeout`, `CONCURRENTLY` 파일의 별도 한도 | (b) | Oracle `DDL_LOCK_TIMEOUT`, MySQL `lock_wait_timeout`·`max_execution_time`(SELECT만). 이름과 범위가 다릅니다 |
| `CREATE INDEX CONCURRENTLY` 처리: 트랜잭션 밖 실행, Flyway 잠금을 세션 단위로(`flyway.postgresql.transactional.lock=false`), INVALID 색인 찾기(`pg_index.indisvalid`)와 `migrate-repair` | (b) | Oracle `CREATE INDEX … ONLINE`, MySQL InnoDB 온라인 DDL(`ALGORITHM=INPLACE, LOCK=NONE`). 실패했을 때 남는 것이 달라 복구 절차를 새로 작성합니다 |
| `SchemaInspector`: `search_path` 없는 `SECURITY DEFINER` 함수, `app`의 `CREATE` 권한, 감사 테이블의 수정할 수 있는 권한, `TEMPORARY` 권한, 사이트 테이블이 가리키는 KASL 테이블(`pg_constraint`), 색인이 없는 외래 키(`pg_constraint`, `pg_index`) | (b) | 검사 내용을 대상 DBMS의 위험에 맞춰 새로 정합니다 |
| squawk(잠금 문장 검사, PostgreSQL 전용 도구), 점검 표시 `-- kasl:maintenance-required`, 이전 앱과 함께 동작한다는 표시 `-- kasl:compatible-with-previous-app: <이유>` | (b) | 대응 도구가 없습니다. 잠금 규칙을 사람의 검토로 대체하거나 규칙 기반 검사를 새로 만듭니다 |
| Flyway 데이터베이스 지원(`flyway-database-postgresql`) | (a) | Oracle·MySQL 모듈이 있습니다. **Tibero·CUBRID는 Flyway가 지원하지 않습니다**(미확인, 차단 요소일 수 있음) |
| 감사 기록 `db.migrate-repair.*`(`?::jsonb`) | (a) | 4번 |

## 7. Spring Session·ShedLock

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| `kasl.spring_session`, `spring_session_attributes`(`V1__core.sql`, spring-session-jdbc의 `schema-postgresql.sql`을 옮김, `initialize-schema=never`) | (a) | spring-session-jdbc에 Oracle·MySQL·SQL Server 등의 스키마가 있습니다. Tibero·CUBRID는 없어 비슷한 것을 수정해 사용합니다(미확인). 속성 직렬화는 그대로 |
| `kasl.shedlock`(`JdbcTemplateLockProvider`, `usingDbTime()`) | (a) | `usingDbTime()`은 DBMS별 SQL을 사용합니다. PostgreSQL·MySQL·MariaDB·Oracle·SQL Server·DB2 등을 지원합니다. Tibero·CUBRID는 지원 목록에 없습니다(미확인) → `usingDbTime()`을 비활성화하면 앱 시계를 사용합니다 |

## 8. 오류 코드

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| `AuditSeals`의 `getSQLState()`(`55P03` 잠금 실패 → 재시도) | (a) | 대상 DBMS의 코드로. Spring의 `CannotAcquireLockException`으로 변경하면 DBMS와 무관해집니다 |
| `DuplicateKeyException`, `DataIntegrityViolationException`(8개 파일) | (a) | Spring의 `sql-error-codes.xml`이 변환합니다. Oracle·MySQL은 포함되어 있습니다. **Tibero·CUBRID는 기본 목록에 없을 수 있습니다**(미확인) → 사용자 정의 변환 |
| PL/pgSQL `RAISE … USING ERRCODE = '22023'` | (a) | 3번 함수와 함께 |

## 9. 시각·정렬·문자

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| DB 서버 `timezone=UTC`, `log_timezone=UTC`(Quadlet), Hibernate `jdbc.time_zone=UTC`, Jackson UTC | (a) | DB 세션 시간대를 UTC로 고정 |
| DB 시각(`now()`)으로 정하는 값: 감사 `occurred_at`·`recorded_at`, 봉인·파기 기준, ShedLock | (a) | `SYSTIMESTAMP`, `NOW(6)`. 정밀도(마이크로초)가 봉인 형식에 들어갑니다(3번) |
| `initdb --encoding=UTF8 --locale-provider=builtin --locale=C.UTF-8`: 정렬이 코드 포인트 순, 대소문자 구분 | (a)~(b) | Oracle `NLS_SORT=BINARY`, MySQL `utf8mb4_bin`. **MySQL의 기본 정렬(`utf8mb4_0900_ai_ci`)은 대소문자·악센트를 무시해 고유 제약의 의미가 변경됩니다**(이메일·slug). 정렬 규칙을 명시해야 합니다 |
| `LIKE … ESCAPE '\'`(`SearchPattern`) | (a) | MySQL은 문자열 안의 `\`가 이스케이프라 `'\\'`로 작성해야 합니다(`NO_BACKSLASH_ESCAPES`가 아니면) |
| 전문 검색(`tsvector`), `pg_trgm` | **없음** | — |

## 10. 테스트 기반

| 항목 | 분류 | 다른 DBMS에서 |
| --- | --- | --- |
| `KaslPostgres`(`docker.io/library/postgres:18`, JVM마다 하나), `testcontainers-postgresql` | (b) | Oracle Free·MySQL은 Testcontainers 모듈이 있습니다. **Tibero는 공개 이미지가 없고(라이선스), CUBRID는 공식 이미지가 있으나 Testcontainers 모듈은 없습니다**(미확인) → 통합 테스트를 실행할 수 없으면 이식 자체가 불가능합니다 |
| `KaslTestDatabase`(부트스트랩 실행, 카탈로그로 테이블 비우기), `RowLockRace`(`pg_stat_activity`로 잠금 대기 관찰) | (b) | 대상 DBMS의 사전·세션 뷰로 다시 작성합니다 |
| 직접 SQL을 작성하는 테스트 47개 파일, 테스트용 스키마 변경(`kasl-alpha`, `kasl-slowix`의 `CONCURRENTLY` 등 12개 파일) | (a)~(b) | 4번과 같은 바꿈. `CONCURRENTLY`·INVALID 색인 테스트는 6번의 새 절차에 맞춰 새로 작성합니다 |
| 실제 서버 E2E(`./kasl-repo test e2e demo`), 업그레이드 테스트(`./kasl-repo test upgrade`) | (b) | 11번 |

## 11. 운영 도구

| 항목 | 위치 | 분류 | 다른 DBMS에서 |
| --- | --- | --- | --- |
| 매일 백업 `pg_dump --format=custom`, `pg_restore --list` 확인 | `infra/server/container/backup-dump.sh` | (c) | Oracle Data Pump(`expdp`)·RMAN, `mysqldump`/`mysqlsh dump`. restic으로 올리는 단계(`backup-restic.sh`)는 그대로 |
| 복원 `pg_restore --clean`, 부트스트랩 다시 실행, `psql`로 이력·봉인 확인 | `infra/server/restore` | (c) | 같은 절차를 새 도구로. 봉인 확인은 3번 함수 |
| 업그레이드 기준선(`pg_dump` 글자), 샘플 데이터 `seed.sql`(`now()`) | `scripts/upgrade/`, `CheckUpgradeCommand` | (c) | 새 기준선 |
| pgaudit DB 이미지(Containerfile, `postgresql-18-pgaudit`), `kasl_db_enable_pgaudit`(`ops` 역할의 읽기·쓰기 기록), 운영자마다의 역할과 접속 허용표(`kasl_db_operator_open`, `pg_hba.conf`·`pg_ident.conf`의 peer 대응과 정규식, `idle_session_timeout`), 릴리스 빌드의 이미지 테스트 | `infra/kasl-infra-tools`의 리소스 `dbimage/Containerfile`, `infra/server/lib/common.sh`, `CheckTemplateCommand` | (b)~(c) | Oracle Unified Auditing, MySQL Enterprise Audit 또는 Percona·MariaDB 감사 플러그인, Tibero 감사(미확인). 운영자 DB 작업 기록이라는 법적 요구(접속기록)는 남으므로 대응물이 반드시 있어야 합니다 |
| DB 유닛(`initdb` 인자, `-c` 설정, `pg_isready` 상태 확인), 메모리 배분(`shared_buffers`·`work_mem`) | 권장 인프라 `infra/server/deploy/quadlet/db.container.in` | (c) | 대상 DBMS의 컨테이너(상용 DBMS는 컨테이너 운영을 지원하지 않거나 라이선스 조건이 있습니다) |
| 비밀번호 설정(`\password`, `db-set-passwords.sh`), 서버 점검(`server-check`) | `infra/server/container/`, `infra/server/server/` | (c) | 새 도구로 |
| 개발용 DB 컨테이너(`./kasl-repo demo start --no-app`) | `kasl-devtools` `Services.java` | (c) | 4·10번과 같은 이미지 문제 |

DB를 따로 운영하는 곳이라면 백업·복원·DB 유닛·pgaudit은 그쪽 일이 되고, 그 조건(감사, 백업 주기, 복원 확인)을 맞추는 일만 남습니다.

## DBMS별로 알려진 차단 요소

확인하지 않은 것은 (미확인)으로 표기했습니다.

| DBMS | 차단 요소·큰 차이 |
| --- | --- |
| Oracle(19c·23ai) | 빈 문자열 = NULL, 트랜잭션 DDL 없음, 부분 색인 없음(함수 색인으로 흉내), `inet`·배열 없음, 19c에는 `boolean`·`JSON` 타입 없음, `ALTER DEFAULT PRIVILEGES` 없음, 스키마 = 사용자. 감사 봉인은 정의자 권한 PL/SQL과 `LOCK TABLE`로 옮길 수 있어 큰 막힘은 없습니다 |
| Tibero | Oracle과 거의 같은 차이에 더해 Flyway·Hibernate 방언·ShedLock·Spring Session 스키마·Spring 오류 코드 변환이 공식 지원 목록에 없고(미확인), Testcontainers용 공개 이미지가 없습니다. **도구 지원이 가장 큰 위험입니다** |
| CUBRID | Flyway 지원 없음(미확인), 저장 프로시저가 Java 기반이라 감사 봉인을 다시 설계(미확인), `SKIP LOCKED`·부분 색인·열 단위 권한 지원 여부(미확인) |
| MySQL 8 | 트랜잭션 DDL 없음, `LOCK TABLES`가 트랜잭션을 커밋해 봉인 상한 설계를 그대로 사용할 수 없음, `RETURNING` 없음, 부분 색인 없음(생성 열로 흉내), 기본 정렬이 대소문자를 무시해 고유 제약 의미가 바뀜, `GENERATED ALWAYS` IDENTITY 없음(감사 id를 앱이 넣지 못하게 하는 것은 열 권한으로) |

## 목록을 최신으로 유지하는 장치

1. **규칙**: 직접 SQL(`JdbcClient`·`JdbcTemplate`·JDBC·네이티브 쿼리)은 각 영역의 `*.internal` 패키지의 저장소 클래스에만 둡니다. 예외는 스키마 변경 실행기(`dev.isaacwell.kasl.db`)와 테스트 지원(`kasl-test`)입니다. 새 PostgreSQL 전용 기능을 사용하면 이 문서에 추가합니다.
2. **검사**: `tools/kasl-repo-tools`의 `PostgresDependenciesTest`(`./gradlew :kasl-repo-tools:test`, `./gradlew build`에 포함되어 있습니다).
   - 운영 코드의 Java 파일과 스키마 변경 SQL을 읽어 부록과 같은 표를 만들고, 부록의 표와 글자까지 같은지 확인합니다. 다르면 새 표를 실패 메시지에 냅니다. 새 파일, 사라진 파일, 새 표현이 생긴 파일 모두 실패합니다.
   - Java는 문자열 상수와 텍스트 블록 안만 확인합니다(주석과 메소드 참조 `Foo::bar`를 형변환으로 세지 않도록). "직접 SQL 파일"은 `JdbcClient`·`JdbcTemplate`·`java.sql.`·네이티브 쿼리를 사용하고, 대문자 SQL 문장(`SELECT `, `INSERT ` …)으로 시작하는 문자열이 있는 파일입니다. 직접 SQL이 없는 파일은 `getSQLState()`만 셉니다.
   - 위치 열: `internal`, `db`(실행기), `kasl-test`, `사이트`(데모), `스키마 변경`(SQL 파일), `공개 패키지`(코어·모듈의 공개 패키지에서 직접 SQL을 작성하는 파일, 규칙 위반), `—`(직접 SQL 없이 오류 코드만). 둘째 테스트는 `공개 패키지` 파일이 하나도 없는지 따로 확인합니다. 예외 목록은 두지 않습니다. 공개 클래스는 같은 영역의 `*.internal` 저장소 클래스에 SQL을 맡깁니다. 데모 사이트의 `memberpost/MemberPostService`(사이트 코드, 이 규칙의 대상은 아닙니다)도 샘플로 SQL을 같은 패키지의 `MemberPostRepository`(`@Repository`)로 나눴습니다. 사이트는 `*.internal`을 사용하지 않으므로 기능 패키지에 둡니다.
   - 정규식으로 세는 근사치입니다. 목적은 "새 의존이 생겼다"를 알리는 것이고, 정확한 분류는 이 문서의 본문이 합니다. 표를 수정할 때는 본문의 숫자(요약 표, 4번)도 함께 맞춥니다.
   - 새 의존성 없이 JUnit과 정규식만 사용합니다. 사이트 프로젝트에는 들어가지 않습니다(KASL 저장소의 검사).

## 부록: 파일 목록

`PostgresDependenciesTest`가 만드는 표입니다. 직접 수정하지 않고 테스트의 실패 메시지에 표시된 표를 붙입니다.

<!-- pg-inventory:begin -->
| 파일 | 위치 | PostgreSQL 전용 표현 |
| --- | --- | --- |
| `backend/kasl-ai/src/main/java/dev/isaacwell/kasl/ai/internal/AiActionNonces.java` | internal | ON CONFLICT |
| `backend/kasl-ai/src/main/java/dev/isaacwell/kasl/ai/internal/AiUsageRepository.java` | internal | RETURNING, ON CONFLICT, advisory, pg_카탈로그, FILTER, LIMIT/OFFSET |
| `backend/kasl-ai/src/main/java/dev/isaacwell/kasl/ai/internal/DefaultAiAssistance.java` | internal | ON CONFLICT |
| `backend/kasl-ai/src/main/resources/db/kasl-ai/V1__ai.sql` | 스키마 변경 | timestamptz, IDENTITY |
| `backend/kasl-board/src/main/java/dev/isaacwell/kasl/board/internal/BoardPostRepository.java` | internal | — |
| `backend/kasl-board/src/main/java/dev/isaacwell/kasl/board/internal/BoardRepository.java` | internal | ON CONFLICT, now() |
| `backend/kasl-board/src/main/resources/db/kasl-board/V1__board.sql` | 스키마 변경 | timestamptz, IDENTITY, 부분 색인 |
| `backend/kasl-board/src/main/resources/db/kasl-board/V2__board_post_text.sql` | 스키마 변경 | plpgsql, TRIGGER, NOT VALID |
| `backend/kasl-board/src/main/resources/db/kasl-board/V3__board_post_text_fill.sql` | 스키마 변경 | — |
| `backend/kasl-board/src/main/resources/db/kasl-board/V4__board_post_locale_index.sql` | 스키마 변경 | CONCURRENTLY, 부분 색인 |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/BoardCommentTargets.java` | internal | — |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentDataSubjects.java` | internal | ILIKE |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentEmailCodes.java` | internal | RETURNING, ON CONFLICT, 행 잠금 |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentGuards.java` | internal | RETURNING, ON CONFLICT, LIMIT/OFFSET |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentHoldSnapshots.java` | internal | ::형변환, timestamptz |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentHoldTargetSearch.java` | internal | ILIKE |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentIncidentChannel.java` | internal | LIMIT/OFFSET |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentLifecycle.java` | internal | — |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentNotices.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentRepository.java` | internal | RETURNING, ON CONFLICT, 행 잠금, ILIKE, LIMIT/OFFSET, timestamptz |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/CommentSettings.java` | internal | ON CONFLICT |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/Comments.java` | internal | — |
| `backend/kasl-comment/src/main/java/dev/isaacwell/kasl/comment/internal/MemberCommentLinks.java` | internal | ON CONFLICT, LIMIT/OFFSET, timestamptz |
| `backend/kasl-comment/src/main/resources/db/kasl-comment-member/V1__comment_member.sql` | 스키마 변경 | timestamptz |
| `backend/kasl-comment/src/main/resources/db/kasl-comment/V1__comment.sql` | 스키마 변경 | 배열, timestamptz, IDENTITY, 부분 색인 |
| `backend/kasl-commerce-mock/src/main/java/dev/isaacwell/kasl/commerce/mock/internal/MockPaymentStore.java` | internal | ON CONFLICT, 행 잠금, jsonb |
| `backend/kasl-commerce-mock/src/main/java/dev/isaacwell/kasl/commerce/mock/internal/recurring/MockEnrollmentStore.java` | internal | ON CONFLICT, 행 잠금, timestamptz |
| `backend/kasl-commerce-mock/src/main/resources/db/kasl-commerce-mock/V1__commerce_mock.sql` | 스키마 변경 | ::형변환, jsonb, timestamptz, IDENTITY |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/OrderListQueries.java` | internal | ILIKE, FILTER, LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/OrderMembers.java` | internal | — |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/OrderPayments.java` | internal | — |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/OrderStore.java` | internal | RETURNING, ON CONFLICT, 행 잠금, ::형변환, jsonb, LIMIT/OFFSET, interval |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/RefundCorrectionRecords.java` | internal | — |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/document/ContractDocumentStore.java` | internal | LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/record/OrderHoldSnapshots.java` | internal | ILIKE, timestamptz |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/record/OrderRecordFields.java` | internal | timestamptz |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/record/OrderTradeRecords.java` | internal | 행 잠금, ::형변환, 세션 설정 |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/refund/RefundStore.java` | internal | RETURNING, ::형변환, ILIKE, jsonb, LIMIT/OFFSET, interval, timestamptz |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/refund/StoredMemberEmails.java` | internal | — |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/refund/UnappliedRefunds.java` | internal | LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/restore/RestoreState.java` | internal | RETURNING, ON CONFLICT, 행 잠금 |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/subscription/CredentialStore.java` | internal | RETURNING, 행 잠금, 배열, LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/subscription/CycleOrders.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/subscription/NoticeStore.java` | internal | RETURNING, ON CONFLICT, ::형변환, FILTER, DISTINCT ON, LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/subscription/PriceConsentStore.java` | internal | RETURNING, FILTER, LIMIT/OFFSET, 세션 설정 |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/subscription/SubscriptionQueries.java` | internal | ILIKE, LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/subscription/SubscriptionStore.java` | internal | RETURNING, SKIP LOCKED, 행 잠금, advisory, pg_카탈로그, ::형변환, jsonb, FILTER, LIMIT/OFFSET |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/internal/withdrawal/WithdrawalStore.java` | internal | RETURNING, 행 잠금, ::형변환, ILIKE, LIMIT/OFFSET, interval |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/payment/internal/AttemptStore.java` | internal | RETURNING, 행 잠금, LIMIT/OFFSET, interval |
| `backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce/payment/internal/PaymentExecution.java` | internal | — |
| `backend/kasl-commerce/src/main/resources/db/kasl-commerce-member/V1__commerce_member.sql` | 스키마 변경 | — |
| `backend/kasl-commerce/src/main/resources/db/kasl-commerce/V1__commerce.sql` | 스키마 변경 | 행 잠금, pg_카탈로그, ::형변환, jsonb, 배열, LIMIT/OFFSET, 세션 설정, plpgsql, TRIGGER, timestamptz, IDENTITY, 부분 색인 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/access/internal/IpAccessRuleRepository.java` | internal | RETURNING, inet, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/accessibility/internal/AccessibilityMarkRepository.java` | internal | 행 잠금 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/audit/internal/AuditExportRepository.java` | internal | ::형변환, inet |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/audit/internal/AuditLogRepository.java` | internal | RETURNING, ::형변환, ILIKE, jsonb, 배열, inet, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/audit/internal/AuditSealRepository.java` | internal | interval, 감사 함수, SQLSTATE |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/audit/internal/SealCheckRepository.java` | internal | ::형변환, 배열, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminDisplayNames.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminLoginIps.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminMails.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminRecoveryCodeRepository.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminSessionRepository.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AuthReplayHandlers.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/LoginGuard.java` | internal | RETURNING |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/SuperAdminOnlyMenus.java` | internal | ON CONFLICT, now() |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/core/internal/SearchSql.java` | internal | LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/db/KaslMigrator.java` | db | pg_카탈로그, ::형변환, jsonb, 세션 설정, CONCURRENTLY |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/db/SchemaInspector.java` | db | pg_카탈로그, ::형변환, 배열, 세션 설정, SECURITY DEFINER |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/db/internal/NewerSchema.java` | internal | pg_카탈로그 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/exposure/internal/ExposureRepository.java` | internal | RETURNING, ON CONFLICT, LOCK TABLE, ::형변환, jsonb, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/FilePurgeJobs.java` | internal | RETURNING, SKIP LOCKED, 행 잠금, FILTER, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/FileRepository.java` | internal | RETURNING, ON CONFLICT, SKIP LOCKED, 행 잠금, FILTER, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/FileVaultRepository.java` | internal | RETURNING, 행 잠금 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/ImageSlotState.java` | internal | LOCK TABLE |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/ImagingGate.java` | internal | advisory, pg_카탈로그 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/OgImageJobs.java` | internal | RETURNING, ON CONFLICT, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/UploadBlockAlerts.java` | internal | RETURNING |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/forms/internal/FormSubmissionRepository.java` | internal | RETURNING, ON CONFLICT, ::형변환, jsonb, LIMIT/OFFSET, interval, timestamptz |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/inbound/internal/InboundEventRepository.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/inbound/internal/InboundHandlingException.java` | — | SQLSTATE |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/intrusion/internal/IntrusionIncidentRepository.java` | internal | RETURNING, 행 잠금, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/legal/internal/LegalProfileRecorder.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/legal/internal/RetentionSettingRecorder.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/mail/internal/AdminMailAddressRepository.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/mail/internal/MailHealthRepository.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/mail/internal/MailOutboxRepository.java` | internal | RETURNING, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/maintenance/internal/MaintenanceScheduleRepository.java` | internal | 행 잠금, jsonb |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/maintenance/internal/PreviewLinks.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/policy/internal/InternalPlanOmissionRepository.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/policy/internal/PolicyDocumentRepository.java` | internal | RETURNING, ON CONFLICT, 행 잠금, ::형변환, jsonb, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/FormIncidentChannel.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/FormSubmissionSubjects.java` | internal | ::형변환, jsonb, timestamptz |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/IncidentNoticeDraftRepository.java` | internal | ON CONFLICT, 행 잠금, ::형변환, jsonb |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/PrivacyIncidentIntrusionLinks.java` | internal | 행 잠금 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/PrivacyIncidentRepository.java` | internal | RETURNING, 행 잠금, ::형변환, jsonb, 배열, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/PrivacyRequestRepository.java` | internal | RETURNING, ON CONFLICT, ::형변환, jsonb, 배열, FILTER, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/ProvisionLedgerRepository.java` | internal | RETURNING, ON CONFLICT, ::형변환, jsonb, 배열, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/ProvisionRecipientRepository.java` | internal | RETURNING, ::형변환, jsonb |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/internal/SqlSubjectExistence.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/publishing/internal/ContentPurgeHoldStore.java` | internal | ON CONFLICT, 행 잠금 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/publishing/internal/ContentTables.java` | internal | ON CONFLICT, 행 잠금, pg_카탈로그, ILIKE, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/publishing/internal/InitialContents.java` | internal | advisory, pg_카탈로그 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/publishing/internal/ReadOnlyDatabase.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/replay/internal/ReplayRuns.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/CoreHoldSnapshots.java` | internal | ::형변환, jsonb, timestamptz |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/CoreHoldTargetSearches.java` | internal | ::형변환, ILIKE, jsonb |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/HoldSnapshotRepository.java` | internal | RETURNING, ON CONFLICT, ::형변환, jsonb, 배열 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/RestoredHoldGraceRepository.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/RetentionHoldRepository.java` | internal | RETURNING, 행 잠금, ::형변환, 배열, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/RetentionHoldTargets.java` | internal | ILIKE |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/RetentionSchedules.java` | internal | 행 잠금, LIMIT/OFFSET, interval |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/internal/RetentionTableCatalog.java` | internal | pg_카탈로그, 배열 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/AccessAnomalyQueries.java` | internal | ::형변환, jsonb, 배열, inet, FILTER, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/AuditCheckRepository.java` | internal | RETURNING, ON CONFLICT, 배열, FILTER, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/LaunchStepDeferralRepository.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/ReviewRecordRepository.java` | internal | RETURNING, ON CONFLICT, advisory, pg_카탈로그, ::형변환, jsonb, LIMIT/OFFSET, interval, 감사 함수 |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/ScheduledJobRunRepository.java` | internal | interval |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/SiteHolidayRepository.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/review/internal/WorkHoursRepository.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/sales/internal/SeparatedTradeRecordHolds.java` | internal | ILIKE |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/sales/internal/TradeRecordRepository.java` | internal | ::형변환, ILIKE, jsonb, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/security/internal/PublicWriteAdvice.java` | — | SQLSTATE |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/security/internal/RateLimitRepository.java` | internal | RETURNING, ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/security/internal/SealedColumnRows.java` | internal | SKIP LOCKED, 행 잠금, LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/settings/internal/SettingRepository.java` | internal | ON CONFLICT, 행 잠금, ::형변환, jsonb |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/status/internal/HealthController.java` | internal | — |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/status/internal/HostJobMissingStore.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/tags/internal/TagStore.java` | internal | LIMIT/OFFSET |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/viewcount/internal/ViewCountRepository.java` | internal | ON CONFLICT |
| `backend/kasl-core/src/main/java/dev/isaacwell/kasl/web/internal/RedirectRepository.java` | internal | RETURNING, ON CONFLICT, ILIKE, LIMIT/OFFSET |
| `backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql` | 스키마 변경 | pg_카탈로그, 배열, 세션 설정, plpgsql |
| `backend/kasl-core/src/main/resources/db/kasl/V1__core.sql` | 스키마 변경 | RETURNING, ON CONFLICT, 행 잠금, LOCK TABLE, pg_카탈로그, ::형변환, jsonb, 배열, inet, now(), interval, 세션 설정, SECURITY DEFINER, 감사 함수, plpgsql, timestamptz, bytea, IDENTITY, 부분 색인, GIN, 열 권한 |
| `backend/kasl-core/src/main/resources/db/kasl/V2__intrusion_incident.sql` | 스키마 변경 | timestamptz, IDENTITY, 부분 색인, NOT VALID |
| `backend/kasl-core/src/main/resources/db/kasl/V3__intrusion_incident_link_check.sql` | 스키마 변경 | — |
| `backend/kasl-core/src/main/resources/db/kasl/V4__inbound_event.sql` | 스키마 변경 | timestamptz, bytea |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberAuditNames.java` | internal | ILIKE, LIMIT/OFFSET |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberConsents.java` | internal | — |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberDataSubjects.java` | internal | ILIKE, timestamptz |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberEmailCodes.java` | internal | RETURNING, 행 잠금, LIMIT/OFFSET |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberGuardians.java` | internal | 행 잠금, LIMIT/OFFSET |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberHoldSnapshots.java` | internal | pg_카탈로그, ::형변환, jsonb |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberHoldTargetSearch.java` | internal | ILIKE |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberIdentities.java` | internal | ON CONFLICT |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberIncidentChannel.java` | internal | — |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberKeepLogins.java` | internal | RETURNING, 행 잠금 |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberLoginIps.java` | internal | ON CONFLICT |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberPasskeys.java` | internal | RETURNING, ON CONFLICT, 행 잠금, LIMIT/OFFSET |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberPepperRotation.java` | internal | — |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberProvisionConsents.java` | internal | — |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberPurgeInspectionRepository.java` | internal | pg_카탈로그, ::형변환 |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberRepository.java` | internal | RETURNING, ON CONFLICT, 행 잠금, ILIKE, LIMIT/OFFSET, timestamptz |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberRetentionNoticeRecipient.java` | internal | ::형변환, jsonb, LIMIT/OFFSET |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberScheduledSuspensions.java` | internal | RETURNING, 행 잠금, LIMIT/OFFSET |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberSessions.java` | internal | RETURNING |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberSocials.java` | internal | 행 잠금 |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberTokens.java` | internal | RETURNING |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberUploadRepository.java` | internal | 행 잠금, advisory, pg_카탈로그 |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberUsageNotices.java` | internal | 행 잠금, FILTER |
| `backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberWithdrawals.java` | internal | ON CONFLICT |
| `backend/kasl-member/src/main/resources/db/kasl-member/V1__member.sql` | 스키마 변경 | timestamptz, bytea, IDENTITY, 부분 색인 |
| `backend/kasl-member/src/main/resources/db/kasl-member/V2__member_upload_account.sql` | 스키마 변경 | 부분 색인, NOT VALID |
| `backend/kasl-member/src/main/resources/db/kasl-member/V3__member_upload_account_check.sql` | 스키마 변경 | — |
| `backend/kasl-member/src/main/resources/db/kasl-member/V4__report_objection_member.sql` | 스키마 변경 | NOT VALID |
| `backend/kasl-member/src/main/resources/db/kasl-member/V5__report_objection_member_validate.sql` | 스키마 변경 | — |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/LegalRequestFiles.java` | internal | 행 잠금, timestamptz |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/LegalRequestHoldTargetSearch.java` | internal | ILIKE |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/LegalRequestRecords.java` | internal | — |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/LegalRequests.java` | internal | RETURNING, ON CONFLICT, 행 잠금, LIMIT/OFFSET, interval, LISTEN/NOTIFY |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ModerationHoldSnapshots.java` | internal | ::형변환, jsonb, timestamptz |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportAutoBlockAlerts.java` | internal | RETURNING |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportContacts.java` | internal | timestamptz |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportDeadlineAlerts.java` | internal | FILTER |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportFileCopyGuard.java` | internal | — |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportHoldTargetSearch.java` | internal | ILIKE |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportObjections.java` | internal | LIMIT/OFFSET |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportRecords.java` | internal | LIMIT/OFFSET |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/ReportRemovals.java` | internal | — |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/Reports.java` | internal | RETURNING, 행 잠금, advisory, pg_카탈로그, FILTER, LIMIT/OFFSET, interval, timestamptz |
| `backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/TargetMeasures.java` | internal | — |
| `backend/kasl-moderation/src/main/resources/db/kasl-moderation/V1__moderation.sql` | 스키마 변경 | ::형변환, 배열, timestamptz, IDENTITY |
| `backend/kasl-moderation/src/main/resources/db/kasl-moderation/V2__moderation_measures.sql` | 스키마 변경 | timestamptz, IDENTITY, 부분 색인, NOT VALID |
| `backend/kasl-moderation/src/main/resources/db/kasl-moderation/V3__moderation_measures_fill.sql` | 스키마 변경 | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/AdminTestClient.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/CommentTargetContractTest.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/HoldSnapshotContractTest.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/KaslPostgres.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/KaslTestDatabase.java` | kasl-test | pg_카탈로그 |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/MemberPublicContentContractTest.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/PersonalDataAccessRecordTest.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/ReportEditContractTest.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/RequiredDocumentsFixture.java` | kasl-test | — |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/RowLockRace.java` | kasl-test | pg_카탈로그 |
| `backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/TradeRecordFixtures.java` | kasl-test | ::형변환 |
| `examples/demo-site/backend/src/main/java/org/example/demo/clubgrade/ClubGradeService.java` | 사이트 | ON CONFLICT |
| `examples/demo-site/backend/src/main/java/org/example/demo/clubroom/ClubRoomCodes.java` | 사이트 | LIMIT/OFFSET |
| `examples/demo-site/backend/src/main/java/org/example/demo/helpfulvote/HelpfulVoteController.java` | 사이트 | RETURNING, ON CONFLICT |
| `examples/demo-site/backend/src/main/java/org/example/demo/member/ClubProfileExtension.java` | 사이트 | ON CONFLICT |
| `examples/demo-site/backend/src/main/java/org/example/demo/memberpost/MemberPostHoldSnapshots.java` | 사이트 | ::형변환, timestamptz |
| `examples/demo-site/backend/src/main/java/org/example/demo/memberpost/MemberPostNotices.java` | 사이트 | RETURNING, ON CONFLICT |
| `examples/demo-site/backend/src/main/java/org/example/demo/memberpost/MemberPostRepository.java` | 사이트 | RETURNING, 행 잠금, ILIKE, LIMIT/OFFSET |
| `examples/demo-site/backend/src/main/java/org/example/demo/openpost/OpenPostHoldSnapshots.java` | 사이트 | ::형변환, timestamptz |
| `examples/demo-site/backend/src/main/java/org/example/demo/openpost/OpenPostRepository.java` | 사이트 | RETURNING, 행 잠금, ILIKE, LIMIT/OFFSET |
| `examples/demo-site/backend/src/main/java/org/example/demo/partnervisit/PartnerVisitController.java` | 사이트 | — |
| `examples/demo-site/backend/src/main/java/org/example/demo/sampleorder/SampleAdvertisementHoldSnapshots.java` | 사이트 | ILIKE |
| `examples/demo-site/backend/src/main/java/org/example/demo/sampleorder/SampleAdvertisementRecords.java` | 사이트 | — |
| `examples/demo-site/backend/src/main/java/org/example/demo/sampleorder/SampleOrderHoldSnapshots.java` | 사이트 | ::형변환, ILIKE |
| `examples/demo-site/backend/src/main/java/org/example/demo/sampleorder/SampleOrderTradeRecords.java` | 사이트 | 행 잠금 |
| `examples/demo-site/backend/src/main/java/org/example/demo/seminar/SeminarSeats.java` | 사이트 | LOCK TABLE |
| `examples/demo-site/backend/src/main/java/org/example/demo/shop/ShopEntitlements.java` | 사이트 | ON CONFLICT, 행 잠금, LIMIT/OFFSET |
| `examples/demo-site/backend/src/main/java/org/example/demo/shop/ShopFeature.java` | 사이트 | pg_카탈로그 |
| `examples/demo-site/backend/src/main/java/org/example/demo/shop/ShopQuoteService.java` | 사이트 | 행 잠금, LIMIT/OFFSET |
| `examples/demo-site/backend/src/main/resources/db/club-grade/V1__club_grade.sql` | 스키마 변경 | — |
| `examples/demo-site/backend/src/main/resources/db/club-profile/V1__club_profile.sql` | 스키마 변경 | — |
| `examples/demo-site/backend/src/main/resources/db/club-room/V1__club_room.sql` | 스키마 변경 | — |
| `examples/demo-site/backend/src/main/resources/db/example-ordered/V1__example_ordered.sql` | 스키마 변경 | timestamptz, IDENTITY |
| `examples/demo-site/backend/src/main/resources/db/example-page/V1__example_page.sql` | 스키마 변경 | timestamptz, IDENTITY |
| `examples/demo-site/backend/src/main/resources/db/example-post/V1__example_post.sql` | 스키마 변경 | timestamptz, IDENTITY, 부분 색인 |
| `examples/demo-site/backend/src/main/resources/db/helpful-vote/V1__helpful_vote.sql` | 스키마 변경 | — |
| `examples/demo-site/backend/src/main/resources/db/member-post/V1__member_post.sql` | 스키마 변경 | timestamptz, IDENTITY, 부분 색인 |
| `examples/demo-site/backend/src/main/resources/db/member-post/V2__member_post_author_name.sql` | 스키마 변경 | — |
| `examples/demo-site/backend/src/main/resources/db/member-post/V3__member_post_notice.sql` | 스키마 변경 | timestamptz |
| `examples/demo-site/backend/src/main/resources/db/open-post/V1__open_post.sql` | 스키마 변경 | timestamptz, IDENTITY, 부분 색인 |
| `examples/demo-site/backend/src/main/resources/db/partner-visit/V1__partner_visit.sql` | 스키마 변경 | timestamptz, IDENTITY |
| `examples/demo-site/backend/src/main/resources/db/sample-order/V1__sample_order.sql` | 스키마 변경 | timestamptz, IDENTITY |
| `examples/demo-site/backend/src/main/resources/db/sample-order/V2__sample_advertisement.sql` | 스키마 변경 | timestamptz, IDENTITY |
| `examples/demo-site/backend/src/main/resources/db/seminar/V1__seminar.sql` | 스키마 변경 | — |
| `examples/demo-site/backend/src/main/resources/db/shop/V1__shop.sql` | 스키마 변경 | timestamptz, IDENTITY |
<!-- pg-inventory:end -->
