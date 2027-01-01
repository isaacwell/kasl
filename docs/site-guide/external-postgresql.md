# 외부 PostgreSQL (DBA가 운영하는 DB)

KASL의 기본 배포는 사이트 서버에서 PostgreSQL 18을 컨테이너로 직접 실행합니다(`<사이트>-db`). 규모가 큰 회사나 단체는 DBA 조직이 DB를 따로 운영하는 경우가 많습니다. 그 DB가 PostgreSQL이면 이 안내대로 **DBA가 운영하는 PostgreSQL에 붙는 방식**(`DB_MODE=external`)으로 배포합니다.

이 방식은 KASL의 서버 도구(`kasl-render`, `kasl-install-site`, `kasl-deploy`, `server-check`)가 그대로 지원합니다. 권장 인프라를 쓰든 안 쓰든 앱이 DB에 기대는 조건(아래 "DBA가 갖출 것")은 같습니다. 다른 역할은 [운영 환경 조건](../environment/README.md)의 "역할 목록"에 있습니다.

## 달라지는 것

| 항목 | 기본(`DB_MODE=container`) | 외부(`DB_MODE=external`) |
| --- | --- | --- |
| DB 서버 | 사이트 서버의 `<사이트>-db` 컨테이너 | DBA의 PostgreSQL 18. 사이트 서버에 DB 유닛과 `backend` 네트워크가 없습니다 |
| 역할·스키마 만들기 | `kasl-install-site`가 superuser로 `bootstrap.sql` 실행 | DBA가 `bootstrap.sql`을 실행합니다(superuser가 아니어도 됩니다, 아래) |
| 역할 비밀번호 | `kasl-install-site`가 secret의 값으로 맞춥니다 | DBA가 정해 운영자에게 안전한 길로 넘기고, 운영자가 secret으로 등록합니다 |
| 접속 | 내부 네트워크, 암호화 없음 | 인터넷 없는 `outbound` 네트워크에서 아웃바운드 프록시를 지나 TLS(`verify-full` 권장). 주소만 아웃바운드 프록시로 변경하고 인증서는 `DB_HOST`로 확인합니다. CA 인증서는 secret `db.ca-cert`. `DB_PORT`가 5432가 아니면 `server-setup --egress-port <포트>` |
| superuser 비밀번호 | secret `db.postgres-password` | KASL에 없습니다 |
| pgaudit | KASL의 DB 이미지, 운영자의 역할에 켬 | DBA 쪽. 없으면 DBA의 접근 기록으로 대신합니다 |
| 매일 덤프·배포 직전 덤프 | KASL(`backup` 역할) | `DB_DUMP=kasl`이면 KASL이 그대로, `DB_DUMP=dba`면 하지 않습니다 |
| 복구 | `restore recover`가 DB와 파일을 되돌립니다 | DB는 DBA가 되돌리고, `restore recover --db-restored-at`이 파일과 다시 적용을 담당합니다 |
| 감시 | `host-watch`가 DB 유닛의 재시작을 확인합니다 | DBA가 확인합니다. `server-check`가 `kasl-db-check`로 접속과 조건을 확인합니다 |

## DBA가 갖출 것

