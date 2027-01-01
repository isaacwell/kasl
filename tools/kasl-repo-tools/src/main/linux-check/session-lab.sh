#!/bin/bash
# SSH 연결의 실험(./kasl-repo check deploy ⑬, SessionChecks). systemd로 띄운 한 번 쓰는 Ubuntu 컨테이너 안에서 root로 돈다.
# 진짜 sshd·PAM·sudo-rs·logind·사용자 systemd 위에서 배포와 복구를 하다가 단계마다 연결을 끊고, 서버에 무엇이 남는지 본다.
# 쓰지 않는 접속이 저절로 닫히는지, 실행 중인 일은 닫지 않는지도 본다.
#
# 줄마다 결과를 낸다: "ok <이름>", "FAIL <이름>: <까닭>". 끝까지 갔으면 마지막 줄이 "done"이다.
# /src: 서버 도구(읽기 전용), /lab/out: 단계별 출력.
# 가짜는 podman(이미지와 DB)과 kasl-render뿐이다. 서비스는 잠만 자는 사용자 유닛이다.
set -u
export LC_ALL=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
SITE=demo
OUT=/lab/out
KASL=/home/kasl
CONF=$KASL/.config/kasl/$SITE
STATE=$CONF/state
SRV=/srv/$SITE
DB=$SRV/fake-db
mkdir -p "$OUT" /root/keys /run/sshd

pass() { printf 'ok %s\n' "$1"; }
fail() { printf 'FAIL %s: %s\n' "$1" "${2:-}" | tr '\n' ' ' && echo; }
check() {
    local name="$1"
    shift
    if "$@" >/dev/null 2>&1; then pass "$name"; else fail "$name" "$*"; fi
}
refuse() {
    local name="$1"
    shift
    if "$@" >/dev/null 2>&1; then fail "$name" "성공하면 안 됩니다: $*"; else pass "$name"; fi
}
same() {
    if [[ "$2" == "$3" ]]; then pass "$1"; else fail "$1" "기대 '$3', 실제 '$2'"; fi
}

# --- 준비 -----------------------------------------------------------------------
groupadd kasl-operator
groupadd kasl-admin
useradd --create-home --shell /bin/bash --groups kasl-operator,kasl-admin kim
useradd --create-home --shell /usr/sbin/nologin kasl
kasl_uid="$(id -u kasl)"
cp -R /src /opt/kasl
mkdir -p /opt/kasl/share
echo 'SELECT 1;' >/opt/kasl/share/bootstrap.sql
cat >/opt/kasl/tools/kasl-render <<'SH'
#!/bin/bash
mkdir -p "$HOME/.config/kasl/$1/rendered/outbound"
echo fake >"$HOME/.config/kasl/$1/rendered/outbound/haproxy.cfg"
SH
cat >/usr/local/bin/podman <<'SH'
#!/bin/bash
# 가짜 podman: DB의 상태는 파일 하나(absent, empty, full)다. 받은 명령을 적는다
db=/srv/demo/fake-db
printf '%s\n' "$*" >>/srv/demo/podman.log
case "$1 $2" in
    "image inspect") echo "sha256:$(printf 'a%.0s' {1..64})" ;;
    "run --rm")
        [[ "$*" != *kasl-restore-*-restic* ]] || {
            mkdir -p /srv/demo/backup/restore/data/data/{db,uploads}
            echo dump >/srv/demo/backup/restore/data/data/db/demo-20261227T010203Z.dump
            sleep 1
        }
        ;;
    "exec -i")
        case "$*" in
            *pg_restore*) cat >/dev/null && sleep 3 && echo full >"$db" ;;
            *"FROM pg_database"*) if [[ "$(cat "$db")" == absent ]]; then echo 0; else echo 1; fi ;;
            *"FROM pg_tables"*) if [[ "$(cat "$db")" == full ]]; then echo 12; else echo 0; fi ;;
            *installed_rank*) echo "1 / 1" ;;
            *information_schema.tables*) echo 3 ;;
            *--dbname=postgres*) cat >/dev/null && echo absent >"$db" && sleep 1 && echo empty >"$db" ;;
            *--command*) ;;
            *) cat >/dev/null ;;
        esac
        ;;
