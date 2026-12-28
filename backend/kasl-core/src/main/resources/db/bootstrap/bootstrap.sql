-- KASL DB 부트스트랩: 역할과 스키마, 권한
--
-- 사이트 DB를 만든 직후 superuser(postgres)가 그 DB에 접속해 한 번 실행한다.
-- superuser가 아니어도 된다(DBA가 운영하는 PostgreSQL): CREATEROLE을 가진 DB 소유자가 새로 만드는 역할의 권한을 쓸 수 있게
-- (createrole_self_grant = 'set,inherit') 실행한다. docs/site-guide/external-postgresql.md
-- 여러 번 실행해도 결과가 같다. 사이트 설치 스크립트와 테스트(kasl-test)가 이 파일을 그대로 쓴다.
--
-- 역할 이름: migrator, app, backup, ops 앞에 사이트가 정한 접두어를 붙인다(앱의 kasl.db.role-prefix, 서버의 site.conf DB_ROLE_PREFIX).
-- 접두어는 이 세션의 설정 kasl.role_prefix에서 읽는다. 정하지 않으면 접두어가 없다(migrator, app, backup, ops).
-- 한 PostgreSQL 인스턴스에 KASL 사이트를 여럿 두면 사이트마다 접두어를 다르게 정한다(역할은 인스턴스 전체의 이름이다).
--
-- 사용법:
--   1) DB 만들기 (DB 이름 = 사이트 코드)
--        createdb -U postgres <사이트 코드>
--   2) 이 파일 실행. 접두어를 쓰면 PGOPTIONS로 준다(접두어가 없으면 PGOPTIONS 없이)
--        PGOPTIONS='-c kasl.role_prefix=<접두어>' psql -U postgres -d <사이트 코드> -v ON_ERROR_STOP=1 -f bootstrap.sql
--   3) 비밀번호 설정. 이 파일에는 비밀번호가 없고, 만든 역할은 비밀번호를 정하기 전에는 비밀번호로 로그인할 수 없다.
--      psql의 \password는 비밀번호를 PC에서 해시해 보내므로 서버 로그에 평문이 남지 않는다.
--        psql -U postgres -d <사이트 코드> -c '\password <접두어>migrator'
--        psql -U postgres -d <사이트 코드> -c '\password <접두어>app'
--        psql -U postgres -d <사이트 코드> -c '\password <접두어>backup'
--        psql -U postgres -d <사이트 코드> -c '\password <접두어>ops'
--
-- 이 파일이 하지 않는 것: pg_hba.conf, ops 역할의 pgaudit 설정(서버 구성), 비밀번호.
-- JDBC로도 한 번에 실행할 수 있게 psql 전용 명령(\로 시작하는 줄, :변수)을 쓰지 않는다. JDBC에서는 앞에 SET kasl.role_prefix = '<접두어>';을 붙인다.

DO $$
DECLARE
    prefix text := coalesce(pg_catalog.current_setting('kasl.role_prefix', true), '');
    migrator text;
    app text;
    backup text;
    ops text;
    role_name text;
    schema_name text;
