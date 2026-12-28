#!/bin/sh
# backup-restic.sh — 덤프와 업로드 파일을 restic으로 암호화해 R2 백업 버킷에 올린다 (restic 이미지 안에서 실행)
# docs/environment/roles/backup.md
#
# 환경: KASL_SITE, RESTIC_REPOSITORY, RESTIC_PASSWORD_FILE, RESTIC_CACHE_DIR,
#       KASL_BACKUP_DB(1: 새 DB 덤프가 있어야 한다(기본). 0: 외부 PostgreSQL에서 DB 백업을 DBA가 맡아(DB_DUMP=dba) 업로드 파일만 올린다)
# 비밀 값: /run/kasl/secrets/r2-access-key-id, /run/kasl/secrets/r2-secret-access-key, /run/kasl/secrets/restic-password
# 읽는 곳: /data/db(덤프), /data/uploads   쓰는 곳: /state/backup.details.json (결과 파일의 상세)
#
# 서버에서는 정리(forget, prune)를 하지 않는다. 정리는 서버 밖에서 별도 자격 증명으로 한다.
# 저장소는 사이트를 열 때 한 번 만든다(restic init과 키 세 개, docs/manual/operator/06-backup-restore.md "백업 저장소 만들기").
set -eu

site="${KASL_SITE:?}"
details=/state/backup.details.json
rm -f "$details"

fail() {
    printf '{"message": "%s"}\n' "$1" >"$details"
    echo "실패: $1" >&2
    exit 1
}

AWS_ACCESS_KEY_ID="$(cat /run/kasl/secrets/r2-access-key-id)"
AWS_SECRET_ACCESS_KEY="$(cat /run/kasl/secrets/r2-secret-access-key)"
export AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY

# DB를 먼저 덤프하고 파일을 나중에 백업한다. 2시간 안에 만든 덤프가 없으면 덤프 단계가 실패한 것이다.
latest=""
paths="/data/db /data/uploads"
if [ "${KASL_BACKUP_DB:-1}" = 0 ]; then
    paths=/data/uploads
else
    latest="$(find /data/db -maxdepth 1 -name "$site-*.dump" -mmin -120 | sort | tail -n 1)"
    [ -n "$latest" ] || fail "새 DB 덤프가 없습니다(덤프 단계 실패)"
fi

# 진행 상황 줄은 버리고 요약 줄만 남긴다(임시 공간이 작다). restic이 실패하면 전체가 실패다
summary=/tmp/restic-summary.json
# shellcheck disable=SC3040  # restic 이미지의 sh(busybox ash)는 pipefail을 지원한다
set -o pipefail
# shellcheck disable=SC2086  # 경로 목록은 위에서 정한 고정 글자다
if ! restic backup --host "$site" --tag daily --one-file-system --json $paths 2>/tmp/restic.err |
    grep '"message_type":"summary"' >"$summary"; then
    # 오류 글에는 경로가 들어갈 수 있으므로 결과 파일에는 넣지 않고 저널에만 남긴다
    tail -n 50 /tmp/restic.err >&2
    fail "restic 백업 실패(자세한 내용은 저널)"
fi

# 결과 파일의 상세: 크기와 파일 수만 넣는다(경로와 내용은 넣지 않는다)
field() {
    value="$(sed -n "s/.*\"$1\":\([0-9]*\).*/\1/p" "$summary" | head -n 1)"
    printf '%s' "${value:-0}"
}
snapshot="$(sed -n 's/.*"snapshot_id":"\([0-9a-f]*\)".*/\1/p' "$summary" | head -n 1 | cut -c1-8)"
dump_bytes=0
[ -z "$latest" ] || dump_bytes="$(stat -c %s "$latest")"
printf '{"message": "백업 완료", "details": {"snapshot": "%s", "dump_bytes": %s, "total_bytes": %s, "added_bytes": %s, "files": %s}}\n' \
    "$snapshot" "${dump_bytes:-0}" "$(field total_bytes_processed)" "$(field data_added)" "$(field total_files_processed)" >"$details"
echo "백업 완료: 스냅샷 $snapshot"