esac
exit 0
SH
chown -R root:root /opt/kasl
chmod 755 /usr/local/bin/podman /opt/kasl/tools/kasl-render
install -m 0440 /src/host/etc/sudoers-kasl /etc/sudoers.d/kasl
# 복구는 sudo 비밀번호를 묻는다. 비밀번호를 치는 것은 ⑫가 본다: 여기서는 묻지 않게 한다
echo 'kim ALL=(kasl) NOPASSWD: /opt/kasl/restore' >/etc/sudoers.d/zz-lab
for tool in /opt/kasl/tools/* /opt/kasl/restore; do ln -s "$tool" "/usr/local/bin/${tool##*/}"; done

mkdir -p "$CONF/deploy" "$STATE" "$SRV"/{status,maint,backup,uploads} $KASL/.config/systemd/user
printf 'SITE=%s\nSITE_DOMAIN=demo.example.kr\n' "$SITE" >"$CONF/deploy/site.conf"
printf 'R2_ENDPOINT=https://r2.example\nR2_BACKUP_BUCKET=backup\nRESTIC_REPO_PREFIX=demo\n' >"$CONF/server.conf"
unit() { printf '[Unit]\nDescription=%s\n%s\n[Service]\nType=%s\nExecStart=%s\n' "$1" "${4:-}" "$2" "$3" >"$KASL/.config/systemd/user/$SITE-$1.service"; }
for name in app db outbound; do unit "$name" exec "/bin/sleep infinity"; done
unit predeploy-dump oneshot "/bin/sh -c 'sleep 1; echo dump >>$SRV/dumps'"
unit migrate oneshot "/bin/sh -c 'sleep 3; test ! -e $SRV/fail-migrate'" "Conflicts=$SITE-app.service"
chown -R kasl:kasl $KASL "$SRV"
loginctl enable-linger kasl
user_systemctl() { runuser -u kasl -- env "XDG_RUNTIME_DIR=/run/user/$kasl_uid" systemctl --user "$@"; }
for _ in {1..60}; do
    [[ ! -S /run/user/$kasl_uid/bus ]] || break
    sleep 0.5
done
check "준비: 서비스 사용자의 systemd가 뜬다" user_systemctl daemon-reload

ssh-keygen -q -t ed25519 -N '' -f /root/keys/kim
install -d -m 0700 -o kim -g kim ~kim/.ssh
install -m 0600 -o kim -g kim /root/keys/kim.pub ~kim/.ssh/authorized_keys
systemctl restart ssh
SSH=(ssh -i /root/keys/kim -o IdentitiesOnly=yes -o BatchMode=yes -o StrictHostKeyChecking=no
    -o UserKnownHostsFile=/dev/null -o LogLevel=ERROR)
same "준비: SSH로 접속된다" "$("${SSH[@]}" kim@127.0.0.1 id -un 2>&1 </dev/null)" kim

