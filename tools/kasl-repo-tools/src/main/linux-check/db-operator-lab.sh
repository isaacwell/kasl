#!/bin/bash
# 운영자의 DB 접속(kasl-db)의 실험(./kasl-repo check deploy ⑭, DbOperatorChecks). 이 PC에서 돈다(리눅스만): 진짜 podman으로 pgaudit이 든
# PostgreSQL을 DB 유닛(db.container.in)의 옵션 그대로 띄우고, 도구와 common.sh의 함수를 그대로 부른다.
#
#   db-operator-lab.sh <infra/server> <bootstrap.sql> <pgaudit DB 이미지> <컨테이너 이름> <작업 폴더>
#
# 줄마다 결과를 낸다: "ok <이름>", "FAIL <이름>: <까닭>". 끝까지 갔으면 마지막 줄이 "done"이다.
# 가짜는 셋이다: 운영자의 계정(id, getent), 서버 접속기록(logger). podman은 이름 demo-db만 이 실험의 컨테이너로 바꿔 진짜를 부른다.
set -u
export LC_ALL=C.UTF-8
SERVER="$1"
BOOTSTRAP="$2"
IMAGE="$3"
NAME="$4"
WORK="$5"
SITE=demo
OUT="$WORK/out"
CONF="$WORK/home/.config/kasl/$SITE"
LOG="$WORK/logger.log"
KDB="$SERVER/tools/kasl-db"
REAL_PODMAN="$(command -v podman)"
REAL_HOME="$HOME"
mkdir -p "$OUT" "$WORK/bin" "$CONF/deploy" "$CONF/rendered/db"

pass() { printf 'ok %s\n' "$1"; }
fail() { printf 'FAIL %s: %s\n' "$1" "${2:-}" | tr '\n' ' ' && echo; }
same() {
    if [[ "$2" == "$3" ]]; then pass "$1"; else fail "$1" "기대 '$3', 실제 '$2'"; fi
}
has() {
    if grep -qE -- "$2" "$3"; then pass "$1"; else fail "$1" "$(tail -n 5 "$3")"; fi
}
hasnt() {
    if grep -qE -- "$2" "$3"; then fail "$1" "있으면 안 됩니다: $(grep -E -m 2 -- "$2" "$3")"; else pass "$1"; fi
}
# HOME을 바꾼 뒤에도 이 PC의 podman 저장소를 쓴다
real() { HOME="$REAL_HOME" "$REAL_PODMAN" "$@"; }
cleanup() {
    real rm --force --volumes "$NAME" >/dev/null 2>&1
    # DB의 파일은 컨테이너의 사용자 것이다
    real unshare rm -rf "$WORK/db" 2>/dev/null
}
trap cleanup EXIT

# --- 가짜 -----------------------------------------------------------------------
cat >"$WORK/bin/podman" <<SH
#!/bin/bash
HOME="$REAL_HOME" exec "$REAL_PODMAN" "\${@/#$SITE-db/$NAME}"
SH
cat >"$WORK/bin/id" <<'SH'
#!/bin/bash
case "$*" in
    "-u kim") echo 20001 ;;
    "-u lee-2") echo 20002 ;;
    "-u choi") echo 20003 ;;
    "-u rescue") echo 1001 ;;
    "-u root") echo 0 ;;
    *) exec /usr/bin/id "$@" ;;
esac
SH
cat >"$WORK/bin/getent" <<'SH'
#!/bin/bash
[[ "$*" != "group kasl-admin" ]] || { echo "kasl-admin:x:990:kim,lee-2" && exit 0; }
exec /usr/bin/getent "$@"
SH
printf '#!/bin/bash\nprintf "%%s\\n" "$*" >>"%s"\n' "$LOG" >"$WORK/bin/logger"
chmod 755 "$WORK/bin/"*
KASL_SERVICE_USER="$(/usr/bin/id -un)"
export KASL_SERVICE_USER PATH="$WORK/bin:$PATH" HOME="$WORK/home"
unset SUDO_USER SUDO_UID PGPASSWORD
# shellcheck source=../../../../../infra/server/lib/common.sh
source "$SERVER/lib/common.sh"

