# shellcheck shell=bash
# deploy-blue-green.sh — 무중단 배포(site.conf의 DEPLOY_STRATEGY=blue-green). kasl-deploy가 읽어 사용한다(single 사이트는 읽지 않는다)
# docs/manual/operator/04-deploy.md
#
# 상태는 common.sh의 "배포 방식" 절에 있다: 표시 파일(어느 색이 요청을 받는지)과 slot-images.env(색마다의 이미지, 있으면 색 유닛 둘로 나뉜 상태).
#
# 무중단 배포의 순서
#   0. 대기 색 중지, 메모리·리버스 프록시·외부 DB 확인      실패: 변경한 것이 없다
#   1. 배포 직전 DB 덤프
#   2. 스키마 변경(이전 앱이 실행 중이다)                실패: 이전 앱이 계속 운영된다. 이전 앱과 함께 동작한다는 선언이 없는 파일이 있으면 아무것도 적용하지 않는다
#   3. 대기 색에 새 이미지로 시작, 상태와 첫 화면 확인       실패·중단: 대기 색을 중지한다. 이전 앱이 계속 운영된다
#   4. 전환: 표시 파일의 이름 변경 한 번(확정)             새 색이 응답하지 않으면 이름을 되돌리고 대기 색을 중지한다
#   5. 배포 기록                                     이전 색을 기다리기 전에 기록한다: 기다리는 동안 서버가 꺼져도 기록과 운영 중인 앱이 같다
#   6. 진행 중인 요청을 기다린 뒤 이전 색 중지, 이미지 정리
# 어느 단계에서 강제로 종료되어도 converge(부팅할 때와 다음 배포)가 표시 파일의 색만 남긴다.
#
# 점검 모드 배포: --maintenance나 --db-image를 지정했거나, 처음 배포하거나, 배포 방식을 변경한 뒤 첫 배포다. 앱을 모두 중지하고 스키마를 변경한 뒤
# 새 앱을 시작한다. 점검 모드는 활성화한 채 끝낸다(single과 같다).
#
# kasl-deploy의 변수(site, conf_dir, site_dir, state_dir, release, previous, db_image_env, history)와 함수(current_image, record,
# begin_work)를 사용한다.
# shellcheck disable=SC2154

# 전환한 뒤 이전 앱의 진행 중인 요청을 기다리는 시간과, 응답을 다시 확인하는 간격. 변경할 일은 없다(검사에서만 줄인다)
KASL_SLOT_DRAIN_SECONDS="${KASL_SLOT_DRAIN_SECONDS:-30}"
KASL_SLOT_RETRY_SECONDS="${KASL_SLOT_RETRY_SECONDS:-2}"
# 새 앱 하나를 더 시작하고도 남아야 하는 여유(MiB). APP_MEMORY에 더한다
KASL_SLOT_MEMORY_MARGIN_MIB=512

declare -A bg_conf=()
# 시작했지만 아직 전환하지 않은 색. 스크립트가 어떻게 끝나든 bg_exit가 중지한다
bg_pending=""

# site.conf와 이 서버의 규모에서 필요한 값을 읽고 조합을 확인한다. 아무것도 변경하기 전에 부른다
bg_load() {
    local -A setup=()
    kasl_read_conf bg_conf "$conf_dir/deploy/site.conf"
    [[ ! -r "$KASL_SETUP_CONF" ]] || kasl_read_conf setup "$KASL_SETUP_CONF"
    [[ "${setup[SIZE]:-}" =~ ^[a-z]+$ && -r "$KASL_DEPLOY_TEMPLATES/sizes/${setup[SIZE]}.conf" ]] ||
        kasl_die "이 서버의 규모(SIZE)를 알 수 없습니다: $KASL_SETUP_CONF"
    kasl_read_conf bg_conf "$KASL_DEPLOY_TEMPLATES/sizes/${setup[SIZE]}.conf"
    bg_conf[PROXY]="${bg_conf[PROXY]:-recommended}"
    bg_conf[DEPLOY_STRATEGY]="${bg_conf[DEPLOY_STRATEGY]:-single}"
    kasl_deploy_settings bg_conf "$(kasl_app_layout "$site")"
}

# 설치된 유닛의 상태. 방식을 변경하는 도중에 종료되었으면 kasl_app_layout과 다르다
bg_installed_layout() {
    if [[ -r "$state_dir/rendered.list" ]] && grep -q -- "/$site-app-blue\.container$" "$state_dir/rendered.list"; then
        printf 'blue-green\n'
    else
        printf 'single\n'
    fi
}

