# shellcheck shell=bash
# KASL 서버 스크립트의 공통 함수. 다른 스크립트가 source로 읽는다.
#
# - 설정 파일 읽기: 이름=값 형식만 읽고 셸로 실행하지 않는다.
# - 사이트 폴더에서 읽고 쓰기: root 작업은 서비스 사용자 권한으로 내려서 한다.
# - 작업 결과 파일 (docs/environment/README.md "서버 작업 결과 파일"): status/<작업>.json
#   형식 정의는 backend/kasl-core/src/main/resources/kasl/schema/host-job-status.schema.json 이다.

# 스크립트가 설치된 곳. 서버에서는 /opt/kasl, 저장소에서는 infra/server/
KASL_HOME="${KASL_HOME:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"

# 쓰지 않는 서버 접속을 끊는 설정: server-setup이 놓고 server-check가 본다(내용은 host/etc/idle-timeout.sh)
# shellcheck disable=SC2034  # server-setup·server-check가 읽는다
KASL_IDLE_FILE=/etc/profile.d/kasl-idle-timeout.sh
# shellcheck disable=SC2034  # server-setup·server-check가 읽는다
KASL_IDLE_BASHRC_LINE='. /etc/profile.d/kasl-idle-timeout.sh'

# 배포 템플릿(Quadlet·systemd·Caddy 템플릿, images.env, sizes/, 견본 파일). 서버 도구 번들에 들어 있고 KASL 버전을 따른다.
# 사이트 프로젝트의 deploy/에는 site.conf(와 고친 점검 안내 maintenance.html)만 둔다
KASL_DEPLOY_TEMPLATES="$KASL_HOME/deploy"

kasl_die() {
    printf '오류: %s\n' "$*" >&2
    exit 1
}

kasl_usage() {
    printf '%s\n' "$*" >&2
    exit 2
}

kasl_info() {
    printf '%s\n' "$*"
}

kasl_warn() {
    printf '경고: %s\n' "$*" >&2
}

# 지원하는 서버 운영체제. 운영자 PC의 명령(infra/kasl-infra-tools의 ServerOs)과 같은 값이다
KASL_OS_ID=ubuntu
KASL_OS_VERSION=26.04

# 서버의 배포판과 버전을 확인한다. 지원하지 않으면 현재 버전, 필요한 버전, 해야 할 일을 알리고 끝낸다.
# 서버를 변경하기 전에 부른다: 패키지를 설치한 뒤에 중단하면 사용할 수 없는 설정이 서버에 남는다
kasl_check_os() {
    local id version now
    # shellcheck source=/dev/null
    id="$(. /etc/os-release 2>/dev/null && printf '%s' "${ID:-}")" || true
    # shellcheck source=/dev/null
    version="$(. /etc/os-release 2>/dev/null && printf '%s' "${VERSION_ID:-}")" || true
    [[ "$id" != "$KASL_OS_ID" || "$version" != "$KASL_OS_VERSION" ]] || return 0
    now="${id:-알 수 없음} ${version:-}"
    if [[ "$id" == ubuntu && "$version" == 24.04 ]]; then
        kasl_die "이 서버의 운영체제는 지원하지 않습니다. 현재 버전: $now, 필요한 버전: $KASL_OS_ID $KASL_OS_VERSION. 아무것도 변경하지 않았습니다. 스냅샷을 만들고 do-release-upgrade로 ${KASL_OS_VERSION}으로 업그레이드한 뒤 다시 실행하세요(운영자 설명서 \"서버 준비\"의 \"Ubuntu 26.04로 업그레이드하기\")"
    fi
    kasl_die "이 서버의 운영체제는 지원하지 않습니다. 현재 버전: $now, 필요한 버전: $KASL_OS_ID $KASL_OS_VERSION. 아무것도 변경하지 않았습니다. Ubuntu $KASL_OS_VERSION 서버를 새로 만들어 설치하세요(운영자 설명서 \"서버 준비\")"
}

# kasl_in_list <찾을 값> [목록…]: 목록에 같은 값이 있으면 0, 없으면 1.
# `printf '%s\n' "${목록[@]}" | grep -qxF -- "$값"`을 쓰지 않는다: grep -q가 첫 줄에서 찾고 끝나면 printf가 남은 줄을 쓰다
# SIGPIPE(141)로 죽고, set -o pipefail 아래에서는 있는 값을 "없다"고 판정한다(부하가 있을 때만 드물게 나는 경쟁).
# 같은 까닭으로 출력이 여러 줄인 명령을 `| grep -q`로 받지 않고 `grep -q … < <(명령)`으로 받는다
kasl_in_list() {
    local needle="$1" item
    shift
    for item in "$@"; do
        [[ "$item" == "$needle" ]] && return 0
    done
    return 1
}

# 사이트 코드의 형식을 확인한다(경로와 유닛 이름에 들어가므로 다른 글자를 받지 않는다. 밑줄은 앱이 컨테이너 주소의 호스트로 읽지 못한다).
kasl_check_site() {
    [[ "${1:-}" =~ ^[a-z][a-z0-9]{0,30}$ ]] || kasl_usage "사이트 코드의 형식이 올바르지 않습니다: ${1:-(없음)}"
}