reset_site() {
    find "$STATE" "$SRV/maint" -type f -delete
    rm -f "${SRV:?}/fail-migrate" "${SRV:?}/dumps" "${SRV:?}/podman.log"
    echo "IMAGE_APP=localhost/$SITE:1" >"$STATE/release.env"
    echo "IMAGE_APP=localhost/$SITE:0" >"$STATE/release.prev.env"
    echo full >"$DB"
    chown kasl:kasl "$STATE/release.env" "$STATE/release.prev.env" "$DB"
    user_systemctl reset-failed
    user_systemctl start "$SITE-db" "$SITE-app"
}
working() { pgrep -u kasl -f '/opt/kasl/(tools/kasl-deploy (run|rollback)|restore recover)'; }
settle() {
    local _
    sleep 1
    for _ in {1..60}; do
        working >/dev/null || return 0
        sleep 0.5
    done
    return 1
}
site_state() {
    printf 'app=%s maint=%s image=%s deployed=%s' "$(user_systemctl is-active "$SITE-app")" \
        "$([[ -e $SRV/maint/on ]] && echo on || echo off)" "$(sed 's/.*://' "$STATE/release.env")" \
        "$(cat "$STATE/deployments.jsonl" 2>/dev/null | grep -c '"kind":"deploy"')"
}
drop_network() {
    nft add table inet lab
    nft 'add chain inet lab cut { type filter hook input priority 0; }'
    nft 'add rule inet lab cut tcp dport 22 drop'
    nft 'add rule inet lab cut tcp sport 22 drop'
}
# cut_at <방법: close|drop> <이 글이 나오면> <출력 이름> <서버 명령>: 터미널을 연 SSH로 실행하다가 그 자리에서 연결을 끊고 서버가 조용해지기를 기다린다
#   close: SSH 클라이언트가 죽는다(PC가 꺼짐, 창을 닫음). drop: 패킷이 사라진다(VPN이 끊김). 서버는 한참 뒤에야 안다(컨테이너의 tcp_retries2=3)
cut_at() {
    local how="$1" text="$2" log="$OUT/$3.log" client _
    : >"$log"
    "${SSH[@]}" -tt kim@127.0.0.1 "$4" >"$log" 2>&1 </dev/null &
    client=$!
    for _ in {1..200}; do
        ! grep -qF -- "$text" "$log" || break
        sleep 0.1
    done
    grep -qF -- "$text" "$log" || fail "끊을 자리가 나오지 않는다: $3" "$(tail -n 3 "$log")"
    sleep 0.3
    if [[ "$how" == close ]]; then
        kill -KILL "$client"
    else
        drop_network
        # 서버가 끊긴 것을 알아챌 때까지(sshd의 세션이 끝난다) 기다린다
        for _ in {1..120}; do
            pgrep -u kim sshd >/dev/null || break
            sleep 0.5
        done
        refuse "끊김: 서버의 sshd가 연결을 닫았다($3)" pgrep -u kim sshd
        nft delete table inet lab
        kill -KILL "$client" 2>/dev/null
    fi
    wait "$client" 2>/dev/null
    settle || fail "끊김: 서버의 작업이 끝나지 않는다($3)" "$(working | tr '\n' ' ')"
}
RUN="sudo -u kasl -H /opt/kasl/tools/kasl-deploy run $SITE localhost/$SITE:2"

# --- 배포 -----------------------------------------------------------------------
reset_site
"${SSH[@]}" -tt kim@127.0.0.1 "$RUN" >"$OUT/deploy.log" 2>&1 </dev/null
same "배포: 끊기지 않으면 끝까지 간다" "$? $(site_state)" "0 app=active maint=on image=2 deployed=1"
check "배포: 마지막 줄까지 화면에 나온다" grep -q "kasl-deploy rollback $SITE" "$OUT/deploy.log"
check "배포: 출력이 서버의 기록에도 남는다" grep -q "kasl-deploy rollback $SITE" "$STATE/deploy.log"
same "배포: 기록은 서비스 사용자만 읽는다" "$(stat -c '%U %a' "$STATE/deploy.log")" "kasl 600"

for step in 1 2 3 4; do
    reset_site
    cut_at close "[$step/6]" "deploy-close-$step" "$RUN"
    same "배포: [$step/6]에서 끊겨도 새 앱까지 간다" "$(site_state)" "app=active maint=on image=2 deployed=1"
done
"${SSH[@]}" kim@127.0.0.1 "kasl-deploy status $SITE" >"$OUT/status.log" 2>&1 </dev/null
check "배포: 다시 접속하면 끝난 배포의 출력을 본다" grep -q "문제가 있으면 직전 이미지로 되돌립니다" "$OUT/status.log"
refuse "배포: 끝났으면 실행 중이라고 하지 않는다" grep -q "지금 배포나 복구가 실행 중" "$OUT/status.log"

