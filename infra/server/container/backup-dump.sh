#!/bin/bash
# backup-dump.sh — DB 전체 덤프 (PostgreSQL 이미지 안에서 실행)
# docs/environment/roles/backup.md. 서버 사본은 3일, 배포 직전 백업은 3개만 둔다. 읽기 전용 역할 backup으로 읽는다
#
# 환경: KASL_SITE, KASL_DUMP_KIND(daily | predeploy), PGHOST, PGUSER, PGDATABASE
# 비밀 값: /run/kasl/secrets/db-backup-password
# 쓰는 곳: /backup/db/(매일) 또는 /backup/predeploy/(배포 직전). 파일 이름에 사이트 코드(DB 이름)가 들어간다.
set -euo pipefail

site="${KASL_SITE:?}"
kind="${KASL_DUMP_KIND:-daily}"
case "$kind" in
    daily) dir=/backup/db ;;
    predeploy) dir=/backup/predeploy ;;
    *) echo "KASL_DUMP_KIND의 형식이 올바르지 않습니다: $kind" >&2 && exit 2 ;;
esac
mkdir -p "$dir"
umask 077

PGPASSWORD="$(cat /run/kasl/secrets/db-backup-password)"
export PGPASSWORD
export PGCONNECT_TIMEOUT=10

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
target="$dir/$site-$stamp.dump"
partial="$target.partial"

# 덤프에서 빼는 테이블: 세션·일회용 토큰·횟수 제한 카운터처럼 잃어도 되는 일회성 데이터는 구조만 담고 행은 담지 않는다.
# 복원한 서버에서 백업 때의 세션 쿠키가 되살아나지 않고, 백업에 세션 값이 남지 않는다. 목록은 DB의 kasl.backup_exclusion이다:
# 코어·선택 모듈·사이트의 스키마 변경 파일이 kasl.backup_exclude(…)로 넣고, 그 테이블은 backup 역할이 읽지 못한다
# (잠그는 것은 MAINTAIN 권한으로 한다). 목록에 없는데 읽지 못하는 테이블이 있으면 pg_dump가 권한 오류로 멈춘다.
# 테이블은 복원 뒤에도 있어야 하므로 --exclude-table이 아니라 데이터만 뺀다.
# 목록 테이블이 아직 없는 DB(그것을 만드는 스키마 변경 전. 예: 첫 배포의 배포 직전 덤프)에서는 아래에 적은 네 테이블을 뺀다.
# 없는 테이블을 적어도 오류가 아니다
psql_list() {
    psql --no-psqlrc --quiet --tuples-only --no-align --set ON_ERROR_STOP=1 --command "$1"
}
has_list="$(psql_list "SELECT count(*) FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'kasl' AND c.relname = 'backup_exclusion' AND c.relkind = 'r'")"
if [[ "$has_list" == "1" ]]; then
    excluded="$(psql_list "SELECT pg_catalog.format('%I.%I', schema_name, table_name) FROM kasl.backup_exclusion ORDER BY 1")"
else
    excluded=$'kasl.spring_session\nkasl.spring_session_attributes\nkasl.rate_limit\nkasl.member_session'
fi
exclude_args=()
while IFS= read -r table; do
    [[ -n "$table" ]] || continue
    exclude_args+=("--exclude-table-data=$table")
done <<<"$excluded"

# 스키마를 고르지 않고 DB 전체를 덤프한다(-n을 쓰면 코어 테이블이 빠진다)
# 소유자와 권한(GRANT, 기본 권한)을 함께 담는다. 복원은 부트스트랩 SQL로 역할을 만든 뒤 superuser로 한다
pg_dump --format=custom --file="$partial" "${exclude_args[@]}"
# 읽을 수 있는 덤프인지 목록을 한 번 뽑아 확인한다
pg_restore --list "$partial" >/dev/null
mv -f "$partial" "$target"
echo "덤프: $target ($(stat -c %s "$target") 바이트)"

# 서버 사본 정리. 새 덤프는 항상 남긴다
find "$dir" -maxdepth 1 -name '*.partial' -mmin +120 -delete
if [[ "$kind" == "daily" ]]; then
    # 3일이 지난 것을 지운다
    find "$dir" -maxdepth 1 -name "$site-*.dump" -mtime +2 ! -name "$(basename "$target")" -delete
else
    # 최근 3개만 남긴다
    mapfile -t old < <(find "$dir" -maxdepth 1 -name "$site-*.dump" -printf '%f\n' | sort -r | tail -n +4)
    for name in "${old[@]}"; do
        rm -f -- "$dir/$name"
    done
fi