# --- DB ------------------------------------------------------------------------
# 자리를 채운다. kasl-render가 같은 값을 넣는지는 ②가 본다
filled() {
    sed -e "s|@SITE@|$SITE|g" -e "s|@DB_ROLE_OPS@|${PREFIX}ops|g" -e "s|@SITE_DIR@/db|$WORK/db|g" -e "s|@CONF_DIR@|$CONF|g" -e "s|@IMAGE_DB@|$IMAGE|g" \
        -e 's|@DB_SHARED_BUFFERS@|64MB|g' -e 's|@DB_MAX_CONNECTIONS@|40|g' -e 's|@DB_WORK_MEM@|4MB|g' -e 's|@DB_PRELOAD_LIBRARIES@|pgaudit|g' "$1"
}
# 유닛의 [Container] 줄을 podman run의 옵션으로 옮긴다. 모르는 줄이 생기면 멈춘다: 유닛과 다른 옵션으로 확인하지 않게
start_db() {
    local -a options=() command=()
    local line key value
    mkdir -p "$WORK/db"
    printf 'DB_ROLE_PREFIX=%s\nSITE=%s\n' "$PREFIX" "$SITE" >"$CONF/deploy/site.conf"
    for name in pg_hba.conf pg_ident.conf; do filled "$SERVER/deploy/db/$name.in" >"$CONF/rendered/db/$name"; done
    head -c 24 /dev/urandom | base64 | tr -d '\n' >"$WORK/super"
    while IFS= read -r line; do
        [[ -n "$line" && "$line" != \#* ]] || continue
        key="${line%%=*}"
        value="${line#*=}"
        value="${value#\"}"
        value="${value%\"}"
        case "$key" in
            ContainerName | Image | Network | Health* | Notify) ;;
            UserNS) options+=(--userns "$value") ;;
            User) options+=(--user "$value") ;;
            ReadOnly) options+=(--read-only) ;;
            Tmpfs) options+=(--tmpfs "$value") ;;
            DropCapability) options+=(--cap-drop "$value") ;;
            NoNewPrivileges) options+=(--security-opt no-new-privileges) ;;
            PidsLimit) options+=(--pids-limit "$value") ;;
            ShmSize) options+=(--shm-size "$value") ;;
            Volume) options+=(--volume "$value") ;;
            Environment) options+=(--env "$value") ;;
            Secret) options+=(--volume "$WORK/super:/run/kasl/secrets/postgres-password:ro") ;;
            # 유닛의 %%는 systemd가 %로 바꾼다. xargs가 따옴표를 풀어 낱말로 나눈다
            Exec) mapfile -t command < <(xargs printf '%s\n' <<<"${value//%%/%}") ;;
            *) fail "준비: DB 유닛에 이 실험이 모르는 줄이 있다" "$line" ;;
        esac
    done < <(filled "$SERVER/deploy/quadlet/db.container.in" | sed -e ':join' -e '/\\$/{N;s/\\\n *//;b join' -e '}' | sed -n '/^\[Container\]/,/^\[Service\]/{/^\[/d;p}')
    real rm --force --volumes "$NAME" >/dev/null 2>&1
    real run --detach --name "$NAME" --network none --security-opt label=disable --log-driver k8s-file "${options[@]}" "$IMAGE" "${command[@]}" \
        >"$OUT/start.log" 2>&1
    for _ in {1..120}; do
        # 처음 만드는 동안의 임시 서버는 TCP를 받지 않는다
        ! podman exec "$SITE-db" pg_isready --quiet --host 127.0.0.1 2>/dev/null || return 0
        sleep 1
    done
    fail "준비: DB가 뜬다" "$(real logs --tail 5 "$NAME" 2>&1)"
    exit 1
}
super() { podman exec -i "$SITE-db" psql --username=postgres --dbname="$SITE" --no-psqlrc --quiet --tuples-only --no-align --set ON_ERROR_STOP=1 "$@"; }
bootstrap() {
    kasl_bootstrap_input "$PREFIX" "$BOOTSTRAP" | super >"$OUT/bootstrap.log" 2>&1
    super >/dev/null 2>&1 <<SQL
CREATE TABLE kasl.lab_person (id int, name text);
INSERT INTO kasl.lab_person VALUES (1, 'x');
GRANT SELECT ON kasl.lab_person TO ${PREFIX}ops, ${PREFIX}app;
SQL
}
# as <계정> <kasl-db에 줄 나머지 인자…>: 그 운영자가 sudo를 거쳐 부른 것처럼
as() {
    local account="$1"
    shift
    SUDO_USER="$account" SUDO_UID="$(id -u "$account")" "$KDB" "$SITE" --reason "가입 오류 확인" "$@"
}
run() { as "$1" -- -c "$2" 2>&1; }
# 하루치 파일에 들어갈 줄: 컨테이너의 로그는 저널에 줄마다 한 항목으로 들어간다
exported() {
    real logs "$NAME" 2>&1 | jq -Rc '{MESSAGE: .}' | kasl_pgaudit_select "$SITE" "${PREFIX}ops" | jq -r .MESSAGE >"$OUT/exported.log"
}
sessions() { super --command "SELECT count(*) FROM pg_stat_activity WHERE usename = '$1'" </dev/null; }

