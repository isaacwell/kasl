#!/bin/bash
# 무중단 배포의 흐름(./kasl-repo check deploy ⑮, BlueGreenDeployChecks). 서버의 kasl-deploy·kasl-render·maint를 그대로 실행하고, systemctl·podman·
# journalctl만 상태를 파일로 흉내 낸 가짜로 바꾼다. 단계마다 실패하거나 강제로 종료되었을 때 이전 앱이 계속 운영되는지, 다시 시작한 서버가 표시 파일의
# 색만 실행하는지, 스키마 변경과 기록이 맞는지 확인한다.
#
#   blue-green-lab.sh <서버 도구 폴더> <site.conf·server.conf가 있는 폴더> <작업 폴더>
#
# 줄마다 결과를 출력한다: "ok <이름>", "FAIL <이름>: <이유>". 끝까지 실행했으면 마지막 줄이 "done"이다.
set -u
export LC_ALL=C.UTF-8
CONF_SOURCE="${2:?}" LAB="${3:?}"
# 저장소에는 번들의 버전 파일이 없으므로 사본에 만든다(kasl-deploy info가 읽는다)
SRC="$LAB/server"
cp -R "${1:?}" "$SRC"
mkdir -p "$SRC/share"
printf 'KASL_VERSION=1.4.0\nCOMMIT=0123abc\n' >"$SRC/share/VERSION"
SITE=demo
CONF="$LAB/conf/$SITE" SRV="$LAB/srv/$SITE" FAKE="$LAB/fake"
STATE="$CONF/state"
OLD="localhost/$SITE:1.0.0" NEW="localhost/$SITE:1.1.0" NEXT="localhost/$SITE:1.2.0"
KASL_SERVICE_USER="$(id -un)"
export KASL_SERVICE_USER FAKE KASL_CONF_ROOT="$LAB/conf" KASL_SRV_ROOT="$LAB/srv" KASL_SETUP_CONF="$LAB/setup.conf"
export HOME="$LAB/home" XDG_RUNTIME_DIR="$LAB/run" KASL_MEMINFO="$LAB/meminfo" PATH="$LAB/bin:$PATH"
export KASL_SLOT_DRAIN_SECONDS=0 KASL_SLOT_RETRY_SECONDS=0

pass() { printf 'ok %s\n' "$1"; }
fail() { printf 'FAIL %s: %s\n' "$1" "${2:-}" | tr '\n' ' ' && echo; }
same() {
    if [[ "$2" == "$3" ]]; then pass "$1"; else fail "$1" "기대 '$3', 실제 '$2' / $(tail -n 3 "$LAB/out")"; fi
}
holds() {
    local name="$1"
    shift
    if "$@" >/dev/null 2>&1; then pass "$name"; else fail "$name" "$* / $(tail -n 4 "$LAB/out")"; fi
}
has() {
    if grep -qF -- "$2" "$LAB/out"; then pass "$1"; else fail "$1" "출력에 '$2' 없음: $(tail -n 6 "$LAB/out")"; fi
}

# --- 가짜 명령 ------------------------------------------------------------------
# 실행 중인 유닛은 $FAKE/running/의 파일이다(내용은 시작할 때의 유닛 파일의 이미지). 부를 때마다 $FAKE/log에 한 줄을 남기고, 끝날 때 다음을 확인한다:
# 점검 모드가 아닌데 표시 파일의 색이 실행 중이 아니면 DOWN을 남긴다. $FAKE/fail의 줄(정규식)에 맞는 호출은 실패한다. $FAKE/kill의 번호에 해당하는
# 호출이 끝나면 kasl-deploy에 신호를 보낸다
mkdir -p "$LAB/bin" "$LAB/run"
cat >"$LAB/bin/fake-step" <<'EOF'
#!/bin/bash
# fake-step <호출>: 기록하고, 실패할 호출이면 1을 돌려준다
printf '%s\n' "$1" >>"$FAKE/log"
[[ ! -s "$FAKE/fail" ]] || ! grep -qxE -f "$FAKE/fail" <<<"$1"
EOF
cat >"$LAB/bin/fake-end" <<'EOF'
#!/bin/bash
# fake-end: 호출이 끝난 상태를 확인하고, 정한 번호의 호출이면 신호를 보낸다
state="$KASL_CONF_ROOT/demo/state"
active=demo-app
if [[ -e "$state/slot-images.env" ]]; then
    active=demo-app-blue
    [[ ! -e "$state/slot/active-green" ]] || active=demo-app-green