bg_active() {
    systemctl --user is-active --quiet "$1.service"
}

bg_render() {
    "$KASL_HOME/tools/kasl-render" "$site" "$@" >/dev/null
}

bg_write_release() {
    printf 'IMAGE_APP=%s\n' "$1" >"$release.tmp" && mv -f -- "$release.tmp" "$release"
}

# 앱의 대상과 이미지 처리의 허용 출처는 유닛과 함께 변경된다. 실행 중인 것만 다시 시작한다
bg_restart_routing() {
    local unit
    for unit in "$site-imaging" "$site-caddy" "$site-caddy-emergency"; do
        if bg_active "$unit"; then
            systemctl --user restart "$unit.service" || return 1
        fi
    done
}

# 실행 중인 리버스 프록시 컨테이너의 이름(비상 설정이면 비상용)
bg_proxy_container() {
    local unit
    for unit in "$site-caddy" "$site-caddy-emergency"; do
        if bg_active "$unit"; then
            printf '%s\n' "$unit"
            return 0
        fi
    done
    return 1
}

# 리버스 프록시 컨테이너에서 앱에 요청해 5xx가 아닌 응답을 받는지 확인한다. 셋째 인자가 있으면 응답 헤더에 그 줄도 있어야 한다
#   bg_request <컨테이너> <주소> [<헤더 줄>]
bg_request() {
    local tries output=""
    for ((tries = 0; tries < 5; tries++)); do
        ((tries == 0)) || sleep "$KASL_SLOT_RETRY_SECONDS"
        # 200이 아니면 wget의 종료 코드가 1이다. 첫 상태 줄로 판단한다(넘기는 응답이면 그 뒤의 주소로는 연결하지 못한다)
        output="$(podman exec "$1" wget -S -q -T 10 -O /dev/null --header "Host: ${bg_conf[SITE_DOMAIN]}" "$2" 2>&1 || true)"
        output="${output//$'\r'/}"
        if [[ "$output" =~ HTTP/1\.[01]\ ([0-9]{3}) ]] && ((BASH_REMATCH[1] < 500)); then
            if [[ -z "${3:-}" || "$output" == *"$3"* ]]; then
                return 0
            fi
        fi
    done
    kasl_warn "응답을 확인하지 못했습니다: $2"
    printf '%s\n' "$output" | tail -n 5 >&2
    return 1
}

# 앱 하나를 더 실행할 메모리가 실제로 남아 있는지 확인한다. 규모가 large여도 다른 프로그램이 사용 중일 수 있다
bg_require_memory() {
    local need available
    need="$(($(numfmt --from=iec "${bg_conf[APP_MEMORY]}") / 1048576 + KASL_SLOT_MEMORY_MARGIN_MIB))"
    available="$(awk '/^MemAvailable:/ { print int($2 / 1024) }' "${KASL_MEMINFO:-/proc/meminfo}")"
    [[ "$available" =~ ^[0-9]+$ ]] || kasl_die "사용할 수 있는 메모리를 확인하지 못했습니다. 배포하지 않습니다"
    ((available >= need)) ||
        kasl_die "새 앱을 함께 실행할 메모리가 부족합니다(사용할 수 있는 메모리 ${available}MiB, 필요 ${need}MiB). 아무것도 변경하지 않았습니다. 메모리를 확보하거나 --maintenance로 배포하세요"
}

bg_journal() {
    journalctl --user --unit "$1.service" --since "$2" --no-pager --output cat | tail -n 30 >&2 || true
}

# 스크립트가 끝날 때: 전환하지 않은 대기 색을 중지한다. 표시 파일이 이미 그 색이면 운영 중인 앱이므로 중지하지 않는다
bg_exit() {
    local code=$?
    if [[ -n "$bg_pending" && "$(kasl_slot_active "$site")" != "$bg_pending" ]]; then
        kasl_warn "새 앱을 중지합니다. 이전 앱이 계속 운영됩니다"
        systemctl --user stop "$site-app-$bg_pending.service" || kasl_warn "새 앱을 중지하지 못했습니다. kasl-deploy converge $site 를 실행하세요"
    fi
    bg_pending=""
    kasl_connection_finish
    return "$code"
}