reset_site
cut_at drop "[3/6]" deploy-drop "$RUN"
same "배포: VPN이 끊겨도(패킷이 사라져도) 새 앱까지 간다" "$(site_state)" "app=active maint=on image=2 deployed=1"

reset_site
touch "$SRV/fail-migrate"
cut_at close "[3/6]" deploy-fail "$RUN"
same "배포: 끊긴 채 스키마 변경이 실패해도 직전 이미지로 앱을 띄운다" "$(site_state)" "app=active maint=on image=1 deployed=0"
check "배포: 그 실패가 기록에 남는다" grep -q "배포에 실패했습니다(스키마 변경)" "$STATE/deploy.log"

reset_site
"${SSH[@]}" -tt kim@127.0.0.1 "$RUN" >"$OUT/first.log" 2>&1 </dev/null &
first=$!
for _ in {1..100}; do
    ! grep -qF "[3/6]" "$OUT/first.log" || break
    sleep 0.1
done
kill -KILL "$first"
sleep 0.5
"${SSH[@]}" kim@127.0.0.1 "kasl-deploy status $SITE" >"$OUT/status-running.log" 2>&1 </dev/null
check "겹침: 끊긴 배포가 실행 중이라고 알린다" grep -q "지금 배포나 복구가 실행 중" "$OUT/status-running.log"
refuse "겹침: 끊긴 배포가 도는 동안 다시 배포하지 못한다" "${SSH[@]}" -n kim@127.0.0.1 "$RUN"
refuse "겹침: 끊긴 배포가 도는 동안 복구하지 못한다" "${SSH[@]}" -n kim@127.0.0.1 "restore recover $SITE --reason 점검"
settle
same "겹침: 앞의 배포는 그대로 끝난다" "$(site_state)" "app=active maint=on image=2 deployed=1"

reset_site
cut_at close "점검 모드를 활성화했습니다" rollback "sudo -u kasl -H /opt/kasl/tools/kasl-deploy rollback $SITE"
same "되돌리기: 끊겨도 끝까지 간다" "$(site_state)" "app=active maint=on image=0 deployed=0"

# --- 복구 -----------------------------------------------------------------------
RECOVER="restore recover $SITE --reason 점검"
recovered() { printf 'db=%s passwords=%s data=%s dumps=%s' "$(cat "$DB")" "$(grep -c "$SITE-db-passwords" "$SRV/podman.log")" \
    "$([[ -e $SRV/backup/restore/data ]] && echo left || echo none)" "$(cat "$SRV/dumps" 2>/dev/null | grep -c .)"; }
for step in "[1]" "[2]" "[3]"; do
    reset_site
    cut_at close "$step" "restore-${step:1:1}" "$RECOVER"
    same "복구: ${step}에서 끊겨도 끝까지 간다" "$(recovered)" "db=full passwords=1 data=none dumps=1"
done
check "복구: 이어서 할 일이 기록에 남는다" grep -q "이어서 할 일" "$STATE/restore.log"
for before in absent empty; do
    reset_site
    echo "$before" >"$DB"
    "${SSH[@]}" -tt kim@127.0.0.1 "$RECOVER" >"$OUT/restore-$before.log" 2>&1 </dev/null
    same "복구: 앞의 복구가 DB를 비운 채 멈췄어도($before) 다시 실행하면 되고 빈 덤프를 만들지 않는다" "$? $(recovered)" "0 db=full passwords=1 data=none dumps=0"
done

