#!/bin/sh
# audit-upload.sh — R2 감사 버킷에 올린다 (rclone 이미지 안에서 실행)
# docs/environment/roles/audit-upload.md, docs/manual/operator/07-audit-export.md
#
# 환경: KASL_SITE, KASL_R2_ENDPOINT, KASL_R2_BUCKET
# 비밀 값: /run/kasl/secrets/r2-access-key-id, /run/kasl/secrets/r2-secret-access-key (감사 버킷의 Object 읽기·쓰기)
# 읽는 곳: /data/export/audit, /data/export/host, /data/replay, /data/status
# 쓰는 곳: /state/upload/(어디까지 올렸는지, host-confirmed: 버킷에 있는 것을 확인한 export/host 파일의 이름),
#          /state/audit-upload.details.json(결과 파일의 상세)
#
# 폴더는 검사(./kasl-repo check deploy, 왕복 테스트)가 바꿔 돌릴 수 있다: KASL_UPLOAD_DATA_DIR(/data),
# KASL_UPLOAD_STATE_DIR(/state), KASL_UPLOAD_SECRETS_DIR(/run/kasl/secrets), KASL_UPLOAD_TMP_DIR(/tmp). 운영 유닛은 주지 않는다.
#
# 다시 적용 기록의 객체 이름(replay/<사이트>/<날짜>/<시각>-<순번>-<기록 파일>.jsonl)은 앱의 판독기(ReplayFiles)가 그대로 읽는
# 이름이다(<날짜> 폴더부터). 내려받을 때 이름과 날짜 폴더를 바꾸지 않는다. 이름 규칙을 고치면 판독기와 함께 고친다.
#
# 객체 이름은 종류가 먼저다(audit/<사이트>/, host/<사이트>/, status/<사이트>/, replay/<사이트>/). 버킷의 잠금·삭제 규칙이
# 이름의 앞부분에 걸리므로 종류마다 규칙 하나면 사이트를 더해도 손댈 것이 없다. 감사 로그·서버 접속기록·작업 결과는 3년,
# 다시 적용 기록은 서버에 두는 날수(기본 60일)만큼 잠기고 그 뒤 버킷의 규칙이 지운다.
# 이 스크립트는 올린 객체를 덮어쓰거나 지우지 않고 항상 새 객체로 올린다(--immutable).
# 서버의 파일은 지우지 않는다(감사 로그 목록 파일은 "내보낸 봉인"의 표시다). export/host의 파일은 호스트 작업이 60일 뒤에
# 지우는데, 여기서 버킷에 있는 것을 확인한 이름(host-confirmed)만 지운다.
set -eu

site="${KASL_SITE:?}"
bucket="${KASL_R2_BUCKET:?}"
data="${KASL_UPLOAD_DATA_DIR:-/data}"
state_root="${KASL_UPLOAD_STATE_DIR:-/state}"
secrets="${KASL_UPLOAD_SECRETS_DIR:-/run/kasl/secrets}"
state="$state_root/upload"
details="$state_root/audit-upload.details.json"
mkdir -p "$state/replay" "$state/status"
rm -f "$details"

RCLONE_CONFIG="${KASL_UPLOAD_TMP_DIR:-/tmp}/rclone.conf"
RCLONE_CONFIG_R2_TYPE=s3
RCLONE_CONFIG_R2_PROVIDER=Cloudflare
RCLONE_CONFIG_R2_ENDPOINT="${KASL_R2_ENDPOINT:?}"
RCLONE_CONFIG_R2_ACCESS_KEY_ID="$(cat "$secrets/r2-access-key-id")"
RCLONE_CONFIG_R2_SECRET_ACCESS_KEY="$(cat "$secrets/r2-secret-access-key")"
RCLONE_CONFIG_R2_NO_CHECK_BUCKET=true
export RCLONE_CONFIG RCLONE_CONFIG_R2_TYPE RCLONE_CONFIG_R2_PROVIDER RCLONE_CONFIG_R2_ENDPOINT
export RCLONE_CONFIG_R2_ACCESS_KEY_ID RCLONE_CONFIG_R2_SECRET_ACCESS_KEY RCLONE_CONFIG_R2_NO_CHECK_BUCKET
: >"$RCLONE_CONFIG"

remote="r2:$bucket"
failed=""
uploaded_replay=0
uploaded_status=0

note_failure() {
    failed="$failed $1"
    echo "실패: $1" >&2
}

rc() {
    rclone --retries 3 --low-level-retries 5 --stats 0 --log-level NOTICE "$@"
}

# 1. 감사 로그 봉인 단위: 기록 파일을 먼저, 목록 파일을 나중에 올린다(목록이 있으면 기록도 있다).
#    앱이 임시 파일에 쓰고 이름을 바꾸므로 정해진 이름만 고른다.
rc copy --checksum --immutable --include 'audit-*.jsonl' "$data/export/audit" "$remote/audit/$site" || note_failure audit
rc copy --checksum --immutable --include 'audit-*.manifest.json' "$data/export/audit" "$remote/audit/$site" || note_failure audit-manifest