bg_begin() {
    begin_work
    trap bg_exit EXIT
    trap 'exit 130' INT
    trap 'exit 143' TERM
}

# 외부 DB가 닿지 않거나 조건이 변경되었으면 아무것도 변경하기 전에 멈춘다
bg_check_database() {
    if [[ "${db[DB_MODE]}" == external ]]; then
        kasl_info "외부 PostgreSQL 접속 확인 (${db[DB_HOST]}:${db[DB_PORT]})"
        "$KASL_HOME/tools/kasl-db-check" "$site" --roles "app migrator" >/dev/null ||
            kasl_die "외부 DB 접속 확인에 실패했습니다(자세한 내용은 kasl-db-check $site 로 확인하세요). 배포하지 않습니다"
    elif ! bg_active "$site-db"; then
        kasl_die "DB가 실행 중이 아닙니다: $site-db.service"
    fi
}

bg_dump() {
    if [[ "${db[DB_DUMP]}" == kasl ]]; then
        kasl_info "[1/6] 배포 직전 DB 덤프 (서버에 최근 3개만)"
        systemctl --user start "$site-predeploy-dump.service" || kasl_die "배포 직전 덤프에 실패했습니다. 배포하지 않습니다"
    else
        kasl_info "[1/6] 배포 직전 덤프 없음(DB_DUMP=dba). 복구 기준 시각: $(kasl_now) (복구할 때는 DBA의 PITR로 이 시각 직전으로 되돌립니다)"
        record recovery-point "$image" ""
    fi
}

# 스키마 변경. 인자는 migrate.env에 추가할 줄이다. 실패하면 이유를 출력하고 1을 돌려준다
bg_migrate() {
    local line gate_cfg gate_sum started failed=0
    : >"$state_dir/migrate.env"
    for line in "$@"; do
        printf '%s\n' "$line" >>"$state_dir/migrate.env"
    done
    if [[ -n "$concurrent_timeout" ]]; then
        kasl_info "CONCURRENTLY가 든 스키마 변경의 문장 실행 한도: $concurrent_timeout (이 배포만)"
        printf 'KASL_MIGRATE_CONCURRENTSTATEMENTTIMEOUT=%s\n' "$concurrent_timeout" >>"$state_dir/migrate.env"
    fi
    bg_render --image-app "$image" || return 1
    # 스키마 변경(외부 DB)과 새 앱이 아웃바운드 프록시를 지나므로 허용 목록이 변경되었으면 먼저 다시 시작한다
    gate_cfg="$conf_dir/rendered/outbound/haproxy.cfg"
    gate_sum="$(sha256sum "$gate_cfg" | cut -d' ' -f1)"
    if [[ "$(cat "$state_dir/outbound.sha256" 2>/dev/null || true)" != "$gate_sum" ]] || ! bg_active "$site-outbound"; then
        kasl_info "허용 목록이 변경되어 아웃바운드 프록시를 다시 시작합니다. 운영 중인 앱의 진행 중인 바깥 연결이 한 번 끊길 수 있습니다"
        if ! systemctl --user restart "$site-outbound.service"; then
            kasl_warn "아웃바운드 프록시($site-outbound)가 시작되지 않았습니다. kasl-svc logs $site $site-outbound.service 로 확인하세요"
            : >"$state_dir/migrate.env"
            return 1
        fi
        printf '%s\n' "$gate_sum" >"$state_dir/outbound.sha256"
    fi
    started="$(date +'%Y-%m-%d %H:%M:%S')"
    systemctl --user start "$site-migrate.service" || failed=1
    : >"$state_dir/migrate.env"
    ((failed)) || return 0
    bg_journal "$site-migrate" "$started"
    if grep -q 'MaintenanceRequiredException' < <(journalctl --user --unit "$site-migrate.service" --since "$started" --no-pager --output cat 2>/dev/null); then
        kasl_warn "이전 앱이 실행 중일 때 적용할 수 없는 스키마 변경이 있습니다(아무것도 적용하지 않았습니다). 예상 시간을 공지한 뒤 --maintenance로 다시 배포하세요"
    fi
    return 1
}