PREFIX=""
start_db
pass "DB: 접속 허용표를 준 채 빈 데이터 폴더에서 처음 뜬다"
bootstrap
same "DB: 지금까지의 길(postgres의 소켓)로 부트스트랩한다" "$(super --command "SELECT count(*) FROM kasl.lab_person" </dev/null)" 1
same "점검: 정한 대로면 다른 것이 없다" "$(kasl_db_access_findings "$SITE" ops kim)" ""
super --command "ALTER ROLE backup PASSWORD 'lab-backup'; ALTER ROLE app PASSWORD 'lab-app'" </dev/null
tcp() { podman exec --env "PGPASSWORD=$2" "$SITE-db" psql --host=127.0.0.1 --username="$1" --dbname="$SITE" --no-psqlrc --no-password -At -c "SELECT 'in'" 2>&1 | tail -n 1; }
same "DB: 백업의 역할은 TCP와 비밀번호로 접속한다" "$(tcp backup lab-backup)" in
same "DB: 앱의 역할은 TCP와 비밀번호로 접속한다" "$(tcp app lab-app)" in

# --- 접속 -----------------------------------------------------------------------
same "접속: 운영자가 자기 이름의 역할로 조회한다" "$(as kim -- -c "\\pset format unaligned" -c "\\pset tuples_only on" -c "SELECT session_user, count(*) FROM kasl.lab_person" 2>/dev/null | tail -n 1)" "ops_kim|1"
same "접속: 계정의 -는 _로 바뀐다" "$(as lee-2 -- -c "\\pset format unaligned" -c "\\pset tuples_only on" -c "SELECT session_user" 2>/dev/null | tail -n 1)" "ops_lee_2"
has "접속: 한 번 실행은 문장을 서버 접속기록에 남긴다" "^--tag kasl-db --priority auth.notice -- user=kim site=demo role=ops_kim action=run statement=.*lab_person.* reason='가입 오류 확인'$" "$LOG"
has "접속: 끝난 것도 남긴다" "user=kim site=demo role=ops_kim action=done status=0$" "$LOG"
printf 'SET ROLE ops;\nSELECT %s\n  , count(*)\n  FROM kasl.lab_person;\n' "'multi'" | as kim >"$OUT/open.log" 2>&1
has "접속: 대화형은 열고 닫은 것을 남긴다" "action=open reason='가입 오류 확인'$" "$LOG"
has "접속: 닫은 것" "action=close status=0$" "$LOG"
exported
has "기록: 하루치 파일에 운영자의 이름으로 문장이 들어간다" "ops_kim@demo LOG:  AUDIT: SESSION,.*SELECT session_user, count" "$OUT/exported.log"
has "기록: SET ROLE ops 뒤에도 운영자의 이름으로 남는다" "ops_kim@demo LOG:  AUDIT: SESSION,.*'multi'" "$OUT/exported.log"
has "기록: 여러 줄로 쓴 문장은 나머지 줄까지 들어간다" "^	  FROM kasl.lab_person" "$OUT/exported.log"