| 항목 | 조건 | 이유 |
| --- | --- | --- |
| 버전 | PostgreSQL **18** | KASL은 18에서만 테스트합니다. 19 이상은 `kasl-db-check`가 경고합니다 |
| 클러스터와 역할 이름 | 이 사이트의 역할 이름(`<접두어>migrator`, `<접두어>app`, `<접두어>backup`, `<접두어>ops`)이 비어 있는 클러스터 | 역할은 클러스터 전체에서 이름이 하나입니다. 접두어는 `site.conf`의 `DB_ROLE_PREFIX`(비우면 접두어 없이 `migrator` 등). **한 클러스터에 KASL 사이트를 여럿 두려면 사이트마다 접두어를 다르게 정합니다**(아래 "역할 이름을 사이트별로"). 같은 클러스터에 다른 시스템의 DB가 있는 것은 괜찮습니다 |
| DB 이름 | **사이트 코드**(`site.conf`의 `SITE`) | 스키마 변경(`migrate`)이 접속한 DB 이름이 사이트 코드인지 확인하고 다르면 중단됩니다 |
| 인코딩·로캘 | `UTF8`, `builtin` 제공자 `C.UTF-8` | KASL이 테스트한 조합입니다. 다른 로캘도 동작은 하지만 정렬 순서가 달라질 수 있어 `kasl-db-check`가 경고합니다 |
| TLS | 서버 인증서와 그 CA. `pg_hba.conf`에서 이 사이트의 역할은 `hostssl … scram-sha-256`만 | 앱 서버와 DB 서버 사이는 내부망이라도 암호화합니다(개인정보가 지나갑니다). KASL은 `sslmode=disable`을 받지 않습니다 |
| 접근 제한 | `pg_hba.conf`와 DB 서버의 방화벽에서 **사이트 서버의 주소만** 이 DB에 받습니다 | 사이트 서버의 방화벽은 나가는 연결을 포트로만 가르고 목적지 주소로는 가르지 않습니다(아래 "네트워크"). 받는 쪽에서 좁힙니다 |
| 연결 수 | `app` 30개, `migrator` 5개, `backup` 3개 정도의 여유 | 앱의 연결 풀은 10개이고, 서버 명령(`kasl-cmd`)이 같은 크기의 풀을 하나 더 만듭니다. 무중단 배포(`DEPLOY_STRATEGY=blue-green`)는 전환하는 동안 앱 둘이 함께 실행되므로 풀이 하나 더 있습니다(서버 명령까지 최대 30개). 필요하면 `ALTER ROLE app CONNECTION LIMIT 30` |
| 연결 중계 | PgBouncer 같은 중계를 쓴다면 **session 모드만** | 앱이 세션 단위 잠금(advisory lock)과 세션 설정(`SET lock_timeout`)을 사용합니다. transaction 모드에서는 깨집니다 |
| 서버 설정 | 따로 변경할 것이 없습니다 | 잠금 대기·문장 실행 한도는 스키마 변경이 연결마다 겁니다. 시간대는 JDBC 드라이버가 연결마다 앱의 시간대(UTC)로 둡니다. psql로 확인할 때 헷갈리지 않게 `ALTER DATABASE <사이트> SET timezone = 'UTC'`를 권합니다 |
| 백업 보관 기간 | 삭제한 데이터가 DBA의 백업(보관본, PITR용 WAL 포함)에서 사라지기까지의 **최대 날수**를 KASL 운영자에게 알립니다 | 처리방침과 이용약관에 "삭제한 정보가 백업에 며칠까지 남는지"를 기재합니다. 실제보다 짧게 기재하면 처리방침이 사실과 다릅니다(개인정보 보호법 제21조, 제30조) |
| 확장 | 필요 없습니다 | KASL의 스키마 변경은 확장을 만들지 않습니다 |
| pgaudit | 선택(권장) | 아래 "pgaudit" |

### DBA가 실행하는 SQL

아래는 **superuser가 아닌** DBA 역할(예: `dba_admin`)로 실행하는 순서입니다. superuser로 실행해도 같습니다(그때는 1과 2의 `createrole_self_grant`가 필요 없습니다). `<사이트>`는 사이트 코드로 대체합니다.

1. (클러스터에 한 번, superuser) 사이트를 만들 DBA 역할에 역할 만들기와 DB 만들기 권한을 부여합니다.

   ```sql
   CREATE ROLE dba_admin LOGIN CREATEROLE CREATEDB;           -- 이미 있으면 ALTER ROLE dba_admin CREATEROLE CREATEDB
   ```

   KASL의 어느 역할도 `pg_read_all_data`를 받지 않으므로 DBA에게 그 역할을 줄 권한도 필요 없습니다.

2. (`dba_admin`) DB를 만듭니다.

   ```sql
   CREATE DATABASE <사이트> TEMPLATE template0 ENCODING 'UTF8'
       LOCALE_PROVIDER 'builtin' BUILTIN_LOCALE 'C.UTF-8' LOCALE 'C.UTF-8';
   ALTER DATABASE <사이트> SET timezone = 'UTC';
   ```

3. (`dba_admin`, 새 DB에 접속) KASL의 부트스트랩 SQL을 **그대로** 실행합니다. 파일은 사이트가 사용하는 KASL 버전의 `backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql`(서버 도구 번들의 `share/bootstrap.sql`과 같습니다)입니다. 이 세션에서만 `createrole_self_grant`를 활성화해 둡니다: 새로 만든 역할로 스키마를 만들고(`CREATE SCHEMA … AUTHORIZATION migrator`) 기본 권한을 정하고(`ALTER DEFAULT PRIVILEGES FOR ROLE migrator`), 다시 실행할 때 `migrator`가 이미 만든 테이블의 읽기 권한을 `ops`에 부여하려면(`GRANT SELECT ON ALL TABLES IN SCHEMA …`) 그 역할의 권한이 필요하기 때문입니다(`set,inherit` 둘 다).

   ```sh
   PGOPTIONS='-c createrole_self_grant=set,inherit -c kasl.role_prefix=<접두어>' \
     psql "host=<DB 서버> dbname=<사이트> user=dba_admin sslmode=verify-full" \
          --set ON_ERROR_STOP=1 -f bootstrap.sql
   ```

   `kasl.role_prefix`는 역할 이름의 접두어입니다(`site.conf`의 `DB_ROLE_PREFIX`와 같은 값, 예: `demo_`). 접두어를 사용하지 않으면 `-c kasl.role_prefix=…`를 제외합니다. 아래의 역할 이름은 모두 이 접두어를 붙인 이름입니다.

   여러 번 실행해도 결과가 같습니다. 역할을 처음 만들 때만 특권(SUPERUSER 등)을 비활성화하고, 이미 있는 역할은 특권이 활성화되어 있을 때만 비활성화합니다(그것은 superuser만 할 수 있습니다).

