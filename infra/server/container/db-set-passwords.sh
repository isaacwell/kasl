#!/bin/bash
# db-set-passwords.sh — DB 역할(migrator, app, backup)의 비밀번호를 Podman secret의 값으로 맞춘다
# (PostgreSQL 이미지 안에서 실행, kasl-install-site와 비밀 값 교체 절차가 부른다)
# docs/manual/operator/03-secrets.md "변경하기"
#
# 비밀 값: /run/kasl/secrets/postgres-password, /run/kasl/secrets/role-migrator, /run/kasl/secrets/role-app, /run/kasl/secrets/role-backup
# 환경: PGHOST, PGDATABASE, KASL_DB_ROLE_PREFIX(역할 이름의 접두어, site.conf의 DB_ROLE_PREFIX. 비우면 migrator·app·backup)
# ops 역할에는 비밀번호를 정하지 않는다. 운영자는 kasl-db가 여는 자기 역할로 비밀번호 없이 접속한다.
set -euo pipefail

PGPASSWORD="$(cat /run/kasl/secrets/postgres-password)"
export PGPASSWORD PGUSER=postgres PGCONNECT_TIMEOUT=10

prefix="${KASL_DB_ROLE_PREFIX:-}"
[[ -z "$prefix" || "$prefix" =~ ^[a-z][a-z0-9_]{0,38}_$ ]] || { echo "KASL_DB_ROLE_PREFIX의 형식이 올바르지 않습니다: $prefix" >&2; exit 1; }
# secret 파일의 이름은 역할의 종류(role-migrator 등)이고, 바꿀 역할의 이름은 접두어를 붙인 것이다
for kind in migrator app backup; do
    role="$prefix$kind"
    file="/run/kasl/secrets/role-$kind"
    [[ -r "$file" ]] || { echo "비밀 값이 없습니다: role-$kind" >&2; exit 1; }
    # 비밀번호가 서버 로그에 남지 않게 이 세션의 문장 기록을 끈다. 값은 명령줄에 올리지 않고 psql이 파일에서 읽어
    # 변수로 넘긴다(따옴표 처리는 psql이 한다)
    psql --no-psqlrc --quiet --set ON_ERROR_STOP=1 --set "role=$role" --set "kind=$kind" <<'SQL'
SET log_statement = 'none';
SET log_min_error_statement = 'panic';
SET log_min_duration_statement = -1;
\set file /run/kasl/secrets/role- :kind
\set password `cat :file`
ALTER ROLE :"role" PASSWORD :'password';
SQL
    echo "비밀번호를 맞췄습니다: $role"
done