# 2. 호스트 작업이 만든 것: 서버 접속기록 하루치와 해시, 검사 결과 요약 (쓰는 중인 파일을 피하려고 5분 지난 것만)
rc copy --checksum --immutable --min-age 5m --exclude '.*' "$data/export/host" "$remote/host/$site" || note_failure host
#    올린 뒤 버킷과 비교해, 같은 내용으로 버킷에 있는 파일의 이름만 확인 목록에 적는다. 호스트 작업은 이 목록에 있는 파일만
#    60일 뒤에 지운다: 올리지 못한 파일은 서버에 남는다. 비교하지 못하면 앞서 확인한 이름은 그대로 두고 새로 더하지 않는다.
confirmed="$state/host-confirmed"
match="$state/.host-match"
: >"$match"
rc check --one-way --min-age 5m --exclude '.*' --match "$match" "$data/export/host" "$remote/host/$site" ||
    note_failure host-confirm
{
    [ ! -f "$confirmed" ] || cat "$confirmed"
    cat "$match"
} | sort -u | while IFS= read -r name; do
    # 서버에서 이미 지운 파일의 이름은 목록에서 뺀다
    [ -n "$name" ] && [ -f "$data/export/host/$name" ] && printf '%s\n' "$name"
done >"$confirmed.tmp" || true
mv -f "$confirmed.tmp" "$confirmed"
rm -f "$match"
confirmed_host="$(wc -l <"$confirmed" | tr -dc '0-9')"

# 3. 다시 적용 기록: 지난번 뒤에 늘어난 줄만 새 객체로 올린다(replay/<사이트>/<날짜>/<시각>-<순번>-<기록 파일>).
#    앱은 줄 단위로 덧붙이기만 한다. 줄이 끝나지 않은 꼬리는 다음에 올린다.
now_date="$(date -u +%Y-%m-%d)"
now_time="$(date -u +%H%M%S)"
for file in "$data"/replay/replay-*.jsonl; do
    [ -f "$file" ] || continue
    name="$(basename "$file" .jsonl)"
    offset=0
    seq=0
    if [ -f "$state/replay/$name" ]; then
        read -r offset seq <"$state/replay/$name" || true
    fi
    size="$(stat -c %s "$file")"
    [ "$size" -gt "$offset" ] || continue
    slice="$state/replay/.slice"
    tail -c "+$((offset + 1))" "$file" | head -c "$((size - offset))" >"$slice"
    if [ "$(tail -c 1 "$slice" | wc -l)" -eq 0 ]; then
        # 마지막 줄이 아직 끝나지 않았다. 그 줄을 빼고 올린다
        sed -i '$d' "$slice"
    fi
    length="$(stat -c %s "$slice")"
    if [ "$length" -eq 0 ]; then
        rm -f "$slice"
        continue
    fi
    seq=$((seq + 1))
    object="$remote/replay/$site/$now_date/$now_time-$(printf '%06d' "$seq")-$name.jsonl"
    if rc copyto --immutable "$slice" "$object"; then
        printf '%s %s\n' "$((offset + length))" "$seq" >"$state/replay/$name.tmp"
        mv -f "$state/replay/$name.tmp" "$state/replay/$name"
        uploaded_replay=$((uploaded_replay + 1))
    else
        note_failure "replay"
    fi
    rm -f "$slice"
done

# 4. 서버 작업 결과(백업, 검사, 서명 업데이트 등): 끝난 결과마다 한 번씩 새 객체로 올린다(status/<사이트>/<작업>/<끝난 시각>.json)
for file in "$data"/status/*.json; do
    [ -f "$file" ] || continue
    job="$(basename "$file" .json)"
    # 작업 이름과 끝난 시각은 객체 경로가 된다. 모양이 맞는 것만 올린다(결과 파일은 서비스 사용자가 쓰는 파일이다)
    case "$job" in
        *[!a-z0-9-]* | "") continue ;;
    esac
    # 이 작업 자신의 결과는 다음 실행 때 올라간다
    finished="$(sed -n 's/.*"finished_at": *"\([^"]*\)".*/\1/p' "$file" | head -n 1)"
    [ -n "$finished" ] || continue
    if ! printf '%s' "$finished" | grep -Eqx '[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z'; then
        echo "결과 파일의 끝난 시각이 시각 형식이 아니어서 업로드하지 않았습니다: $job" >&2
        continue
    fi
    last=""
    [ -f "$state/status/$job" ] && last="$(cat "$state/status/$job")"
    [ "$finished" != "$last" ] || continue
    stamp="$(printf '%s' "$finished" | tr -d ':')"
    if rc copyto --immutable "$file" "$remote/status/$site/$job/$stamp.json"; then
        printf '%s\n' "$finished" >"$state/status/$job"
        uploaded_status=$((uploaded_status + 1))
    else
        note_failure "status-$job"
    fi
done

if [ -n "$failed" ]; then
    printf '{"message": "업로드하지 못한 파일이 있습니다:%s", "details": {"replay_objects": %s, "status_objects": %s, "host_confirmed": %s}}\n' \
        "$failed" "$uploaded_replay" "$uploaded_status" "$confirmed_host" >"$details"
    exit 1
fi
printf '{"message": "업로드를 마쳤습니다", "details": {"replay_objects": %s, "status_objects": %s, "host_confirmed": %s}}\n' \
    "$uploaded_replay" "$uploaded_status" "$confirmed_host" >"$details"
echo "감사 버킷에 업로드를 마쳤습니다: 다시 적용 기록 $uploaded_replay개, 작업 결과 $uploaded_status개"