code_of() {
    "$@" >"$OUT/refused.log" 2>&1 </dev/null
    printf '%s' "$?"
}
lines_before="$(wc -l <"$LOG")"
same "거부: sudo kasl-db(root)" "$(code_of as root -- -c "SELECT 1")" 1
has "거부: 자기 계정에서 sudo 없이 실행하라고 알린다" "운영자의 계정에서 sudo 없이" "$OUT/refused.log"
same "거부: 여러 사람이 쓰는 비상 계정" "$(code_of as rescue -- -c "SELECT 1")" 1
same "거부: kasl이 직접 부름" "$(code_of "$KDB" "$SITE" --reason 점검)" 1
same "거부: 서비스 작업 권한만 있는 운영자" "$(code_of as choi -- -c "SELECT 1")" 1
for wrong in "-U postgres" "-f /etc/passwd" "-c" "--command=x" "x"; do
    # shellcheck disable=SC2086  # 낱말로 나눈다
    same "거부: psql의 다른 인자($wrong)" "$(code_of as kim -- $wrong)" 2
done
same "거부: 사유 없음" "$(code_of env SUDO_USER=kim SUDO_UID=20001 "$KDB" "$SITE")" 2
same "거부: 63자를 넘는 역할 이름" "$( (kasl_db_operator_role "$(printf 'a%.0s' {1..39})_ops" "$(printf 'b%.0s' {1..31})") >/dev/null 2>&1; echo $?)" 1
same "거부한 것은 접속으로 남기지 않는다" "$(wc -l <"$LOG")" "$lines_before"

# --- 들어오지 못하는 길 -------------------------------------------------------------
socket() { podman exec --user "$1" "$SITE-db" psql --username="$2" --dbname="$SITE" --no-psqlrc --no-password -At -c "SELECT 'in'" 2>&1 | tail -n 1; }
while read -r user role; do
    # 거부의 까닭이 다른 것(명령이 없음 등)이면 확인한 것이 아니다
    printf '%s\n' "$(socket "$user" "$role")" >"$OUT/socket.log"
    has "소켓: 컨테이너의 $user 는 $role 이(가) 되지 못한다" "Peer authentication failed|local user with ID .* does not exist" "$OUT/socket.log"
done <<'LIST'
nobody postgres
nobody ops
nobody app
nobody migrator
nobody backup
999 ops_kim
999 app
0 ops_kim
12345 ops_kim
LIST
run kim "ALTER ROLE ops_kim PASSWORD 'lab-self'" >/dev/null
printf '%s\n' "$(tcp ops_kim lab-self)" >"$OUT/tcp.log"
has "TCP: 운영자가 스스로 비밀번호를 정해도 쓰지 못한다" "pg_hba.conf rejects" "$OUT/tcp.log"
same "점검: 비밀번호가 있는 운영자의 역할을 찾는다" "$(kasl_db_access_findings "$SITE" ops $'kim\nlee-2')" "password|ops_kim"
run kim "ALTER ROLE ops_kim SET idle_session_timeout = 0" >/dev/null
run kim "ALTER ROLE ops_kim IN DATABASE $SITE SET idle_session_timeout = 0" >/dev/null
has "접속: 다시 열면 운영자가 바꾼 설정이 되돌아온다" "15min" <(run kim "SHOW idle_session_timeout")
same "점검: 다시 열면 비밀번호가 없어진다" "$(kasl_db_access_findings "$SITE" ops $'kim\nlee-2')" ""

# --- 세션 안에서 할 수 없는 것 -----------------------------------------------------------
while IFS='|' read -r name statement expected; do
    run kim "$statement" >"$OUT/inside.log"
    has "세션 안: $name" "$expected" "$OUT/inside.log"