BEGIN
    -- 접두어는 비우거나, 소문자로 시작해 밑줄로 끝나는 40자 이하의 소문자·숫자·밑줄이다(DbRoles.PREFIX와 같다)
    IF prefix !~ '^([a-z][a-z0-9_]{0,38}_)?$' THEN
        RAISE EXCEPTION 'kasl.role_prefix의 모양이 틀렸다: %', prefix USING ERRCODE = '22023';
    END IF;
    migrator := prefix || 'migrator';
    app := prefix || 'app';
    backup := prefix || 'backup';
    ops := prefix || 'ops';

    -- 1. 역할 -------------------------------------------------------------
    -- migrator: 스키마 소유자. 스키마 변경(migrate 모드)에서만 쓴다.
    -- app:      앱 실행. 데이터 읽기·쓰기만 한다.
    -- backup:   전체 덤프용. 읽기만 한다. 세션 테이블 등 덤프에서 빼는 테이블은 읽지 못한다.
    -- ops:      운영자가 psql로 직접 접속할 때 쓴다(postgres 대신). 보존 스키마(kasl_retained) 밖의 모든 스키마를 읽는다.
    --           쓰지는 못한다: 권한·설정·보류를 직접 고치면 화면의 확인과 감사 로그를 지나친다. 데이터는 관리자 화면이나 서버 명령으로 고친다.
    -- 특권(SUPERUSER 등)은 처음 만들 때 끄고, 이미 있는 역할은 특권이 켜져 있을 때만 끈다. 특권을 바꾸는 ALTER ROLE은 superuser만
    -- 할 수 있어서, 늘 실행하면 CREATEROLE만 가진 DBA 역할로는 이 파일을 실행할 수 없다(외부 PostgreSQL).
    FOREACH role_name IN ARRAY ARRAY[migrator, app, backup, ops] LOOP
        IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = role_name) THEN
            EXECUTE format(
                'CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS',
                role_name);
        ELSE
            IF EXISTS (SELECT FROM pg_catalog.pg_roles
                        WHERE rolname = role_name
                          AND (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls)) THEN
                EXECUTE format(
                    'ALTER ROLE %I NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS',
                    role_name);
            END IF;
            EXECUTE format('ALTER ROLE %I LOGIN', role_name);
        END IF;
    END LOOP;

    -- ops는 pg_read_all_data를 받지 않는다: 그 역할은 보존 스키마(kasl_retained, 법령·영장 때문에 따로 보관하는 사본)까지 읽는다.
    -- 읽기 권한은 아래 3·4번에서 보존 스키마를 뺀 스키마마다 준다. 이 역할을 이미 받은 DB에서 다시 실행하면 여기서 거둔다.
    IF pg_catalog.pg_has_role(ops, 'pg_read_all_data', 'MEMBER') THEN
        EXECUTE format('REVOKE pg_read_all_data FROM %I', ops);
    END IF;
    -- backup은 pg_read_all_data를 받지 않는다: 그 역할은 관리자 세션 테이블(kasl.spring_session, 세션 id 평문)까지 읽는다.
    -- 읽기 권한은 아래 3·4번에서 스키마와 기본 권한으로 준다. 이 역할을 이미 받은 DB에서 다시 실행하면 여기서 거둔다.
    IF pg_catalog.pg_has_role(backup, 'pg_read_all_data', 'MEMBER') THEN
        EXECUTE format('REVOKE pg_read_all_data FROM %I', backup);
    END IF;

    -- 2. DB 권한 ----------------------------------------------------------
    -- PUBLIC의 기본 권한(CONNECT, TEMPORARY)을 거두고 접속만 다시 준다.
    -- TEMPORARY를 주지 않으므로 app은 임시 스키마(pg_temp)에도 객체를 만들 수 없다.
    EXECUTE format('REVOKE ALL ON DATABASE %I FROM PUBLIC', current_database());
    EXECUTE format('REVOKE ALL ON DATABASE %I FROM %I, %I, %I, %I', current_database(), migrator, app, backup, ops);
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO %I, %I, %I, %I', current_database(), migrator, app, backup, ops);

    -- 3. 스키마 -----------------------------------------------------------
    -- public은 쓰지 않는다. 모든 계정의 권한을 거둔다.
    REVOKE ALL ON SCHEMA public FROM PUBLIC;
    EXECUTE format('REVOKE ALL ON SCHEMA public FROM %I, %I, %I, %I', migrator, app, backup, ops);

    EXECUTE format('CREATE SCHEMA IF NOT EXISTS kasl AUTHORIZATION %I', migrator);
    EXECUTE format('CREATE SCHEMA IF NOT EXISTS kasl_audit AUTHORIZATION %I', migrator);
    EXECUTE format('CREATE SCHEMA IF NOT EXISTS site AUTHORIZATION %I', migrator);
    EXECUTE format('ALTER SCHEMA kasl OWNER TO %I', migrator);
    EXECUTE format('ALTER SCHEMA kasl_audit OWNER TO %I', migrator);
    EXECUTE format('ALTER SCHEMA site OWNER TO %I', migrator);
    -- 보존 스키마: 영장·법원 명령이나 법령상 보존 의무로 보류를 걸 때 뜬 사본을 운영 데이터와 따로 둔다(개인정보 보호법 제21조 ③).
    -- app이 사본을 뜨고 열고 파기하며, backup이 덤프에 담는다. ops는 읽지 못한다(운영자 직접 접속에서 보이지 않게).
    EXECUTE format('CREATE SCHEMA IF NOT EXISTS kasl_retained AUTHORIZATION %I', migrator);
    EXECUTE format('ALTER SCHEMA kasl_retained OWNER TO %I', migrator);

    REVOKE ALL ON SCHEMA kasl, kasl_audit, site, kasl_retained FROM PUBLIC;
    EXECUTE format('REVOKE ALL ON SCHEMA kasl, kasl_audit, site, kasl_retained FROM %I, %I, %I', app, backup, ops);
    -- 쓰기만 하고 만들지는 못한다. 모든 스키마에서 CREATE는 migrator(소유자)만 갖는다.
    EXECUTE format('GRANT USAGE ON SCHEMA kasl, kasl_audit, site, kasl_retained TO %I, %I', app, backup);
    -- ops의 USAGE는 아래 4번에서 보존 스키마를 뺀 스키마마다 준다.

    -- 4. 기본 권한 --------------------------------------------------------
    -- migrator가 kasl·site에 새로 만드는 테이블·시퀀스·함수에 app 권한이 자동으로 붙는다. ops에는 읽기만 붙는다(아래).
    -- kasl_audit는 대상에서 뺀다. 감사 테이블은 스키마 변경 파일에서 테이블마다
    -- 열을 지정한 INSERT와 SELECT만 준다. 표 단위 INSERT가 있으면 열 단위 회수가 효과가 없다.
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl, site'
                   ' GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO %I', migrator, app);
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl, site'
                   ' GRANT USAGE, SELECT ON SEQUENCES TO %I', migrator, app);

    -- backup은 migrator가 세 스키마에 새로 만드는 모든 테이블·시퀀스를 읽는다. 테이블마다 권한을 적지 않아도 되므로
    -- 새 테이블이 덤프에서 빠지거나 덤프가 권한 오류로 멈추는 일이 없다. 감사 스키마도 넣는다(읽기뿐이다).
    -- 읽지 못하게 하는 것은 덤프에서 빼는 테이블(세션 등 잃어도 되는 일회성 데이터)뿐이고, 스키마 변경 파일이
    -- kasl.backup_exclude(…)로 등록하면 그 함수가 SELECT를 거둔다(코어 V1__core.sql).
    -- 기본 권한은 그 뒤에 만드는 테이블에만 붙는다. 이미 있는 테이블의 권한은 그 파일이 준다(테이블의 주인인 migrator가 실행한다).
    -- 보존 스키마도 담는다: 복원하면 보존 대상이 사라지면 안 된다. kasl.backup_exclude(…)는 이 스키마의 테이블을 받지 않는다.
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl, kasl_audit, site, kasl_retained'
                   ' GRANT SELECT ON TABLES TO %I', migrator, backup);
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl, kasl_audit, site, kasl_retained'
                   ' GRANT SELECT ON SEQUENCES TO %I', migrator, backup);

    -- 보존 스키마: app은 사본을 뜨고 열고 파기한다(읽기·쓰기). ops는 아무 권한도 없다. 다시 실행하면 잘못 준 권한을 거둔다.
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl_retained'
                   ' GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO %I', migrator, app);
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl_retained'
                   ' GRANT USAGE, SELECT ON SEQUENCES TO %I', migrator, app);
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl_retained REVOKE ALL ON TABLES FROM %I', migrator, ops);
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl_retained REVOKE ALL ON SEQUENCES FROM %I', migrator, ops);
    EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA kasl_retained FROM %I', ops);
    EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA kasl_retained FROM %I', ops);

    -- ops의 읽기 범위: 보존 스키마와 public(쓰지 않는다)을 뺀 모든 스키마. 목록을 적지 않고 카탈로그에서 센다.
    -- 스키마는 이 파일만 만든다(migrator에게는 DB의 CREATE가 없다, 2번). 새 스키마를 더하는 버전은 이 파일을 다시 실행하게 하고, 그때 다시 센다.
    -- 스키마를 정하지 않은(전역) 기본 권한은 쓰지 않는다: 전역 기본 권한은 스키마별로 거둘 수 없어 보존 스키마의 새 테이블에도 붙는다.
    -- 기본 권한은 새 테이블에만 붙으므로 이미 있는 테이블에도 준다.
    -- 쓰기, 시퀀스 사용, 함수 실행은 거둔다. 다시 실행하면 손으로 준 권한도 읽기만 남는다. 표를 골라 거두지 않고 기본 권한에서도 거둬 새 표에도 적용된다.
    FOR schema_name IN
        SELECT n.nspname FROM pg_catalog.pg_namespace n
         WHERE n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public', 'kasl_retained')
         ORDER BY 1
    LOOP
        EXECUTE format('REVOKE CREATE ON SCHEMA %I FROM %I', schema_name, ops);
        EXECUTE format('REVOKE INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER, MAINTAIN ON ALL TABLES IN SCHEMA %I FROM %I',
                       schema_name, ops);
        EXECUTE format('REVOKE USAGE, UPDATE ON ALL SEQUENCES IN SCHEMA %I FROM %I', schema_name, ops);
        EXECUTE format('REVOKE EXECUTE ON ALL FUNCTIONS IN SCHEMA %I FROM %I', schema_name, ops);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA %I'
                       ' REVOKE INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER, MAINTAIN ON TABLES FROM %I',
                       migrator, schema_name, ops);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA %I REVOKE USAGE, UPDATE ON SEQUENCES FROM %I',
                       migrator, schema_name, ops);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA %I REVOKE EXECUTE ON FUNCTIONS FROM %I',
                       migrator, schema_name, ops);
        EXECUTE format('GRANT USAGE ON SCHEMA %I TO %I', schema_name, ops);
        EXECUTE format('GRANT SELECT ON ALL TABLES IN SCHEMA %I TO %I', schema_name, ops);
        EXECUTE format('GRANT SELECT ON ALL SEQUENCES IN SCHEMA %I TO %I', schema_name, ops);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA %I GRANT SELECT ON TABLES TO %I',
                       migrator, schema_name, ops);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA %I GRANT SELECT ON SEQUENCES TO %I',
                       migrator, schema_name, ops);
    END LOOP;

    -- 함수는 PostgreSQL 기본값이 "누구나 실행"이다. 이 기본값을 없애고 kasl·site의 함수만 app에 준다.
    -- kasl_audit의 함수(봉인, 파기)는 스키마 변경 파일에서 함수마다 실행 권한을 준다.
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC', migrator);
    EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA kasl, site'
                   ' GRANT EXECUTE ON FUNCTIONS TO %I', migrator, app);

    -- 5. 검색 경로 --------------------------------------------------------
    -- psql로 직접 접속해도 사이트 스키마가 기본이 된다. 코어 테이블은 스키마 이름을 붙여 쓴다.
    EXECUTE format('ALTER ROLE %I SET search_path = site', app);
END
$$;