fi
if [[ -e "$FAKE/watch" && ! -e "$KASL_SRV_ROOT/demo/maint/on" && ! -e "$FAKE/running/$active" ]]; then
    printf 'DOWN\n' >>"$FAKE/log"
fi
if [[ -s "$FAKE/kill" && "$(grep -vc '^DOWN$' "$FAKE/log")" -ge "$(cat "$FAKE/kill")" ]]; then
    signal="$(cat "$FAKE/signal" 2>/dev/null || echo KILL)"
    rm -f "$FAKE/kill"
    kill -s "$signal" "$(cat "$FAKE/pid")"
fi
exit 0
EOF
cat >"$LAB/bin/systemctl" <<'EOF'
#!/bin/bash
[[ "$1" != --user ]] || shift
verb="$1"
shift
code=0
units="$HOME/.config/containers/systemd"
for unit in "$@"; do
    [[ "$unit" != --* ]] || continue
    name="${unit%.service}"
    case "$verb" in
        is-active)
            [[ -e "$FAKE/running/$name" ]]
            exit
            ;;
        start | restart)
            [[ "$verb" == start ]] || rm -f "$FAKE/running/$name"
            if ! fake-step "$verb $name" || [[ ! -e "$units/$name.container" ]]; then
                code=1
                continue
            fi
            case "$name" in
                *-migrate)
                    cat "$KASL_CONF_ROOT/demo/state/migrate.env" >"$FAKE/migrate-env"
                    grep '^Image=' "$units/$name.container" >"$FAKE/migrate-image"
                    ;;
                *-predeploy-dump) ;;
                *) [[ -e "$FAKE/running/$name" ]] || grep '^Image=' "$units/$name.container" >"$FAKE/running/$name" ;;
            esac
            ;;
        stop)
            fake-step "stop $name" || { code=1; continue; }
            rm -f "$FAKE/running/$name"
            ;;
        enable)
            if ! fake-step "enable $name" || [[ ! -e "$HOME/.config/systemd/user/$name.service" ]]; then
                code=1
                continue
            fi
            : >"$FAKE/enabled/$name"
            ;;
        disable)
            fake-step "disable $name" || { code=1; continue; }
            rm -f "$FAKE/enabled/$name"
            ;;
    esac
done
[[ "$verb" != daemon-reload ]] || fake-step daemon-reload || code=1
fake-end
exit "$code"
EOF
cat >"$LAB/bin/podman" <<'EOF'
#!/bin/bash
code=0
case "$1 ${2:-}" in
    "image exists")
        grep -qxF -- "$3" "$FAKE/images"
        exit
        ;;
    "image inspect")
        printf 'sha256:%064d\n' "$(printf '%s' "${@: -1}" | cksum | cut -d' ' -f1)"
        exit 0
        ;;
    "images "*)
        tac "$FAKE/images"
        exit 0
        ;;
    "image rm")
        fake-step "image rm $3" || exit 1
        grep -vxF -- "$3" "$FAKE/images" >"$FAKE/images.new"
        mv "$FAKE/images.new" "$FAKE/images"
        ;;
    exec*)
        # exec <리버스 프록시> wget … <주소>
        url="${@: -1}"
        if ! fake-step "request $url"; then
            echo '  HTTP/1.1 502 Bad Gateway' >&2
            code=1
        elif [[ "$url" == *:8099/health ]]; then
            color=blue
            [[ ! -e "$KASL_CONF_ROOT/demo/state/slot/active-green" ]] || color=green
            [[ ! -e "$FAKE/caddy-stuck" ]] || color="$(cat "$FAKE/caddy-stuck")"
            printf '  HTTP/1.1 200 OK\r\n  X-Kasl-Slot: %s\r\n' "$color" >&2
        else
            # 앱의 첫 화면. 다른 주소로 넘기는 응답이면 wget은 그 주소에 연결하지 못해 1로 끝난다
            name="${url#http://}"
            code=1
            if [[ -e "$FAKE/running/${name%%:*}" ]]; then
                printf '  HTTP/1.1 302 Found\r\n' >&2
            else
                echo 'wget: bad address' >&2
            fi
        fi
        ;;
    *) fake-step "podman $*" || code=1 ;;