4. (`dba_admin`) 비밀번호를 정합니다. `\password`는 PC에서 해시해 보내므로 서버 로그에 평문이 남지 않습니다.

   ```
   \password migrator
   \password app
   \password backup        -- DB_DUMP=kasl일 때. dba면 ALTER ROLE backup NOLOGIN
   ```

   `ops`는 KASL 운영자가 psql로 직접 확인할 때 사용하는 읽기 전용 역할입니다(보존 스키마 `kasl_retained`를 제외한 모든 스키마의 읽기). 비상 수정은 DBA가 합니다. 이 방식에서는 서버의 `kasl-db`를 사용할 수 없습니다. 운영자가 여럿이면 `ops`를 함께 사용하지 않고, 사람마다 역할을 만들어 `ops`의 구성원으로 둡니다. 누가 실행했는지 역할 이름으로 구분되고, 그만둔 사람의 역할만 없앨 수 있습니다.

   ```sql
   ALTER ROLE ops NOLOGIN;
   CREATE ROLE ops_kim LOGIN IN ROLE ops;
   ALTER ROLE ops_kim SET idle_session_timeout = '15min';
   \password ops_kim
   ```

   내부 정책이 운영자의 DB 직접 접속을 허용하지 않으면 `ALTER ROLE ops NOLOGIN`으로 둡니다. 역할 자체는 있어야 합니다(스키마 변경이 이력 테이블의 읽기 권한을 `app`과 `ops`에 부여합니다).

5. (선택) 3에서 붙은 자기 권한을 거둡니다. 부트스트랩을 다시 실행할 때는 다시 줍니다.

   ```sql
   REVOKE migrator, app, backup, ops FROM dba_admin;   -- 역할을 관리할 권한(ADMIN)은 남는다
   ```

### 필요한 권한과 이유

| 역할 | 갖는 것 | 이유 |
| --- | --- | --- |
| `migrator` | 스키마 `kasl`·`kasl_audit`·`site`·`kasl_retained`의 소유자. 그 밖에는 DB 접속뿐 | 스키마 변경(`--kasl.mode=migrate`)에서만 사용합니다. 감사 로그의 봉인·파기 함수(`SECURITY DEFINER`)의 소유자이기도 합니다. superuser가 아닙니다 |
| `app` | 네 스키마의 사용, `kasl`·`site`·`kasl_retained`의 읽기·쓰기, 감사 테이블은 열을 정한 INSERT와 SELECT, 봉인 함수의 실행 | 앱이 사용합니다. 객체를 만들지 못하고 임시 테이블도 못 만듭니다(DB의 `CREATE`·`TEMPORARY`를 거둡니다). 감사 로그를 수정하거나 삭제하지 못합니다 |
| `backup` | 네 스키마(보존 스키마 포함)의 사용, `migrator`가 만든 테이블·시퀀스의 SELECT(기본 권한). 세션 테이블 등 덤프에서 제외하는 테이블은 읽지 못합니다 | 매일 덤프(`DB_DUMP=kasl`). 읽기만 합니다. `pg_read_all_data`는 주지 않습니다 |
| `ops` | 보존 스키마와 `public`을 제외한 모든 스키마의 사용과 SELECT(부트스트랩이 카탈로그에서 세어 줍니다). 데이터를 수정할 권한과 함수 실행 권한은 없습니다. 보존 스키마 `kasl_retained`에는 권한이 없습니다. `pg_read_all_data`는 주지 않습니다 | 운영자의 직접 조회. pgaudit 기록 대상. 보존 스키마는 영장·법령 근거 보류의 사본이라 운영자 직접 접속에서 조회되지 않게 합니다(접근할 수 있는 사람을 줄입니다, 개인정보 보호법 제21조 ③) |
| DBA 역할 | `CREATEROLE`, DB 소유자 | 부트스트랩과 비밀번호. 앱은 이 역할을 모릅니다. DB 소유자라 보존 스키마도 읽을 수 있습니다(superuser와 같은 한계) |

**superuser는 KASL의 어느 단계에도 필요 없습니다.** 클러스터 관리자가 1의 한 줄을 한 번 실행하면 그 뒤는 superuser 없이 됩니다. 비교: 기본 배포에서 KASL이 superuser를 사용하는 곳은 부트스트랩, 비밀번호 맞추기, pgaudit 활성화, `restore recover`의 DB 삭제하고 다시 만들기인데, 외부 방식에서는 모두 DBA의 일이 됩니다.