# 표시 파일의 색과 release.env가 다르면 맞춘다: 전환한 직후 강제로 종료되어 기록하지 못한 배포다. 그 배포가 무엇을 적용했는지 확인할 수 없으므로
# 점검이 필요한 배포로 기록해 무중단 되돌리기를 허용하지 않는다
bg_sync_release() {
    local color now_image was
    color="$(kasl_slot_active "$site")"
    now_image="$(kasl_slot_image "$site" "$color")"
    was="$(current_image "$release")"
    [[ -n "$now_image" && "$now_image" != "$was" ]] || return 0
    kasl_warn "전환한 뒤 기록하지 못한 배포가 있습니다. 운영 중인 앱의 이미지로 기록합니다: $now_image"
    [[ -z "$was" ]] || printf 'IMAGE_APP=%s\n' "$was" >"$previous"
    bg_write_release "$now_image"
    record converge "$now_image" "$(podman image inspect --format '{{.Id}}' "$now_image" 2>/dev/null || true)" \
        "$(bg_details "$color" true)"
}

# 배포 기록에 추가하는 항목
bg_details() {
    jq -c -n --arg color "$1" --argjson maintenance "$2" \
        '{strategy: (if $color == "" then "single" else "blue-green" end), color: $color, maintenance: $maintenance}'
}

# 대기 색에 이미지를 넣어 시작하고, 확인한 뒤 전환한다. 실패하면 이전 앱이 계속 운영된다(bg_exit가 대기 색을 중지한다)
#   bg_swap <이미지>
bg_swap() {
    local color old proxy started
    old="$(kasl_slot_active "$site")"
    color="$(kasl_slot_other "$old")"
    proxy="$(bg_proxy_container)" || kasl_die "리버스 프록시가 실행 중이 아닙니다. 이전 앱을 변경하지 않았습니다"
    kasl_info "[3/6] 새 앱 시작($color) → 상태 확인. 이전 앱($old)이 계속 요청을 받습니다"
    kasl_slot_image_set "$site" "$color" "$1" || kasl_die "이미지를 기록하지 못했습니다. 이전 앱이 계속 운영됩니다"
    bg_render || kasl_die "유닛을 만들지 못했습니다. 이전 앱이 계속 운영됩니다"
    started="$(date +'%Y-%m-%d %H:%M:%S')"
    bg_pending="$color"
    if ! systemctl --user restart "$site-app-$color.service"; then
        bg_journal "$site-app-$color" "$started"
        kasl_die "새 앱이 시작되지 않습니다. 이전 앱이 계속 운영됩니다"
    fi
    bg_request "$proxy" "http://$site-app-$color:8080/" || kasl_die "새 앱의 첫 화면을 확인하지 못했습니다. 이전 앱이 계속 운영됩니다"

    kasl_info "[4/6] 전환 ($old → $color)"
    # 여기부터 기록이 끝날 때까지 중단하지 않는다: 전환한 앱과 기록이 달라진다
    trap '' INT TERM
    kasl_slot_switch "$site" "$color" || kasl_die "전환하지 못했습니다. 이전 앱이 계속 운영됩니다"
    if ! bg_request "$proxy" "http://127.0.0.1:$KASL_SLOT_PROBE_PORT/health" "X-Kasl-Slot: $color"; then
        kasl_slot_switch "$site" "$old" || kasl_die "전환을 되돌리지 못했습니다. 바로 확인하세요: kasl-deploy status $site"
        kasl_die "전환한 뒤 새 앱의 응답을 확인하지 못해 되돌렸습니다. 이전 앱이 계속 운영됩니다"
    fi
    bg_pending=""
}

# 운영 중인 이미지를 기록한다. 유닛(스키마 변경 등)의 이미지도 맞춘다
#   bg_record <종류> <이미지> <이미지 id> <이전 이미지> <점검 모드로 배포했는지(true|false)>
bg_record() {
    local color=""
    [[ -z "$4" || "$4" == "$2" ]] || printf 'IMAGE_APP=%s\n' "$4" >"$previous"
    bg_write_release "$2"
    bg_render || kasl_warn "유닛을 다시 만들지 못했습니다. kasl-render $site 를 실행하세요"
    [[ "$(kasl_app_layout "$site")" == single ]] || color="$(kasl_slot_active "$site")"
    record "$1" "$2" "$3" "$(bg_details "$color" "$5")"
}

bg_stop_old() {
    local old
    old="$(kasl_slot_other "$(kasl_slot_active "$site")")"
    kasl_info "이전 앱($old)이 진행 중인 요청을 마치도록 ${KASL_SLOT_DRAIN_SECONDS}초 기다린 뒤 중지합니다"
    sleep "$KASL_SLOT_DRAIN_SECONDS"
    systemctl --user stop "$site-app-$old.service" ||
        kasl_warn "이전 앱($site-app-$old)을 중지하지 못했습니다. kasl-deploy converge $site 를 실행하세요"
}