esac
fake-end
exit "$code"
EOF
cat >"$LAB/bin/journalctl" <<'EOF'
#!/bin/bash
cat "$FAKE/journal" 2>/dev/null || true
EOF
printf '#!/bin/sh\nexit 0\n' >"$LAB/bin/logger"
chmod +x "$LAB"/bin/*

# --- 상태 만들기 -----------------------------------------------------------------
value() { sed -n "s/^$2=//p" "$1" 2>/dev/null; }
color() { if [[ -e "$STATE/slot/active-green" ]]; then echo green; else echo blue; fi; }
strategy() { sed -i "s/^DEPLOY_STRATEGY=.*/DEPLOY_STRATEGY=$1/" "$CONF/deploy/site.conf"; }
running() { (cd "$FAKE/running" && printf '%s\n' "$SITE"-app* | grep -v '\*' | tr '\n' ' ' | sed 's/ $//'); }
image_of() { sed -n 's/^Image=//p' "$FAKE/running/$1" 2>/dev/null; }
last() { tail -n 1 "$STATE/deployments.jsonl" | jq -r "$1"; }
calls() { grep -c -- "$1" "$FAKE/log"; }
clear_lab() { rm -rf "${LAB:?}/conf" "${LAB:?}/srv" "${LAB:?}/home" "${LAB:?}/fake"; }

deploy() {
    local code
    : >"$FAKE/log"
    # 종료할 프로세스의 번호를 남기고 kasl-deploy가 된다
    # shellcheck disable=SC2016
    bash -c 'echo $$ >"$FAKE/pid"; exec "$@"' _ "$SRC/tools/kasl-deploy" "$@" >"$LAB/out" 2>&1
    code=$?
    # 강제로 종료하면 그때 실행 중이던 명령이 자물쇠를 잠시 더 잡고 있다
    [[ $code -ne 137 ]] || flock "$STATE/work.lock" true
    return "$code"
}

# single로 운영 중인 사이트(1.0.0)
fresh() {
    clear_lab
    mkdir -p "$CONF/deploy" "$STATE" "$SRV/status" "$SRV/maint" "$HOME" "$FAKE/running" "$FAKE/enabled"
    cp "$CONF_SOURCE/deploy/site.conf" "$CONF/deploy/site.conf"
    cp "$CONF_SOURCE/server.conf" "$CONF/server.conf"
    printf 'SITE=%s\nSIZE=large\n' "$SITE" >"$KASL_SETUP_CONF"
    printf 'MemAvailable:    4000000 kB\n' >"$KASL_MEMINFO"
    printf '%s\n' "$OLD" "$NEW" "$NEXT" >"$FAKE/images"
    printf 'IMAGE_APP=%s\n' "$OLD" >"$STATE/release.env"
    : >"$FAKE/log"
    strategy single
    "$SRC/tools/kasl-render" "$SITE" >"$LAB/out" 2>&1 || fail "kasl-render" "$(tail -n 3 "$LAB/out")"
    systemctl --user start "$SITE-db" "$SITE-app" "$SITE-imaging" "$SITE-caddy" "$SITE-outbound"
}
# 무중단 배포로 변경한 사이트: blue가 1.0.0을 실행한다. 여러 번 필요하므로 한 번 만들어 복사한다
saved() {
    if [[ ! -d "$LAB/saved" ]]; then
        fresh
        strategy blue-green
        deploy run "$SITE" "$OLD" --maintenance || fail "무중단 배포로 변경" "$(tail -n 3 "$LAB/out")"
        rm -f "$SRV/maint/on"
        mkdir "$LAB/saved"
        cp -a "$LAB/conf" "$LAB/srv" "$LAB/home" "$FAKE" "$LAB/saved/"
    fi
    clear_lab
    cp -a "$LAB/saved/." "$LAB/"
    : >"$FAKE/watch"
}
# 서버가 꺼졌다가 켜졌다: 부팅할 때 시작하는 유닛만 실행한다. 앱 유닛은 [Install]이 있으면 스스로 시작한다
reboot() {
    local unit
    rm -f "${FAKE:?}/running/"* "$FAKE/kill" "$FAKE/watch" "$FAKE/fail"
    systemctl --user start "$SITE-db" "$SITE-imaging" "$SITE-caddy" "$SITE-outbound"
    for unit in "$SITE-app" "$SITE-app-blue" "$SITE-app-green"; do
        if grep -qs '^\[Install\]' "$HOME/.config/containers/systemd/$unit.container"; then
            systemctl --user start "$unit.service"
        fi
    done
    [[ ! -e "$FAKE/enabled/$SITE-app-active" ]] || deploy converge "$SITE" --boot
}