done <<'LIST'
고치기|INSERT INTO kasl.lab_person VALUES (2, 'y')|permission denied
기록 끄기|SET pgaudit.log = 'none'|permission denied
다음 접속의 기록 끄기|ALTER ROLE ops_kim SET pgaudit.log = 'none'|permission denied
다른 사람 되기|SET SESSION AUTHORIZATION postgres|permission denied
postgres 되기|SET ROLE postgres|permission denied
다른 운영자 되기|SET ROLE ops_lee_2|permission denied
\!로 postgres 되기|\! psql -U postgres -d demo -c "SELECT 1"|Peer authentication failed
\!로 비밀번호 파일 읽기|\! cat /run/kasl/secrets/postgres-password|Permission denied
\!로 DB 파일 읽기|\! ls /var/lib/postgresql/18|Permission denied
LIST

# --- 동시에, 끊겼을 때 ----------------------------------------------------------------
for number in 1 2 3; do run kim "SELECT pg_sleep(2), 'both$number'" >"$OUT/both$number.log" & done
run lee-2 "SELECT pg_sleep(2), 'both4'" >"$OUT/both4.log" &
wait %1 %2 %3 %4 2>/dev/null || wait
same "동시에: 같은 사람 셋과 다른 사람 하나가 함께 접속한다" "$(cat "$OUT"/both[1-4].log | grep -c '| both[1-4]$')" 4
(sleep 60 | as kim >/dev/null 2>&1) &
sleep 3
same "끊김: 입력을 기다리는 세션이 있다" "$(sessions ops_kim)" 1
pkill -KILL -f "exec --user nobody .*$NAME psql --username=ops_kim"
sleep 4
same "끊김: podman을 KILL해도 DB의 세션은 없어진다" "$(sessions ops_kim)" 0

# 쓰지 않아 DB가 끊은 psql은 저절로 다시 접속하지 못한다. psql은 터미널에서만 다시 접속을 시도하므로 터미널(python3의 pty)을 준다. 15분을 2초로
# 줄이고, 새 로그인이 닫히는 30초를 지나 다음 줄을 친다
idle() {
    SUDO_USER=kim SUDO_UID=20001 python3 -I - "$KDB" "$SITE" >"$OUT/idle.log" 2>&1 <<'PY'
import os, pty, select, sys, time

pid, terminal = pty.fork()
if pid == 0:
    os.execv(sys.argv[1], [sys.argv[1], sys.argv[2], "--reason", "점검"])


def show(seconds):
    until = time.time() + seconds
    while time.time() < until:
        if select.select([terminal], [], [], 0.2)[0]:
            try:
                os.write(1, os.read(terminal, 4096))
            except OSError:
                return


show(4)
for line, wait in (("SET idle_session_timeout = '2s';", 34), ("SELECT 'came' || 'back';", 4), ("\\q", 2)):
    try:
        os.write(terminal, (line + "\n").encode())
    except OSError:
        break
    show(wait)
os.close(terminal)
os.waitpid(pid, 0)
PY
}
idle
has "쓰지 않는 접속: DB가 세션을 끊는다" "idle-session timeout" "$OUT/idle.log"
hasnt "쓰지 않는 접속: 다음 입력 때 저절로 다시 접속하지 못한다" "cameback" "$OUT/idle.log"
has "쓰지 않는 접속: 도구를 다시 실행하면 접속된다" "came" <(run kim "SELECT 'came'")