# --reason으로 받은 사유를 확인한다. 비었거나, UTF-8이 아니거나, 제어 문자(줄바꿈, 터미널 제어 문자열)가 있거나, 길면 사용법 오류로 끝낸다:
# 사유는 서버 접속기록(journald)의 한 줄과 앱의 인자가 된다. 사유를 받는 도구는 모두 이 함수를 부른다.
#   kasl_check_reason <글> <최대 글자 수>
kasl_check_reason() {
    # 글자 수와 제어 문자(C1 포함)를 부른 쪽의 언어 설정과 상관없이 UTF-8 글자로 센다
    local text="$1" max="$2" LC_ALL=C.UTF-8
    [[ -n "$text" ]] || kasl_usage "--reason이 비어 있습니다"
    printf '%s' "$text" | iconv -f UTF-8 -t UTF-8 >/dev/null 2>&1 || kasl_usage "--reason이 UTF-8 글자가 아닙니다"
    [[ "$text" != *[[:cntrl:]]* ]] || kasl_usage "--reason에 줄바꿈이나 제어 문자를 사용할 수 없습니다"
    ((${#text} <= max)) || kasl_usage "--reason은 ${max}자 이하여야 합니다(지금 ${#text}자)"
}

# 사이트 폴더 (docs/manual/operator/01-overview.md "폴더")
kasl_site_dir() {
    printf '%s/%s' "${KASL_SRV_ROOT:-/srv}" "$1"
}

# 사이트의 배포 설정 폴더 (kasl 사용자 소유). deploy/(사이트 프로젝트의 deploy 폴더 사본: site.conf), server.conf, app.env, state/, rendered/
kasl_conf_dir() {
    printf '%s/%s' "${KASL_CONF_ROOT:-$HOME/.config/kasl}" "$1"
}

# 이 명령을 실제로 실행한 사람(서버 접속기록의 user=). 운영자가 자기 계정에서 `sudo -u kasl …`로 부르면 지금 사용자는 kasl이므로
# sudo가 넣어 준 SUDO_USER를 쓴다.
# - sudo는 SUDO_USER·SUDO_UID를 환경 초기화 뒤에 직접 넣는다: 호출자가 `SUDO_USER=…`를 주어도 sudo를 거치면 덮인다.
# - 호출자가 준 KASL_INVOKER는 읽지 않는다(누구나 넣을 수 있는 값이다).
# - 이름의 형식과 SUDO_UID가 그 계정의 것인지 본다(로그 줄에 빈칸·줄바꿈이 섞이지 않게). 하나라도 어긋나면 지금 사용자를 쓴다.
# sudo 없이 kasl 사용자가 직접 돌린 것(타이머)은 kasl로 남는다. 이 값은 편의 기록이고, 바꿀 수 없는 원본은
# sudo 자체의 기록(journald의 SYSLOG_IDENTIFIER=sudo 줄)이다.
kasl_invoker() {
    local user="${SUDO_USER:-}"
    if [[ "$user" =~ ^[a-z_][a-z0-9_-]{0,31}$ && "${SUDO_UID:-}" =~ ^[0-9]+$ ]] &&
        [[ "$(id -u "$user" 2>/dev/null)" == "$SUDO_UID" ]]; then
        printf '%s' "$user"
    else
        id -un
    fi
}

# kasl 사용자로 다시 실행한다. 운영자(kasl-operator 그룹)는 sudo 규칙으로 비밀번호 없이 된다.
# sudo 규칙이 허락하는 것은 도구 그 자체(/opt/kasl/tools/…)다. `env`를 끼워 부르면 그 규칙에 맞지 않아
# 비밀번호를 묻는 일반 규칙으로 넘어가므로 도구를 그대로 부른다. 실행자는 SUDO_USER로 넘어온다.
# systemd 사용자 세션에 닿도록 XDG_RUNTIME_DIR을 맞춘다(loginctl enable-linger 전제).
# 도구는 링크(/usr/local/bin/<도구>)로 불리므로 링크를 푼 실제 경로로 다시 부른다: sudo-rs(Ubuntu의 sudo)는 링크 경로를
# 규칙의 /opt/kasl/tools/<도구>와 같은 것으로 보지 않아 비밀번호를 묻는 일반 규칙으로 넘어간다(컨테이너에서 확인)
kasl_as_service_user() {
    local user="${KASL_SERVICE_USER:-kasl}"
    if [[ "$(id -un)" != "$user" ]]; then
        exec sudo -u "$user" -H -- "$(readlink -f "$0")" "$@"
    fi
    export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
    KASL_INVOKER="$(kasl_invoker)"
    export KASL_INVOKER
    cd "$HOME" || kasl_die "홈 폴더로 이동할 수 없습니다"
}

# 서비스 사용자의 도구(타이머가 부르는 것, 다른 도구가 부르는 것)가 root로는 돌지 않게 한다.
# 사이트 폴더와 설정 폴더는 서비스 사용자의 것이라 root 권한으로 읽고 쓰면 안 된다
kasl_refuse_root() {
    [[ "$(id -u)" -ne 0 ]] || kasl_die "root로 실행할 수 없습니다. 서비스 사용자(${KASL_SERVICE_USER:-kasl})로 실행하세요"
}

# 연결이 끊겨도 하던 일을 끝낸다. 배포(run, rollback)와 복구(recover)가 확인을 마치고 서버를 바꾸기 직전에 부른다.
# 이 함수가 없으면 운영자의 SSH가 끊길 때 스크립트가 HUP을 받거나(터미널) 닫힌 화면에 쓰다가(PIPE) 죽는다. 그 자리가 앱을 멈춘 뒤이면
# 사이트가 멈춘 채 남고, 실패했을 때 직전 이미지로 되돌리는 처리도 하지 못한다.
# - HUP·PIPE를 무시한다. 여기서 띄우는 명령(systemctl, podman)도 물려받는다. Ctrl-C(INT)는 그대로 받는다: 사람이 멈춘 것이다.
# - 화면에 내는 것을 기록 파일에도 쓴다. 화면에 쓰지 못하면 파일에만 쓴다. 표준 오류도 함께 표준 출력으로 나간다.
# - 한 사이트의 배포와 복구는 한 번에 하나만 돈다. 끊긴 뒤 다시 접속한 운영자가 남아서 도는 앞의 실행과 겹쳐 실행하지 못하게 한다.
# 끝날 때 kasl_connection_finish를 불러 남은 출력을 마저 낸다(EXIT 처리에서 부른다).
#   kasl_outlive_connection <사이트> <기록 파일의 이름(deploy|restore)>
kasl_outlive_connection() {
    local state
    state="$(kasl_conf_dir "$1")/state"
    mkdir -p "$state"
    exec 9>"$state/work.lock"
    flock --nonblock 9 ||
        kasl_die "이 사이트의 다른 배포나 복구가 실행 중입니다. 연결이 끊긴 실행도 서버에서 끝까지 계속됩니다. 진행 상황 보기: kasl-deploy status $1"
    local output="$state/$2.log"
    rm -f "$output"
    (umask 077 && printf '%s %s %s\n' "$(kasl_now)" "$2" "$KASL_INVOKER" >"$output")
    # podman이 띄우고 가는 프로세스(네트워크의 이름 풀이 등)가 자물쇠를 물려받아 계속 쥐지 않게 한다
    # shellcheck disable=SC2329  # 이 함수를 부른 스크립트가 쓴다
    podman() { command podman "$@" 9>&-; }
    trap '' HUP PIPE
    KASL_SCREEN_OUT="" KASL_SCREEN_ERR="" # 아래 exec가 빈 fd 번호를 넣는다
    exec {KASL_SCREEN_OUT}>&1 {KASL_SCREEN_ERR}>&2
    # 한 줄씩 옮긴다. 화면이 닫혀도(쓰기 실패) 파일에는 계속 쓴다. tee는 닫힌 터미널에서의 동작이 구현마다 달라 쓰지 않는다
    exec > >(
        trap '' INT TERM
        exec 9>&-
        while IFS= read -r line || [[ -n "$line" ]]; do
            # DB 오류의 DETAIL·CONTEXT에는 행의 값(개인정보)이 실릴 수 있다. 화면에만 내고 파일에는 남기지 않는다
            [[ "$line" =~ ^(DETAIL|CONTEXT): ]] || printf '%s\n' "$line" >>"$output" || true
            printf '%s\n' "$line" 2>/dev/null || true
        done
    ) 2>&1
    KASL_SCREEN_PID=$!
}

# 옮기던 출력이 모두 나가기를 기다린다(기다리지 않으면 마지막 줄이 SSH가 닫힌 뒤에 나와 화면에서 사라진다)
kasl_connection_finish() {
    [[ -n "${KASL_SCREEN_PID:-}" ]] || return 0
    exec 1>&"$KASL_SCREEN_OUT" 2>&"$KASL_SCREEN_ERR"
    wait "$KASL_SCREEN_PID" 2>/dev/null || true
    KASL_SCREEN_PID=""
}

# 배포나 복구가 지금 도는가
kasl_work_running() {
    local lock
    lock="$(kasl_conf_dir "$1")/state/work.lock"
    [[ -e "$lock" ]] && ! flock --nonblock "$lock" true
}

# 이름=값 파일을 읽어 연관 배열에 넣는다. 주석(#)과 빈 줄은 건너뛴다. 셸로 실행하지 않는다.
# 사용: declare -A conf; kasl_read_conf conf 파일
kasl_read_conf() {
    [[ -r "$2" ]] || kasl_die "설정 파일을 읽을 수 없습니다: $2"
    # shellcheck disable=SC2094  # 둘째 인자는 알림에 쓰는 이름일 뿐 쓰지 않는다
    kasl_read_conf_input "$1" "$2" <"$2"
}

# 표준 입력의 설정을 읽는다(kasl_read_conf와 같은 규칙). root 작업이 서비스 사용자의 파일을 권한을 내려 읽어 넘길 때 쓴다.
# 틀린 줄은 줄 번호로만 알리고 내용은 내지 않는다. 내용을 내면 비밀번호 없이 부르는 도구에 다른 파일의 경로를 주어 그 첫 줄을 볼 수 있고,
# 설정 파일의 비밀 값이나 터미널 제어 문자열이 화면과 기록에 나간다.
#   … | kasl_read_conf_input <배열 이름> <알림에 쓸 이름>
kasl_read_conf_input() {
    local -n _target="$1"
    local label="$2" line key value number=0
    while IFS= read -r line || [[ -n "$line" ]]; do
        number=$((number + 1))
        line="${line%$'\r'}"
        [[ -z "$line" || "$line" =~ ^[[:space:]]*# ]] && continue
        if [[ "$line" =~ ^([A-Z][A-Z0-9_]*)=(.*)$ ]]; then
            key="${BASH_REMATCH[1]}"
            value="${BASH_REMATCH[2]}"
            _target["$key"]="$value"
        else
            kasl_die "설정 파일의 줄을 읽을 수 없습니다($label ${number}번째 줄)"
        fi
    done
}

# 사이트가 쓰는 이미지 목록을 읽는다: 서버 도구 번들의 deploy/images.env(KASL 버전을 따른다) 위에, 배포 스크립트가 올린
# pgaudit DB 이미지의 기록 state/db-image.env(IMAGE_DB, DB_PRELOAD_LIBRARIES)가 있으면 그 두 값을 덮는다.
# kasl-render와 같은 규칙이다.
#   kasl_read_images <배열 이름> <사이트>
kasl_read_images() {
    local -n _images="$1"
    local _conf_dir
    _conf_dir="$(kasl_conf_dir "$2")"
    kasl_read_conf "$1" "$KASL_DEPLOY_TEMPLATES/images.env"
    if [[ -r "$_conf_dir/state/db-image.env" ]]; then
        local -A _db_image=()
        kasl_read_conf _db_image "$_conf_dir/state/db-image.env"
        [[ -n "${_db_image[IMAGE_DB]:-}" ]] || kasl_die "state/db-image.env에 IMAGE_DB가 없습니다"
        _images[IMAGE_DB]="${_db_image[IMAGE_DB]}"
        _images[DB_PRELOAD_LIBRARIES]="${_db_image[DB_PRELOAD_LIBRARIES]:-}"
    fi
}

# 서버 규모의 값(메모리 상한, DB 설정)을 읽는다. 규모는 서버의 성질이라 server-setup이 남긴 /etc/kasl/setup.conf의 SIZE다
# (운영자 PC의 서버 파일 deploy/servers/<별칭>.conf의 SIZE에서 온다).
#   kasl_read_size <배열 이름> [규모]   규모를 주지 않으면 setup.conf에서 읽는다
kasl_read_size() {
    local _size="${2:-}"
    if [[ $# -lt 2 ]]; then
        local -A _setup=()
        kasl_read_setup_conf _setup
        _size="${_setup[SIZE]:-}"
    fi
    case "$_size" in
        standard | large) ;;
        *) kasl_die "$KASL_SETUP_CONF 의 SIZE는 standard 또는 large여야 합니다: ${_size:-없음}. 운영자 PC의 서버 파일(deploy/servers/<별칭>.conf)의 SIZE를 수정하고 ./kasl ops install server-tools <별칭>을 실행하세요" ;;
    esac
    kasl_read_conf "$1" "$KASL_DEPLOY_TEMPLATES/sizes/$_size.conf"
}

# server-setup이 남긴 이 서버의 기록(/etc/kasl/setup.conf, root 소유 0644, 비밀 아님)을 읽는다. 없으면 멈춘다.
# 이 서버의 사이트·별칭·운영 여부·규모·클라우드·WireGuard·자체 장비용 포트·바깥 연결 값의 원본이다(nftables도 이것으로 쓴다).
# 서비스 사용자가 읽을 수 있고 고칠 수 없다.
#   kasl_read_setup_conf <배열 이름> [파일]
kasl_read_setup_conf() {
    local _file="${2:-$KASL_SETUP_CONF}"
    [[ -r "$_file" ]] || kasl_die "$_file 이 없습니다: 서버 설정(server-setup)을 먼저 실행하세요(운영자 PC에서 ./kasl ops install server-tools <별칭>)"
    kasl_read_conf "$1" "$_file"
}

# ops 역할의 읽기·쓰기 문장을 pgaudit으로 남기게 한다(값은 남기지 않는다). pgaudit을 미리 올린 DB에서만 부른다.
# 여러 번 불러도 결과가 같다. kasl-install-site와 kasl-deploy(DB 이미지를 바꿀 때)가 쓴다
#   kasl_db_enable_pgaudit <사이트> <ops 역할 이름(kasl_db_settings의 DB_ROLE_OPS)>
kasl_db_enable_pgaudit() {
    [[ "$2" =~ ^[a-z][a-z0-9_]*$ ]] || kasl_die "ops 역할 이름의 형식이 올바르지 않습니다: $2"
    podman exec -i "$1-db" psql --username=postgres --dbname="$1" --no-psqlrc --quiet --set ON_ERROR_STOP=1 <<SQL
CREATE EXTENSION IF NOT EXISTS pgaudit;
ALTER ROLE "$2" SET pgaudit.log = 'read, write';
ALTER ROLE "$2" SET pgaudit.log_parameter = off;
SQL
}

# DB 컨테이너의 저널(journalctl --output json, 한 줄에 항목 하나)에서 pgaudit 줄만 고른다.
# 그 사이트 DB에서 운영자의 역할(<ops 역할>_<계정>)이나 ops 역할이 남긴 LOG 수준의 "AUDIT: " 줄만 고른다. ops 역할의 이름은 그 사이트의 것 그대로
# 비교한다: 접두어를 느슨하게 보면 접두어가 ops_인 사이트에서 앱의 역할(ops_app)까지 고른다.
# 줄의 맨 앞(\A)에서 로그 접두어(db.container.in의 log_line_prefix '%m [%p] %u@%d ')부터 비교한다: 오류 줄(DETAIL·CONTEXT·STATEMENT)이나
# 다른 역할의 줄에 실린 "AUDIT:"는 방문자 입력일 수 있어 고르지 않는다. 항목의 내용이 여러 줄이어도 첫 줄의 접두어만 본다.
# 여러 줄로 쓴 문장은 저널에 줄마다 다른 항목으로 들어가고, PostgreSQL은 둘째 줄부터 탭을 앞에 붙인다. 고른 줄 바로 뒤의 그런 줄도 함께 고른다:
# 첫 줄만 남기면 무엇을 조회했는지 알 수 없다. 제어 문자가 든 줄은 저널이 바이트 배열로 낸다.
# 긴 줄(8KB쯤부터)은 podman이 여러 항목으로 나누고 마지막 조각 앞까지 CONTAINER_PARTIAL_MESSAGE=true를 붙인다. 뒤 조각은 첫 조각을 따른다: 조각의
# 첫머리는 문장의 한가운데라 방문자 입력이 접두어를 흉내 낼 수 있다. journalctl은 4096바이트가 넘는 값을 --all이 있어야 낸다.
#   kasl_pgaudit_select <사이트> <ops 역할>   (표준 입력: 저널 JSON, 표준 출력: 고른 항목)
kasl_pgaudit_select() {
    kasl_check_site "$1"
    [[ "$2" =~ ^[a-z][a-z0-9_]*$ ]] || kasl_die "ops 역할 이름의 형식이 올바르지 않습니다: $2"
    jq -cn --arg site "$1" --arg ops "$2" '
        ("\\A[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]+)? UTC \\[[0-9]+\\] " + $ops + "(_[a-z0-9_]+)?@" + $site + " LOG:  AUDIT: ") as $head
        | foreach inputs as $entry ({chosen: false, partial: false};
            ($entry.MESSAGE | if type == "array" then (try implode catch "") elif type == "string" then . else "" end) as $text
            | if .partial or ($text | startswith("\t")) then . else .chosen = ($text | test($head)) end
            | .partial = ($entry.CONTAINER_PARTIAL_MESSAGE == "true");
            select(.chosen) | $entry)'
}

# --- 운영자의 DB 역할 --------------------------------------------------------------
# 운영자마다 DB 역할이 하나다: <ops 역할>_<계정>. ops 역할의 구성원이라 읽기만 하고, 그 이름으로 pgaudit 줄이 남는다. kasl-db가 접속할 때마다 만들거나
# 다시 맞추고, server-operators가 제외할 때 지운다. 비밀번호가 없다: 컨테이너의 nobody를 이 이름에만 이어 주는 peer 인증이다(deploy/db/).

# DB 유닛(db.container.in)이 주는 접속 허용표의 자리. server-check도 본다
# shellcheck disable=SC2034  # kasl-db와 server-check가 읽는다
KASL_DB_HBA_FILE=/etc/kasl-db/pg_hba.conf
# shellcheck disable=SC2034  # kasl-db와 server-check가 읽는다
KASL_DB_IDENT_FILE=/etc/kasl-db/pg_ident.conf

# 그 역할 이름을 낸다. 계정 이름에는 밑줄이 없어(server-operators의 규칙) -를 _로 바꿔도 겹치지 않는다. PostgreSQL은 63바이트를 넘는 이름을 자른다
#   kasl_db_operator_role <ops 역할> <계정>
kasl_db_operator_role() {
    local role="$1_${2//-/_}"
    [[ "$2" =~ ^[a-z][a-z0-9-]{1,30}$ && "$role" =~ ^[a-z][a-z0-9_]*$ ]] || kasl_die "운영자의 DB 역할 이름을 만들 수 없습니다: $1, $2"
    ((${#role} <= 63)) || kasl_die "운영자의 DB 역할 이름이 63자를 넘습니다($role). 계정 이름을 짧게 만들거나 DB_ROLE_PREFIX를 줄이세요"
    printf '%s\n' "$role"
}

# 접속하기 전에 역할을 만들거나 다시 맞춘다. 운영자가 세션 안에서 바꾼 설정과 비밀번호도 되돌린다.
# 로그인은 지금부터 30초만 연다: 15분 동안 쓰지 않아 DB가 끊은 psql이 다음 입력 때 저절로 다시 접속하지 못하게 한다(kasl_db_operator_close).
# VALID UNTIL은 비밀번호의 기한이라 peer 인증에는 뜻이 없다. 문을 연 때를 적어 두는 데만 쓴다.
#   kasl_db_operator_open <사이트> <ops 역할> <운영자의 역할>
kasl_db_operator_open() {
    podman exec -i "$1-db" psql --username=postgres --dbname="$1" --no-psqlrc --quiet --single-transaction --set ON_ERROR_STOP=1 >/dev/null <<SQL
SET LOCAL client_min_messages = warning;
SELECT pg_advisory_xact_lock(hashtext('kasl-db'));
SELECT 'CREATE ROLE "$3" NOLOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$3') \gexec
ALTER ROLE "$3" RESET ALL;
ALTER ROLE "$3" IN DATABASE "$1" RESET ALL;
ALTER ROLE "$3" SET pgaudit.log = 'read, write';
ALTER ROLE "$3" SET pgaudit.log_parameter = off;
ALTER ROLE "$3" SET idle_session_timeout = '15min';
GRANT "$2" TO "$3";
SELECT format('ALTER ROLE %I LOGIN INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD NULL VALID UNTIL %L',
    '$3', now() + interval '30 seconds') \gexec
SQL
}

# 30초가 지났으면 새 로그인을 닫는다. 열려 있는 세션은 그대로다. 그 사이 같은 사람이 다시 열었으면 그쪽이 닫는다
#   kasl_db_operator_close <사이트> <운영자의 역할>
kasl_db_operator_close() {
    podman exec -i "$1-db" psql --username=postgres --dbname="$1" --no-psqlrc --quiet --single-transaction --set ON_ERROR_STOP=1 >/dev/null <<SQL
SET LOCAL client_min_messages = warning;
SELECT pg_advisory_xact_lock(hashtext('kasl-db'));
SELECT format('ALTER ROLE %I NOLOGIN', rolname) FROM pg_roles WHERE rolname = '$2' AND rolvaliduntil <= now() \gexec
SQL
}

# 운영자의 역할을 없앤다(운영자를 제외하거나 root 작업 권한을 뺄 때). 새 접속을 막고, 열린 세션을 끊고, 지운다: 접속 중인 역할도 지워지지만 세션은 남는다.
# 없으면 아무 일도 하지 않는다. DB에 닿지 못하면 실패한다
#   kasl_db_operator_drop <사이트> <운영자의 역할>
kasl_db_operator_drop() {
    local -a psql=(podman exec -i "$1-db" psql --username=postgres --no-psqlrc --quiet --tuples-only --no-align --set ON_ERROR_STOP=1)
    local exists database databases
    exists="$("${psql[@]}" --dbname="$1" --command "SELECT count(*) FROM pg_roles WHERE rolname = '$2'" </dev/null)" || return 1
    [[ "$exists" != 0 ]] || return 0
    "${psql[@]}" --dbname="$1" --command "ALTER ROLE \"$2\" NOLOGIN" </dev/null || return 1
    "${psql[@]}" --dbname="$1" --command "SELECT pg_terminate_backend(pid, 5000) FROM pg_stat_activity WHERE usename = '$2'" </dev/null >/dev/null || return 1
    # 역할이 스스로 남길 수 있는 것(ALTER DEFAULT PRIVILEGES 등)이 있으면 역할이 지워지지 않는다. DB마다 걷어 낸다
    databases="$("${psql[@]}" --dbname="$1" --command "SELECT datname FROM pg_database WHERE datallowconn" </dev/null)" || return 1
    while IFS= read -r database; do
        "${psql[@]}" --dbname="$database" --command "DROP OWNED BY \"$2\"" </dev/null || return 1
    done <<<"$databases"
    "${psql[@]}" --dbname="$1" --command "DROP ROLE \"$2\"" </dev/null
}

# DB의 접속 허용표와 운영자의 역할이 정한 대로인지 본다. 다른 것을 한 줄에 하나씩 낸다(없으면 아무것도 내지 않는다). DB에 닿지 못하면 실패한다.
#   settings(허용표 파일의 자리가 다름), rules(허용표의 내용이 다르거나 읽지 못함), shared-password(ops 역할에 비밀번호가 있음),
#   leftover|<역할>(root 작업 운영자가 아님), too-much|<역할>(읽기 밖의 권한), password|<역할>(비밀번호가 있음)
#   kasl_db_access_findings <사이트> <ops 역할> <root 작업 운영자의 계정(한 줄에 하나)>
kasl_db_access_findings() {
    local accounts="" account
    while IFS= read -r account; do
        [[ ! "$account" =~ ^[a-z][a-z0-9-]*$ ]] || accounts+="${accounts:+,}'$2_${account//-/_}'"
    done <<<"$3"
    podman exec -i "$1-db" psql --username=postgres --dbname="$1" --no-psqlrc --quiet --tuples-only --no-align --set ON_ERROR_STOP=1 <<SQL
SELECT 'settings'
    WHERE current_setting('hba_file') <> '$KASL_DB_HBA_FILE' OR current_setting('ident_file') <> '$KASL_DB_IDENT_FILE';
SELECT 'rules'
    WHERE (SELECT string_agg(concat_ws(' ', type, array_to_string(user_name, ','), auth_method, array_to_string(options, ','), error), '; ' ORDER BY line_number)
            FROM pg_hba_file_rules) IS DISTINCT FROM
            'local all peer map=kasl; host /^$2_[a-z0-9_]+\$ reject; host all scram-sha-256; host all scram-sha-256; host all scram-sha-256'
        OR (SELECT string_agg(concat_ws(' ', map_name, sys_name, pg_username, error), '; ' ORDER BY line_number) FROM pg_ident_file_mappings)
            IS DISTINCT FROM 'kasl postgres postgres; kasl nobody /^$2_[a-z0-9_]+\$';
SELECT 'shared-password' FROM pg_authid WHERE rolname = '$2' AND rolpassword IS NOT NULL;
WITH operators AS (
    SELECT rolname, rolname = ANY (ARRAY[$accounts]::text[]) AS expected, rolpassword IS NOT NULL AS has_password,
        rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls OR EXISTS (SELECT FROM pg_auth_members m
            WHERE m.member = r.oid AND m.roleid <> (SELECT oid FROM pg_authid WHERE rolname = '$2')) AS too_much
    FROM pg_authid r WHERE rolname ~ '^$2_[a-z0-9_]+\$'
)
SELECT CASE WHEN NOT expected THEN 'leftover' WHEN too_much THEN 'too-much' ELSE 'password' END || '|' || rolname
    FROM operators WHERE NOT expected OR too_much OR has_password ORDER BY rolname;
SQL
}

# 부트스트랩 SQL을 psql의 표준 입력으로 낸다. 앞에 역할 이름의 접두어(site.conf의 DB_ROLE_PREFIX)를 정하는 줄을 붙인다.
#   kasl_bootstrap_input <역할 이름의 접두어(비어도 된다)> <bootstrap.sql>
kasl_bootstrap_input() {
    [[ -z "$1" || "$1" =~ ^[a-z][a-z0-9_]{0,38}_$ ]] || kasl_die "역할 이름의 접두어의 형식이 올바르지 않습니다: $1"
    printf "SET kasl.role_prefix = '%s';\n" "$1"
    cat "$2"
}

# --- DB 방식 ------------------------------------------------------------
#
# site.conf의 DB_MODE: container(이 서버의 DB 컨테이너, 기본) | external(DBA가 운영하는 PostgreSQL 18).
# site.conf의 DB_DUMP: kasl(KASL이 backup 역할로 덤프) | dba(KASL은 덤프하지 않는다. 외부일 때만).
# site.conf의 DB_ROLE_PREFIX: DB 역할 이름의 접두어. 비우면 migrator·app·backup·ops, demo_면 demo_migrator·demo_app·…
#   한 PostgreSQL 인스턴스에 KASL 사이트를 여럿 둘 때 쓴다(역할은 인스턴스 전체의 이름이다). 앱의 kasl.db.role-prefix와 같은 값이다.
# server.conf의 DB_HOST·DB_PORT·DB_SSLMODE: 외부일 때만 둔다. DB 이름은 늘 사이트 코드다(migrate가 확인한다).
# docs/site-guide/external-postgresql.md

# 외부 DB에 붙일 때 컨테이너 안에서 CA 인증서가 놓이는 곳(secret <사이트>.db.ca-cert). /run/kasl/secrets 밖에 둔다:
# 그 폴더의 파일은 앱이 설정 값으로 읽는다
KASL_DB_CA_PATH=/run/kasl/db-ca.crt

kasl_check_role_prefix() {
    [[ -z "$1" || "$1" =~ ^[a-z][a-z0-9_]{0,38}_$ ]] ||
        kasl_die "DB_ROLE_PREFIX는 비우거나, 소문자로 시작해 밑줄(_)로 끝나는 40자 이하의 소문자·숫자·밑줄이어야 합니다(예: demo_): $1"
}

# 배열에 든 site.conf·server.conf의 값으로 DB 방식을 확인하고 빠진 값을 채운다. 틀린 값이면 멈춘다. 배열에 SITE가 있어야 한다.
# 채우는 것: DB_MODE, DB_DUMP, DB_HOST, DB_PORT, DB_SSLMODE, DB_CA(외부의 verify-*면 1), DB_ROLE_PREFIX,
#   역할 이름 DB_ROLE_MIGRATOR·DB_ROLE_APP·DB_ROLE_BACKUP·DB_ROLE_OPS
#   kasl_db_settings <배열 이름>
kasl_db_settings() {
    local -n _db="$1"
    local site="${_db[SITE]:?site.conf에 SITE가 없다}"
    _db[DB_ROLE_PREFIX]="${_db[DB_ROLE_PREFIX]:-}"
    kasl_check_role_prefix "${_db[DB_ROLE_PREFIX]}"
    _db[DB_ROLE_MIGRATOR]="${_db[DB_ROLE_PREFIX]}migrator"
    _db[DB_ROLE_APP]="${_db[DB_ROLE_PREFIX]}app"
    _db[DB_ROLE_BACKUP]="${_db[DB_ROLE_PREFIX]}backup"
    _db[DB_ROLE_OPS]="${_db[DB_ROLE_PREFIX]}ops"
    _db[DB_MODE]="${_db[DB_MODE]:-container}"
    _db[DB_DUMP]="${_db[DB_DUMP]:-kasl}"
    _db[DB_CA]=0
    case "${_db[DB_MODE]}" in
        container)
            [[ "${_db[DB_DUMP]}" == kasl ]] || kasl_die "DB_MODE=container에서는 DB_DUMP=kasl만 사용할 수 있습니다: ${_db[DB_DUMP]}"
            [[ -z "${_db[DB_HOST]:-}${_db[DB_PORT]:-}${_db[DB_SSLMODE]:-}" ]] ||
                kasl_die "DB_MODE=container인데 server.conf에 DB_HOST·DB_PORT·DB_SSLMODE가 있습니다(외부 DB면 site.conf의 DB_MODE=external)"
            _db[DB_HOST]="$site-db"
            _db[DB_PORT]=5432
            _db[DB_SSLMODE]=disable
            ;;
        external)
            case "${_db[DB_DUMP]}" in kasl | dba) ;; *) kasl_die "DB_DUMP는 kasl 또는 dba여야 합니다: ${_db[DB_DUMP]}" ;; esac
            # 이름 또는 IPv4 주소만 받는다(유닛과 JDBC 주소에 그대로 들어간다)
            [[ "${_db[DB_HOST]:-}" =~ ^[A-Za-z0-9]([A-Za-z0-9.-]{0,251}[A-Za-z0-9])?$ ]] ||
                kasl_die "DB_MODE=external에는 server.conf의 DB_HOST(이름 또는 IPv4 주소)가 필요합니다: ${_db[DB_HOST]:-없음}"
            _db[DB_PORT]="${_db[DB_PORT]:-5432}"
            if [[ ! "${_db[DB_PORT]}" =~ ^[1-9][0-9]{0,4}$ ]] || ((_db[DB_PORT] > 65535)); then
                kasl_die "DB_PORT의 형식이 올바르지 않습니다: ${_db[DB_PORT]}"
            fi
            case "${_db[DB_SSLMODE]:-}" in
                verify-full | verify-ca) _db[DB_CA]=1 ;;
                require) ;;
                *) kasl_die "DB_MODE=external에는 server.conf의 DB_SSLMODE(verify-full, verify-ca, require)가 필요합니다. 외부 DB에는 암호화 없이 연결하지 않습니다: ${_db[DB_SSLMODE]:-없음}" ;;
            esac
            ;;
        *) kasl_die "DB_MODE는 container 또는 external이어야 합니다: ${_db[DB_MODE]}" ;;
    esac
}

# --- 역할별 스위치 -----------------------------------------------------
#
# site.conf의 EDGE·PROXY·MALWARE_SCAN·BACKUP·AUDIT_UPLOAD·KR_IP: recommended(권장 인프라, 기본) | external(자체 구성).
# EDGE만 값이 하나 더 있다: direct(앞단 장비 없이 권장 인프라의 앞단 프록시가 인터넷에서 바로 받는다). PROXY=recommended여야 하고
# EDGE_CLIENT_IP_HEADER·EDGE_LISTEN·EDGE_TRUSTED를 두지 않는다(방문자 IP는 헤더가 아니라 TCP 연결의 주소다).
# PROXY=external은 EDGE=external일 때만 된다(Cloudflare 터널은 권장 인프라의 Caddy를 전제로 한다). DB는 DB_MODE·DB_DUMP.
# 서버마다 다른 주소는 server.conf에 적는다(KASL 문서 docs/environment/README.md "역할 목록"):
#   EDGE_LISTEN·EDGE_TRUSTED: EDGE=external이고 PROXY=recommended일 때
#   PROXY_LISTEN·PROXY_TRUSTED: PROXY=external일 때. 게이트 컨테이너 <사이트>-gate가 소켓 유닛으로 받아 출발지를 본다
#   CLAMD_HOST·CLAMD_PORT: MALWARE_SCAN=external에서 자체 clamd를 쓸 때
# 운영자 PC의 ./kasl ops check site-conf(kasl-infra-tools의 SiteConf·Role)가 site.conf에 같은 규칙을 건다. 알림 문구도 같게 둔다.