### pgaudit

기본 배포는 운영자가 자기 역할로 실행한 조회 문장을 pgaudit으로 남겨 서버 접속기록에 추가합니다. 외부 방식에서 DB 서버의 로그는 DBA의 것이라 KASL이 가져오지 않습니다.

- **권장**: DBA가 `shared_preload_libraries`에 pgaudit을 두고 `CREATE EXTENSION pgaudit`, 운영자의 역할마다 `ALTER ROLE ops_kim SET pgaudit.log = 'read, write'`, `ALTER ROLE ops_kim SET pgaudit.log_parameter = off`(`ops`에 건 설정은 구성원에게 이어지지 않습니다. 역할 설정은 superuser 또는 `GRANT SET ON PARAMETER pgaudit.log`가 필요합니다). 그 로그의 보관은 DBA의 접속기록 보관 절차를 따릅니다.
- **없으면 잃는 것**: 운영자가 무엇을 조회했는지가 남지 않습니다. 자체 DB 접근제어 제품이나 DBA의 접속 기록이 그 자리를 대신해야 하고, 그것도 없으면 운영자의 역할을 만들지 않고 운영자의 DB 직접 접속을 하지 않습니다. 앱 안의 개인정보 조회·처리 기록(감사 로그)은 pgaudit과 무관하게 그대로 남습니다.

## KASL 운영자가 하는 일

1. **사이트 프로젝트** `deploy/site.conf`(새 사이트 생성기가 만듭니다. 수정한 뒤 `./kasl ops check site-conf`):

   ```
   DB_MODE=external
   DB_DUMP=kasl        # 또는 dba (아래 "백업과 복구")
   DB_BACKUP_KEEP_DAYS=30   # 지운 데이터가 DBA의 백업에서 사라지기까지의 최대 날수(DBA에게 받습니다. 백업이 없으면 0)
   ```

   **백업 날수**: `backend/src/main/resources/application.yaml`의 `kasl.legal.backup-retention-days`를 `DB_BACKUP_KEEP_DAYS`와 60(KASL의 파일 백업) 가운데 큰 값으로 맞춥니다(30이면 60 그대로, 90이면 90). `DB_DUMP=kasl`이어도 DBA가 자기 백업을 따로 두면 그 날수를 입력합니다. 둘이 어긋나면 `./kasl ops check site-conf`가 실패하고, 서버에서도 앱이 시작하지 않습니다. 업로드 파일의 백업도 직접 맡으면(`BACKUP=external`) KASL이 그 날수를 모르므로 `check site-conf`가 DBA의 날수보다 짧은 것만 차단합니다. 파일 백업의 날수까지 비교해 큰 값인지는 직접 확인합니다. 값을 변경하면 처리방침과 이용약관 화면에 "갱신 필요"가 뜨므로 새 버전을 시행합니다.

2. **서버의** `server.conf`(서버마다 다른 값):

   ```
   DB_HOST=db.example.org    # 이름 또는 IPv4 주소
   DB_PORT=5432
   DB_SSLMODE=verify-full         # verify-full(권장) | verify-ca | require
   ```

   `require`는 암호화만 하고 상대가 그 DB 서버인지 확인하지 않습니다. `kasl-render`와 `server-check`가 경고합니다. `verify-full`은 인증서의 이름이 `DB_HOST`와 맞아야 합니다.

3. **비밀 값**(`docs/manual/operator/03-secrets.md`): `spring.datasource.password`(app), `kasl.migrate.password`(migrator), `DB_DUMP=kasl`이면 `db.backup-password`(backup). `db.postgres-password`는 등록하지 않습니다. CA 인증서는 비밀이 아니지만 컨테이너에 전달하는 방법이 같아 secret으로 둡니다.

   ```sh
   kasl-secret set <사이트> db.ca-cert < ca.crt
   ```

   사이트 설치 전에는 서버가 `site.conf`를 몰라 `kasl-secret list`가 기본 배포의 목록을 표시합니다. 처음에는 `./kasl ops push secrets <서버 별칭> --only <이름>`으로 위의 것만 넣고, 설치 뒤에 `kasl-secret list`로 누락된 것이 없는지 확인합니다.

4. **사이트 설치**: `kasl-install-site <사이트> --deploy-dir … --server-conf …`. DB를 실행하거나 부트스트랩하지 않고, 유닛을 만든 뒤 `kasl-db-check`로 외부 DB에 실제로 붙어 조건을 확인합니다. 문제가 있으면 설치를 중단합니다.