# --- 없애기 ---------------------------------------------------------------------
run kim "ALTER DEFAULT PRIVILEGES GRANT SELECT ON TABLES TO PUBLIC" >/dev/null
(sleep 60 | as kim >/dev/null 2>&1) &
sleep 3
same "제외: 없애기 전에 세션이 있다" "$(sessions ops_kim)" 1
same "점검: 운영자가 아닌 사람의 역할을 찾는다" "$(kasl_db_access_findings "$SITE" ops lee-2)" "leftover|ops_kim"
kasl_db_operator_drop "$SITE" ops_kim >"$OUT/drop.log" 2>&1
same "제외: 역할을 없앤다" "$? $(super --command "SELECT count(*) FROM pg_roles WHERE rolname = 'ops_kim'" </dev/null)" "0 0"
same "제외: 열려 있던 세션을 끊는다" "$(sessions ops_kim)" 0
kasl_db_operator_drop "$SITE" ops_kim >/dev/null 2>&1
same "제외: 이미 없으면 아무 일도 하지 않는다" "$?" 0
super --command "ALTER ROLE ops_lee_2 CREATEDB; ALTER ROLE ops PASSWORD 'lab-shared'" </dev/null
same "점검: 읽기 밖의 권한과 함께 쓰는 비밀번호를 찾는다" "$(kasl_db_access_findings "$SITE" ops lee-2 | tr '\n' ' ')" "shared-password too-much|ops_lee_2 "
printf 'local all all trust\n' >>"$CONF/rendered/db/pg_hba.conf"
same "점검: 바뀐 접속 허용표를 찾는다" "$(kasl_db_access_findings "$SITE" ops lee-2 | head -n 1)" "rules"
filled "$SERVER/deploy/db/pg_hba.conf.in" >"$CONF/rendered/db/pg_hba.conf"

# --- 복구 -----------------------------------------------------------------------
printf 'DROP DATABASE %s WITH (FORCE);\nCREATE DATABASE %s;\n' "$SITE" "$SITE" |
    podman exec -i "$SITE-db" psql --username=postgres --dbname=postgres --no-psqlrc --quiet --set ON_ERROR_STOP=1 >"$OUT/recreate.log" 2>&1
bootstrap
has "복구: DB를 지우고 다시 만든 뒤에도 접속된다" "after-recreate" <(run lee-2 "SELECT 'after-recreate' FROM kasl.lab_person")
exported
has "복구: 그 뒤의 문장도 기록된다" "ops_lee_2@demo LOG:  AUDIT: SESSION,.*after-recreate" "$OUT/exported.log"

# --- 접두어가 ops_인 사이트 ---------------------------------------------------------------
cleanup
PREFIX=ops_
start_db
bootstrap
super --command "ALTER ROLE ops_app PASSWORD 'lab-app'; ALTER ROLE ops_app SET pgaudit.log = 'read'" </dev/null
has "접두어: 운영자의 역할 이름에 접두어가 붙는다" "ops_ops_kim" <(run kim "SELECT session_user FROM kasl.lab_person")
podman exec --env PGPASSWORD=lab-app "$SITE-db" psql --host=127.0.0.1 --username=ops_app --dbname="$SITE" --no-psqlrc --no-password -c "SELECT 'visitor' FROM kasl.lab_person" >/dev/null 2>&1
has "접두어: 앱의 역할(ops_app)도 이 실험에서는 기록된다" "ops_app@demo LOG:  AUDIT" <(real logs "$NAME" 2>&1)
exported
has "접두어: 하루치 파일에 운영자의 문장이 들어간다" "ops_ops_kim@demo LOG:  AUDIT" "$OUT/exported.log"
hasnt "접두어: 하루치 파일에 앱의 문장은 들어가지 않는다" "ops_app@|visitor" "$OUT/exported.log"
printf '%s\n' "$(socket nobody ops_app)" >"$OUT/socket.log"
has "접두어: nobody는 앱의 역할(ops_app)이 되지 못한다" "Peer authentication failed" "$OUT/socket.log"
same "접두어: 점검도 이 이름으로 본다" "$(kasl_db_access_findings "$SITE" ops_ops kim)" ""

# 새 로그인을 닫는 뒷일(31초)이 끝나기를 기다린다: 남은 프로세스를 두지 않는다
for _ in {1..80}; do
    pgrep -f "$KDB $SITE" >/dev/null || break
    sleep 0.5
done
same "뒷정리: 새 로그인을 닫고 남는 프로세스가 없다" "$(pgrep -fc "$KDB $SITE") $(super --command "SELECT rolcanlogin FROM pg_roles WHERE rolname = 'ops_ops_kim'" </dev/null)" "0 f"
echo "done"