# --- 1. 방식 변경의 첫 배포 -------------------------------------------------------
fresh
deploy run "$SITE" "$NEW"
same "single: 배포 뒤 앱 하나" "$? $(running) $(image_of $SITE-app)" "0 $SITE-app $NEW"
holds "single: 점검 모드로 끝남" test -e "$SRV/maint/on"
same "single: 배포 기록의 항목이 그대로" "$(last 'keys_unsorted | join(" ")')" "site kind image image_id version sbom at by"
holds "single: 무중단 배포의 상태를 만들지 않음" test ! -e "$STATE/slot" -a ! -e "$STATE/slot-images.env"
deploy info "$SITE"
same "single: info에 배포 방식의 줄이 없음" "$? $(grep -cE '^(DEPLOY_STRATEGY|APP_LAYOUT|ACTIVE_COLOR)=' "$LAB/out")" "0 0"

fresh
strategy blue-green
deploy run "$SITE" "$NEW"
same "첫 배포에 --maintenance가 없으면 거부" "$?" 1
has "첫 배포의 거부가 다음 할 일을 안내" "--maintenance로 다시 배포하세요"
same "거부하면 앱이 그대로" "$(running) $(image_of $SITE-app) $(grep -c . "$FAKE/log")" "$SITE-app $OLD 0"
deploy run "$SITE" "$NEW" --maintenance
same "방식 변경의 첫 배포" "$? $(running) $(image_of $SITE-app-blue)" "0 $SITE-app-blue $NEW"
holds "방식 변경: 점검 모드로 끝남" test -e "$SRV/maint/on"
holds "방식 변경: 부팅할 때 시작하는 유닛 활성화" test -e "$FAKE/enabled/$SITE-app-active"
same "방식 변경: 리버스 프록시와 이미지 처리를 다시 시작" "$(calls "restart $SITE-caddy$") $(calls "restart $SITE-imaging$")" "1 1"
same "방식 변경: 기록" "$(last '[.kind, .strategy, .color, .maintenance | tostring] | join(" ")')" "deploy blue-green blue true"
same "방식 변경: 직전 이미지" "$(value "$STATE/release.prev.env" IMAGE_APP)" "$OLD"
holds "방식 변경: 스키마 변경에 점검 허용" grep -q 'KASL_MIGRATE_ALLOWMAINTENANCE=true' "$FAKE/migrate-env"

fresh
strategy blue-green
echo "restart $SITE-app-blue" >"$FAKE/fail"
deploy run "$SITE" "$NEW" --maintenance
same "방식 변경 실패: 이전 유닛과 이미지로 복구" "$? $(running) $(image_of $SITE-app) $(value "$STATE/release.env" IMAGE_APP)" "1 $SITE-app $OLD $OLD"
holds "방식 변경 실패: 점검 모드 유지, 색 상태 없음" test -e "$SRV/maint/on" -a ! -e "$STATE/slot-images.env" -a ! -e "$FAKE/enabled/$SITE-app-active"

# 처음 설치한 사이트: 이전 앱이 없으므로 --maintenance 없이 점검 모드로 배포한다. 점검 표시가 있는 파일은 지금처럼 허용하지 않는다
fresh
rm -f "$STATE/release.env" "$FAKE/running/$SITE-app"
strategy blue-green
deploy run "$SITE" "$NEW"
same "처음 배포" "$? $(running) $(cat "$FAKE/migrate-env")" "0 $SITE-app-blue "

# --- 2. 무중단 배포 --------------------------------------------------------------
saved
deploy run "$SITE" "$NEW"
same "무중단 배포" "$? $(color) $(running) $(image_of $SITE-app-green)" "0 green $SITE-app-green $NEW"
same "무중단 배포: 요청을 받는 앱이 없는 순간이 없음" "$(calls '^DOWN$')" 0
holds "무중단 배포: 점검 모드를 활성화하지 않음" test ! -e "$SRV/maint/on"
same "무중단 배포: 스키마 변경은 새 이미지로, 선언을 요구" "$(cat "$FAKE/migrate-image" "$FAKE/migrate-env" | tr '\n' ' ')" \
    "Image=$NEW KASL_MIGRATE_REQUIRECOMPATIBILITYMARK=true "