5. **확인**: `kasl-db-check <사이트>`(언제든), `server-check <사이트>`(그 결과를 포함합니다). `kasl-db-check`가 확인하는 것: TLS 여부와 버전, PostgreSQL 버전, 인코딩·로캘, `app`에 특권과 다른 역할이 없는지, DB의 `CREATE`·`TEMPORARY`가 없는지, 객체를 만들 수 있는 스키마가 없는지, 네 스키마(보존 스키마 `kasl_retained` 포함)의 소유자, 네 역할, `ops`가 보존 스키마를 읽지 못하는지(`pg_read_all_data` 없음, USAGE 없음)와 데이터를 수정할 수 없는지, `migrator`가 네 스키마에 만들 수 있는지, `backup`이 보존 스키마까지 모두 읽을 수 있는지, 연결 수 한도, 시간대, pgaudit 확장, 스키마 변경 이력. 아무것도 변경하지 않습니다. 권장 인프라를 사용하지 않으면(`kaslInfra=none`) 같은 항목을 DBA가 SQL로 확인합니다.

6. **배포**는 그대로 `./kasl ops deploy <서버 별칭> <이미지>`입니다. `--db-image`는 사용하지 않습니다(서버가 거부합니다). 서버의 `kasl-deploy run`은 점검 모드를 켜기 전에 `app`·`migrator` 접속을 확인하고, 실패하면 아무것도 변경하지 않고 중단됩니다.

### 네트워크

외부 방식의 유닛은 이렇게 닿습니다. `backend`(인터넷 없는 내부 네트워크)는 외부 호스트에 닿지 않으므로 만들지 않습니다.

| 유닛 | 네트워크 | DB 접속 |
| --- | --- | --- |
| app | `imaging`, `proxy`, `outbound` (`KASL_OUTBOUND_CONNECTTO=<DB_HOST>:<DB_PORT>:10.90.6.10:<DB_PORT>`) | `jdbc:postgresql://<DB_HOST>:<DB_PORT>/<사이트>?currentSchema=site&sslmode=<DB_SSLMODE>[&sslrootcert=/run/kasl/db-ca.crt]` |
| migrate, `kasl-cmd` | `outbound` (migrate는 기본 배포에서 `backend`뿐이었습니다. 같은 connect-to) | 같은 주소, `migrator` |
| backup-dump, predeploy-dump (`DB_DUMP=kasl`) | `outbound` | `PGHOST`·`PGHOSTADDR`(문 주소)·`PGPORT`·`PGSSLMODE`·`PGSSLROOTCERT`, `backup` |

사이트 서버의 nftables는 서비스 사용자(`kasl`)가 나가는 연결을 443과 표준 포트(SMTP 25·465·587, PostgreSQL 5432, clamd 3310), `server-setup --egress-port`로 추가한 포트로만 허용하고 나머지는 거부합니다. 목적지 주소는 확인하지 않습니다. 루트 없는 Podman의 컨테이너가 나가는 연결은 호스트의 `kasl` 사용자 연결로 인식되므로 유닛마다 목적지를 나눠 차단할 수 없습니다. 그래서 "이 DB에는 사이트 서버만"은 **DB 쪽**(`pg_hba.conf`의 주소, DB 서버 방화벽)에서 겁니다. DB가 내부망 안에만 있으면 사이트 서버에서 그 망으로 가는 길(VPN, 전용 회선, 같은 VPC)은 내부의 망 담당과 정합니다.

## 책임 나누기

| 일 | DBA | KASL 운영자 |
| --- | --- | --- |
| PostgreSQL 설치·버전 올리기·보안 패치 | ● (18의 마이너 버전은 언제든. 메이저 버전은 KASL이 지원을 밝힌 뒤) | 버전을 업그레이드하기 전과 뒤에 `kasl-db-check`, 스테이징에서 E2E |
| 역할·스키마·비밀번호, `pg_hba.conf`, TLS 인증서 | ● | 비밀번호와 CA를 secret으로 등록하고 앱을 다시 시작 |
| 스키마 변경(migrate) | 시간 창 합의, 잠금 감시 | ● 배포가 실행합니다(아래) |
| DB 백업·PITR·복원 훈련 | ● | `DB_DUMP=kasl`이면 KASL 덤프도 있습니다(두 번째 사본). DBA의 보관 날수를 받아 처리방침의 날수와 맞춥니다 |
| 업로드 파일 백업(restic → R2) | — | ● 그대로 |
| DB 감시(용량, 연결 수, 복제, 느린 문장) | ● | 앱의 운영 알림과 `server-check` |
| 감사 로그(앱 안의 개인정보 처리 기록) 3년 보관·봉인·내보내기 | DB 안에 있으니 백업에 포함 | ● 앱이 봉인하고 R2 감사 버킷(3년 잠금)에 올립니다. 그대로입니다 |
| 운영자 서버 접속기록 | — | ● 그대로(SSH, sudo, 서버 명령) |
| DB 직접 접속의 접속기록(운영자의 역할, DBA 자신) | ● pgaudit 또는 접근제어 제품으로 남기고 보관 | 운영자가 자기 역할로 접속하면 DBA의 기록에 남는 것을 압니다 |
| 침해 뒤 복구 | DB를 정한 시각으로 되돌립니다 | 파일을 채우고 다시 적용(`replay`)합니다 |