KASL_ROLES=(EDGE PROXY MALWARE_SCAN BACKUP AUDIT_UPLOAD KR_IP)

# EDGE=direct에서 앞단 프록시가 TCP 연결의 주소를 담아 앱에 넘기는 헤더(방문자가 보낸 같은 이름의 값은 덮어쓴다)
KASL_DIRECT_CLIENT_IP_HEADER=X-Kasl-Client-Ip
# EDGE=direct의 알림(kasl-infra-tools의 Role.DIRECT_NOTICE와 같은 문구)
KASL_EDGE_DIRECT_NOTICE='EDGE=direct — CDN·웹 방화벽 보호 없음: 서비스 거부 공격 흡수·웹 방화벽·CDN 캐시가 없습니다. 리버스 프록시가 인터넷에서 바로 연결을 받고 인증서를 직접 발급받습니다(ACME). 갖출 것과 확인하는 법은 KASL 문서 docs/environment/roles/edge.md의 "CDN·웹 방화벽 없이"를 보세요'

# site.conf에 둘 수 있는 이름. 모르는 이름은 오타로 보고 거부한다(스위치를 잘못 적으면 조용히 권장 인프라로 돈다)
# shellcheck disable=SC2034  # kasl-render가 읽는다
KASL_SITE_CONF_KEYS=(SITE SITE_DOMAIN MEDIA_DOMAIN DEPLOY_STRATEGY PREVIOUS_MASTER_KEYS MODULES MEMBER_PREVIOUS_PEPPERS
    MEMBER_IDENTITY AI_PROVIDER AI_KEYS API_CALLERS API_CALLERS_ROTATING INBOUND_CALLERS INBOUND_CALLERS_ROTATING SITE_SECRETS SITE_CACHE_VOLUMES EXTRA_HOSTS BACKUP_STRATEGY DB_MODE DB_DUMP DB_ROLE_PREFIX DB_BACKUP_KEEP_DAYS EDGE EDGE_CLIENT_IP_HEADER PROXY MALWARE_SCAN BACKUP AUDIT_UPLOAD KR_IP
    UPLOAD_MAX_MIB ACCESS_LOG_KEEP_DAYS OUTBOUND_EXTRA)

# 앞단(Caddy)의 업로드 한도(site.conf의 UPLOAD_MAX_MIB, MiB): 적지 않으면 27(앱의 요청 한도 기본값 27MB = 27MiB), 1~100의 정수만 받는다.
# 상한은 앱 컨테이너의 임시 폴더(Tmpfs /tmp 128MB) 때문이다. 운영자 PC의 ops check site-conf(kasl-infra-tools의 SiteConf)와 같은 규칙이다
KASL_UPLOAD_MAX_MIB_DEFAULT=27
KASL_UPLOAD_MAX_MIB_LIMIT=100

# 방문자 접속 로그를 두는 날수는 사이트마다 site.conf의 ACCESS_LOG_KEEP_DAYS다. 앱 설정(application.yaml의 kasl.legal.access-log-keep-days,
# 처리방침에 적힌 날수)과 같아야 한다.
# - 새 사이트 생성기가 두 곳에 같은 값을 적고(부가통신사업자면 93 고정), ops check site-conf가 다르면 실패한다.
# - kasl-render가 Caddy의 roll_keep_for(시간)로 넣고 앱에도 넘긴다(KASL_LEGAL_DEPLOYEDACCESSLOGKEEPDAYS). 앱의 값과 다르면 앱이 시작하지 않는다.
# - 서버 접속기록 내보내기가 같은 날수로 한 번 더 지우고, server-check가 이 날수에 여유를 더해 남은 파일을 본다.
#
# 부가통신사업자의 법정 하한: 통신비밀보호법 시행령 제41조 ② 2호의 3개월. 3개월은 길어야 92일이라 93일로 둔다.
# 하한과 상한은 운영자 PC의 SiteConf(ACCESS_LOG_LEGAL_DAYS, ACCESS_LOG_MAX_DAYS), 앱의 RetentionChoices와 같다
# shellcheck disable=SC2034  # ./kasl-repo check deploy가 읽는다
KASL_ACCESS_LOG_LEGAL_DAYS=93
KASL_ACCESS_LOG_MAX_DAYS=3650
# server-check가 "지워지지 않은 방문자 접속 로그"로 보는 여유(일): Caddy는 파일을 바꿀 때, 내보내기는 하루에 한 번 지운다
# shellcheck disable=SC2034  # server-check가 읽는다
KASL_ACCESS_LOG_CHECK_SLACK_DAYS=2
# 서버 접속기록 등 export/host의 파일을 서버에 두는 날수. 서버 밖 저장소에 올라간 것이 확인된 파일만 이 날수 뒤에 지운다
# shellcheck disable=SC2034  # 내보내기·server-check가 읽는다
KASL_EXPORT_HOST_KEEP_DAYS=60

# 배열의 UPLOAD_MAX_MIB를 확인하고 비었으면 기본값을 채운다. 틀리면 멈춘다.
#   kasl_upload_settings <배열 이름>
kasl_upload_settings() {
    local -n _u="$1"
    _u[UPLOAD_MAX_MIB]="${_u[UPLOAD_MAX_MIB]:-$KASL_UPLOAD_MAX_MIB_DEFAULT}"
    if [[ ! "${_u[UPLOAD_MAX_MIB]}" =~ ^[1-9][0-9]{0,2}$ ]] || ((_u[UPLOAD_MAX_MIB] > KASL_UPLOAD_MAX_MIB_LIMIT)); then
        kasl_die "UPLOAD_MAX_MIB는 1~$KASL_UPLOAD_MAX_MIB_LIMIT 사이의 정수(MiB)여야 합니다: ${_u[UPLOAD_MAX_MIB]}"
    fi
}

# 배열의 ACCESS_LOG_KEEP_DAYS(site.conf, 방문자 접속 로그를 두는 날수)를 확인한다. 없거나 1~KASL_ACCESS_LOG_MAX_DAYS가 아니면 멈춘다.
# 기본값을 두지 않는다: 처리방침에 적힌 날수(앱 설정)와 같은 값을 새 사이트 생성기가 적는다
#   kasl_access_log_settings <배열 이름>
kasl_access_log_settings() {
    local -n _a="$1"
    [[ -n "${_a[ACCESS_LOG_KEEP_DAYS]:-}" ]] ||
        kasl_die "site.conf에 ACCESS_LOG_KEEP_DAYS(방문자 접속 로그를 두는 날수)가 없습니다: 운영자 PC에서 ./kasl ops check site-conf로 보고 앱 설정(kasl.legal.access-log-keep-days)과 같은 값을 기재하세요"
    if [[ ! "${_a[ACCESS_LOG_KEEP_DAYS]}" =~ ^[1-9][0-9]{0,3}$ ]] || ((_a[ACCESS_LOG_KEEP_DAYS] > KASL_ACCESS_LOG_MAX_DAYS)); then
        kasl_die "ACCESS_LOG_KEEP_DAYS는 1~$KASL_ACCESS_LOG_MAX_DAYS 사이의 정수(날)여야 합니다: ${_a[ACCESS_LOG_KEEP_DAYS]}"
    fi
}

# 권장 인프라의 파일 백업이 남는 최대 날수와 백업 날수의 상한. 운영자 PC의 SiteConf(FILE_BACKUP_DAYS, BACKUP_MAX_DAYS),
# 앱의 ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS·RetentionChoices.MAX_BACKUP_DAYS와 같다
# shellcheck disable=SC2034  # kasl-render가 읽는다
KASL_FILE_BACKUP_DAYS=60
KASL_BACKUP_MAX_DAYS=3650

# 배열의 DB_BACKUP_KEEP_DAYS(site.conf, 외부 PostgreSQL에서 DBA의 백업이 남는 최대 날수)를 확인한다. 외부 DB인데 없거나
# 0~KASL_BACKUP_MAX_DAYS가 아니면 멈추고, 이 서버의 DB 컨테이너인데 적혀 있어도 멈춘다. DB_MODE를 확인한 뒤에 부른다.
#   kasl_db_backup_settings <배열 이름>
kasl_db_backup_settings() {
    local -n _b="$1"
    local days="${_b[DB_BACKUP_KEEP_DAYS]:-}"
    if [[ "${_b[DB_MODE]}" != external ]]; then
        [[ -z "$days" ]] || kasl_die "DB_BACKUP_KEEP_DAYS는 DB_MODE=external일 때만 기재합니다: site.conf에서 줄을 삭제하세요"
        return 0
    fi
    [[ -n "$days" ]] ||
        kasl_die "site.conf에 DB_BACKUP_KEEP_DAYS가 없습니다: 삭제한 데이터가 DBA의 백업에서 사라지기까지의 최대 날수를 DBA에게 받아 기재하고 운영자 PC에서 ./kasl ops check site-conf로 확인하세요(처리방침의 파기 항목에 기재되는 날수와 대조합니다. DBA의 백업이 없으면 0)"
    if [[ ! "$days" =~ ^(0|[1-9][0-9]{0,3})$ ]] || ((days > KASL_BACKUP_MAX_DAYS)); then
        kasl_die "DB_BACKUP_KEEP_DAYS는 0~$KASL_BACKUP_MAX_DAYS 사이의 정수(날)여야 합니다: $days"
    fi
}

# 사이트의 site.conf에서 방문자 접속 로그를 두는 날수를 낸다. root 작업은 서비스 사용자의 권한으로 읽는다
#   kasl_site_access_log_days <사이트>
kasl_site_access_log_days() {
    local -A _site_conf=()
    kasl_read_conf_input _site_conf "site.conf" < <(kasl_site_read "$(kasl_conf_dir "$1")/deploy/site.conf" | head -c 65536)
    kasl_access_log_settings _site_conf
    printf '%s\n' "${_site_conf[ACCESS_LOG_KEEP_DAYS]}"
}

# 사이트의 site.conf에서 ops 역할의 이름(접두어 포함)을 낸다. root 작업은 서비스 사용자의 권한으로 읽는다
#   kasl_site_ops_role <사이트>
kasl_site_ops_role() {
    local -A _site_conf=()
    kasl_read_conf_input _site_conf "site.conf" < <(kasl_site_read "$(kasl_conf_dir "$1")/deploy/site.conf" | head -c 65536)
    kasl_check_role_prefix "${_site_conf[DB_ROLE_PREFIX]:-}"
    printf '%sops\n' "${_site_conf[DB_ROLE_PREFIX]:-}"
}

# 주소:포트(IPv4)의 형식인지 본다
_kasl_listen_ok() {
    [[ "$1" =~ ^([0-9]{1,3}\.){3}[0-9]{1,3}:([1-9][0-9]{0,4})$ ]] && ((BASH_REMATCH[2] <= 65535))
}

# 자체 외부 접속 장비의 주소(server.conf의 EDGE_TRUSTED): IPv4 주소나 CIDR을 쉼표로 나눠(공백 없이) 1~32개 적는다.
# 이 목록 밖에서 온 연결은 서버의 nftables(server-setup)와 앞단 Caddy(kasl-render)가 이중으로 막는다. 앱은 Caddy가 넘긴 방문자 IP
# 헤더를 믿으므로, 그 포트에 아무나 닿으면 헤더를 지어내 국내 IP 제한·관리자 IP 허용·횟수 제한·접속 기록을 속일 수 있다.
# - 전체 대역(0.0.0.0/0)과 /8보다 넓은 대역은 거부한다("자체 장비의 목록"이 아니다). IPv6(::/0 포함)는 받지 않는다: EDGE_LISTEN이 IPv4다.
# - CIDR은 대역의 첫 주소로 적는다(192.0.2.5/24가 아니라 192.0.2.0/24): 방화벽 규칙과 글자로 비교할 수 있게 한다.
# - /16보다 넓은 대역은 받되 server-check와 운영자 PC의 ops check site-conf --server-conf가 경고한다(kasl_edge_trusted_wide).
# 운영자 PC의 kasl-infra-tools(EdgeTrusted)와 같은 규칙이다. 알림 문구도 같게 둔다.
KASL_EDGE_TRUSTED_MIN_PREFIX=8
KASL_EDGE_TRUSTED_WARN_PREFIX=16
KASL_EDGE_TRUSTED_MAX_ENTRIES=32