same "무중단 배포: 끝나면 migrate.env를 비움" "$(cat "$STATE/migrate.env")" ""
same "무중단 배포: 덤프 → 스키마 변경 → 새 앱 → 이전 앱 중지" \
    "$(grep -E "^(start $SITE-predeploy-dump|start $SITE-migrate|restart $SITE-app-green|stop $SITE-app-blue)$" "$FAKE/log" | tr '\n' ' ')" \
    "start $SITE-predeploy-dump start $SITE-migrate restart $SITE-app-green stop $SITE-app-blue "
same "무중단 배포: 기록" \
    "$(last '[.kind, .strategy, .color, .maintenance | tostring] | join(" ")') $(value "$STATE/release.env" IMAGE_APP) $(value "$STATE/release.prev.env" IMAGE_APP)" \
    "deploy blue-green green false $NEW $OLD"
deploy info "$SITE"
same "info: 배포 방식과 색" "$(grep -E '^(DEPLOY_STRATEGY|APP_LAYOUT|ACTIVE_COLOR)=' "$LAB/out" | tr '\n' ' ')" \
    "DEPLOY_STRATEGY=blue-green APP_LAYOUT=blue-green ACTIVE_COLOR=green "
deploy status "$SITE"
has "status: 요청을 받는 색" "green: 실행 중, 요청을 받는 앱 $NEW"

# 무중단 되돌리기, 그리고 점검 모드로 배포한 뒤의 되돌리기
deploy rollback "$SITE"
same "무중단 되돌리기" "$? $(color) $(running) $(image_of $SITE-app-blue) $(calls '^DOWN$')" "0 blue $SITE-app-blue $OLD 0"
same "되돌리기는 스키마를 변경하지 않음" "$(calls migrate)" 0
same "되돌리기의 기록" "$(last '[.kind, .maintenance | tostring] | join(" ")') $(value "$STATE/release.prev.env" IMAGE_APP)" "rollback false $NEW"
deploy run "$SITE" "$NEXT" --maintenance
same "점검 모드 배포" "$? $(color) $(running) $(last .maintenance)" "0 green $SITE-app-green true"
holds "점검 모드 배포: 점검 모드로 끝남" test -e "$SRV/maint/on"
rm -f "$SRV/maint/on"
deploy rollback "$SITE"
same "점검 모드로 배포한 버전의 무중단 되돌리기를 거부" "$? $(color) $(image_of $SITE-app-green) $(calls "stop\|restart")" "1 green $NEXT 0"
has "되돌리기의 거부가 명령을 안내" "kasl-deploy rollback $SITE --maintenance"
deploy rollback "$SITE" --maintenance
same "점검 모드로 되돌리기" "$? $(color) $(running) $(image_of $SITE-app-blue)" "0 blue $SITE-app-blue $OLD"
holds "점검 모드로 되돌리기: 점검 모드로 끝남" test -e "$SRV/maint/on"

# --- 3. 단계별 실패: 이전 앱이 계속 운영되고 기록이 그대로다 -------------------------------
kept() {
    same "$1: 이전 앱 유지" "$2 $(color) $(running) $(image_of $SITE-app-blue) $(calls '^DOWN$')" "1 blue $SITE-app-blue $OLD 0"
    same "$1: 기록이 그대로" "$(value "$STATE/release.env" IMAGE_APP) $(last '[.kind, .image] | join(" ")')" "$OLD deploy $OLD"
    holds "$1: 점검 모드를 활성화하지 않음" test ! -e "$SRV/maint/on"
    same "$1: migrate.env를 비움" "$(cat "$STATE/migrate.env")" ""
}
while IFS='|' read -r name pattern; do
    saved
    printf '%s\n' "$pattern" >"$FAKE/fail"
    deploy run "$SITE" "$NEW" </dev/null
    kept "$name" "$?"