개인정보의 안전성 확보조치 기준과의 관계:

- **제8조(접속기록)**: 앱의 관리자 화면 접속과 개인정보 처리 기록은 DB 방식과 무관하게 KASL 앱이 남기고 3년 보관합니다. 개인정보처리시스템에 DB 서버가 들어가므로, DB에 직접 접속한 사람(운영자의 `ops`, DBA)의 기록은 **DBA 쪽에서** 남기고 같은 기간 보관해야 합니다. 기본 배포에서 KASL이 pgaudit으로 하던 일이 DBA에게 넘어갑니다. 제8조 ③(위·변조 방지)도 그 기록에 같이 걸립니다.
- **제5조(권한)**: `app`의 최소 권한은 부트스트랩이 정하고 `kasl-db-check`가 확인합니다. DBA 계정의 권한 부여·말소 기록(3년)은 DBA 쪽의 절차입니다.
- **제7조 ④(전송 구간 암호화)**: 앱 서버와 DB 서버 사이는 TLS입니다(`sslmode=disable`을 받지 않습니다).
- **제11조(백업·복구 계획)**: DB 백업과 복구 테스트는 DBA의 계획에 들어갑니다. 내부 관리계획에 "DB 백업: DBA, 파일 백업: 운영자"처럼 나눈 것을 기재합니다.

## 스키마 변경 (migrate)

스키마 변경은 지금처럼 배포가 실행합니다(`kasl-deploy run`의 3단계, `migrator` 계정, 앱을 중지한 점검 모드 안). DBA가 따로 SQL을 실행하지 않습니다.

- **잠금 대기와 실행 한도**: 연결마다 `lock_timeout` 5초, `statement_timeout` 60초를 겁니다. 공유 서버에서 다른 시스템의 긴 트랜잭션이나 백업 작업이 KASL 테이블에 잠금을 쥐고 있으면 기다리지 않고 실패합니다. 실패하면 아무것도 변경되지 않거나(파일 단위 트랜잭션) 실패한 파일만 기록되고, 배포는 직전 이미지로 앱을 되돌립니다. KASL의 테이블은 KASL만 사용하므로 보통은 걸리지 않습니다. DBA의 `VACUUM FULL`·`REINDEX`·덤프 시간과 겹치지 않게 배포 시간을 정합니다.
- **`CONCURRENTLY`**: 색인을 만드는 파일(`CREATE INDEX CONCURRENTLY`)은 트랜잭션 밖에서 돌고 다른 트랜잭션이 끝나기를 기다립니다. 공유 서버의 **다른 DB에서 열린 오래된 트랜잭션**도 기다리는 대상이라 오래 걸릴 수 있습니다. 한도는 기본 30분이고, 걸리면 사용할 수 없는(INVALID) 색인이 남습니다. 뒷정리는 `kasl-cmd <사이트> migrate-repair`(점검 모드), 다시 배포할 때 `--concurrent-statement-timeout 2h` 등으로 늘립니다. DBA에게 그 시간대의 긴 트랜잭션을 알려 달라고 합니다.
- **점검이 필요한 변경**(`-- kasl:maintenance-required`): `--maintenance`로 배포하면 잠금 대기 한도를 풉니다. DBA와 시간 창을 미리 맞춥니다.
- **되돌리기**: 스키마는 이전 버전과 호환되게 변경하므로 앱만 되돌립니다. DB를 되돌려야 하면 배포 직전 덤프(`DB_DUMP=kasl`)나 배포 기록의 복구 기준 시각(`DB_DUMP=dba`, `kasl-deploy status`의 `recovery-point`)으로 DBA가 PITR합니다.

## 백업과 복구

| | `DB_DUMP=kasl` | `DB_DUMP=dba` |
| --- | --- | --- |
| 매일 백업 | KASL이 `backup` 역할로 `pg_dump`해 업로드 파일과 함께 restic으로 R2에 업로드합니다 | 업로드 파일만 올립니다(`KASL_BACKUP_DB=0`) |
| 배포 직전 | 덤프(서버에 3개) | 덤프 없음. 스키마 변경 직전 시각을 찍고 배포 기록에 남깁니다 |
| `restore verify` | 됩니다(덤프를 임시 DB에 복원해 확인) | 거부합니다. DB의 복원 확인은 DBA의 복원 훈련 결과를 받습니다 |
| 선택하는 경우 | DBA가 KASL 사용 덤프를 허용할 때(권장: KASL 쪽 사본과 복원 확인이 남습니다) | 내부 정책상 DB 사본을 사이트 쪽에 두지 않을 때, DB가 커서 밤마다 전체 덤프가 부담일 때 |