# 오래된 이미지 정리. 두 색이 참조하는 이미지와 직전 이미지는 남긴다
bg_prune() {
    local old old_images=()
    kasl_info "[6/6] 오래된 이미지 정리 (현재 버전과 직전 2개만 남김)"
    mapfile -t old_images < <(podman images --sort created --format '{{.Repository}}:{{.Tag}}' "${image%:*}" | tail -n +4)
    for old in "${old_images[@]}"; do
        if kasl_in_list "$old" "$image" "$(current_image "$release")" "$(current_image "$previous")" \
            "$(kasl_slot_image "$site" blue)" "$(kasl_slot_image "$site" green)"; then
            continue
        fi
        podman image rm "$old" >/dev/null 2>&1 || kasl_warn "이미지를 삭제하지 못했습니다: $old"
    done
    # 배포 직후 컨테이너 이미지 저장소 검사를 부른다(호스트의 경로 감시 유닛이 이 파일을 본다)
    date -u +%Y-%m-%dT%H:%M:%SZ >"$site_dir/status/.deployed"
}

# kasl-deploy status에 추가하는 줄
bg_status() {
    local color installed active
    layout="$(kasl_app_layout "$site")"
    installed="$(bg_installed_layout)"
    kasl_info "배포 방식: $(kasl_deploy_strategy "$site") (앱 유닛의 현재 상태: $layout)"
    [[ "$layout" == "$installed" ]] || kasl_warn "배포 방식을 변경하던 배포가 중단되었습니다. kasl-deploy converge $site 를 실행하세요"
    [[ "$layout" == blue-green ]] || return 0
    active="$(kasl_slot_active "$site")"
    for color in "${KASL_SLOT_COLORS[@]}"; do
        kasl_info "  $color: $(bg_active "$site-app-$color" && printf '실행 중' || printf '중지됨')$([[ "$color" != "$active" ]] || printf ', 요청을 받는 앱') $(kasl_slot_image "$site" "$color")"
    done
}

# --- 점검 모드 배포 --------------------------------------------------------------------

# 앱을 모두 중지한 상태에서 앱 유닛의 상태·색·이미지를 정하고 시작한다. 배포 방식의 변경과 실패했을 때의 복구에 함께 사용한다
#   bg_apply <single|blue-green> <색(single이면 빈 글자)> <이미지>
bg_apply() {
    local layout="$1" color="$2" target="$3" installed
    installed="$(bg_installed_layout)"
    if [[ "$layout" == blue-green ]]; then
        kasl_slot_image_set "$site" "$color" "$target" || return 1
        bg_render || return 1
        systemctl --user enable "$site-app-active.service" || return 1
    else
        # 유닛 파일이 삭제되기 전에 비활성화한다
        systemctl --user disable "$site-app-active.service" 2>/dev/null || true
        rm -f -- "$state_dir/slot-images.env" "$state_dir/slot/active-blue" "$state_dir/slot/active-green" || return 1
        bg_write_release "$target" || return 1
        bg_render || return 1
    fi
    if [[ "$installed" != "$layout" ]]; then
        bg_restart_routing || return 1
    fi
    if [[ "$layout" == blue-green ]]; then
        # 앱이 중지되어 있고 점검 모드이므로 전환을 먼저 해도 방문자가 새 앱에 닿지 않는다. 시작하는 도중 서버가 꺼져도 부팅할 때 이 색을 시작한다
        kasl_slot_switch "$site" "$color" || return 1
        systemctl --user restart "$site-app-$color.service" || return 1
        bg_write_release "$target"
    else
        systemctl --user restart "$site-app.service"
    fi
}

# 실패했을 때: 배포하기 전의 상태로 앱을 다시 시작한다. 점검 모드는 활성화한 채 둔다
bg_restore() {
    [[ -n "$old_image" ]] || return 0
    kasl_warn "직전 이미지로 앱을 다시 시작합니다(스키마는 그대로 둡니다)"
    systemctl --user stop "$site-app.service" "$site-app-blue.service" "$site-app-green.service" 2>/dev/null || true
    bg_apply "$old_layout" "$old_color" "$old_image" || kasl_warn "직전 이미지로도 앱이 시작되지 않습니다"
}