done <<EOF
덤프 실패|start $SITE-predeploy-dump
스키마 변경 실패|start $SITE-migrate
새 앱 시작 실패|restart $SITE-app-green
첫 화면 확인 실패|request http://$SITE-app-green:8080/
전환 확인 실패|request http://127.0.0.1:8099/health
EOF
saved
echo "MaintenanceRequiredException: 이전 앱과 함께 동작한다는 선언이 없는 파일" >"$FAKE/journal"
echo "start $SITE-migrate" >"$FAKE/fail"
deploy run "$SITE" "$NEW"
kept "선언이 없는 스키마 변경" "$?"
has "선언이 없는 스키마 변경: --maintenance 안내" "--maintenance로 다시 배포하세요"
saved
echo blue >"$FAKE/caddy-stuck"
deploy run "$SITE" "$NEW"
kept "리버스 프록시가 전환을 따르지 않음" "$?"
saved
printf 'MemAvailable:    1200000 kB\n' >"$KASL_MEMINFO"
deploy run "$SITE" "$NEW"
kept "메모리 부족" "$?"
same "메모리 부족: 덤프와 스키마 변경 전에 거부" "$(calls 'dump\|migrate')" 0
printf 'MemAvailable:    4000000 kB\n' >"$KASL_MEMINFO"
saved
rm -f "$FAKE/running/$SITE-caddy"
deploy run "$SITE" "$NEW"
kept "리버스 프록시가 실행 중이 아님" "$?"

# 점검 모드 배포의 실패: 이전 색과 이미지로 다시 시작하고 점검 모드를 유지한다
for pattern in "start $SITE-migrate" "restart $SITE-app-green"; do
    saved
    echo "$pattern" >"$FAKE/fail"
    deploy run "$SITE" "$NEW" --maintenance
    same "점검 모드 배포 실패($pattern)" "$? $(color) $(running) $(image_of $SITE-app-blue) $(value "$STATE/release.env" IMAGE_APP)" \
        "1 blue $SITE-app-blue $OLD $OLD"
    holds "점검 모드 배포 실패($pattern): 점검 모드 유지" test -e "$SRV/maint/on"
done

# single로 돌아가기
saved
strategy single
deploy run "$SITE" "$NEW"
same "single로 변경한 첫 배포에도 --maintenance 필요" "$? $(running)" "1 $SITE-app-blue"
deploy run "$SITE" "$NEW" --maintenance
same "single로 변경" "$? $(running) $(image_of $SITE-app)" "0 $SITE-app $NEW"
holds "single로 변경: 색 상태와 부팅 유닛 없음" test ! -e "$STATE/slot-images.env" -a ! -e "$FAKE/enabled/$SITE-app-active" \
    -a ! -e "$HOME/.config/containers/systemd/$SITE-app-blue.container"
reboot
same "single로 변경한 뒤 부팅" "$(running)" "$SITE-app"
saved
strategy single
echo "restart $SITE-app" >"$FAKE/fail"
deploy run "$SITE" "$NEW" --maintenance
same "single로 변경 실패: 이전 색으로 복구" "$? $(running) $(image_of $SITE-app-blue)" "1 $SITE-app-blue $OLD"
holds "single로 변경 실패: 부팅 유닛이 다시 활성화됨" test -e "$FAKE/enabled/$SITE-app-active"

# 두 색이 참조하는 이미지와 직전 이미지는 정리하지 않는다
saved
printf '%s\n' "localhost/$SITE:0.8.0" "localhost/$SITE:0.9.0" "$OLD" "$NEXT" "localhost/$SITE:1.3.0" "$NEW" >"$FAKE/images"
deploy run "$SITE" "$NEW"
same "이미지 정리" "$? $(tr '\n' ' ' <"$FAKE/images")" "0 $OLD $NEXT localhost/$SITE:1.3.0 $NEW "

# --- 4. 강제 종료 ----------------------------------------------------------------
# 신호를 받으면 전환하지 않은 새 앱을 중지한다
saved
deploy run "$SITE" "$NEW"
grep -v '^DOWN$' "$FAKE/log" >"$LAB/calls"
total="$(grep -c . "$LAB/calls")"
start_call="$(grep -n "^restart $SITE-app-green$" "$LAB/calls" | cut -d: -f1)"
probe_call="$(grep -n ':8099/health$' "$LAB/calls" | head -n 1 | cut -d: -f1)"
saved
echo TERM >"$FAKE/signal"
echo "$start_call" >"$FAKE/kill"
deploy run "$SITE" "$NEW"
same "새 앱을 시작한 뒤 TERM" "$? $(color) $(running) $(calls '^DOWN$')" "143 blue $SITE-app-blue 0"