**복구**(침해, 장애):

1. DBA가 DB를 정한 시각 T로 되돌립니다(PITR, 또는 KASL 덤프로). KASL 덤프로 되돌릴 때는 새로 만든 같은 이름의 DB에 위의 2~3을 한 뒤 DBA 역할로 `pg_restore --clean --if-exists --exit-on-error --single-transaction <덤프>`(superuser가 아니어도 됩니다).
2. 운영자가 `restore recover <사이트> --db-restored-at <T, UTC> --reason "…"`: 점검 모드를 켜고 앱을 중지한 뒤 restic의 업로드 파일을 채우고(덮어쓰지 않습니다), T의 10분 전부터의 다시 적용(`kasl-cmd <사이트> replay`)을 안내합니다. 이어서는 기본 배포의 복구와 같습니다(`docs/manual/operator/06-backup-restore.md`). DB를 되돌린 뒤 이 명령을 실행하지 않고 앱을 실행하면 해지한 정기 결제와 삭제한 개인정보가 되살아납니다. 앱은 DB와 다시 적용 기록이 다른 것을 감지해 정기 결제의 자동 결제를 보류하고 관리자에게 알리지만, 해지와 삭제를 다시 적용하지는 않습니다.
3. 역할의 비밀번호가 되돌아갔을 수 있으니 `kasl-db-check <사이트>`로 확인합니다.

**다시 적용 기록을 두는 기간**: 앱은 삭제하거나 차단한 것을 DB와 따로 기록해 두었다가 복구 뒤에 다시 삭제하고 차단합니다. DBA의 백업이 남아 있는 동안은 DB를 그 시점으로 되돌릴 수 있으므로 기록도 그만큼 있어야 합니다. 없으면 그 뒤에 삭제한 개인정보가 되살아납니다.

| 기록이 있는 곳 | 기간 | 할 일 |
| --- | --- | --- |
| 서버(`/srv/<사이트>/replay/`) | `DB_BACKUP_KEEP_DAYS`와 60 가운데 큰 날수. `kasl-render`가 앱에 전달하고 앱이 날마다 오래된 파일을 삭제합니다 | 없습니다 |
| 서버 밖 사본(감사 버킷의 `replay/<사이트>/`) | 서버와 같은 날수. 버킷의 기본 규칙은 60일 잠금과 60일 뒤 삭제입니다 | `DB_BACKUP_KEEP_DAYS`가 60보다 길면 버킷에 `replay/<사이트>/`의 잠금 규칙을 그 날수로 추가합니다(`docs/manual/operator/02-server-setup.md` "R2 버킷"). 긴 잠금이 우선하므로 그 날수가 지난 뒤에 삭제됩니다. 서버는 버킷의 설정을 변경할 수 없고, `./kasl ops check site-conf`가 알립니다 |

- `DB_BACKUP_KEEP_DAYS`를 늘리기 전에 서버와 감사 버킷에서 삭제된 기록은 돌아오지 않습니다. 날수를 늘리기 전에 버킷의 잠금 규칙부터 추가합니다. 늘리기 전에 삭제된 기간으로는 되돌리지 않습니다.
- 정해진 날수보다 오래된 백업(따로 떼어 둔 보관본 등)으로는 되돌리지 않습니다. 그런 백업이 있으면 그 날수까지 `DB_BACKUP_KEEP_DAYS`에 반영합니다.
- `BACKUP=external`이고 `DB_DUMP=kasl`이면 자체 파일 백업에 DB 덤프도 들어갑니다. 그 백업이 `DB_BACKUP_KEEP_DAYS`보다 오래 남으면 서버가 알 수 없으므로 그 날수도 비교해 큰 값을 `DB_BACKUP_KEEP_DAYS`에 입력합니다.

## 역할 이름을 사이트별로

역할은 클러스터 전체의 이름이라, DBA가 공용 인스턴스 하나에 KASL 사이트 여럿(본 사이트와 부설 사이트 등)을 둘 때는 사이트마다 역할 이름의 **접두어**를 정합니다. 접두어는 소문자로 시작해 밑줄로 끝나는 40자 이하의 소문자·숫자·밑줄이고, 보통 `<사이트 코드>_`로 둡니다(사이트 `demo`면 `demo_migrator`, `demo_app`, `demo_backup`, `demo_ops`).