bg_maintenance_failed() {
    bg_restore
    kasl_die "배포에 실패했습니다($1). 점검 모드는 활성화된 상태로 둡니다. 확인한 뒤 maint off $site 를 실행하세요"
}

bg_replace_database() {
    kasl_info "[2-1/6] DB 이미지 교체: $db_image (pgaudit)"
    rm -f -- "$db_image_env.prev"
    [[ ! -r "$db_image_env" ]] || cp -f "$db_image_env" "$db_image_env.prev"
    printf 'IMAGE_DB=%s\nDB_PRELOAD_LIBRARIES=pgaudit\n' "$db_image" >"$db_image_env.tmp"
    mv -f "$db_image_env.tmp" "$db_image_env"
    if ! bg_render || ! systemctl --user restart "$site-db.service" || ! kasl_db_enable_pgaudit "$site" "${db[DB_ROLE_OPS]}"; then
        kasl_warn "새 DB 이미지로 DB가 시작되지 않았거나 pgaudit을 활성화하지 못했습니다. 직전 DB 이미지로 되돌립니다"
        if [[ -r "$db_image_env.prev" ]]; then
            mv -f "$db_image_env.prev" "$db_image_env"
        else
            rm -f "$db_image_env"
        fi
        bg_render || true
        systemctl --user restart "$site-db.service" || kasl_warn "직전 DB 이미지로도 DB가 시작되지 않습니다"
        bg_maintenance_failed "DB 이미지"
    fi
    record db-image "$db_image" "$db_image_id"
}

bg_run_maintenance() {
    local allow=() target_color=""
    bg_check_database
    bg_dump
    kasl_info "[2/6] 점검 모드 활성화 → 기존 앱 중지"
    "$KASL_HOME/tools/maint" on "$site"
    systemctl --user stop "$site-app.service" "$site-app-blue.service" "$site-app-green.service" 2>/dev/null || true
    [[ -z "$db_image" ]] || bg_replace_database
    kasl_info "[3/6] 스키마 변경 (migrate)"
    ((allow_maintenance == 0)) || allow=(KASL_MIGRATE_ALLOWMAINTENANCE=true)
    bg_migrate "${allow[@]}" || bg_maintenance_failed "스키마 변경"

    kasl_info "[4/6] 새 앱 시작 → 상태 확인"
    if [[ "${bg_conf[DEPLOY_STRATEGY]}" == blue-green ]]; then
        # 방식을 변경한 뒤 첫 배포는 blue에서 시작한다. 이미 색이 나뉘어 있으면 대기 색에 넣어 이전 이미지를 다른 색에 남긴다
        target_color=blue
        [[ "$old_layout" == single ]] || target_color="$(kasl_slot_other "$old_color")"
    fi
    local started
    started="$(date +'%Y-%m-%d %H:%M:%S')"
    if ! bg_apply "${bg_conf[DEPLOY_STRATEGY]}" "$target_color" "$image"; then
        bg_journal "$site-app${target_color:+-$target_color}" "$started"
        bg_maintenance_failed "앱 시작"
    fi
    trap '' INT TERM
    kasl_info "[5/6] 배포 기록"
    bg_record deploy "$image" "$image_id" "$old_image" true
    bg_prune
    cat <<EOF2

$site: 배포했습니다. 점검 모드는 활성화되어 있습니다.

  이미지   $image
  방식     ${bg_conf[DEPLOY_STRATEGY]}${target_color:+ ($target_color)}

이어서 할 일
  1. 확인 링크를 받아 평소 주소로 사이트를 확인하세요.
     점검 모드를 건너뛰고, 관리자 로그인도 됩니다.
       kasl-cmd $site issue-preview-link --reason="배포 확인"
  2. 이상이 없으면 점검 모드를 비활성화합니다.
       maint off $site
  3. 문제가 있으면 직전 이미지로 되돌립니다.
       kasl-deploy rollback $site${target_color:+ --maintenance}
EOF2
}

# --- kasl-deploy의 동작 ----------------------------------------------------------------