# 호출마다 강제로 종료한다: 그 순간에도 요청을 받는 앱이 있고, 부팅하면 표시 파일의 색만 실행하며, 기록이 그 앱과 같고, 다시 배포할 수 있다
bad="" served="" steps=0
for ((step = 1; step <= total; step++)); do
    saved
    echo "$step" >"$FAKE/kill"
    deploy run "$SITE" "$NEW"
    [[ $? -eq 137 ]] || continue
    steps=$((steps + 1))
    at="$(grep -v '^DOWN$' "$FAKE/log" | tail -n 1)"
    [[ "$(calls '^DOWN$')" == 0 && -e "$FAKE/running/$SITE-app-$(color)" ]] || served+=" $step($at)"
    if ((step % 2)); then
        reboot
    else
        # 서버를 다시 시작하지 않고 운영자가 맞춘다
        deploy converge "$SITE" || bad+=" $step($at): converge 실패"
    fi
    active="$SITE-app-$(color)"
    [[ "$(running)" == "$active" ]] || bad+=" $step($at): 실행 중 $(running), 표시 $(color)"
    [[ "$(value "$STATE/release.env" IMAGE_APP)" == "$(image_of "$active")" ]] || bad+=" $step($at): 기록과 앱의 이미지가 다름"
    : >"$FAKE/watch"
    deploy run "$SITE" "$NEXT" || bad+=" $step($at): 다시 배포하지 못함 $(tail -n 2 "$LAB/out")"
    [[ "$(image_of "$SITE-app-$(color)")" == "$NEXT" && "$(calls '^DOWN$')" == 0 ]] || bad+=" $step($at): 다시 배포한 앱이 다름"
done
same "강제 종료: 모든 호출에서 종료해 봄" "$steps" "$total"
same "강제 종료: 종료된 순간에도 요청을 받는 앱이 실행 중" "$served" ""
same "강제 종료: 맞춘 뒤 표시 파일의 색만 실행, 기록이 같음, 다시 배포됨" "$bad" ""

# 전환한 직후 종료되어 기록하지 못한 배포: 점검 모드로 배포한 것으로 보고 무중단 되돌리기를 허용하지 않는다
saved
echo "$probe_call" >"$FAKE/kill"
deploy run "$SITE" "$NEW"
reboot
same "전환 직후 종료: 부팅하면 새 앱" \
    "$(color) $(running) $(value "$STATE/release.env" IMAGE_APP) $(value "$STATE/release.prev.env" IMAGE_APP)" "green $SITE-app-green $NEW $OLD"
deploy rollback "$SITE"
same "전환 직후 종료: 무중단 되돌리기를 거부" "$? $(color)" "1 green"

# 방식을 변경하는 배포가 종료되었을 때(점검 모드): converge가 유닛과 리버스 프록시를 맞추고 다시 배포할 수 있다
bad=""
fresh
strategy blue-green
deploy run "$SITE" "$NEW" --maintenance
total="$(grep -c . "$FAKE/log")"
for ((step = 1; step <= total; step++)); do
    fresh
    strategy blue-green
    echo "$step" >"$FAKE/kill"
    deploy run "$SITE" "$NEW" --maintenance
    [[ $? -eq 137 ]] || continue
    at="$(tail -n 1 "$FAKE/log")"
    deploy converge "$SITE" || bad+=" $step($at): converge 실패 $(tail -n 2 "$LAB/out")"
    [[ "$(running | wc -w)" == 1 ]] || bad+=" $step($at): 실행 중 $(running)"
    deploy run "$SITE" "$NEXT" --maintenance || bad+=" $step($at): 다시 배포하지 못함 $(tail -n 2 "$LAB/out")"
    [[ "$(image_of "$(running)")" == "$NEXT" && -e "$STATE/slot-images.env" ]] || bad+=" $step($at): 다시 배포한 앱이 다름"
done
same "방식 변경 중 종료: 맞춘 뒤 앱 하나, 다시 배포됨" "$bad" ""

# 배포가 실행 중이면 converge가 끼어들지 않는다
saved
exec 8>"$STATE/work.lock"
flock 8
deploy converge "$SITE" 8>&-
same "배포 중의 converge를 거부" "$? $(calls 'stop\|start')" "1 0"
exec 8>&-
echo "done"