# --- 쓰지 않는 접속 --------------------------------------------------------------
# server-setup이 놓는 것과 같은 파일·같은 줄을 놓되 15분을 2초로 줄인다(놓는 것 자체와 값은 ⑪이 본다)
eval "$(grep '^KASL_IDLE_' /opt/kasl/lib/common.sh)"
sed -i 's/TMOUT=900/TMOUT=2/' /opt/kasl/host/etc/idle-timeout.sh
install -m 0644 /opt/kasl/host/etc/idle-timeout.sh "$KASL_IDLE_FILE"
printf '%s\n' "$KASL_IDLE_BASHRC_LINE" >>/etc/bash.bashrc
useradd --create-home --shell /bin/bash rescue
install -d -m 0700 -o rescue -g rescue ~rescue/.ssh
install -m 0600 -o rescue -g rescue /root/keys/kim.pub ~rescue/.ssh/authorized_keys
echo 'kim ALL=(ALL) NOPASSWD: ALL' >>/etc/sudoers.d/zz-lab
# typed <이름> <계정> <서버 명령, 없으면 빈 글> [입력 줄…]: 터미널을 연 SSH에 줄을 치고 그 뒤로는 아무것도 치지 않는다. 스스로 닫히면 성공이다
# shellcheck disable=SC2016
typed() {
    local name="$1" account="$2" command="$3"
    shift 3
    timeout 30 "${SSH[@]}" -tt "$account@127.0.0.1" ${command:+"$command"} >"$OUT/idle-$name.log" 2>&1 < <((($# == 0)) || printf '%s\n' "$@"; exec sleep 40)
    [[ $? != 124 ]]
}
check "쓰지 않는 접속: 로그인 셸이 닫히고 SSH가 끝난다" typed login kim ""
check "쓰지 않는 접속: 비상 계정의 셸도 닫힌다" typed rescue rescue ""
check "쓰지 않는 접속: root 셸(sudo -i)도 닫힌다" typed sudo-i kim "sudo -i"
check "쓰지 않는 접속: root 셸(sudo bash)도 닫힌다" typed sudo-bash kim "sudo bash"
check "쓰지 않는 접속: kasl-shell의 셸도 닫힌다" typed kasl-shell kim "kasl-shell --reason 점검"
check "쓰지 않는 접속: kasl-shell의 프롬프트로 kasl임을 안다" grep -q '\[kasl@' "$OUT/idle-kasl-shell.log"
for name in login rescue sudo-i sudo-bash kasl-shell; do
    check "쓰지 않는 접속: 시간이 지나 닫혔다고 알린다($name)" grep -q 'timed out waiting for input' "$OUT/idle-$name.log"
done
check "쓰지 않는 접속: 풀려고 해도 닫힌다" typed keep kim "" 'unset TMOUT' 'TMOUT=0' 'echo "still=$TMOUT"'
check "쓰지 않는 접속: 셸 안에서 값을 바꾸지 못한다" grep -q '^still=2' "$OUT/idle-keep.log"
typed busy kim "" 'sleep 6; echo "fin""ished"'
check "쓰지 않는 접속: 명령이 도는 동안은 닫지 않는다" grep -q '^finished' "$OUT/idle-busy.log"
typed child kim "" 'echo "exported=$(env | grep -c TMOUT)"'
check "쓰지 않는 접속: 셸에서 부른 명령에는 값이 넘어가지 않는다" grep -q '^exported=0' "$OUT/idle-child.log"
reset_site
typed deploy kim "" "$RUN"
same "쓰지 않는 접속: 셸에서 친 배포가 끝까지 간다" "$(site_state)" "app=active maint=on image=2 deployed=1"
slow() { sleep 5; echo "$1"; }
same "쓰지 않는 접속: 셸을 열지 않는 SSH 명령은 끊지 않는다" "$("${SSH[@]}" -n kim@127.0.0.1 'sleep 5; echo finished' 2>&1)" finished
same "쓰지 않는 접속: SSH 명령이 입력을 기다려도 끊지 않는다" "$(slow late | "${SSH[@]}" kim@127.0.0.1 'read -r line; echo "got=$line"' 2>&1)" "got=late"
same "쓰지 않는 접속: 표준 입력으로 보낸 스크립트를 끊지 않는다" "$(slow 'echo finished' | "${SSH[@]}" kim@127.0.0.1 'bash -s' 2>&1)" finished
echo done