# kasl-deploy run. 이미지와 인자는 kasl-deploy가 확인했다
bg_run() {
    local old_layout old_color="" old_image standby
    bg_load
    old_layout="$(kasl_app_layout "$site")"
    [[ "$old_layout" == single ]] || old_color="$(kasl_slot_active "$site")"
    old_image="$(current_image "$release")"
    if [[ "$old_layout" != "${bg_conf[DEPLOY_STRATEGY]}" && -n "$old_image" ]] && ((allow_maintenance == 0)); then
        kasl_die "배포 방식을 변경한 뒤 첫 배포(DEPLOY_STRATEGY=${bg_conf[DEPLOY_STRATEGY]})는 점검 모드로 실행합니다. 점검 시간을 공지한 뒤 --maintenance로 다시 배포하세요"
    fi
    bg_begin
    if [[ "$old_layout" != "$(bg_installed_layout)" ]]; then
        kasl_die "배포 방식을 변경하던 배포가 중단되어 유닛이 맞지 않습니다. kasl-deploy converge $site 를 실행한 뒤 다시 배포하세요"
    fi
    if [[ "$old_layout" == blue-green ]]; then
        bg_sync_release
        old_image="$(current_image "$release")"
    fi
    if [[ "$old_layout" != "${bg_conf[DEPLOY_STRATEGY]}" ]] || ((allow_maintenance)) || [[ -n "$db_image" ]]; then
        bg_run_maintenance
        return 0
    fi

    kasl_info "[0/6] 배포 준비: 대기 색 중지, 메모리와 리버스 프록시 확인"
    standby="$(kasl_slot_other "$old_color")"
    # 중단된 배포가 남긴 앱일 수 있다. 메모리를 확인하기 전에 중지한다
    systemctl --user stop "$site-app-$standby.service" || kasl_die "대기 중인 앱($site-app-$standby)을 중지하지 못했습니다. 배포하지 않습니다"
    bg_require_memory
    bg_proxy_container >/dev/null || kasl_die "리버스 프록시가 실행 중이 아닙니다. 배포하지 않습니다"
    bg_check_database
    bg_dump
    kasl_info "[2/6] 스키마 변경 (migrate). 이전 앱이 계속 요청을 받습니다"
    if ! bg_migrate KASL_MIGRATE_REQUIRECOMPATIBILITYMARK=true; then
        bg_render || kasl_warn "유닛을 다시 만들지 못했습니다. kasl-render $site 를 실행하세요"
        kasl_die "배포에 실패했습니다(스키마 변경). 이전 앱이 계속 운영됩니다"
    fi
    bg_swap "$image"
    kasl_info "[5/6] 배포 기록"
    bg_record deploy "$image" "$image_id" "$old_image" false
    bg_stop_old
    bg_prune
    cat <<EOF2

$site: 무중단으로 배포했습니다. 방문자의 요청을 새 앱이 받습니다.

  이미지   $image
  색       $(kasl_slot_active "$site")

이어서 할 일
  1. 사이트를 확인하세요.
  2. 문제가 있으면 직전 이미지로 되돌립니다(점검 모드 없이 전환합니다).
       kasl-deploy rollback $site
EOF2
}

# 가장 최근에 앱을 변경한 배포가 점검 모드였는지. 기록이 없거나 읽지 못하면 점검 모드로 본다
bg_last_was_maintenance() {
    local last=""
    [[ ! -r "$history" ]] ||
        last="$(jq -r 'select(.kind == "deploy" or .kind == "rollback" or .kind == "converge") | .maintenance' "$history" 2>/dev/null | tail -n 1)" || last=""
    [[ "$last" != false ]]
}