# 값이 맞으면 0. 틀리면 까닭을 표준 출력에 한 줄로 내고 1.
#   kasl_edge_trusted_problem <값>
kasl_edge_trusted_problem() {
    local value="$1" entry prefix index address
    local -a _edge_entries=()
    if [[ ${#value} -gt 600 || ! "$value" =~ ^[0-9./]+(,[0-9./]+)*$ ]]; then
        printf '%s\n' "IPv4 주소나 CIDR을 쉼표로 나눠 기재하세요(공백 없이, IPv6는 받지 않습니다. 예: 192.0.2.10,192.0.2.16/28)"
        return 1
    fi
    IFS=, read -r -a _edge_entries <<<"$value"
    if ((${#_edge_entries[@]} > KASL_EDGE_TRUSTED_MAX_ENTRIES)); then
        printf '%s\n' "$KASL_EDGE_TRUSTED_MAX_ENTRIES개까지 기재할 수 있습니다(현재 ${#_edge_entries[@]}개)"
        return 1
    fi
    for entry in "${_edge_entries[@]}"; do
        if [[ ! "$entry" =~ ^([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})(/([0-9]{1,2}))?$ ]]; then
            printf '%s\n' "IPv4 주소나 CIDR 형식이 아닙니다: $entry"
            return 1
        fi
        for index in 1 2 3 4; do
            if ((10#${BASH_REMATCH[index]} > 255)); then
                printf '%s\n' "IPv4 주소 형식이 아닙니다: $entry"
                return 1
            fi
        done
        prefix="${BASH_REMATCH[6]:-32}"
        if ((10#$prefix > 32)); then
            printf '%s\n' "CIDR의 길이는 32까지입니다: $entry"
            return 1
        fi
        if ((10#$prefix < KASL_EDGE_TRUSTED_MIN_PREFIX)); then
            printf '%s\n' "전체 대역이거나 /$KASL_EDGE_TRUSTED_MIN_PREFIX보다 넓은 대역은 받지 않습니다(자체 장비의 주소만 기재하세요): $entry"
            return 1
        fi
        address=$(((10#${BASH_REMATCH[1]} << 24) | (10#${BASH_REMATCH[2]} << 16) | (10#${BASH_REMATCH[3]} << 8) | 10#${BASH_REMATCH[4]}))
        if (((address & ((1 << (32 - 10#$prefix)) - 1)) != 0)); then
            printf '%s\n' "CIDR은 대역의 첫 주소로 기재하세요(주소 하나면 /길이를 제외하세요): $entry"
            return 1
        fi
    done
    return 0
}

# 받기는 하지만 지나치게 넓은 대역(/16보다 넓다)을 한 줄에 하나씩 낸다. 값은 kasl_edge_trusted_problem을 지난 것이다.
#   kasl_edge_trusted_wide <값>
kasl_edge_trusted_wide() {
    local entry
    local -a _edge_entries=()
    IFS=, read -r -a _edge_entries <<<"$1"
    for entry in "${_edge_entries[@]}"; do
        [[ "$entry" == */* ]] || continue
        ((10#${entry#*/} >= KASL_EDGE_TRUSTED_WARN_PREFIX)) || printf '%s\n' "$entry"
    done
}

# 배열에 든 site.conf·server.conf의 값으로 역할별 스위치와 DB 방식을 확인하고 빠진 값을 채운다(kasl_db_settings도 부른다).
# 틀린 값·맞지 않는 조합이면 멈춘다. 채우는 것: 적지 않은 역할은 recommended, CLIENT_IP_HEADER, CLAMD_PORT(자체 clamd), UPLOAD_MAX_MIB(기본 27).
#   kasl_role_settings <배열 이름>
kasl_role_settings() {
    local -n _r="$1"
    local role _problem
    for role in "${KASL_ROLES[@]}"; do
        _r["$role"]="${_r[$role]:-recommended}"
        case "${_r[$role]}" in
            recommended | external) ;;
            direct) [[ "$role" == EDGE ]] || kasl_die "$role는 recommended 또는 external이어야 합니다(direct는 EDGE만): ${_r[$role]}" ;;
            *)
                [[ "$role" != EDGE ]] || kasl_die "EDGE는 recommended, external 또는 direct여야 합니다: ${_r[$role]}"
                kasl_die "$role는 recommended 또는 external이어야 합니다: ${_r[$role]}"
                ;;
        esac
    done
    [[ "${_r[PROXY]}" == recommended || "${_r[EDGE]}" == external ]] ||
        kasl_die "PROXY=external은 EDGE=external일 때만 사용할 수 있습니다(Cloudflare 터널은 권장 인프라의 리버스 프록시를 전제로 합니다)"
    if [[ "${_r[EDGE]}" == external ]]; then
        [[ "${_r[EDGE_CLIENT_IP_HEADER]:-}" =~ ^[A-Za-z][A-Za-z0-9-]{0,63}$ ]] ||
            kasl_die "EDGE=external에는 site.conf의 EDGE_CLIENT_IP_HEADER(CDN·웹 방화벽 장비가 방문자 IP를 추가하는 헤더 이름)가 필요합니다: ${_r[EDGE_CLIENT_IP_HEADER]:-없음}"
        _r[CLIENT_IP_HEADER]="${_r[EDGE_CLIENT_IP_HEADER]}"
        if [[ "${_r[PROXY]}" == recommended ]]; then
            _kasl_listen_ok "${_r[EDGE_LISTEN]:-}" ||
                kasl_die "EDGE=external에는 server.conf의 EDGE_LISTEN(리버스 프록시가 받을 이 서버의 주소:포트, 예: 192.0.2.5:8443)이 필요합니다: ${_r[EDGE_LISTEN]:-없음}"
            [[ -n "${_r[EDGE_TRUSTED]:-}" ]] ||
                kasl_die "EDGE=external에는 server.conf의 EDGE_TRUSTED(자체 외부 접속 장비의 주소나 대역, 쉼표로 나눔. 그 밖의 출발지는 방화벽과 리버스 프록시가 차단합니다)가 필요합니다: 없음"
            _problem="$(kasl_edge_trusted_problem "${_r[EDGE_TRUSTED]}")" ||
                kasl_die "EDGE_TRUSTED가 올바르지 않습니다: $_problem"
        fi
    elif [[ "${_r[EDGE]}" == direct ]]; then
        [[ -z "${_r[EDGE_CLIENT_IP_HEADER]:-}${_r[EDGE_LISTEN]:-}${_r[EDGE_TRUSTED]:-}" ]] ||
            kasl_die "EDGE=direct에는 EDGE_CLIENT_IP_HEADER·EDGE_LISTEN·EDGE_TRUSTED를 두지 않습니다(CDN·웹 방화벽 장비가 없습니다. 방문자 IP는 헤더가 아니라 TCP 연결의 주소입니다)"
        _r[CLIENT_IP_HEADER]="$KASL_DIRECT_CLIENT_IP_HEADER"
    else
        [[ -z "${_r[EDGE_CLIENT_IP_HEADER]:-}${_r[EDGE_LISTEN]:-}${_r[EDGE_TRUSTED]:-}" ]] ||
            kasl_die "EDGE=recommended인데 EDGE_CLIENT_IP_HEADER·EDGE_LISTEN·EDGE_TRUSTED가 있습니다(CDN·웹 방화벽을 변경했으면 site.conf의 EDGE=external)"
        _r[CLIENT_IP_HEADER]=CF-Connecting-IP
    fi
    if [[ "${_r[PROXY]}" == external ]]; then
        [[ -z "${_r[EDGE_LISTEN]:-}${_r[EDGE_TRUSTED]:-}" ]] ||
            kasl_die "PROXY=external이면 EDGE_LISTEN·EDGE_TRUSTED를 두지 않습니다(리버스 프록시가 없습니다). 자체 프록시가 닿을 주소는 PROXY_LISTEN, 믿을 자체 프록시는 PROXY_TRUSTED에 기재합니다"
        _kasl_listen_ok "${_r[PROXY_LISTEN]:-}" ||
            kasl_die "PROXY=external에는 server.conf의 PROXY_LISTEN(자체 프록시가 닿을 이 서버의 주소:포트, 예: 192.0.2.5:8080)이 필요합니다: ${_r[PROXY_LISTEN]:-없음}"
        [[ -n "${_r[PROXY_TRUSTED]:-}" ]] ||
            kasl_die "PROXY=external에는 server.conf의 PROXY_TRUSTED(자체 프록시의 주소나 대역, 쉼표로 나눔. 그 밖의 출발지는 방화벽과 게이트 컨테이너가 차단합니다)가 필요합니다: 없음"
        # EDGE_TRUSTED와 같은 규칙이다(IPv4 주소·CIDR, 전체 대역과 /8보다 넓은 대역·틀린 형식은 거부): 게이트 컨테이너의 출발지 검사와
        # nftables 규칙에 그대로 들어간다
        _problem="$(kasl_edge_trusted_problem "${_r[PROXY_TRUSTED]}")" ||
            kasl_die "PROXY_TRUSTED가 올바르지 않습니다: $_problem"
    else
        [[ -z "${_r[PROXY_LISTEN]:-}${_r[PROXY_TRUSTED]:-}" ]] ||
            kasl_die "PROXY=recommended인데 PROXY_LISTEN·PROXY_TRUSTED가 있습니다(리버스 프록시를 변경했으면 site.conf의 PROXY=external)"
    fi
    if [[ "${_r[MALWARE_SCAN]}" == external ]]; then
        if [[ -n "${_r[CLAMD_HOST]:-}" ]]; then
            [[ "${_r[CLAMD_HOST]}" =~ ^[A-Za-z0-9]([A-Za-z0-9.-]{0,251}[A-Za-z0-9])?$ ]] ||
                kasl_die "CLAMD_HOST(이름 또는 IPv4 주소)의 형식이 올바르지 않습니다: ${_r[CLAMD_HOST]}"
            _r[CLAMD_PORT]="${_r[CLAMD_PORT]:-3310}"
            if [[ ! "${_r[CLAMD_PORT]}" =~ ^[1-9][0-9]{0,4}$ ]] || ((_r[CLAMD_PORT] > 65535)); then
                kasl_die "CLAMD_PORT의 형식이 올바르지 않습니다: ${_r[CLAMD_PORT]}"
            fi
        else
            [[ -z "${_r[CLAMD_PORT]:-}" ]] || kasl_die "CLAMD_PORT만 있고 CLAMD_HOST가 없습니다"
        fi
    else
        [[ -z "${_r[CLAMD_HOST]:-}${_r[CLAMD_PORT]:-}" ]] ||
            kasl_die "MALWARE_SCAN=recommended인데 CLAMD_HOST·CLAMD_PORT가 있습니다(이 서버의 clamd를 사용합니다. 자체 검사기면 site.conf의 MALWARE_SCAN=external)"
    fi
    kasl_upload_settings "$1"
    kasl_db_settings "$1"
}

# external로 바꾼 역할마다 KASL이 보증하지 않는 것을 표준 오류에 한 줄씩 알린다(kasl-infra-tools의 Role과 같은 문구).
# EDGE=direct면 앞단 보호가 없다는 것을 알린다.
#   kasl_role_notices <배열 이름>
kasl_role_notices() {
    local -n _n="$1"
    local role doc what unverified
    [[ "${_n[EDGE]:-recommended}" != direct ]] || printf '알림: %s\n' "$KASL_EDGE_DIRECT_NOTICE" >&2
    for role in "${KASL_ROLES[@]}"; do
        [[ "${_n[$role]:-recommended}" == external ]] || continue
        unverified=""
        case "$role" in
            EDGE)
                doc=edge
                what="CDN·웹 방화벽 장비의 TLS·차단 규칙·캐시, 그 장비가 방문자 IP 헤더를 덮어쓰는지(이 서버는 EDGE_TRUSTED 밖의 출발지만 차단합니다), 캐시 퍼지, 서버 밖 상태 확인"
                ;;
            PROXY)
                doc=proxy
                what="자체 프록시의 점검 모드 분기와 장애 안내, 방문자 IP 헤더 덮어쓰기, 업로드 한도, 방문자 접속 로그의 3개월 삭제"
                unverified="(확인 전: 실제 서버에서 실행해 보지 않았습니다) "
                ;;
            MALWARE_SCAN)
                doc=malware-scan
                what="업로드 검사기(자체 clamd 또는 사이트의 MalwareScanner 빈), 서버 백신과 서명 갱신, 결과 파일(malware-scan, signature-update)"
                ;;
            BACKUP)
                doc=backup
                what="자체 백업의 보관 기간(최대 60일)·암호화·삭제할 수 없는 사본, DB와 파일의 시점, 복원 뒤 다시 적용"
                ;;
            AUDIT_UPLOAD)
                doc=audit-upload
                what="감사 기록의 삭제할 수 없는 3년 보관과 그 뒤 삭제, 다시 적용 기록의 보관 날수 뒤 삭제, 파일 이름·순서·덧붙는 파일의 규칙"
                ;;
            KR_IP)
                doc=kr-ip
                what="국내 IP 목록의 형식과 주 1회 갱신, 변화 폭 검사, 결과 파일(kr-ip-ranges)"
                ;;
        esac
        printf '알림: %s=external %s— KASL이 보증하지 않는 것: %s. 대신 갖출 의무와 확인하는 법은 KASL 문서 docs/environment/roles/%s.md를 보세요\n' \
            "$role" "$unverified" "$what" "$doc" >&2
    done
}

# 사이트의 site.conf와 server.conf에서 역할·DB 값을 읽어 확인한다(kasl_role_settings). kasl-render 밖의 도구가 쓴다.
#   kasl_read_role_settings <배열 이름> <사이트>
kasl_read_role_settings() {
    local -n _out="$1"
    local _conf_dir key
    _conf_dir="$(kasl_conf_dir "$2")"
    local -A _site=() _server=()
    kasl_read_conf _site "$_conf_dir/deploy/site.conf"
    [[ -r "$_conf_dir/server.conf" ]] && kasl_read_conf _server "$_conf_dir/server.conf"
    _out[SITE]="${_site[SITE]:-$2}"
    for key in DB_MODE DB_DUMP DB_ROLE_PREFIX DB_BACKUP_KEEP_DAYS EDGE_CLIENT_IP_HEADER UPLOAD_MAX_MIB ACCESS_LOG_KEEP_DAYS "${KASL_ROLES[@]}"; do
        [[ -z "${_site[$key]+x}" ]] || _out["$key"]="${_site[$key]}"
    done
    for key in DB_HOST DB_PORT DB_SSLMODE EDGE_LISTEN EDGE_TRUSTED PROXY_LISTEN PROXY_TRUSTED CLAMD_HOST CLAMD_PORT; do
        [[ -z "${_server[$key]+x}" ]] || _out["$key"]="${_server[$key]}"
    done
    kasl_role_settings "$1"
}

# kasl_read_role_settings와 같다. DB 값만 쓰는 도구가 부른다(역할 값도 함께 확인한다)
#   kasl_read_db_settings <배열 이름> <사이트>
kasl_read_db_settings() {
    kasl_read_role_settings "$@"
}

# 외부 DB에 libpq(psql·pg_dump)로 붙는 일회용 컨테이너의 podman 옵션을 한 줄에 하나씩 낸다: 네트워크(outbound), 접속 환경, CA.
# 연결은 아웃바운드 프록시(<사이트>-outbound)의 주소(PGHOSTADDR)로 가고, TLS 확인은 원래 이름(PGHOST)으로 한다.
# 부르는 쪽이 할 일: DB 이미지(IMAGE_DB)로 띄우기, 비밀번호를 secret으로 붙이기, 아웃바운드 프록시를 먼저 띄우기(kasl_outbound_start).
#   kasl_db_external_options <사이트> <DB 값 배열 이름>
kasl_db_external_options() {
    local -n _v="$2"
    printf '%s\n' --network "$1-outbound" \
        --env "PGHOST=${_v[DB_HOST]}" --env "PGHOSTADDR=$KASL_OUTBOUND_GATE_IP" \
        --env "PGPORT=${_v[DB_PORT]}" --env "PGDATABASE=$1" \
        --env "PGSSLMODE=${_v[DB_SSLMODE]}" --env PGCONNECT_TIMEOUT=10
    if [[ "${_v[DB_CA]}" == 1 ]]; then
        printf '%s\n' --env "PGSSLROOTCERT=$KASL_DB_CA_PATH" \
            --secret "$1.db.ca-cert,type=mount,target=$KASL_DB_CA_PATH,mode=0444"
    fi
}

# --- 배포 방식 -----------------------------------------------------------
#
# site.conf의 DEPLOY_STRATEGY: single(점검 모드에서 앱을 교체, 기본) | blue-green(무중단 배포: 앱 유닛 둘을 번갈아 사용).
# blue-green의 상태는 둘뿐이다(<설정 폴더>/state/):
# - slot/active-green: 있으면 방문자의 요청을 green이, 없으면 blue가 받는다. Caddy가 요청마다 이 파일 하나만 확인하므로 이름 변경 한 번이
#   전환이고 Caddy를 다시 읽게 하지 않는다. 파일 둘을 각각 확인하면 이름을 변경하는 사이의 요청이 어느 쪽에도 해당하지 않을 수 있다.
# - slot-images.env: 색마다의 이미지(IMAGE_BLUE, IMAGE_GREEN). 이 파일이 있으면 앱 유닛이 색 둘로 나뉜 상태다.
# site.conf를 변경한 뒤 첫 배포를 하기 전에는 site.conf의 방식과 유닛의 상태가 다르다. 그동안 모든 도구는 유닛의 상태(kasl_app_layout)를 따른다:
# 운영 중인 앱의 유닛 파일을 삭제하지 않는다.

# shellcheck disable=SC2034  # 서버 도구가 읽는다
KASL_SLOT_COLORS=(blue green)
# Caddy 컨테이너 안에서만 듣는 확인용 포트. 어느 색이 응답했는지 X-Kasl-Slot 헤더로 알린다(방문자의 요청은 이 포트에 닿지 않는다)
# shellcheck disable=SC2034  # 서버 도구가 읽는다
KASL_SLOT_PROBE_PORT=8099

# site.conf의 배포 방식. site.conf가 아직 없으면 single이다
kasl_deploy_strategy() {
    local _file
    local -A _strategy=()
    _file="$(kasl_conf_dir "$1")/deploy/site.conf"
    if [[ -r "$_file" ]]; then
        kasl_read_conf _strategy "$_file"
    fi
    printf '%s\n' "${_strategy[DEPLOY_STRATEGY]:-single}"
}

# 앱 유닛의 현재 상태: blue-green(색 유닛 둘) | single(<사이트>-app 하나)
kasl_app_layout() {
    if [[ -e "$(kasl_conf_dir "$1")/state/slot-images.env" ]]; then
        printf 'blue-green\n'
    else
        printf 'single\n'
    fi
}

# 방문자의 요청을 받는 색. Caddyfile의 @slot_green과 같은 규칙이다
kasl_slot_active() {
    if [[ -e "$(kasl_conf_dir "$1")/state/slot/active-green" ]]; then
        printf 'green\n'
    else
        printf 'blue\n'
    fi
}

kasl_slot_other() {
    if [[ "$1" == blue ]]; then
        printf 'green\n'
    else
        printf 'blue\n'
    fi
}

# 방문자의 요청을 받는 색을 변경한다. 이름 변경 한 번이라 중간 상태가 없다
#   kasl_slot_switch <사이트> <색>
kasl_slot_switch() {
    local _slot _from
    _slot="$(kasl_conf_dir "$1")/state/slot"
    _from="$(kasl_slot_other "$2")"
    [[ "$(kasl_slot_active "$1")" != "$2" ]] || return 0
    [[ -e "$_slot/active-$_from" ]] || : >"$_slot/active-$_from" || return 1
    mv -f -T -- "$_slot/active-$_from" "$_slot/active-$2"
}

# 그 색의 이미지. 기록이 없으면 아무것도 출력하지 않는다
#   kasl_slot_image <사이트> <색>
kasl_slot_image() {
    local _file
    local -A _slots=()
    _file="$(kasl_conf_dir "$1")/state/slot-images.env"
    [[ -r "$_file" ]] || return 0
    kasl_read_conf _slots "$_file"
    printf '%s' "${_slots[IMAGE_${2^^}]:-}"
}

# 색 하나의 이미지를 기록한다. 다른 색의 값은 그대로 둔다. 파일이 없으면 만든다(색 유닛 둘로 나뉜 상태가 된다)
#   kasl_slot_image_set <사이트> <색> <이미지>
kasl_slot_image_set() {
    local _file _other
    _file="$(kasl_conf_dir "$1")/state/slot-images.env"
    _other="$(kasl_slot_other "$2")"
    {
        printf 'IMAGE_%s=%s\n' "${2^^}" "$3"
        printf 'IMAGE_%s=%s\n' "${_other^^}" "$(kasl_slot_image "$1" "$_other")"
    } >"$_file.tmp" && mv -f -T -- "$_file.tmp" "$_file"
}

# 이 사이트의 앱 유닛(컨테이너) 이름을 모두 한 줄에 하나씩 출력한다. 앱을 모두 중지하거나 모두 중지되었는지 확인할 때 사용한다
kasl_app_units() {
    if [[ "$(kasl_app_layout "$1")" == blue-green ]]; then
        printf '%s\n' "$1-app-blue" "$1-app-green"
    else
        printf '%s\n' "$1-app"
    fi
}

# 방문자의 요청을 받는 앱 유닛(컨테이너)의 이름
kasl_app_active_unit() {
    if [[ "$(kasl_app_layout "$1")" == blue-green ]]; then
        printf '%s\n' "$1-app-$(kasl_slot_active "$1")"
    else
        printf '%s\n' "$1-app"
    fi
}

# 배포 방식의 값과 조합을 확인한다. 배열에는 kasl_role_settings가 채운 값과 서버 규모의 값(DEPLOY_BLUE_GREEN)이 있어야 한다.
# 운영자 PC의 ops check site-conf(kasl-infra-tools의 SiteConf)와 같은 규칙과 문구다. 규모는 서버의 값이라 여기와 ops deploy가 확인한다.
#   kasl_deploy_settings <배열 이름> <앱 유닛의 현재 상태(kasl_app_layout)>
kasl_deploy_settings() {
    local -n _d="$1"
    case "${_d[DEPLOY_STRATEGY]:-}" in
        single)
            [[ "$2" == single || "${_d[PROXY]}" == recommended ]] ||
                kasl_die "무중단 배포의 앱이 운영 중입니다. 먼저 PROXY=recommended인 상태에서 DEPLOY_STRATEGY=single로 배포한 뒤 PROXY=external로 변경하세요"
            ;;
        blue-green)
            [[ "${_d[PROXY]}" == recommended ]] ||
                kasl_die "DEPLOY_STRATEGY=blue-green은 PROXY=recommended일 때만 사용할 수 있습니다(권장 인프라의 리버스 프록시가 두 앱 사이를 전환합니다)"
            [[ "${_d[DEPLOY_BLUE_GREEN]:-0}" == 1 ]] ||
                kasl_die "DEPLOY_STRATEGY=blue-green은 메모리 8GB 이상(규모 large)의 서버에서만 사용할 수 있습니다. 앱 둘을 함께 실행할 메모리가 필요합니다"
            ;;
        *) kasl_die "DEPLOY_STRATEGY는 single 또는 blue-green이어야 합니다: ${_d[DEPLOY_STRATEGY]:-없음}" ;;
    esac
}

# --- 바깥 연결 제한 -----------------------------------------------------
#
# 컨테이너는 인터넷 없는 outbound 네트워크에 붙고, 바깥으로는 아웃바운드 프록시(<사이트>-outbound, HAProxy)만 나간다.
# 443은 TLS의 이름(SNI)이 허용 목록에 있을 때만, 그 밖의 고정 포트는 포트마다 정해진 목적지 하나로만 이어 준다.
# - 443: 허용한 이름만 AddHost로 아웃바운드 프록시의 주소를 가리키게 한다.
# - 고정 포트: 연결할 주소만 아웃바운드 프록시로 바꾸고 TLS 확인은 원래 이름으로 한다
#   (앱 kasl.outbound.connect-to, libpq PGHOSTADDR, curl --connect-to).
# 아웃바운드 프록시를 거치지 않는 연결은 호스트 nftables의 output 규칙이 한 번 더 막는다(server-setup).

# 아웃바운드 프록시의 outbound 네트워크 주소(outbound.network의 10.90.6.0/24)
# shellcheck disable=SC2034  # 서버 도구가 읽는다
KASL_OUTBOUND_GATE_IP=10.90.6.10
# 서비스 사용자(kasl)가 호스트 방화벽에서 늘 나갈 수 있는 포트(443 밖). SMTP 25·465·587, PostgreSQL 5432, clamd 3310
# shellcheck disable=SC2034  # 서버 도구가 읽는다
KASL_EGRESS_STANDARD_PORTS="25 465 587 5432 3310"
# Cloudflare 터널(cloudflared)이 닿는 주소(포트 7844, TCP·UDP). 터널은 아웃바운드 프록시를 지나지 않고 호스트 방화벽이 이 주소만 허용한다.
# 출처: Cloudflare 문서 "Tunnel with firewall"의 region1·region2.v2.argotunnel.com
#   https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/configure-tunnels/tunnel-with-firewall/
#   (2026-12-09 확인, 문서 수정일 2026-10-12)
# 주소가 바뀌면 KASL을 업데이트하지 않고 운영자 PC의 서버 파일에 TUNNEL_ADDR를 적어 바꾼다(server-setup --tunnel-addr, /etc/kasl/setup.conf)
KASL_TUNNEL_ADDR_DEFAULT="198.41.192.167,198.41.192.67,198.41.192.57,198.41.192.107,198.41.192.27,198.41.192.7,198.41.192.227,198.41.192.47,198.41.192.37,198.41.192.77,198.41.200.13,198.41.200.193,198.41.200.33,198.41.200.233,198.41.200.53,198.41.200.63,198.41.200.113,198.41.200.73,198.41.200.43,198.41.200.23,2606:4700:a0::1-2606:4700:a0::10,2606:4700:a8::1-2606:4700:a8::10"
# server-setup이 쓰는 이 서버의 기록(root만 쓴다. 비밀이 아니라 server-check·kasl-render·kasl-deploy info가 읽게 0644)
# shellcheck disable=SC2034  # 서버 도구가 읽는다
KASL_SETUP_CONF="${KASL_SETUP_CONF:-/etc/kasl/setup.conf}"
# site.conf의 OUTBOUND_EXTRA(사이트 기능이 더 쓰는 443 목적지 이름)의 최대 개수
KASL_OUTBOUND_EXTRA_MAX=32

# 이름의 형식: 소문자 도메인(와일드카드·IP·포트 없음)
_kasl_outbound_name_ok() {
    ((${#1} <= 253)) && [[ "$1" =~ ^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$ ]]
}

# 배열의 설정(site.conf·server.conf·kasl_role_settings가 채운 값)으로 바깥 연결의 허용 목록을 계산한다. 틀리면 멈춘다.
# 채우는 것: OUTBOUND_NAMES(443으로 나가는 이름, 공백으로 나눔), OUTBOUND_DESTS(고정 포트 목적지 "포트=호스트", 공백으로 나눔, 포트 순).
#   kasl_outbound_settings <배열 이름>
kasl_outbound_settings() {
    local -n _o="$1"
    local -A _ports=()
    local -a _names=()
    local name port entry r2 r2_host=""
    _kasl_outbound_add_name() {
        kasl_in_list "$1" "${_names[@]}" || _names+=("$1")
    }
    # 고정 포트 목적지: 포트 하나에 목적지 하나다(아웃바운드 프록시가 같은 포트 번호로 받아 그 목적지로만 잇는다)
    _kasl_outbound_add_dest() {
        local what="$1" dest_host="$2" dest_port="$3"
        [[ "$dest_host" =~ ^[A-Za-z0-9]([A-Za-z0-9.-]{0,251}[A-Za-z0-9])?$ ]] || kasl_die "$what의 호스트 형식이 올바르지 않습니다: $dest_host"
        if [[ ! "$dest_port" =~ ^[1-9][0-9]{0,4}$ ]] || ((dest_port > 65535)); then
            kasl_die "$what의 포트 형식이 올바르지 않습니다: $dest_port"
        fi
        ((dest_port != 443)) || kasl_die "$what의 포트가 443입니다: 443은 이름(SNI)으로 가르는 아웃바운드 프록시의 포트라 고정 목적지로 사용할 수 없습니다"
        dest_host="${dest_host,,}"
        if [[ -n "${_ports[$dest_port]:-}" && "${_ports[$dest_port]}" != "$dest_host" ]]; then
            kasl_die "포트 $dest_port에 목적지가 둘입니다(${_ports[$dest_port]}, $dest_host): 아웃바운드 프록시는 포트마다 목적지 하나로만 연결합니다. 한쪽의 포트를 변경하세요"
        fi
        _ports[$dest_port]="$dest_host"
    }
    if [[ " ${_o[MODULES]:-} " == *" ai "* ]]; then
        case "${_o[AI_PROVIDER]:-}" in
            anthropic) _kasl_outbound_add_name api.anthropic.com ;;
            openai) _kasl_outbound_add_name api.openai.com ;;
        esac
    fi
    # 캐시 퍼지(권장 구성은 Cloudflare API)
    [[ "${_o[EDGE]:-recommended}" != recommended ]] || _kasl_outbound_add_name api.cloudflare.com
    # 인증서 발급(EDGE=direct. 비상 설정 kasl-render --emergency도): Caddy의 기본 발급처 둘
    if [[ "${_o[EDGE]:-recommended}" == direct || "${_o[EMERGENCY]:-off}" == on ]]; then
        _kasl_outbound_add_name acme-v02.api.letsencrypt.org
        _kasl_outbound_add_name acme.zerossl.com
    fi
    # 백업·감사 반출의 R2
    if [[ "${_o[BACKUP]:-recommended}" == recommended || "${_o[AUDIT_UPLOAD]:-recommended}" == recommended ]]; then
        r2="${_o[R2_ENDPOINT]:-}"
        [[ "$r2" =~ ^https://([A-Za-z0-9_-]+(\.[A-Za-z0-9_-]+)+)$ ]] && r2_host="${BASH_REMATCH[1],,}"
        [[ -n "$r2_host" && ${#r2_host} -le 253 ]] ||
            kasl_die "server.conf의 R2_ENDPOINT는 https://<계정 id>.r2.cloudflarestorage.com 형식이어야 합니다(포트·경로 없이): ${r2:-없음}"
        _kasl_outbound_add_name "$r2_host"
    fi
    for name in ${_o[OUTBOUND_EXTRA]:-}; do
        _kasl_outbound_name_ok "$name" ||
            kasl_die "site.conf의 OUTBOUND_EXTRA에는 443으로 나갈 이름(소문자 도메인)만 공백으로 나눠 기재하세요(와일드카드·IP·포트·*는 받지 않습니다): $(printf '%s' "$name" | tr -d '\000-\037\177')"
        _kasl_outbound_add_name "$name"
    done
    local -a _extra=()
    read -r -a _extra <<<"${_o[OUTBOUND_EXTRA]:-}"
    ((${#_extra[@]} <= KASL_OUTBOUND_EXTRA_MAX)) || kasl_die "OUTBOUND_EXTRA는 $KASL_OUTBOUND_EXTRA_MAX개까지 기재할 수 있습니다"
    # 고정 포트: 알림·앱 메일(SMTP), 외부 DB, 자체 clamd
    [[ -z "${_o[ALERT_SMTP_HOST]:-}" ]] || _kasl_outbound_add_dest "ALERT_SMTP_HOST" "${_o[ALERT_SMTP_HOST]}" "${_o[ALERT_SMTP_PORT]:-587}"
    [[ "${_o[DB_MODE]:-container}" != external ]] || _kasl_outbound_add_dest "DB_HOST" "${_o[DB_HOST]}" "${_o[DB_PORT]}"
    [[ -z "${_o[CLAMD_HOST]:-}" ]] || _kasl_outbound_add_dest "CLAMD_HOST" "${_o[CLAMD_HOST]}" "${_o[CLAMD_PORT]}"
    _o[OUTBOUND_NAMES]="${_names[*]}"
    _o[OUTBOUND_DESTS]=""
    for port in $(printf '%s\n' "${!_ports[@]}" | sort -n); do
        entry="$port=${_ports[$port]}"
        _o[OUTBOUND_DESTS]+="${_o[OUTBOUND_DESTS]:+ }$entry"
    done
    unset -f _kasl_outbound_add_name _kasl_outbound_add_dest
}

# 고정 포트 목적지(kasl_outbound_settings의 OUTBOUND_DESTS)를 "원래 호스트:포트:아웃바운드 프록시 주소:포트"의 쉼표 목록으로 낸다
# (앱의 kasl.outbound.connect-to, curl --connect-to와 같은 뜻).
#   kasl_outbound_connect_to <OUTBOUND_DESTS 값>
kasl_outbound_connect_to() {
    local entry list=""
    for entry in $1; do
        list+="${list:+,}${entry#*=}:${entry%%=*}:$KASL_OUTBOUND_GATE_IP:${entry%%=*}"
    done
    printf '%s\n' "$list"
}

# 아웃바운드 프록시를 띄운다(이미 떠 있으면 그대로). 일회용 컨테이너를 outbound 네트워크에 붙이기 전에 부른다.
#   kasl_outbound_start <사이트>
kasl_outbound_start() {
    export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
    systemctl --user start "$1-outbound.service" ||
        kasl_die "아웃바운드 프록시($1-outbound)가 시작되지 않았습니다. kasl-svc logs $1 $1-outbound.service 로 확인하세요"
}

# server-setup이 쓴 바깥 연결 값(/etc/kasl/setup.conf의 EGRESS_EXTRA_PORTS·TUNNEL_ADDR)과 KASL 기본값을 합쳐 배열에 넣는다. 파일이 없으면 기본값이다.
# 채우는 것: TUNNEL_ADDR, TUNNEL_ADDR_SOURCE(default|operator), EGRESS_EXTRA_PORTS(공백으로 나눔).
#   kasl_read_egress_conf <배열 이름> [파일]
kasl_read_egress_conf() {
    local -n _e="$1"
    local file="${2:-$KASL_SETUP_CONF}"
    local -A _saved=()
    [[ ! -r "$file" ]] || kasl_read_conf _saved "$file"
    if [[ -n "${_saved[TUNNEL_ADDR]:-}" ]]; then
        _e[TUNNEL_ADDR]="${_saved[TUNNEL_ADDR]}"
        _e[TUNNEL_ADDR_SOURCE]=operator
    else
        _e[TUNNEL_ADDR]="$KASL_TUNNEL_ADDR_DEFAULT"
        _e[TUNNEL_ADDR_SOURCE]=default
    fi
    _e[EGRESS_EXTRA_PORTS]="${_saved[EGRESS_EXTRA_PORTS]:-}"
}

# 터널 주소 목록(쉼표로 나눔)의 형식: IPv4·IPv6 주소, 대역(CIDR), 범위(주소-주소). 맞으면 0, 틀리면 까닭을 내고 1
#   kasl_tunnel_addr_problem <값>
kasl_tunnel_addr_problem() {
    local entry
    local -a _entries=()
    if [[ -z "$1" || ${#1} -gt 2000 || ! "$1" =~ ^[0-9A-Fa-f.:/,-]+$ ]]; then
        printf '%s\n' "IPv4·IPv6 주소, 대역(CIDR)이나 범위(주소-주소)를 쉼표로 나눠 기재하세요(공백 없이)"
        return 1
    fi
    IFS=, read -r -a _entries <<<"$1"
    ((${#_entries[@]} <= 64)) || { printf '%s\n' "64개까지 기재할 수 있습니다" && return 1; }
    for entry in "${_entries[@]}"; do
        if [[ "$entry" =~ ^([0-9]{1,3}\.){3}[0-9]{1,3}(/([0-9]|[12][0-9]|3[0-2]))?$ ]]; then
            [[ ! "$entry" =~ ^0\.|/([0-9]|1[0-5])$ ]] || { printf '%s\n' "/16보다 넓은 대역이나 0.0.0.0은 받지 않습니다: $entry" && return 1; }
        elif [[ "$entry" =~ ^[0-9A-Fa-f:]*:[0-9A-Fa-f:]*(/([0-9]{1,3}))?$ ]]; then
            [[ -z "${BASH_REMATCH[2]}" ]] || ((10#${BASH_REMATCH[2]} >= 32 && 10#${BASH_REMATCH[2]} <= 128)) ||
                { printf '%s\n' "/32보다 넓은 IPv6 대역은 받지 않습니다: $entry" && return 1; }
        elif [[ "$entry" =~ ^([0-9.]+|[0-9A-Fa-f:]+)-([0-9.]+|[0-9A-Fa-f:]+)$ ]]; then
            :
        else
            printf '%s\n' "주소 형식이 아닙니다: $entry"
            return 1
        fi
    done
    return 0
}

# --- 비밀번호 없는 sudo ---------------------------------------------
# 비밀번호 없는 sudo는 운영자(kasl-operator 그룹)가 kasl 사용자로 부르는 도구 규칙(host/etc/sudoers-kasl) 하나뿐이어야 한다. 클라우드가 넣는 규칙
# (cloud-init의 ubuntu, SSM 에이전트의 ssm-user)이 남으면, 그 계정으로 들어온 쪽이 비밀번호 없이 root가 된다.

# SSM 에이전트의 sudoers 파일(/etc/sudoers.d/ssm-agent-users)을 껐을 때의 내용. AWS 문서가 안내하는 그대로다
# https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-getting-started-ssm-user-permissions.html
# shellcheck disable=SC2034  # server-setup과 server-check가 읽는다
KASL_SSM_SUDOERS_OFF='#User rules for ssm-user'

# 운영자가 비밀번호 없이 kasl로 부르는 도구(/opt/kasl/tools/<이름>). sudoers-kasl의 NOPASSWD 줄과 같아야 한다(check deploy가 비교한다).
# kasl-shell, kasl-db, restore는 넣지 않는다: kasl의 셸과 DB 접속과 복구는 sudo 비밀번호를 묻는다
KASL_OPERATOR_NOPASSWD_TOOLS=(kasl-cmd maint kasl-deploy kasl-secret kasl-install-site kasl-render kasl-status kasl-db-check kasl-sbom
    kasl-log-preserve kasl-svc)

# sudo -l 이 운영자에게 보여 주는 줄이 예상한 것인가: kasl 사용자로, 위 목록의 도구만
kasl_operator_nopasswd_expected() {
    local list item
    local -a items
    [[ "$1" =~ ^[[:space:]]*\(kasl\)\ NOPASSWD:\ (.*[^[:space:],])[[:space:],]*$ ]] || return 1
    list="${BASH_REMATCH[1]}"
    IFS=',' read -ra items <<<"$list"
    for item in "${items[@]}"; do
        item="${item# }"
        [[ "$item" =~ ^/opt/kasl/tools/([a-z-]+)$ ]] || return 1
        kasl_in_list "${BASH_REMATCH[1]}" "${KASL_OPERATOR_NOPASSWD_TOOLS[@]}" || return 1
    done
}

# OTP를 아직 등록하지 않은 운영자에게만 보이는 줄: 본인의 OTP를 등록하는 명령
KASL_OTP_ENROLL_COMMAND=/opt/kasl/server/server-otp-enroll
kasl_otp_nopasswd_expected() {
    [[ "$1" =~ ^[[:space:]]*\(root\)\ NOPASSWD:\ "$KASL_OTP_ENROLL_COMMAND"\ \"\"[[:space:]]*$ ]]
}

# 예상한 규칙 밖의 NOPASSWD를 한 줄에 하나씩 찍는다(없으면 아무것도 찍지 않는다). root로 부른다.
# 사용: kasl_nopasswd_findings <이 번들의 sudoers-kasl> [sudoers 파일] [sudoers.d 폴더]
# ① sudoers 파일: 주석이 아닌 줄에 NOPASSWD가 있으면 모두. /etc/sudoers.d/kasl은 번들의 것과 내용이 같을 때만 뺀다.
# ② 계정마다 sudo -l -U: 다른 폴더를 끌어오는 규칙이나 그룹 규칙도 여기서 드러난다. root는 보지 않는다.
# 찍는 값에는 서버의 파일 이름과 내용이 들어가므로, 부르는 쪽이 제어 문자를 걸러 보여 준다.
kasl_nopasswd_findings() {
    local expected="$1" main="${2:-/etc/sudoers}" dir="${3:-/etc/sudoers.d}" file line user
    local -a operators=() pending=()
    mapfile -t operators < <(kasl_group_members "$KASL_OPERATOR_GROUP")
    mapfile -t pending < <(kasl_group_members "$KASL_OTP_PENDING_GROUP")
    for file in "$main" "$dir"/*; do
        [[ -f "$file" ]] || continue
        if [[ "$file" == "$dir/kasl" ]] && cmp -s "$file" "$expected"; then
            continue
        fi
        # '#' 뒤가 숫자면 주석이 아니라 uid로 적은 규칙이다
        while IFS= read -r line; do
            printf '%s: %s\n' "$file" "$line"
        done < <(grep -E 'NOPASSWD' "$file" 2>/dev/null | grep -vE '^[[:space:]]*#([^0-9]|$)' || true)
    done
    while IFS=: read -r user _; do
        [[ -n "$user" && "$user" != root ]] || continue
        while IFS= read -r line; do
            if kasl_in_list "$user" "${operators[@]}" && kasl_operator_nopasswd_expected "$line"; then
                continue
            fi
            if kasl_in_list "$user" "${pending[@]}" && kasl_otp_nopasswd_expected "$line"; then
                continue
            fi
            printf 'sudo -l -U %s: %s\n' "$user" "$line"
        done < <(LC_ALL=C sudo -l -U "$user" 2>/dev/null | grep -E 'NOPASSWD' || true)
    done < <(getent passwd)
}

# --- 운영자 계정 ---------------------------------------------------------------
# 운영자마다 OS 계정이 하나다(server-operators가 추가·변경·제외한다). 명부 파일을 따로 두지 않는다. 원본은 넷이다:
# - 계정과 권한: /etc/passwd와 두 그룹. SSH 공개 키: KASL_OPERATOR_KEYS/<계정>(root 소유). VPN: wg0.conf의 [Peer](바로 아래 줄에 "# operator: <계정> [라벨]")
# - 사람 이름, 사유, 이력: KASL_OPERATOR_STATE/history.jsonl(권한 부여·변경·말소 기록의 원본. 한 줄에 하나, JSON)
# user-data.sh는 이 파일을 읽을 수 없어 같은 이름과 형식을 스스로 적는다(check deploy가 둘을 이어 돌려 본다)

# 운영자 모두: WireGuard 안의 SSH와 비밀번호 없는 도구
KASL_OPERATOR_GROUP=kasl-operator
# root 작업까지 하는 운영자(sudo 비밀번호). 늘 KASL_OPERATOR_GROUP에도 든다
KASL_ADMIN_GROUP=kasl-admin
KASL_OPERATOR_KEYS=/etc/ssh/kasl-keys
KASL_OPERATOR_STATE=/var/lib/kasl-operators
KASL_OPERATOR_HISTORY="$KASL_OPERATOR_STATE/history.jsonl"
KASL_WG_CONF=/etc/wireguard/wg0.conf
# 접속 방식은 운영자마다 하나다: 보안 키(기본), 또는 일반 SSH 키와 OTP. OTP 방식의 운영자는 KASL_OTP_GROUP에 들고, OTP를 등록할 때까지
# KASL_OTP_PENDING_GROUP에도 든다(sshd가 등록 화면만 실행한다). sshd-kasl.conf.in과 user-data.sh가 같은 이름을 쓴다
KASL_OTP_GROUP=kasl-otp
KASL_OTP_PENDING_GROUP=kasl-otp-pending
# OTP의 비밀 값. 계정마다 파일 하나(root 소유, 0600 이하). pam-kasl-sshd-otp가 같은 폴더를 읽는다
KASL_OTP_DIR="$KASL_OPERATOR_STATE/otp"
# 등록 번호의 유효 시간
KASL_OTP_REGISTRATION_HOURS=72
KASL_OTP_PAM_FILES=(/etc/pam.d/kasl-sshd-otp /usr/lib/pam.d/kasl-sshd-otp)
# shellcheck disable=SC2034  # server-setup·server-operators·server-otp-enroll가 읽는다
KASL_SSHD_CONF=/etc/ssh/sshd_config.d/10-kasl.conf
# 구성원을 두지 않는 그룹의 이름(만들지 않는다). sshd의 기본 AllowGroups다: WireGuard 밖에서는 아무도 받지 않는다
KASL_NO_LOGIN_GROUP=kasl-no-login
# Lightsail의 브라우저 SSH(비상 접속): 이 CA가 서명한 이 종류의 인증서로 클라우드의 기본 계정 ubuntu에 접속한다
KASL_LIGHTSAIL_CA=/etc/ssh/lightsail_instance_ca.pub
KASL_LIGHTSAIL_CERT_ALGORITHMS=ecdsa-sha2-nistp256-cert-v01@openssh.com
# 비상 접속에서 셸 대신 실행하는 명령. 브라우저 SSH는 화면용 연결과 함께 터미널이 없는 SFTP 연결을 만든다. 거기서도 su를 실행하면
# 비밀번호를 받지 못한 채 기다리다가 창을 닫을 때마다 인증 실패로 기록된다. 터미널이 없으면 바로 끝낸다
KASL_EMERGENCY_COMMAND='if [ -t 0 ]; then exec /usr/bin/su - rescue; fi; exit 1'
# 운영자의 uid. 다른 계정(kasl, rescue, ssm-user)은 이 아래에서 받는다(login.defs의 UID_MAX): 제외한 운영자의 uid를 다른 계정이 받지 않는다
KASL_OPERATOR_UID_MIN=20000
# shellcheck disable=SC2034  # server-operators와 server-check가 읽는다
KASL_OPERATOR_UID_MAX=29999
# 제외한 운영자의 기록을 서버에 두는 날수(고시 「개인정보의 안전성 확보조치 기준」 제5조 제3항의 3년. 윤일이 든 3년은 1096일이다)
# shellcheck disable=SC2034  # kasl-access-record-export가 읽는다
KASL_OPERATOR_HISTORY_DAYS=1096

# 그룹의 구성원을 한 줄에 하나씩
kasl_group_members() {
    getent group "$1" | cut -d: -f4 | tr ',' '\n' | sed '/^$/d' || true
}

kasl_in_group() {
    grep -qxF -- "$1" < <(kasl_group_members "$2")
}

# wg0.conf의 피어를 "계정|라벨|공개 키|AllowedIPs" 한 줄씩 낸다. 표시 줄이 없는 피어의 계정은 -다. 개인 키는 내지 않는다
#   kasl_operator_peers [파일]
kasl_operator_peers() {
    awk '
        function flush() { if (peer) printf "%s|%s|%s|%s\n", (account == "" ? "-" : account), label, key, ips; peer = 0 }
        /^[ \t]*\[/ { flush(); peer = ($0 ~ /^[ \t]*\[Peer\]/); account = label = key = ips = ""; next }
        !peer { next }
        /^# operator: / { account = $3; label = $4; next }
        /^[ \t]*PublicKey[ \t]*=/ { sub(/^[^=]*=[ \t]*/, ""); sub(/[ \t]*$/, ""); key = $0; next }
        /^[ \t]*AllowedIPs[ \t]*=/ { sub(/^[^=]*=[ \t]*/, ""); gsub(/[ \t]/, ""); ips = (ips == "" ? $0 : ips "," $0); next }
        END { flush() }
    ' "${1:-$KASL_WG_CONF}"
}

# 그 계정의 접속 방식: otp | security-key. sshd가 그룹으로 나누므로 그룹이 원본이다
kasl_operator_login() {
    if kasl_in_group "$1" "$KASL_OTP_GROUP"; then printf 'otp'; else printf 'security-key'; fi
}

# 접속 방식에 맞는 SSH 키의 종류
#   kasl_login_key_type <otp | security-key>
kasl_login_key_type() {
    if [[ "$1" == otp ]]; then printf 'ssh-ed25519'; else printf 'sk-ssh-ed25519@openssh.com'; fi
}

# OTP 파일을 PAM 모듈이 받는가: root 소유의 비지 않은 일반 파일이고 다른 사용자가 읽을 수 없다
kasl_otp_file_ok() {
    [[ -f "$KASL_OTP_DIR/$1" && ! -L "$KASL_OTP_DIR/$1" && -s "$KASL_OTP_DIR/$1" ]] &&
        [[ "$(stat -c '%U %a' "$KASL_OTP_DIR/$1")" =~ ^root\ [46]00$ ]]
}

# 등록 번호를 마지막으로 발급한 시각(UTC). 없으면 비운다
kasl_otp_issued_at() {
    kasl_operator_history | jq -rs --arg account "$1" \
        '[.[] | select(.account == $account and .login == "otp" and (.action | IN("add", "otp-reset", "login-change"))) | .at] | last // ""'
}

# OTP 방식인 계정의 상태: enrolled(등록함) | pending(등록 전) | expired(등록 전이고 등록 번호의 유효 시간이 지남) | missing(파일이 없거나 쓸 수 없음)
kasl_otp_state() {
    if ! kasl_in_group "$1" "$KASL_OTP_PENDING_GROUP"; then
        if kasl_otp_file_ok "$1"; then printf 'enrolled'; else printf 'missing'; fi
    elif [[ "$(kasl_otp_issued_at "$1")" > "$(date -u -d "$KASL_OTP_REGISTRATION_HOURS hours ago" +%Y-%m-%dT%H:%M:%SZ)" ]]; then
        printf 'pending'
    else
        printf 'expired'
    fi
}

# 그 계정으로 WireGuard와 SSH를 거쳐 들어올 수 있는가: 두 그룹, 접속 방식에 맞는 키, 표시된 피어, OTP 방식이면 등록한 OTP
kasl_admin_can_enter() {
    local login
    login="$(kasl_operator_login "$1")"
    kasl_in_group "$1" "$KASL_OPERATOR_GROUP" && kasl_in_group "$1" "$KASL_ADMIN_GROUP" &&
        grep -qs "^$(kasl_login_key_type "$login") " "$KASL_OPERATOR_KEYS/$1" && grep -q "^$1|" < <(kasl_operator_peers 2>/dev/null) &&
        [[ "$login" != otp || "$(kasl_otp_state "$1")" == enrolled ]]
}

kasl_lightsail_ca_ok() {
    ssh-keygen -l -f "$KASL_LIGHTSAIL_CA" >/dev/null 2>&1
}

# sshd 설정(sshd-kasl.conf.in)의 자리를 채워 낸다. Lightsail이고 CA 파일을 읽을 수 있을 때만 비상 접속을 넣는다.
#   kasl_sshd_config <sshd-kasl.conf.in> <lightsail | ec2> <서버의 WireGuard 주소>
kasl_sshd_config() {
    local content listen emergency subnet="${3%.*}.0/24"
    emergency="# 비상 접속: SSH로는 받지 않는다"
    listen="ListenAddress $3"
    if [[ "$2" == lightsail ]]; then
        listen="# 모든 주소에서 듣는다(Lightsail 비상 접속)"
        if kasl_lightsail_ca_ok; then
            # 인증서의 종류는 아래 블록에서만 받는다. 전역 목록에 없어도 브라우저 SSH로 접속되는 것을 실제 Lightsail에서 확인했다
            # ubuntu에게 셸을 주지 않는다: 셸이 있으면 전달을 차단해도 서버 안의 주소와 컨테이너에 닿는다
            emergency="# 비상 접속(Lightsail 브라우저 SSH): WireGuard 밖에서 클라우드의 기본 계정은 인증서로만 접속할 수 있습니다.
# 셸을 주지 않고 비상 계정으로 전환하는 명령만 실행한다(rescue의 비밀번호가 필요하다). 인증서가 허용하는 전달 기능은 모두 차단한다
# SHLVL은 위의 등록 화면과 같은 이유다: ubuntu의 .bashrc를 읽지 않는다
# 이 CA는 여러 서버가 함께 쓸 수 있고 인증서에 출발지 제한이 없다: 다른 서버용 인증서로 접속해도 rescue의 비밀번호에서 멈춰야 한다
Match User ubuntu Address *,!$subnet
    AllowGroups ubuntu
    AuthorizedKeysFile none
    PubkeyAcceptedAlgorithms $KASL_LIGHTSAIL_CERT_ALGORITHMS
    TrustedUserCAKeys $KASL_LIGHTSAIL_CA
    AuthenticationMethods publickey
    KbdInteractiveAuthentication no
    AllowTcpForwarding no
    AllowStreamLocalForwarding no
    AllowAgentForwarding no
    X11Forwarding no
    PermitTunnel no
    PermitUserRC no
    PermitTTY yes
    SetEnv SHLVL=1
    ForceCommand $KASL_EMERGENCY_COMMAND"
        fi
    fi
    content="$(<"$1")"
    content="${content//@LISTEN_ADDRESS@/$listen}"
    content="${content//@WG_SUBNET@/$subnet}"
    printf '%s\n' "${content//@EMERGENCY_BLOCK@/$emergency}"
}

# sshd의 유효 설정에서 기대한 줄이 빠진 것을 "설정 값" 한 줄씩 낸다. 모두 있으면 0.
#   kasl_sshd_missing <계정> <접속해 오는 주소> <기대하는 줄 …>
kasl_sshd_missing() {
    local account="$1" address="$2" effective line result=0
    shift 2
    if ! effective="$(sshd -T -C "user=$account,host=x,addr=$address")"; then
        printf 'sshd -T\n'
        return 1
    fi
    for line in "$@"; do
        if ! grep -qxF -- "$line" <<<"$effective"; then
            printf '%s\n' "$line"
            result=1
        fi
    done
    return "$result"
}

# 클라이언트가 보낸 환경 변수로 sshd가 실행하는 명령(ForceCommand)을 바꿀 수 있는 AcceptEnv를 "acceptenv 패턴" 한 줄씩 낸다. 없으면 0.
# bash는 BASH_ENV의 파일을 명령보다 먼저 실행하고, SHLVL이 없으면 홈의 .bashrc를 읽는다. LD_로 시작하는 변수는 다른 코드를 함께 실행한다
#   kasl_sshd_unsafe_env <계정> <접속해 오는 주소>
kasl_sshd_unsafe_env() {
    local effective pattern name result=0
    effective="$(sshd -T -C "user=$1,host=x,addr=$2")" || return 1
    while IFS= read -r pattern; do
        for name in BASH_ENV ENV SHLVL LD_PRELOAD LD_AUDIT LD_LIBRARY_PATH; do
            # 오른쪽은 sshd의 패턴이다(* ?). 따옴표를 붙이지 않는다
            # shellcheck disable=SC2053
            if [[ "$name" == $pattern ]]; then
                printf 'acceptenv %s\n' "$pattern"
                result=1
                break
            fi
        done
    done < <(sed -n 's/^acceptenv //p' <<<"$effective")
    return "$result"
}

# 그 운영자가 자기 접속 방식으로만 들어오는 설정인가. 다른 것을 한 줄씩 낸다(server-setup은 되돌리고 server-check는 문제로 알린다).
#   kasl_sshd_operator_problems <계정> <WireGuard 대역의 주소> <서버 도구 폴더>
kasl_sshd_operator_problems() {
    local account="$1" address="$2" root="$3" file result=0
    local -a required=("allowgroups $KASL_OPERATOR_GROUP" "authorizedkeysfile $KASL_OPERATOR_KEYS/%u" "trustedusercakeys none"
        "usepam yes" "passwordauthentication no" "pubkeyacceptedalgorithms $(kasl_login_key_type "$(kasl_operator_login "$account")")")
    if [[ "$(kasl_operator_login "$account")" == otp ]]; then
        required+=("authenticationmethods publickey,keyboard-interactive:pam" "kbdinteractiveauthentication yes" "pamservicename kasl-sshd-otp")
        # PAM 파일이 없거나 다르면 계정 비밀번호로 접속될 수 있다
        for file in "${KASL_OTP_PAM_FILES[@]}"; do
            cmp -s "$root/host/etc/pam-kasl-sshd-otp" "$file" || { printf '%s\n' "$file" && result=1; }
        done
        compgen -G '/usr/lib/*/security/pam_google_authenticator.so' >/dev/null || { printf 'pam_google_authenticator.so\n' && result=1; }
    else
        required+=("authenticationmethods publickey" "kbdinteractiveauthentication no")
    fi
    # OTP를 등록하기 전에는 등록 화면만 실행한다. 이 셋이 다르면 셸을 얻거나, 본인이 바꾼 .bashrc와 ~/.ssh/rc로 등록 화면을 건너뛸 수 있다
    if kasl_in_group "$account" "$KASL_OTP_PENDING_GROUP"; then
        required+=("forcecommand /usr/bin/sudo -n $KASL_OTP_ENROLL_COMMAND" "permituserrc no" "setenv SHLVL=1" "permituserenvironment no")
    fi
    kasl_sshd_unsafe_env "$account" "$address" || result=1
    kasl_sshd_missing "$account" "$address" "${required[@]}" || result=1
    # WireGuard 밖에서는 받지 않는다
    kasl_sshd_missing "$account" 203.0.113.1 "allowgroups $KASL_NO_LOGIN_GROUP" || result=1
    return "$result"
}

# Lightsail의 비상 접속 설정이 맞는가. 다른 것을 한 줄씩 낸다.
#   kasl_sshd_emergency_problems <WireGuard 대역의 주소>
kasl_sshd_emergency_problems() {
    local result=0
    kasl_sshd_missing ubuntu 203.0.113.1 "allowgroups ubuntu" "pubkeyacceptedalgorithms $KASL_LIGHTSAIL_CERT_ALGORITHMS" \
        "trustedusercakeys $KASL_LIGHTSAIL_CA" "authorizedkeysfile none" "authenticationmethods publickey" "passwordauthentication no" \
        "kbdinteractiveauthentication no" "forcecommand $KASL_EMERGENCY_COMMAND" "allowtcpforwarding no" "allowstreamlocalforwarding no" \
        "allowagentforwarding no" "x11forwarding no" "permittunnel no" "permituserrc no" "setenv SHLVL=1" "permituserenvironment no" || result=1
    kasl_sshd_unsafe_env ubuntu 203.0.113.1 || result=1
    # 운영자가 들어오는 WireGuard 대역에서는 이 CA를 신뢰하지 않는다
    kasl_sshd_missing ubuntu "$1" "trustedusercakeys none" "allowgroups $KASL_OPERATOR_GROUP" || result=1
    return "$result"
}

# sudo 비밀번호의 상태: ok(스스로 정함) | temporary(임시 비밀번호를 아직 바꾸지 않음) | none(없음·잠김)
kasl_password_state() {
    local fields
    read -r -a fields < <(LC_ALL=C passwd --status "$1" 2>/dev/null) || true
    if [[ "${fields[1]:-}" != P ]]; then
        printf 'none'
    elif [[ "${fields[2]:-}" == 1970-01-01 || "${fields[2]:-}" == 01/01/1970 ]]; then
        printf 'temporary'
    else
        printf 'ok'
    fi
}

# 다음 로그인 때 비밀번호를 바꿔야 하는 상태인가. 비밀번호가 잠긴 계정이 이 상태면 바꿀 수 없어 SSH로 들어오지 못한다
kasl_password_change_forced() {
    local fields
    read -r -a fields < <(LC_ALL=C passwd --status "$1" 2>/dev/null) || true
    [[ "${fields[2]:-}" == 1970-01-01 || "${fields[2]:-}" == 01/01/1970 ]]
}

# 이 명령이 도는 로그인 세션의 "계정|접속해 온 주소". 알 수 없으면 비운다. su나 sudo로 계정을 바꿔도 처음 로그인한 세션의 값이다
kasl_login_session() {
    local id
    id="$(grep -oE 'session-[A-Za-z0-9]+\.scope' /proc/self/cgroup 2>/dev/null | head -n 1 || true)"
    id="${id#session-}"
    { loginctl show-session "${id%.scope}" --property=Name --property=RemoteHost 2>/dev/null || true; } |
        awk -F= '$1 == "Name" {name = $2} $1 == "RemoteHost" {host = $2} END {if (name != "") printf "%s|%s", name, host}'
}

# 들어올 수 있는 root 작업 운영자를 한 줄에 하나씩
kasl_ready_admins() {
    local account
    while IFS= read -r account; do
        kasl_admin_can_enter "$account" && printf '%s\n' "$account"
    done < <(kasl_group_members "$KASL_ADMIN_GROUP")
    return 0
}

# 기록에서 읽을 수 있는 줄만 낸다. 쓰다 멈춘 줄이나 손으로 고친 줄 하나 때문에 나머지를 못 읽으면 안 된다.
# 깨진 줄은 아래 함수가 따로 센다(server-operators가 경고하고 server-check가 문제로 알린다)
# shellcheck disable=SC2016  # $line은 jq의 변수다
KASL_OPERATOR_HISTORY_VALID='(try fromjson catch null) as $line
    | ($line | type) == "object" and ([$line.at, $line.action, $line.account] | all(type == "string"))
        and ([$line.person, $line.access, $line.login, $line.by, $line.approved_by, $line.reason] | all(. == null or type == "string"))
        and ($line.at | test("^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z$"))'
kasl_operator_history() {
    [[ -s "$KASL_OPERATOR_HISTORY" ]] || return 0
    jq -rR "select($KASL_OPERATOR_HISTORY_VALID)" "$KASL_OPERATOR_HISTORY"
}
# 읽을 수 없는 줄을 그대로
kasl_operator_history_broken() {
    [[ -s "$KASL_OPERATOR_HISTORY" ]] || return 0
    jq -rR "select($KASL_OPERATOR_HISTORY_VALID | not) | select(test(\"[^[:space:]]\"))" "$KASL_OPERATOR_HISTORY"
}

# 그 계정의 마지막 상태를 기록에서: none(기록 없음) | active | removed
kasl_operator_recorded() {
    kasl_operator_history | jq -rs --arg account "$1" '[.[] | select(.account == $account and (.action == "add" or .action == "remove"))] | last
        | if . == null then "none" elif .action == "add" then "active" else "removed" end'
}

# 그 계정의 기록에서 마지막 값: person | access | login | uid
kasl_operator_recorded_value() {
    kasl_operator_history | jq -rs --arg account "$1" --arg name "$2" '[.[] | select(.account == $account) | .[$name] | select(. != null and . != "")] | last // ""'
}

# 그 계정의 SSH 키 지문과 WireGuard 주소를 한 줄에 하나씩
kasl_operator_fingerprints() {
    [[ ! -s "$KASL_OPERATOR_KEYS/$1" ]] || ssh-keygen -l -f "$KASL_OPERATOR_KEYS/$1" 2>/dev/null | awk '{print $2}' || true
}
kasl_operator_addresses() {
    { kasl_operator_peers 2>/dev/null || true; } | awk -F'|' -v account="$1" '$1 == account {sub(/\/32$/, "", $4); print $4}'
}

# 권한 부여·변경·말소와 접속 수단의 기록 한 줄. 쓰지 못하면 실패한다(부르는 쪽이 권한을 주지 않는다). OTP의 비밀 값과 등록 번호는 받지 않는다
#   kasl_operator_record <action> <계정> <권한> <접속 방식> <사람> <실행한 계정> <승인한 사람> <사유>
kasl_operator_record() {
    local line uid size=0
    uid="$({ getent passwd "$2" || true; } | cut -d: -f3)"
    # 계정이 이미 없으면 기록에 있던 번호를 적는다
    [[ -n "$uid" ]] || uid="$(kasl_operator_recorded_value "$2" uid)" || return 1
    line="$(jq -n -c --arg at "$(date -u +%Y-%m-%dT%H:%M:%SZ)" --arg action "$1" --arg account "$2" --arg person "$5" \
        --arg uid "$uid" --arg access "$3" --arg login "$4" --arg by "$6" --arg approved_by "$7" --arg reason "$8" \
        --arg ssh "$(kasl_operator_fingerprints "$2")" --arg wg "$(kasl_operator_addresses "$2")" \
        '{at: $at, action: $action, account: $account, person: $person, uid: ($uid | tonumber? // null), access: $access, login: $login, by: $by,
          approved_by: $approved_by, reason: $reason, ssh_fingerprints: ($ssh | split("\n") | map(select(. != ""))),
          wg_addresses: ($wg | split("\n") | map(select(. != "")))}')" || return 1
    # 앞줄이 줄바꿈 없이 끊겼으면 새 줄에서 시작한다. 다 쓰지 못했으면 쓰다 만 줄을 남기지 않는다
    if [[ -s "$KASL_OPERATOR_HISTORY" ]]; then
        size="$(stat -c %s "$KASL_OPERATOR_HISTORY")" || return 1
        [[ -z "$(tail -c 1 "$KASL_OPERATOR_HISTORY")" ]] || line=$'\n'"$line"
    fi
    if ! (umask 077 && printf '%s\n' "$line" >>"$KASL_OPERATOR_HISTORY" && sync "$KASL_OPERATOR_HISTORY") 2>/dev/null; then
        [[ ! -f "$KASL_OPERATOR_HISTORY" ]] || truncate --size "$size" "$KASL_OPERATOR_HISTORY" || true
        return 1
    fi
    kasl_operator_log "${line#$'\n'}" ||
        { printf '경고: journald에 기록하지 못했습니다. 서버의 기록(%s)에는 남았습니다\n' "$KASL_OPERATOR_HISTORY" >&2 2>/dev/null || true; }
}

# OTP 파일을 표준 입력의 내용으로 바꾼다(root 소유, 0600). 폴더가 없으면 만든다
#   kasl_otp_replace <계정>
kasl_otp_replace() {
    local draft
    install -d -m 0700 -o root -g root "$KASL_OPERATOR_STATE" "$KASL_OTP_DIR" || return 1
    draft="$(umask 077 && mktemp "$KASL_OTP_DIR/.draft.XXXXXXXX")" || return 1
    if cat >"$draft" && mv -f "$draft" "$KASL_OTP_DIR/$1"; then return 0; fi
    rm -f "$draft"
    return 1
}
# OTP의 새 비밀 값(base32 32자). 인자나 환경 변수로 넘기지 않는다
kasl_otp_secret() {
    head -c 20 /dev/urandom | base32 --wrap=0
}

# 기록 한 줄(JSON)을 journald에도 남긴다: 접속기록 내보내기가 서버 밖으로 보낸다(root가 남긴 줄만 고른다)
kasl_operator_log() {
    logger --tag kasl-operators --priority auth.notice --size 16KiB -- "$1"
}

# sshd를 띄운 명령줄의 AuthorizedKeysCommand(EC2 Instance Connect 패키지가 넣는다). 없으면 아무것도 내지 않는다
kasl_sshd_keys_command() {
    { systemctl show ssh.service --property=ExecStart 2>/dev/null && pgrep -a -x sshd; } | grep -o 'AuthorizedKeysCommand[ =][^ ]*' | sort -u || true
}

# 다른 계정이 운영자의 uid 범위를 쓰지 않게 한다: useradd의 기본 범위를 그 아래로 좁힌다
kasl_reserve_operator_uids() {
    local name
    for name in UID_MAX GID_MAX; do
        if grep -qE "^${name}[[:space:]]" /etc/login.defs; then
            sed -i -E "s/^${name}[[:space:]].*/${name} $((KASL_OPERATOR_UID_MIN - 1))/" /etc/login.defs
        else
            printf '%s %s\n' "$name" "$((KASL_OPERATOR_UID_MIN - 1))" >>/etc/login.defs
        fi
    done
}

# --- 예전 키 -----------------------------------------------------------------

# site.conf에 적은 예전 키의 라벨을 한 줄에 하나씩 낸다. 라벨은 운영자가 정하는 이름(변경한 날짜 등)이고 secret 이름의 끝이 된다.
#   kasl_key_labels <site.conf의 이름> <라벨들(공백으로 나눔)>
kasl_key_labels() {
    local setting="$1" labels="$2" label
    local -A seen=()
    [[ "$labels" =~ ^[a-z0-9\ ]*$ ]] ||
        kasl_die "$setting에는 예전 키의 라벨(소문자와 숫자. 예: 변경한 날짜 20261224)을 공백으로 나눠 기재하세요: $labels"
    for label in $labels; do
        [[ -z "${seen[$label]+x}" ]] || kasl_die "$setting에 같은 라벨이 두 번 있습니다: $label"
        seen[$label]=1
        printf '%s\n' "$label"
    done
}

# 마스터 키를 변경한 뒤 함께 두는 예전 키의 비밀 값을 "이름|쓰는 곳" 한 줄씩 낸다.
# kasl-render(Secret= 줄)와 kasl-secret(목록)이 이 함수 하나를 쓴다.
#   kasl_previous_master_key_secrets <라벨들(site.conf의 PREVIOUS_MASTER_KEYS)>
kasl_previous_master_key_secrets() {
    local labels label
    labels="$(kasl_key_labels PREVIOUS_MASTER_KEYS "$1")" || exit 1
    for label in $labels; do
        printf '%s\n' "kasl.security.previous-master-keys.$label|앱: 예전 마스터 키. 앱이 삭제해도 된다고 알릴 때까지 둡니다"
    done
}

# --- 선택 모듈 ---------------------------------------------------------------

# 선택 모듈이 앱 컨테이너에 더하는 비밀 값을 "이름|쓰는 곳" 한 줄씩 낸다.
# 사이트가 켠 모듈은 site.conf의 MODULES에 적는다. kasl-render(Secret= 줄)와 kasl-secret(목록)이 이 함수 하나를 쓴다.
#   kasl_module_secrets <모듈> [회원 모듈의 예전 페퍼의 라벨들(공백으로 나눔)] [AI 모듈의 공급자] [AI 모듈의 키(공백으로 나눔)]
#     [회원 모듈의 본인인증 업체 연동이 있는지(yes)]
# 모르는 모듈이나 틀린 설정이면 무엇이 틀렸는지 알리고 1로 끝난다. 부르는 쪽은 메시지를 덧붙이지 않고 끝낸다.
kasl_module_secrets() {
    local module="$1" labels="${2:-}" ai_provider="${3:-}" ai_keys="${4:-}" identity="${5:-}" label key
    case "$module" in
        board) ;; # 비밀 값이 없다
        moderation | comment) ;; # 비밀 값이 없다(키는 서버 키에서 파생한다)
        commerce) ;; # 비밀 값이 없다. 결제대행 업체의 키는 사이트 코드의 구현이 사용하므로 SITE_SECRETS에 적는다
        member)
            printf '%s\n' "kasl.member.password-pepper|앱(회원 모듈): 회원 비밀번호 페퍼(32자 이상)"
            labels="$(kasl_key_labels MEMBER_PREVIOUS_PEPPERS "$labels")" || exit 1
            for label in $labels; do
                printf '%s\n' "kasl.member.previous-peppers.$label|앱(회원 모듈): 예전 페퍼. 그 페퍼로 저장한 비밀번호가 남아 있는 동안 둡니다"
            done
            # 본인인증 업체 연동(IdentityVerifier)은 사이트 코드에 있어 여기서 알 수 없다. 연동한 사이트만 MEMBER_IDENTITY=yes를 적는다
            case "$identity" in
                "" | no) ;;
                yes) printf '%s\n' "kasl.member.identity.di-hmac-key|앱(회원 모듈): 본인인증 결과(DI)의 HMAC 키(32자 이상). 변경하지 않습니다" ;;
                *) kasl_die "MEMBER_IDENTITY는 yes 또는 no여야 합니다(본인인증 업체를 연동하지 않았으면 비우세요): $identity" ;;
            esac
            ;;
        ai)
            # AI를 켠 사이트만 공급자를 적는다(AI_PROVIDER). 비워 두면 모듈은 있어도 AI가 꺼진 사이트라 비밀 값이 없다.
            # 키는 쓰는 쪽마다 따로다(AI_KEYS): 관리자 키(admin)는 늘 들어가고, 방문자 AI를 켠 사이트는 visitor를 더한다.
            # member는 회원용 AI 기능의 자리다(아직 그 기능이 없다)
            case "$ai_provider" in
                "") ;;
                anthropic | openai)
                    printf '%s\n' "kasl.ai.$ai_provider.api-key.admin|앱(AI 모듈): 관리자 기능의 AI 서비스 업체 API 키(고객 명의)"
                    for key in $ai_keys; do
                        case "$key" in
                            admin) ;;
                            visitor) printf '%s\n' "kasl.ai.$ai_provider.api-key.visitor|앱(AI 모듈): 방문자 AI의 API 키(관리자 키와 다른 키)" ;;
                            member) printf '%s\n' "kasl.ai.$ai_provider.api-key.member|앱(AI 모듈): 회원용 AI 기능의 API 키(관리자 키와 다른 키)" ;;
                            *) kasl_die "AI_KEYS는 admin, visitor, member를 공백으로 나눠 기재하세요: $key" ;;
                        esac
                    done
                    ;;
                *) kasl_die "AI_PROVIDER는 anthropic 또는 openai여야 합니다(AI를 사용하지 않으면 비우세요): $ai_provider" ;;
            esac
            ;;
        *) kasl_die "site.conf의 MODULES에 알 수 없는 모듈이 있습니다: $module (사용할 수 있는 것: board moderation member comment ai commerce)" ;;
    esac
}

# --- 공개 API의 서버 호출자 --------------------------------------------------

# 공개 API의 횟수를 따로 세는 서버 호출자(앱의 kasl.security.rate-limit.callers.<이름>)의 이름은 site.conf의 API_CALLERS에,
# 비밀 값을 교체하는 동안 이전 값도 받을 호출자는 API_CALLERS_ROTATING에 공백으로 나눠 적는다. 한도는 application.yaml에 있다.
# 운영자 PC의 ops check site-conf(kasl-infra-tools의 ApiCallerNames)와 같은 규칙이고 알림 문구도 같다(check deploy가 비교한다).

# 값이 맞으면 0. 틀리면 이유를 표준 출력에 한 줄로 내고 1. 이름 대신 비밀 값을 적은 실수일 수 있어 적힌 글자는 내지 않는다.
#   kasl_api_callers_problem <API_CALLERS의 값> <API_CALLERS_ROTATING의 값> [설정 이름, 기본 API_CALLERS]
kasl_api_callers_problem() {
    local setting name value="$1" key="${3:-API_CALLERS}"
    local -A callers=() seen=()
    for setting in "$key" "${key}_ROTATING"; do
        seen=()
        if [[ ! "$value" =~ ^\ *([a-z0-9]{1,30}(\ +|$))*$ ]]; then
            printf '%s\n' "$setting에는 서버 호출자의 이름(소문자와 숫자 30자 이하)만 공백으로 나눠 기재하세요. 비밀 값은 기재하지 않습니다"
            return 1
        fi
        for name in $value; do
            if [[ -n "${seen[$name]+x}" ]]; then
                printf '%s\n' "$setting에 같은 이름이 두 번 있습니다"
                return 1
            fi
            seen[$name]=1
            if [[ "$setting" == "$key" ]]; then
                callers[$name]=1
            elif [[ -z "${callers[$name]+x}" ]]; then
                printf '%s\n' "${key}_ROTATING에는 ${key}에 있는 이름만 기재할 수 있습니다"
                return 1
            fi
        done
        value="$2"
    done
}

# 서버 호출자의 비밀 값을 "이름|쓰는 곳" 한 줄씩 낸다. kasl-render(Secret= 줄)와 kasl-secret(목록)이 이 함수 하나를 쓴다.
#   kasl_api_caller_secrets <API_CALLERS의 값> <API_CALLERS_ROTATING의 값>
kasl_api_caller_secrets() {
    local problem name
    problem="$(kasl_api_callers_problem "$1" "$2")" || kasl_die "site.conf의 $problem"
    for name in $1; do
        printf '%s\n' "kasl.security.rate-limit.callers.$name.secret|앱: 공개 API를 호출하는 서버($name)의 비밀 값(32자 이상)"
    done
    for name in $2; do
        printf '%s\n' "kasl.security.rate-limit.callers.$name.previous-secret|앱: 공개 API를 호출하는 서버($name)의 이전 비밀 값. 교체가 끝나면 삭제합니다"
    done
}

# --- 사이트가 추가하는 쓰기 폴더와 호스트 --------------------------------------
#
# 두 값의 규칙과 문구는 운영자 PC의 ops check site-conf(kasl-infra-tools의 SiteCacheVolumes·ExtraHosts)와 같다(check deploy가 비교한다).

# 앱이 다시 생성할 수 있는 산출물의 폴더(site.conf의 SITE_CACHE_VOLUMES). 경로는 받지 않는다: 호스트의 다른 폴더나 비밀 값을 연결하지 못하게 한다
KASL_SITE_CACHE_MAX=4
# KASL이 사용하는 폴더의 이름은 혼동하지 않게 받지 않는다
KASL_SITE_CACHE_RESERVED=(uploads replay export status maint site-data log-preserve)
# shellcheck disable=SC2034  # kasl-render가 읽는다
KASL_SITE_CACHE_NOTICE='SITE_CACHE_VOLUMES의 폴더는 백업하지 않고 복원하지 않습니다. 복원한 뒤에는 비어 있거나 DB와 맞지 않을 수 있으므로, 앱이 다시 생성할 수 있는 산출물만 저장하세요. 정보주체의 삭제 요구, 보관 기간, 법적 보류가 이 폴더에는 적용되지 않습니다. 개인정보와 원본 파일은 업로드 기능으로 저장하세요. 용량 제한이 없으므로 이 폴더가 디스크를 채우면 업로드와 DB도 영향을 받습니다'

# 올바르면 0, 아니면 이유를 표준 출력에 한 줄로 내고 1.
#   kasl_site_cache_problem <SITE_CACHE_VOLUMES의 값>
kasl_site_cache_problem() {
    local name number=0 LC_ALL=C
    local -a names=()
    local -A seen=()
    read -r -a names <<<"$1"
    if ((${#names[@]} > KASL_SITE_CACHE_MAX)); then
        printf '%s\n' "SITE_CACHE_VOLUMES는 ${KASL_SITE_CACHE_MAX}개까지 기재할 수 있습니다"
        return 1
    fi
    for name in "${names[@]}"; do
        number=$((number + 1))
        if [[ ! "$name" =~ ^[a-z0-9]([a-z0-9-]{0,28}[a-z0-9])?$ ]]; then
            printf '%s\n' "SITE_CACHE_VOLUMES의 ${number}번째 이름의 형식이 올바르지 않습니다: 폴더의 이름만 소문자, 숫자, 하이픈 30자 이하로 기재하세요. 경로는 기재하지 않습니다(예: reports)"
            return 1
        fi
        if kasl_in_list "$name" "${KASL_SITE_CACHE_RESERVED[@]}"; then
            printf '%s\n' "SITE_CACHE_VOLUMES의 ${number}번째 이름은 KASL이 사용하는 폴더의 이름입니다. 다른 이름을 사용하세요"
            return 1
        fi
        if [[ -n "${seen[$name]+x}" ]]; then
            printf '%s\n' "SITE_CACHE_VOLUMES에 같은 이름이 두 번 있습니다(${number}번째 이름)"
            return 1
        fi
        seen[$name]=1
    done
}

# 리버스 프록시가 사이트의 다른 컨테이너로 전달할 도메인(site.conf의 EXTRA_HOSTS, "<도메인>=ext-<이름>:<포트>").
# 앱은 대상으로 받지 않는다: 앱은 관리자 화면을 도메인으로 구분하지 않으므로, 전달하면 관리자 화면을 포함한 사이트 전체가 그 도메인에서도 열린다
KASL_EXTRA_HOSTS_MAX=8
# 추가 컨테이너와 리버스 프록시만 연결하는 네트워크(ext.network)의 대역
# shellcheck disable=SC2034  # kasl-render가 읽는다
KASL_EXT_SUBNET=10.90.7.0/24
# shellcheck disable=SC2034  # kasl-render가 읽는다
KASL_EXTRA_HOSTS_NOTICE='추가 호스트(EXTRA_HOSTS)의 컨테이너는 사이트가 직접 운영하며 KASL의 보안 헤더, 점검 모드, 관리자 접근 제한이 적용되지 않습니다. 추가 호스트가 본 사이트 도메인의 하위 도메인이면 브라우저가 같은 사이트로 취급하므로, 그 컨테이너의 화면에 취약점이 있을 때 본 사이트의 로그인 상태로 요청을 보낼 수 있습니다. 본 사이트와 다른 등록 도메인을 권장합니다. 추가 호스트의 접속 로그도 본 사이트와 같은 기간 동안 보관됩니다'

# 올바르면 0, 아니면 이유를 표준 출력에 한 줄로 내고 1.
#   kasl_extra_hosts_problem <EXTRA_HOSTS의 값> <SITE_DOMAIN> <MEDIA_DOMAIN> <EDGE> <PROXY>
kasl_extra_hosts_problem() {
    local entry host port number=0 LC_ALL=C
    local -a items=()
    local -A seen=()
    read -r -a items <<<"$1"
    ((${#items[@]} > 0)) || return 0
    if [[ "$4" == direct || "$5" == external ]]; then
        printf '%s\n' "EXTRA_HOSTS는 PROXY=recommended이고 EDGE가 recommended 또는 external일 때만 사용할 수 있습니다(EDGE=direct에서는 추가 호스트의 인증서를 발급하지 않습니다)"
        return 1
    fi
    if ((${#items[@]} > KASL_EXTRA_HOSTS_MAX)); then
        printf '%s\n' "EXTRA_HOSTS는 ${KASL_EXTRA_HOSTS_MAX}개까지 기재할 수 있습니다"
        return 1
    fi
    for entry in "${items[@]}"; do
        number=$((number + 1))
        host="${entry%%=*}"
        if [[ "$entry" != *=* ]] || ! _kasl_outbound_name_ok "$host"; then
            printf '%s\n' "EXTRA_HOSTS의 ${number}번째 항목의 형식이 올바르지 않습니다: <소문자 도메인>=ext-<이름>:<포트>로 기재하세요(예: files.example.kr=ext-viewer:8080)"
            return 1
        fi
        port=0
        [[ ! "${entry#*=}" =~ ^ext-[a-z0-9]([a-z0-9-]{0,28}[a-z0-9])?:([1-9][0-9]{3,4})$ ]] || port="${BASH_REMATCH[2]}"
        if ((port < 1024 || port > 65535)); then
            printf '%s\n' "EXTRA_HOSTS의 ${number}번째 항목의 대상이 올바르지 않습니다: 사이트가 운영하는 컨테이너만 ext-<이름>:<포트 1024~65535>로 지정할 수 있습니다. 앱(app)과 KASL의 컨테이너, IP 주소는 지정할 수 없습니다"
            return 1
        fi
        if [[ "$host" == "$2" || "$host" == "www.$2" || "$host" == "$3" ]]; then
            printf '%s\n' "EXTRA_HOSTS의 ${number}번째 항목의 도메인은 이 사이트가 사용하는 도메인입니다(SITE_DOMAIN, www, MEDIA_DOMAIN)"
            return 1
        fi
        if [[ -n "${seen[$host]+x}" ]]; then
            printf '%s\n' "EXTRA_HOSTS에 같은 도메인이 두 번 있습니다(${number}번째 항목)"
            return 1
        fi
        seen[$host]=1
    done
}

# --- 외부 서버를 확인하는 비밀 값 --------------------------------------------

# 비밀 값으로 확인하는 외부 서버(앱의 @InboundCall)의 이름은 site.conf의 INBOUND_CALLERS에, 비밀 값을 교체하는 동안 이전 값도 받을
# 호출자는 INBOUND_CALLERS_ROTATING에 공백으로 나눠 적는다. 규칙은 API_CALLERS와 같다(운영자 PC는 kasl-infra-tools의 InboundCallerNames).

# 외부 서버를 확인하는 비밀 값을 "이름|쓰는 곳" 한 줄씩 낸다. kasl-render(Secret= 줄)와 kasl-secret(목록)이 이 함수 하나를 쓴다.
#   kasl_inbound_caller_secrets <INBOUND_CALLERS의 값> <INBOUND_CALLERS_ROTATING의 값>
kasl_inbound_caller_secrets() {
    local problem name
    problem="$(kasl_api_callers_problem "$1" "$2" INBOUND_CALLERS)" || kasl_die "site.conf의 $problem"
    for name in $1; do
        printf '%s\n' "kasl.inbound.callers.$name.secret|앱: 이 사이트를 호출하는 외부 서버($name)를 확인하는 비밀 값"
    done
    for name in $2; do
        printf '%s\n' "kasl.inbound.callers.$name.previous-secret|앱: 이 사이트를 호출하는 외부 서버($name)의 이전 비밀 값. 교체가 끝나면 삭제합니다"
    done
}

# --- 사이트 기능의 비밀 값 ---------------------------------------------------

# 사이트가 만든 기능의 비밀 값(업체의 API 키 등)의 이름은 site.conf의 SITE_SECRETS에 공백으로 나눠 적는다. 앱 컨테이너에만 연결한다.
# 앱은 파일 이름을 설정 이름으로 읽으므로 이름이 곧 앱의 설정이다. 그래서 첫 세그먼트가 아래 목록에 있는 이름은 받지 않는다:
# - kasl·spring·server·management·logging·springdoc: 코어·모듈·Spring Boot의 설정을 덮거나, 앱이 갖지 않는 값(kasl.migrate.password)을 준다
# - db·backup·audit·tunnel: DB·백업·감사 버킷·터널의 자격 증명. 앱이 뚫려도 닿지 않아야 한다
# Spring은 설정 이름의 하이픈을 무시하므로(s-pring = spring) 첫 세그먼트의 하이픈을 빼고 비교한다.
# 운영자 PC의 ops check site-conf(kasl-infra-tools의 SiteSecrets)와 같은 규칙이고 알림 문구도 같다(check deploy가 비교한다).
KASL_SITE_SECRETS_RESERVED=(kasl spring server management logging springdoc db backup audit tunnel)
KASL_SITE_SECRETS_MAX=32
KASL_SITE_SECRETS_MAX_LENGTH=80

# 값이 맞으면 0. 틀리면 까닭을 표준 출력에 한 줄로 내고 1. 이름 대신 비밀 값을 적은 실수일 수 있어, 적힌 글자는 내지 않고 몇 번째인지만 알린다.
#   kasl_site_secrets_problem <SITE_SECRETS의 값>
kasl_site_secrets_problem() {
    local value="$1" name first number=0 LC_ALL=C
    local shape='^[a-z0-9. -]*$'
    local pattern='^[a-z]([a-z0-9-]*[a-z0-9])?([.][a-z0-9]([a-z0-9-]*[a-z0-9])?)+$'
    local -a names=()
    local -A seen=()
    if [[ ! "$value" =~ $shape ]]; then
        printf '%s\n' "SITE_SECRETS에는 비밀 값의 이름(소문자, 숫자, 점, 하이픈)만 공백으로 나눠 기재하세요. 값은 기재하지 않습니다(예: site.sms.api-key)"
        return 1
    fi
    read -r -a names <<<"$value"
    if ((${#names[@]} > KASL_SITE_SECRETS_MAX)); then
        printf '%s\n' "SITE_SECRETS는 ${KASL_SITE_SECRETS_MAX}개까지 기재할 수 있습니다"
        return 1
    fi
    for name in "${names[@]}"; do
        number=$((number + 1))
        if ((${#name} > KASL_SITE_SECRETS_MAX_LENGTH)) || [[ ! "$name" =~ $pattern ]]; then
            printf '%s\n' "SITE_SECRETS의 ${number}번째 이름의 형식이 올바르지 않습니다: 앱의 설정 이름처럼 점으로 나누고 ${KASL_SITE_SECRETS_MAX_LENGTH}자 이하로 기재하세요(예: site.sms.api-key)"
            return 1
        fi
        first="${name%%.*}"
        first="${first//-/}"
        if kasl_in_list "$first" "${KASL_SITE_SECRETS_RESERVED[@]}"; then
            printf '%s\n' "SITE_SECRETS의 ${number}번째 이름은 사용할 수 없습니다: ${first}.으로 시작하는 이름은 KASL, Spring Boot, 서버 작업이 사용합니다. 사이트의 접두어를 사용하세요(예: site.sms.api-key)"
            return 1
        fi
        if [[ -n "${seen[$name]+x}" ]]; then
            printf '%s\n' "SITE_SECRETS에 같은 이름이 두 번 있습니다(${number}번째 이름)"
            return 1
        fi
        seen[$name]=1
    done
}

# 사이트 기능의 비밀 값을 "이름|쓰는 곳" 한 줄씩 낸다. 틀린 값이면 까닭을 알리고 1로 끝난다.
# kasl-render(Secret= 줄)와 kasl-secret(목록)이 이 함수 하나를 쓴다.
#   kasl_site_secrets <SITE_SECRETS의 값>
kasl_site_secrets() {
    local problem name
    local -a names=()
    problem="$(kasl_site_secrets_problem "$1")" || kasl_die "site.conf의 $problem"
    read -r -a names <<<"$1"
    for name in "${names[@]}"; do
        printf '%s\n' "$name|앱(사이트 기능): site.conf의 SITE_SECRETS에 기재한 값"
    done
}

# --- 사이트 폴더에서 읽고 쓰기 (root 작업의 권한 내리기) -------------------------
#
# 사이트 폴더(/srv/<사이트>)와 그 아래는 서비스 사용자(kasl)의 것이다. root로 도는 호스트 작업이 그 안의 경로를
# root 권한으로 읽거나 쓰면, 서비스 사용자(앱이 뚫리면 공격자)가 심볼릭 링크를 놓아 root에게 다른 파일을 읽히거나
# 덮어쓰게 할 수 있다(/etc/shadow를 읽을 수 있는 곳으로 복사, 아무 파일이나 0644로 바꾸기 등).
# 그래서 root 작업은 사이트 폴더 안의 파일을 **서비스 사용자 권한으로 내려서** 다룬다.
# 내린 뒤에는 링크를 따라가도 서비스 사용자가 원래 할 수 있는 일만 된다.
# - 호스트 스크립트(infra/server/host)는 사이트 폴더의 경로에 install·cp·mv·cat·리다이렉션을 직접 쓰지 않고 아래 함수만 쓴다
#   (./kasl-repo check deploy가 검사한다).
# - root가 아니면(서비스 사용자의 도구와 타이머) 그대로 실행한다.

# 서비스 사용자 권한으로 명령을 실행한다. 사용: kasl_site_run <명령> [인자 …]
kasl_site_run() {
    local user="${KASL_SERVICE_USER:-kasl}" uid gid
    if [[ "$(id -u)" -ne 0 ]]; then
        "$@"
        return
    fi
    uid="$(id -u "$user")" || kasl_die "서비스 사용자가 없습니다: $user"
    gid="$(id -g "$user")" || kasl_die "서비스 사용자가 없습니다: $user"
    [[ "$uid" =~ ^[1-9][0-9]*$ ]] || kasl_die "서비스 사용자가 root입니다: $user"
    setpriv --reuid "$uid" --regid "$gid" --clear-groups -- "$@"
}

# 표준 입력을 파일에 쓴다(같은 폴더의 임시 파일에 쓴 뒤 이름을 바꿔 통째로 교체).
# 사용: … | kasl_site_write <파일> [권한(기본 0644)]
kasl_site_write() {
    local file="$1" mode="${2:-0644}"
    [[ "$mode" =~ ^0[0-7]{3}$ ]] || kasl_die "권한의 형식이 올바르지 않습니다: $mode"
    # shellcheck disable=SC2016  # $1·$2는 안쪽 sh가 푼다
    kasl_site_run sh -c '
        set -eu
        tmp="$(mktemp "${1%/*}/.tmp.XXXXXXXX")"
        trap "rm -f \"\$tmp\"" EXIT
        cat >"$tmp"
        chmod "$2" "$tmp"
        mv -f -T "$tmp" "$1"
    ' kasl-site-write "$file" "$mode"
}

# 파일 내용을 표준 출력에 낸다. 사용: kasl_site_read <파일>
kasl_site_read() {
    kasl_site_run cat -- "$1"
}

# 사이트의 감사 반출이 "서버 밖 저장소에 같은 내용으로 있다"고 확인한 export/host 파일 이름의 목록.
# 권장 구성은 audit-upload.sh가 쓴다. 자체 도구(AUDIT_UPLOAD=external)도 같은 파일에 한 줄에 이름 하나씩 적는다.
kasl_export_confirmed_file() {
    printf '%s/backup/state/upload/host-confirmed\n' "$(kasl_site_dir "$1")"
}

# 폴더 바로 아래의 파일 가운데 그 날수가 지났고 "올라간 것이 확인된" 것만 지운다. 확인 목록에 이름이 없는 파일은
# 아무리 오래돼도 지우지 않는다: 올리기가 실패한 동안 서버의 파일이 유일한 사본이다. 목록이 없거나 읽을 수 없으면 올린 파일을 하나도 지우지 않는다.
# 점으로 시작하는 파일(쓰다 만 임시 파일)은 올리는 대상이 아니라 날수만 보고 지운다.
# find의 -mtime +N은 N일을 꽉 채우고 하루가 더 지난 파일을 고르므로, 날수를 채운 파일부터 고르려고 1을 뺀다.
# 지우지 않고 남긴 파일의 수를 표준 출력에 낸다.
# 사용: kasl_purge_confirmed <폴더> <확인 목록 파일> <날수>
kasl_purge_confirmed() {
    local dir="$1" list="$2" days="$3" file name kept=0
    [[ "$days" =~ ^[1-9][0-9]*$ ]] || kasl_die "날수의 형식이 올바르지 않습니다: $days"
    while IFS= read -r -d '' file; do
        name="${file##*/}"
        if [[ "$name" == .* ]] || kasl_site_run grep -qxF -- "$name" "$list" 2>/dev/null; then
            kasl_site_run rm -f -- "$file"
        else
            kept=$((kept + 1))
        fi
    done < <(kasl_site_run find "$dir" -maxdepth 1 -type f -mtime "+$((days - 1))" -print0)
    printf '%s\n' "$kept"
}

# --- 작업 결과 파일 ----------------------------------------------------------

kasl_now() {
    date -u +%Y-%m-%dT%H:%M:%SZ
}

# 지금부터 주어진 시간 뒤의 시각. 예: kasl_time_after 26h, 90m, 7d
kasl_time_after() {
    local spec="$1" amount unit
    # 이미 시각이면 그대로 쓴다
    if [[ "$spec" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:]+Z$ ]]; then
        printf '%s' "$spec"
        return 0
    fi
    [[ "$spec" =~ ^([0-9]+)([mhd])$ ]] || kasl_die "시간의 형식이 올바르지 않습니다(예: 26h): $spec"
    amount="${BASH_REMATCH[1]}"
    case "${BASH_REMATCH[2]}" in
        m) unit=minutes ;;
        h) unit=hours ;;
        *) unit=days ;;
    esac
    date -u -d "+${amount} ${unit}" +%Y-%m-%dT%H:%M:%SZ
}

_kasl_status_file() {
    local site="$1" job="$2"
    [[ "$job" =~ ^[a-z][a-z0-9-]{0,63}$ ]] || kasl_die "작업 이름의 형식이 올바르지 않습니다: $job"
    printf '%s/status/%s.json' "$(kasl_site_dir "$site")" "$job"
}

# 통째로 교체한다. 앱(다른 사용자)이 읽을 수 있게 권한을 연다. root로 불려도 쓰기는 서비스 사용자 권한으로 한다.
_kasl_status_write() {
    local file="$1" json="$2"
    printf '%s\n' "$json" | kasl_site_write "$file" 0644 || kasl_die "결과 파일을 저장할 수 없습니다: $file"
}

# 작업을 시작할 때 "실행 중"을 먼저 쓴다.
# 사용: kasl_status_begin <사이트> <작업> [다음 결과까지의 시간(예: 26h)]
kasl_status_begin() {
    local site="$1" job="$2" next="${3:-}" file json next_at=""
    file="$(_kasl_status_file "$site" "$job")"
    [[ -n "$next" ]] && next_at="$(kasl_time_after "$next")"
    json="$(jq -n --arg job "$job" --arg started "$(kasl_now)" --arg next "$next_at" '
        {schema: 1, job: $job, started_at: $started, result: "running"}
        + (if $next == "" then {} else {next_expected_by: $next} end)')" || kasl_die "결과 파일을 만들 수 없습니다"
    _kasl_status_write "$file" "$json"
}

# 작업이 끝났을 때 결과를 쓴다. 시작 시각은 "실행 중" 파일에서 이어받는다.
# 사용: kasl_status_end <사이트> <작업> <ok|failed|rejected> <설명> [다음 결과까지의 시간] [상세(JSON 객체)]
# 설명과 상세에 개인정보, 파일 내용, 비밀 값을 넣지 않는다.
kasl_status_end() {
    local site="$1" job="$2" result="$3" message="${4:-}" next="${5:-}" details="${6:-}" file json started="" next_at=""
    case "$result" in ok | failed | rejected) ;; *) kasl_die "결과의 형식이 올바르지 않습니다: $result" ;; esac
    file="$(_kasl_status_file "$site" "$job")"
    started="$(kasl_site_read "$file" 2>/dev/null | jq -r 'select(.result == "running") | .started_at // empty' 2>/dev/null || true)"
    [[ -n "$started" ]] || started="$(kasl_now)"
    [[ -n "$next" ]] && next_at="$(kasl_time_after "$next")"
    [[ -n "$details" ]] || details='{}'
    jq -e 'type == "object"' <<<"$details" >/dev/null 2>&1 || details='{}'
    json="$(jq -n --arg job "$job" --arg started "$started" --arg finished "$(kasl_now)" --arg result "$result" \
        --arg message "${message:0:500}" --arg next "$next_at" --argjson details "$details" '
        {schema: 1, job: $job, started_at: $started, finished_at: $finished, result: $result}
        + (if $message == "" then {} else {message: $message} end)
        + (if $next == "" then {} else {next_expected_by: $next} end)
        + (if ($details | length) == 0 then {} else {details: $details} end)')" || kasl_die "결과 파일을 만들 수 없습니다"
    _kasl_status_write "$file" "$json"
    # 방금 쓴 결과. 요약을 다른 곳에 남기는 작업은 파일을 다시 읽지 않고 이 값을 쓴다
    # shellcheck disable=SC2034  # 부른 스크립트가 읽는다
    KASL_STATUS_LAST_JSON="$json"
    if [[ "$result" == "ok" && "${KASL_STATUS_KEEP_LAST_OK:-0}" != "1" ]]; then
        date -u +%s | kasl_site_write "${file%.json}.last-ok" 0644 2>/dev/null || true
    fi
}

# 실패했지만 마지막 성공이 유예 시간 안이면 아직 "실패"로 알리지 않는다.
# "26시간 넘게 성공하지 않으면 알림"처럼 한 번의 실패가 아니라 이어진 실패를 알릴 때 쓴다.
# 유예 안이면 결과를 ok로 두고 설명에 이번 실패를 적으며, 다음 결과 시각을 "마지막 성공 + 유예"로 둔다.
# 사용: kasl_status_fail_after <사이트> <작업> <유예(예: 26h)> <설명> [상세(JSON 객체)]
kasl_status_fail_after() {
    local site="$1" job="$2" grace="$3" message="$4" details="${5:-}" file last_ok=0 grace_seconds amount
    file="$(_kasl_status_file "$site" "$job")"
    [[ "$grace" =~ ^([0-9]+)([hd])$ ]] || kasl_die "유예의 형식이 올바르지 않습니다(예: 26h): $grace"
    amount="${BASH_REMATCH[1]}"
    if [[ "${BASH_REMATCH[2]}" == "h" ]]; then
        grace_seconds=$((amount * 3600))
    else
        grace_seconds=$((amount * 86400))
    fi
    last_ok="$(kasl_site_read "${file%.json}.last-ok" 2>/dev/null | head -c 32 | tr -dc '0-9' || true)"
    [[ -n "$last_ok" ]] || last_ok=0
    if ((last_ok > 0 && $(date -u +%s) - last_ok < grace_seconds)); then
        KASL_STATUS_KEEP_LAST_OK=1 kasl_status_end "$site" "$job" ok "이번 실행은 실패했습니다(유예 중): $message" \
            "$(date -u -d "@$((last_ok + grace_seconds))" +%Y-%m-%dT%H:%M:%SZ)" "$details"
    else
        kasl_status_end "$site" "$job" failed "$message" "$grace" "$details"
    fi
}

# 운영자가 손으로 하는 정기 작업의 결과를 적는다 (docs/manual/operator/11-appendix.md "운영 주기표").
# 앱이 읽어 최고관리자 대시보드에 마지막 실시일과 밀림을 보인다. 이 두 작업 말고는 적지 못한다(백업 같은 작업의 결과를 손으로 꾸미지 못하게).
#   server-access-review  서버 접속기록 점검(매월, 지난달분). 다음 기한은 다음 달 말(한국 시간)
#   restore-drill         복원 연습·재해 훈련(매년). 다음 기한은 1년 뒤
# 주기는 앱의 ComplianceDefaults(ACCESS_REVIEW_INTERVAL, RESTORE_DRILL_INTERVAL)와 같아야 한다.
# 사용: kasl_status_record <사이트> <작업> <ok|failed> <설명>
# 설명에는 점검한 기간과 결과만 적고 개인정보, 비밀 값을 넣지 않는다.
kasl_status_record() {
    local site="$1" job="$2" result="$3" message="${4:-}" first due next
    case "$job" in
        server-access-review)
            first="$(TZ=Asia/Seoul date +%Y-%m-01)"
            due="$(TZ=Asia/Seoul date -d "$first +2 months" +%Y-%m-%d)"
            next="$(date -u -d "${due}T00:00:00+09:00" +%Y-%m-%dT%H:%M:%SZ)"
            ;;
        restore-drill) next="$(date -u -d '+1 year' +%Y-%m-%dT%H:%M:%SZ)" ;;
        *) kasl_die "직접 기록하는 작업은 server-access-review, restore-drill뿐입니다: $job" ;;
    esac
    case "$result" in ok | failed) ;; *) kasl_die "결과는 ok(이상 없음)나 failed(문제 있음)여야 합니다: $result" ;; esac
    [[ -n "${message//[[:space:]]/}" ]] || kasl_die "--message로 점검한 범위와 결과를 입력하세요"
    KASL_STATUS_KEEP_LAST_OK=1 kasl_status_end "$site" "$job" "$result" "$message" "$next"
}

# 지금 "실행 중"인 작업 이름을 한 줄에 하나씩 낸다. 시작한 지 오래된 것(기본 6시간)은 죽은 작업으로 보고 뺀다.
# 사용: kasl_status_running <사이트> [작업 …]  (작업을 적지 않으면 모든 작업)
# 종료 코드: 0이면 목록을 읽었다(출력이 비면 실행 중인 작업이 없다). 3이면 status/ 폴더를 읽지 못했다:
#   **실행 중인 작업이 있는지 알 수 없다.** 부른 쪽은 이것을 "없다"로 읽지 않는다.
# 폴더의 목록도 파일 내용처럼 서비스 사용자 권한으로 내려서 읽는다. root 유닛에는 사이트 폴더(0750, 서비스 사용자
# 소유)를 열 capability가 없다(CAP_DAC_*를 주지 않는다). root 셸이 직접 나열하면 목록이 늘 비어 보인다.
kasl_status_running() {
    local site="$1" dir names name job started age
    shift
    dir="$(kasl_site_dir "$site")/status"
    local stale_seconds="${KASL_STATUS_STALE_SECONDS:-21600}"
    names="$(kasl_site_run find "$dir" -mindepth 1 -maxdepth 1 -name '*.json' -printf '%f\n' 2>/dev/null)" || return 3
    while IFS= read -r name; do
        job="${name%.json}"
        # 작업 이름의 형식이 아닌 파일은 결과 파일이 아니다(이름이 기록과 출력에 그대로 나간다)
        [[ "$job" =~ ^[a-z][a-z0-9-]{0,63}$ ]] || continue
        if [[ $# -gt 0 ]] && ! kasl_in_list "$job" "$@"; then
            continue
        fi
        started="$(kasl_site_read "$dir/$name" 2>/dev/null | jq -r 'select(.result == "running") | .started_at // empty' 2>/dev/null || true)"
        [[ -n "$started" ]] || continue
        age=$(($(date -u +%s) - $(date -u -d "$started" +%s 2>/dev/null || echo 0)))
        if ((age < stale_seconds)); then
            printf '%s\n' "$job"
        fi
    done <<<"$names"
    return 0
}