| 어디에 | 무엇을 |
| --- | --- |
| 사이트 프로젝트 `deploy/site.conf` | `DB_ROLE_PREFIX=demo_`. `kasl-render`가 앱·스키마 변경 유닛에 `KASL_DB_ROLEPREFIX`(앱의 `kasl.db.role-prefix`)와 `SPRING_DATASOURCE_USERNAME=demo_app`을, 덤프 유닛에 `PGUSER=demo_backup`을 추가합니다. `kasl-db-check`·`kasl-install-site`·`restore`·pgaudit 활성화도 이 값을 읽습니다 |
| DBA의 부트스트랩 | 위 3의 `PGOPTIONS`에 `-c kasl.role_prefix=demo_`. 비밀번호와 `NOLOGIN`도 접두어를 붙인 이름에 합니다 |
| 스키마 변경 | 할 일 없습니다. 스키마 변경 파일은 역할 이름을 직접 사용하지 않고 Flyway 자리(`${app_role}` 등)로 작성하고, `migrate`가 `kasl.db.role-prefix`로 채웁니다. 접속 계정도 `<접두어>migrator`입니다 |
| 앱을 서버 밖에서 실행할 때 | `kasl.db.role-prefix`와 `spring.datasource.username`(`<접두어>app`)을 함께 정합니다 |

**DB를 만든 뒤에는 접두어를 변경하지 않습니다.** 객체의 주인과 권한이 옛 이름에 붙어 있어, 변경하려면 덤프를 새 역할로 복원하는 이전 작업이 됩니다. 접두어를 비운 사이트는 지금까지와 똑같이 동작합니다.

## 한계와 위험

- **역할 이름의 접두어는 DB를 만들 때 정합니다**: 뒤에 변경하지 않습니다(위). 한 클러스터의 사이트끼리 접두어가 겹치지 않게 DBA가 관리합니다.
- **DB 이름이 사이트 코드입니다**: 내부의 DB 이름 규칙과 맞지 않으면 사이트 코드를 그 규칙에 맞게 정합니다.
- **나가는 연결을 목적지별로 차단하지 못합니다**: 받는 쪽(DB)에서 좁힙니다(위 "네트워크").
- **superuser와 DB 소유자(DBA 역할)는 보존 스키마를 읽을 수 있습니다**: PostgreSQL에서 차단할 수 없으므로 DBA의 접근 기록과 업무 분장으로 관리합니다.
- **DB 서버와 사이트 서버 사이의 지연**: 앱의 화면 하나가 문장 여러 개를 보냅니다. 같은 망(같은 리전·VPC) 안에 둡니다. 왕복 지연이 수 밀리초를 넘으면 관리자 화면이 눈에 띄게 느려집니다.
- **DBA의 변경이 앱을 중단시킬 수 있습니다**: 비밀번호 교체, 인증서 교체(CA가 변경되면 secret도 변경합니다), `pg_hba.conf` 변경, 버전 올리기는 KASL 운영자와 시간을 맞춥니다. 비밀번호를 변경하면 운영자가 secret을 변경하고 앱을 다시 시작합니다(`kasl-install-site`는 외부 DB의 비밀번호를 변경하지 않습니다).
- **pgaudit과 DB 접속기록이 DBA에게 넘어갑니다**: 위 "책임 나누기". 계약서나 업무 분장에 적어 둡니다.
- **서버 검증 전**: 이 방식도 기본 배포처럼 실제 운영 서버(Ubuntu의 Podman)에서는 아직 실행해 보지 않았습니다. 확인하지 못한 것은 아래에 있습니다.

## 권장 구성으로 되돌리기

`DB_MODE=container`로 실행하면 사이트 서버에 DB 컨테이너가 생깁니다. 데이터는 옮겨지지 않습니다. 외부 DB에서 사이트 서버의 DB로 데이터를 옮기는 절차는 KASL이 아직 정해 두지 않았습니다: 점검 모드에서 덤프를 떠 새 DB에 되돌리고 `kasl-db-check`와 같은 항목을 확인하는 식으로 직접 계획합니다.

## 확인하지 못한 것

실제 운영 서버의 Quadlet으로 실행한 유닛, 내부망을 건너는 접속(VPN·전용 회선), pgaudit이 포함된 외부 DB, 관리형 서비스(RDS 등)의 역할 제한에서 부트스트랩이 도는지는 확인하지 못했습니다. superuser가 아닌 DBA 역할의 부트스트랩은 테스트용 PostgreSQL 18 컨테이너에서만 확인했습니다(`OpsRoleTest`). `createrole_self_grant`에서 `inherit`를 제외한 실행은 확인하지 않았습니다(위 3의 명령은 둘 다 줍니다. 제외하면 다시 실행할 때 이미 있는 테이블의 `GRANT`가 권한 없음으로 중단될 것으로 봅니다). 예전 버전으로 만든 DB의 `ops`에서 `pg_read_all_data`를 거두려면 그 역할을 준 계정(`ADMIN` 권한)이 실행해야 합니다.