# kasl-deploy rollback. 스키마는 되돌리지 않는다
bg_rollback() {
    local maintenance=0 target now_image image_id image
    case "${1:-}" in
        "") ;;
        --maintenance) maintenance=1 ;;
        *) usage ;;
    esac
    [[ $# -le 1 ]] || usage
    bg_load
    bg_begin
    [[ "$(bg_installed_layout)" == blue-green ]] ||
        kasl_die "배포 방식을 변경하던 배포가 중단되어 유닛이 맞지 않습니다. kasl-deploy converge $site 를 실행한 뒤 다시 실행하세요"
    bg_sync_release
    target="$(current_image "$previous")"
    [[ -n "$target" ]] || kasl_die "직전 이미지 기록이 없습니다"
    podman image exists "$target" || kasl_die "직전 이미지가 서버에 없습니다: $target"
    if ((maintenance == 0)) && bg_last_was_maintenance; then
        kasl_die "점검 모드로 배포한 버전은 무중단으로 되돌리지 않습니다: 이전 앱이 변경한 스키마에서 동작하는지 확인한 뒤 공개해야 합니다. 점검 시간을 공지한 뒤 kasl-deploy rollback $site --maintenance 를 실행하세요"
    fi
    now_image="$(current_image "$release")"
    image="$target"
    image_id="$(podman image inspect --format '{{.Id}}' "$target")"
    if ((maintenance)); then
        local old_layout=blue-green old_color old_image="$now_image"
        old_color="$(kasl_slot_active "$site")"
        "$KASL_HOME/tools/maint" on "$site"
        systemctl --user stop "$site-app-blue.service" "$site-app-green.service" || true
        if ! bg_apply blue-green "$(kasl_slot_other "$old_color")" "$target"; then
            kasl_warn "직전 이미지로 앱이 시작되지 않습니다. 되돌리기 전의 이미지로 다시 시작합니다"
            systemctl --user stop "$site-app-blue.service" "$site-app-green.service" || true
            bg_apply blue-green "$old_color" "$old_image" || kasl_warn "되돌리기 전의 이미지로도 앱이 시작되지 않습니다"
            kasl_die "되돌리지 못했습니다. 점검 모드는 활성화된 상태로 둡니다"
        fi
        trap '' INT TERM
        bg_record rollback "$target" "$image_id" "$now_image" true
        kasl_info "$site: 앱을 $target 이미지로 되돌렸습니다. 확인한 뒤 점검 모드를 비활성화하세요(maint off $site)"
        return 0
    fi
    systemctl --user stop "$site-app-$(kasl_slot_other "$(kasl_slot_active "$site")").service" ||
        kasl_die "대기 중인 앱을 중지하지 못했습니다. 되돌리지 않습니다"
    bg_require_memory
    bg_swap "$target"
    bg_record rollback "$target" "$image_id" "$now_image" false
    bg_stop_old
    kasl_info "$site: 앱을 $target 이미지로 되돌렸습니다. 방문자의 요청을 되돌린 앱이 받습니다"
}

# kasl-deploy converge: 표시 파일의 색만 실행한다. 부팅할 때(<사이트>-app-active.service)와 중단된 배포의 뒤처리에 사용한다.
# 배포 방식을 변경하는 도중에 종료되었으면 유닛과 리버스 프록시도 현재 상태에 맞춘다
bg_converge() {
    local layout color
    layout="$(kasl_app_layout "$site")"
    exec 9>"$state_dir/work.lock"
    flock --nonblock 9 || kasl_die "이 사이트의 배포나 복구가 실행 중입니다. 끝난 뒤 다시 실행하세요: kasl-deploy status $site"
    # podman이 시작한 프로세스가 자물쇠를 물려받지 않게 한다
    podman() { command podman "$@" 9>&-; }
    if [[ "$layout" != "$(bg_installed_layout)" ]]; then
        kasl_warn "배포 방식을 변경하던 배포가 중단되었습니다. 유닛을 $layout 상태로 맞춥니다"
        [[ "$layout" == blue-green ]] || systemctl --user disable "$site-app-active.service" 2>/dev/null || true
        bg_render || kasl_die "유닛을 만들지 못했습니다"
        bg_restart_routing || kasl_die "리버스 프록시나 이미지 처리 컨테이너가 다시 시작되지 않았습니다"
    fi
    if [[ "$layout" == single ]]; then
        systemctl --user stop "$site-app-blue.service" "$site-app-green.service" 2>/dev/null || true
        systemctl --user start "$site-app.service" || kasl_die "앱이 시작되지 않습니다: $site-app"
        kasl_info "$site: $site-app 을 실행합니다"
        return 0
    fi
    systemctl --user enable "$site-app-active.service" || kasl_warn "부팅할 때 앱을 시작하는 유닛을 활성화하지 못했습니다"
    color="$(kasl_slot_active "$site")"
    [[ -n "$(kasl_slot_image "$site" "$color")" ]] || kasl_die "$color 에 배포한 이미지가 없습니다. 먼저 배포하세요"
    systemctl --user stop "$site-app-$(kasl_slot_other "$color").service" || kasl_warn "대기 중인 앱을 중지하지 못했습니다"
    systemctl --user stop "$site-app.service" 2>/dev/null || true
    bg_sync_release
    systemctl --user start "$site-app-$color.service" || kasl_die "앱이 시작되지 않습니다: $site-app-$color"
    kasl_info "$site: $color 가 요청을 받습니다"
}
