#!/bin/bash
# 운영자 계정의 실험(./kasl-repo check deploy ⑫, OperatorChecks). systemd로 띄운 한 번 쓰는 Ubuntu 컨테이너 안에서 root로 돈다.
# 서버 생성 스크립트(user-data.sh)를 그대로 실행한 뒤 진짜 sshd·PAM·sudo-rs·logind·journald로 추가 → 접속 → 변경 → 제외를 해 본다.
#
# 줄마다 결과를 낸다: "ok <이름>", "FAIL <이름>: <까닭>", "skip <이름>: <까닭>". 끝까지 갔으면 마지막 줄이 "done"이다.
# /src: 서버 도구(읽기 전용), /lab: 사이트 설정(conf)과 단계별 출력(out).
# 가짜는 apt-get, 하드웨어 보안 키(도구에는 형식이 맞는 sk 공개 키를 주고 접속할 때 일반 키로 바꿔 끼운다), WireGuard 커널 모듈이 없을 때의 wg뿐이다.
set -u
export LC_ALL=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
OUT=/lab/out
SITE="${LAB_SITE:?}"
HISTORY=/var/lib/kasl-operators/history.jsonl
WG_CONF=/etc/wireguard/wg0.conf
OPERATORS=/opt/kasl/server/server-operators
mkdir -p "$OUT" /root/keys

pass() { printf 'ok %s\n' "$1"; }
fail() { printf 'FAIL %s: %s\n' "$1" "${2:-}" | tr '\n' ' ' && echo; }
# check <이름> <명령 …>: 성공해야 한다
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
# as <실행한 계정> <출력 이름> <인자 …>: sudo로 부른 것처럼 server-operators를 실행한다. 종료 코드는 code에 둔다
as() {
    local actor="$1" log="$OUT/$2.log"
    shift 2
    code=0
    SUDO_USER="$actor" SUDO_UID="$(id -u "$actor")" "$OPERATORS" "$@" >"$log" 2>&1 </dev/null || code=$?
}
expect_code() {
    if [[ "$code" == "$2" ]]; then pass "$1"; else fail "$1" "종료 코드 $code(기대 $2): $(tail -n 3 "$OUT/$3.log")"; fi
}
records() { jq -nrR --arg account "$1" --arg action "$2" '[inputs | fromjson? | select(.account == $account and .action == $action)] | length' "$HISTORY"; }
sk_key() {
    python3 - "$1" <<'PY'
import base64, hashlib, struct, sys
pack = lambda b: struct.pack(">I", len(b)) + b
print("sk-ssh-ed25519@openssh.com", base64.b64encode(pack(b"sk-ssh-ed25519@openssh.com") + pack(hashlib.sha256(sys.argv[1].encode()).digest()) + pack(b"ssh:")).decode(), "lab")
PY
}
wg_key() { wg genkey | wg pubkey; }
# 등록한 sk 키 대신 접속에 쓸 일반 키를 끼운다
swap_key() {
    [[ -e /root/keys/$1 ]] || ssh-keygen -q -t ed25519 -N '' -f "/root/keys/$1"
    cat "/root/keys/$1.pub" >"/etc/ssh/kasl-keys/$1"
}
login() {
    local account="$1"
    shift
    ssh -n -i "/root/keys/$account" -o IdentitiesOnly=yes -o BatchMode=yes -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null \
        -o ConnectTimeout=5 -o LogLevel=ERROR "$account@10.88.3.1" "$@"
}
temporary_of() { sed -n '/임시 sudo 비밀번호/{n;s/^ *//;p}' "$OUT/$1.log"; }

# 터미널에서 묻고 답하기: drive <출력> <명령> <정규식> <답> …
cat >/root/drive.py <<'PY'
import os, pty, re, select, sys, time
log, command, steps = sys.argv[1], sys.argv[2], sys.argv[3:]
pid, fd = pty.fork()
if pid == 0:
    os.execvp("bash", ["bash", "-c", command])
seen, mark, end = b"", 0, time.time() + 40
while time.time() < end:
    if steps and re.search(steps[0].encode(), seen[mark:]):
        mark = len(seen)
        time.sleep(0.2)
        os.write(fd, steps[1].encode() + b"\n")
        steps = steps[2:]
    if select.select([fd], [], [], 0.3)[0]:
        try:
            data = os.read(fd, 4096)
        except OSError:
            break
        if not data:
            break
        seen += data
else:
    os.kill(pid, 9)
open(log, "wb").write(seen)
_, status = os.waitpid(pid, 0)
sys.exit(os.waitstatus_to_exitcode(status) if not steps else 90)
PY
drive() { python3 /root/drive.py "$@"; }

# --- 준비 -----------------------------------------------------------------------
printf '#!/bin/sh\nexit 0\n' >/usr/local/sbin/apt-get
chmod 755 /usr/local/sbin/apt-get
kernel_wg=1
if [[ "${LAB_FAKE_WG:-}" == 1 ]] || ! ip link add wgprobe type wireguard 2>/dev/null; then
    kernel_wg=0
    # 설정 파일을 다루는 부분은 가짜 wg로도 모두 본다. 실행 중인 상태는 마지막으로 받은 파일로 흉내 낸다
    cat >/usr/local/sbin/wg <<'WG'
#!/bin/bash
state=/run/lab-wg.conf
case "$1 ${3:-}" in
    "syncconf "*) cat "$3" >"$state" ;;
    "show public-key") sed -n 's/^PrivateKey = //p' "$state" | /usr/bin/wg pubkey ;;
    "show allowed-ips") awk '/^PublicKey/ {key = $3} /^AllowedIPs/ {print key "\t" $3}' "$state" ;;
    *) exec /usr/bin/wg "$@" ;;
esac
WG
    chmod 755 /usr/local/sbin/wg
    mkdir -p /etc/systemd/system/wg-quick@.service.d
    printf '[Service]\nExecStart=\nExecStart=/bin/bash -c "wg-quick strip %%i | /usr/local/sbin/wg syncconf %%i /dev/stdin; ip address add 10.88.3.1/24 dev lo"\nExecStop=\n' \
        >/etc/systemd/system/wg-quick@.service.d/lab.conf
    systemctl daemon-reload
else
    ip link delete wgprobe
fi
useradd --create-home --shell /bin/bash ubuntu 2>/dev/null
install -d -m 0700 -o ubuntu -g ubuntu /home/ubuntu/.ssh
sk_key ubuntu >/home/ubuntu/.ssh/authorized_keys
chown ubuntu: /home/ubuntu/.ssh/authorized_keys
mkdir -p /run/sshd

# --- 서버 생성 스크립트 ----------------------------------------------------------
fill_user_data() {
    sed -e "s|^FIRST_OPERATOR=.*|FIRST_OPERATOR=\"$1\"|" -e "s|^FIRST_OPERATOR_SSH_KEY=.*|FIRST_OPERATOR_SSH_KEY=\"$2\"|" \
        -e "s|^FIRST_OPERATOR_WG_KEY=.*|FIRST_OPERATOR_WG_KEY=\"$3\"|" -e "s|^SERVER_NUMBER=.*|SERVER_NUMBER=\"$4\"|" \
        /src/server/user-data.sh >/root/user-data.sh
}
kim_wg="$(wg_key)"
bad_values() {
    local name="$1"
    shift
    fill_user_data "$@"
    rm -f /root/kasl-user-data-error.txt
    # sh로 실행해도(클라우드가 자기 스크립트를 앞에 붙인 때) 본문은 bash로 돌고 이유를 남긴다
    sh /root/user-data.sh >"$OUT/user-data-bad.log" 2>&1
    if [[ $? -eq 1 && -s /root/kasl-user-data-error.txt && ! -e /etc/ssh/sshd_config.d/10-kasl.conf && ! -e /etc/sudoers.d/kasl &&
        ! -e $WG_CONF ]] && ! getent group kasl-operator >/dev/null; then
        pass "$name"
    else
        fail "$name" "$(tail -n 2 "$OUT/user-data-bad.log")"
    fi
}
bad_values "생성 스크립트: 값을 채우지 않으면 아무것도 바꾸지 않는다" "" "" "" ""
bad_values "생성 스크립트: 여러 사람이 함께 쓰는 이름을 거부한다" admin "$(sk_key kim)" "$kim_wg" 3
bad_values "생성 스크립트: 이미 있는 계정의 이름을 거부한다" ubuntu "$(sk_key kim)" "$kim_wg" 3
bad_values "생성 스크립트: 하드웨어 보안 키가 아닌 공개 키를 거부한다" kim "ssh-ed25519 AAAA kim" "$kim_wg" 3
bad_values "생성 스크립트: 내용이 틀린 보안 키를 거부한다" kim "sk-ssh-ed25519@openssh.com AAAA kim" "$kim_wg" 3
bad_values "생성 스크립트: 틀린 WireGuard 키를 거부한다" kim "$(sk_key kim)" "채운다" 3
bad_values "생성 스크립트: 틀린 서버 번호를 거부한다" kim "$(sk_key kim)" "$kim_wg" 300
fill_user_data kim "$(sk_key kim)" "$kim_wg" 3
# 중간에 실패하면(패키지를 받지 못한 때 등) 어디서 멈췄는지 남긴다
rm -f /root/kasl-user-data-error.txt
printf '#!/bin/sh\nexit 100\n' >/usr/local/sbin/apt-get
bash /root/user-data.sh >"$OUT/user-data-broken.log" 2>&1
same "생성 스크립트: 중간에 실패하면 종료 코드와 멈춘 명령을 남긴다" "$? $(grep -c '종료 코드 100): apt-get update' /root/kasl-user-data-error.txt)" "1 1"
printf '#!/bin/sh\nexit 0\n' >/usr/local/sbin/apt-get
rm -f /root/kasl-user-data-error.txt
# 클라우드가 자기 sh 스크립트를 앞에 붙인 모양으로 실행한다
{ printf '#!/bin/sh\nset -eu\necho cloud >/root/cloud-prefix\n' && cat /root/user-data.sh; } >/root/user-data-prefixed.sh
chmod 0700 /root/user-data-prefixed.sh
/root/user-data-prefixed.sh >"$OUT/user-data.log" 2>&1
same "생성 스크립트: 앞에 sh 스크립트가 붙어도 끝까지 실행된다" "$? $(cat /root/cloud-prefix)" "0 cloud"
same "생성 스크립트: 끝나면 오류 파일과 임시 파일이 없다" "$(find /root -maxdepth 1 -name 'kasl-user-data*' | wc -l)" 0
private_key="$(sed -n 's/^PrivateKey = //p' "$WG_CONF")"
[[ ${#private_key} -eq 44 ]] || fail "생성 스크립트: WireGuard 서버 키" "wg0.conf에 개인 키가 없습니다"
same "생성 스크립트: 첫 운영자의 uid와 두 그룹" "$(id -u kim) $(id -nG kim)" "20000 kim kasl-operator kasl-admin"
same "생성 스크립트: 권한 부여 기록의 첫 줄" "$(jq -c '[.action, .account, .uid, .access, .by]' "$HISTORY")" '["add","kim",20000,"root","user-data"]'
for account in kim ubuntu; do
    same "생성 스크립트: $account 의 키를 읽는 자리(확인 전이라 기본 접속도 남는다)" \
        "$(sshd -T -C "user=$account,host=x,addr=10.88.3.2" | grep '^authorizedkeysfile')" "authorizedkeysfile /etc/ssh/kasl-keys/%u .ssh/authorized_keys"
done
same "생성 스크립트: 서버 공개 키를 적어 둔다" "$(grep -c "$(wg show wg0 public-key)" /root/kasl-wireguard-public-key.txt)" 1

# --- 본 설정의 접속 부분 (server-setup 전체는 ⑪이 본다) --------------------------
cp -R /src /opt/kasl
chown -R root:root /opt/kasl
useradd --create-home --shell /usr/sbin/nologin kasl
useradd --create-home --shell /bin/bash rescue
for account in kasl rescue; do
    if (($(id -u "$account") < 20000)); then pass "다른 계정은 운영자의 uid 범위 밖: $account"; else fail "다른 계정의 uid" "$account $(id -u "$account")"; fi
done
install -m 0440 /src/host/etc/sudoers-kasl /etc/sudoers.d/kasl
sed -e 's/@LISTEN_ADDRESS@//' -e 's/@DEFAULT_ALLOW_GROUPS@/rescue/' -e 's|@WG_SUBNET@|10.88.3.0/24|' /src/host/etc/sshd-kasl.conf.in \
    >/etc/ssh/sshd_config.d/10-kasl.conf
# 실험의 접속은 일반 키로 한다(먼저 읽힌 값이 이긴다)
printf 'PubkeyAcceptedAlgorithms ssh-ed25519,sk-ssh-ed25519@openssh.com\nMaxStartups 100\n' >/etc/ssh/sshd_config.d/05-lab.conf
check "sshd 설정을 받는다" sshd -t
systemctl restart ssh
printf 'kim:kim-own-password-1\n' | chpasswd
swap_key kim
same "첫 운영자가 자기 계정으로 접속한다" "$(login kim id -un 2>&1)" kim
sshd -T -C "user=kim,host=x,addr=203.0.113.1" | grep '^allowgroups' >"$OUT/outside.log"
same "WireGuard 밖에서는 rescue만 받는다" "$(cat "$OUT/outside.log")" "allowgroups rescue"

# --- 추가 -----------------------------------------------------------------------
lee_wg="$(wg_key)"
as kim add-lee add lee --person 이서비스 --access service --ssh-key "$(sk_key lee)" --wg-key "$lee_wg" --reason "운영 담당 입사"
expect_code "추가: 서비스 작업 운영자" 0 add-lee
same "추가: 그룹과 uid" "$(id -u lee) $(id -nG lee)" "20001 lee kasl-operator"
check "추가: 새 운영자에게 보낼 WireGuard 설정이 나온다" grep -qx '    Address = 10.88.3.3/32' "$OUT/add-lee.log"
check "추가: 서버의 공개 키가 나온다" grep -qF "PublicKey = $(wg show wg0 public-key)" "$OUT/add-lee.log"
check "추가: 접속과 서버 등록 명령이 나온다" grep -qx '    ./kasl ops add server --from-server lee@10.88.3.1' "$OUT/add-lee.log"
refuse "추가: 서비스 작업 운영자에게는 비밀번호가 없다" grep -q '임시 sudo 비밀번호' "$OUT/add-lee.log"
check "추가: 서비스 작업 권한도 개인정보와 비밀 값에 접근할 수 있다고 알린다" grep -q "개인정보와 비밀 값에 접근할 수 있습니다" "$OUT/add-lee.log"
check "추가: 실행 중인 WireGuard에도 들어간다" grep -qF "$lee_wg" <(wg show wg0 allowed-ips)
same "추가: 서버의 WireGuard 키는 그대로다" "$(sed -n 's/^PrivateKey = //p' "$WG_CONF")" "$private_key"
swap_key lee
same "추가: 접속된다" "$(login lee id -un 2>&1)" lee
check "서비스 작업: kasl 도구를 비밀번호 없이 부른다" grep -q '사용법\|usage\|사이트' <(login lee 'sudo -n -u kasl /opt/kasl/tools/kasl-status' 2>&1)
for forbidden in "true" "/opt/kasl/server/server-operators list" "-u kasl /opt/kasl/tools/kasl-shell $SITE" "-u kasl /bin/bash -c true" \
    "KASL_CONF_ROOT=/tmp/x -u kasl /opt/kasl/tools/kasl-status $SITE" "-u root /opt/kasl/tools/kasl-status $SITE"; do
    if ! login lee "sudo -n $forbidden" >"$OUT/forbidden.log" 2>&1 && grep -qi 'sudo' "$OUT/forbidden.log"; then pass "서비스 작업: 거부 sudo $forbidden"; else fail "서비스 작업: sudo $forbidden" "$(head -n 2 "$OUT/forbidden.log")"; fi
done

as kim add-park add park --person 박루트 --access root --ssh-key "$(sk_key park)" --wg-key "$(wg_key)" --reason "교대 담당" --approved-by 김대표
expect_code "추가: root 작업 운영자" 0 add-park
park_temporary="$(temporary_of add-park)"
same "추가: 임시 비밀번호는 한 번만 나온다" "${#park_temporary} $(grep -cF -- "$park_temporary" "$OUT/add-park.log")" "23 1"
same "기록: 사람·승인자·사유·실행자" "$(jq -c 'select(.account == "park") | [.person, .approved_by, .reason, .by, .access]' "$HISTORY")" \
    '["박루트","김대표","교대 담당","kim","root"]'
swap_key park
ssh_park="ssh -tt -i /root/keys/park -o IdentitiesOnly=yes -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o LogLevel=ERROR park@10.88.3.1"
refuse "root 작업: 임시 비밀번호를 바꾸기 전에는 명령을 실행하지 못한다" login park true
same "root 작업: 그때 sshd는 셸을 띄우지 않고 1로 끊는다(운영자 PC의 명령이 이것으로 원인을 가린다)" "$(login park 'echo SHELL=ran' 2>/dev/null; echo $?)" 1
drive "$OUT/first-login.log" "$ssh_park" '[Cc]urrent.*: ' "$park_temporary" '[Nn]ew.*: ' 'Park-own-word-77' '[Rr]etype.*: ' 'Park-own-word-77' >/dev/null
same "root 작업: 첫 접속에서 새 비밀번호를 정한다" "$(passwd --status park | awk '{print $2, ($3 == "1970-01-01" ? "temporary" : "changed")}')" "P changed"
drive "$OUT/park-sudo.log" "$ssh_park 'sudo /opt/kasl/server/server-operators list'" '[Pp]assword.*: ' 'Park-own-word-77'
same "root 작업: 자기 비밀번호로 server-operators를 실행한다" "$?" 0
check "목록: 사람 이름과 권한이 나온다" grep -q '박루트' "$OUT/park-sudo.log"

# --- 거부 -----------------------------------------------------------------------
new_key="$(sk_key new)"
new_wg="$(wg_key)"
add_new() { as kim "$1" add "$2" --person 새사람 --access service --ssh-key "$3" --wg-key "$4" --reason 점검; }
before="$(cat /etc/passwd /etc/group "$WG_CONF" "$HISTORY" | sha256sum)"
add_new refuse root "$new_key" "$new_wg" && expect_code "거부: 시스템 계정의 이름" 2 refuse
add_new refuse Kim "$new_key" "$new_wg" && expect_code "거부: 형식에 맞지 않는 이름" 2 refuse
add_new refuse lee "$new_key" "$new_wg" && expect_code "거부: 이미 있는 운영자" 1 refuse
add_new refuse new "$(sk_key lee-copy)" "$lee_wg" && expect_code "거부: 다른 사람의 WireGuard 키" 2 refuse
add_new refuse new "restrict,pty $new_key" "$new_wg" && expect_code "거부: 옵션이 붙은 SSH 키" 2 refuse
add_new refuse new "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" "$new_wg" && expect_code "거부: 하드웨어 보안 키가 아닌 SSH 키" 2 refuse
add_new refuse new "$new_key"$'\n'"$new_key" "$new_wg" && expect_code "거부: 두 줄짜리 SSH 키" 2 refuse
for hidden in $'\xE2\x80\xAE' $'\xE2\x81\xA6' $'\xE2\x80\x8B' $'\xD8\x9C'; do
    as kim refuse add new --person "김${hidden}첫" --access service --ssh-key "$new_key" --wg-key "$new_wg" --reason 점검
    expect_code "거부: 방향을 바꾸거나 보이지 않는 글자가 든 이름 $(printf '%s' "$hidden" | od -An -tx1 | tr -d ' ')" 2 refuse
done
as kim refuse add new --person 새사람 --access service --ssh-key "$new_key" --wg-key "$new_wg" --reason $'사\xE2\x80\xAE유'
expect_code "거부: 방향을 바꾸는 글자가 든 사유" 2 refuse
as kim refuse add new --person 새사람 --access service --ssh-key "$new_key" --wg-key "$new_wg"
expect_code "거부: 사유가 없으면 추가하지 않는다" 2 refuse
as rescue refuse add new --person 새사람 --access service --ssh-key "$new_key" --wg-key "$new_wg" --reason 점검
expect_code "거부: 여러 사람이 쓰는 계정은 실제 사람 없이 추가하지 못한다" 2 refuse
as rescue refuse remove lee --reason 점검 --yes
expect_code "거부: 여러 사람이 쓰는 계정은 실제 사람 없이 제외하지 못한다" 2 refuse
as kim refuse remove kim --reason 점검 --yes
expect_code "거부: 자기 자신은 제외하지 못한다" 1 refuse
as kim refuse change kim --access service --reason 점검
expect_code "거부: 자기 자신의 권한은 줄이지 못한다" 1 refuse
as kim refuse remove lee --reason 점검
expect_code "거부: 터미널이 아니면 --yes 없이 제외하지 않는다" 2 refuse
as kim refuse key remove lee "$(ssh-keygen -l -f /etc/ssh/kasl-keys/lee | awk '{print $2}')" --reason 점검
expect_code "거부: 마지막 SSH 키는 빼지 못한다" 1 refuse
as kim refuse key remove lee "$lee_wg" --reason 점검
expect_code "거부: 마지막 WireGuard 키는 빼지 못한다" 1 refuse
as kim refuse password lee --reason 점검
expect_code "거부: 서비스 작업 운영자의 비밀번호는 정하지 않는다" 1 refuse
same "거부한 명령은 계정·WireGuard·기록을 바꾸지 않았다" "$(cat /etc/passwd /etc/group "$WG_CONF" "$HISTORY" | sha256sum)" "$before"

# --- 터미널에서 묻기 --------------------------------------------------------------
drive "$OUT/ask.log" "SUDO_USER=rescue SUDO_UID=$(id -u rescue) $OPERATORS add choi" '실행하는 사람의 이름.*(\n|.)*> ' 홍길동 '사용할 사람의 이름(\n|.)*> ' 최질문 \
    '권한을 입력(\n|.)*> ' admin '다시|입력하세요(\n|.)*> ' service 'SSH 공개 키(\n|.)*> ' "$(sk_key choi)" 'WireGuard 공개 키(\n|.)*> ' "$(wg_key)" \
    '사유를 입력(\n|.)*> ' "야간 담당" '승인한 사람(\n|.)*> ' ""
same "묻기: 빠진 값을 차례로 물어 추가한다" "$?" 0
check "묻기: 사유를 묻는 근거를 함께 보인다" grep -q '제5조 제3항' "$OUT/ask.log"
same "기록: 여러 사람이 쓰는 계정으로 실행한 사람" "$(jq -r 'select(.account == "choi") | .by + " " + .person' "$HISTORY")" "rescue(홍길동) 최질문"

# --- 키와 권한의 변경 ------------------------------------------------------------
as kim key-add key add lee --ssh-key "$(sk_key lee-spare)" --label spare --reason "예비 키"
expect_code "키: SSH 키를 더한다" 0 key-add
same "키: 두 개가 된다" "$(wc -l </etc/ssh/kasl-keys/lee)" 2
as kim refuse key add park --ssh-key "$(sk_key lee-spare)" --reason 점검
expect_code "거부: 다른 사람의 SSH 키" 2 refuse
as kim key-remove key remove lee "$(ssh-keygen -l -f - <<<"$(sk_key lee-spare)" | awk '{print $2}')" --reason "예비 키 분실"
expect_code "키: SSH 키를 뺀다" 0 key-remove
same "키: 남은 키로 접속된다" "$(login lee id -un 2>&1)" lee
lee_wg2="$(wg_key)"
as kim wg-add key add lee --wg-key "$lee_wg2" --label laptop --reason "새 PC"
expect_code "키: WireGuard 키를 더한다" 0 wg-add
check "키: 새 PC의 설정이 나온다" grep -q 'Address = 10.88.3.6/32' "$OUT/wg-add.log"
before="$(cat "$WG_CONF" /etc/ssh/kasl-keys/lee "$HISTORY" | grep . | sha256sum)"
for value in "\"$lee_wg\"" "$lee_wg " "$lee_wg"$'\r' "\"$(ssh-keygen -l -f /etc/ssh/kasl-keys/lee | awk '{print $2}')\""; do
    as kim refuse key remove lee "$value" --reason 점검
    expect_code "거부: 따옴표나 빈칸이 붙은 키는 빼지 않는다" 2 refuse
done
# 기록하지 못하면(sync 실패) 더한 키를 되돌린다
printf '#!/bin/sh\nexit 1\n' >/usr/local/sbin/sync
chmod 755 /usr/local/sbin/sync
as kim refuse key add lee --ssh-key "$(sk_key lee-unrecorded)" --reason 점검
expect_code "키: 기록하지 못하면 SSH 키를 더하지 않는다" 1 refuse
as kim refuse key add lee --wg-key "$(wg_key)" --reason 점검
expect_code "키: 기록하지 못하면 WireGuard 키를 더하지 않는다" 1 refuse
rm -f /usr/local/sbin/sync
same "키: 실패한 명령은 키와 기록을 바꾸지 않았다" "$(cat "$WG_CONF" /etc/ssh/kasl-keys/lee "$HISTORY" | grep . | sha256sum)" "$before"
as kim wg-remove key remove lee "$lee_wg" --reason "헌 PC"
expect_code "키: WireGuard 키를 뺀다" 0 wg-remove
refuse "키: 뺀 WireGuard 키는 실행 중인 상태에도 없다" grep -qF "$lee_wg" <(wg show wg0 allowed-ips)
as kim promote change lee --access root --reason "담당 변경"
expect_code "변경: root 작업까지" 0 promote
lee_temporary="$(temporary_of promote)"
check "변경: 두 그룹에 든다" grep -q kasl-admin <(id -nG lee)
as kim reset password park --reason "비밀번호 분실"
expect_code "비밀번호: 임시 비밀번호를 다시 정한다" 0 reset
park_temporary2="$(temporary_of reset)"
printf 'lee:lee-own-password-1\npark:park-own-password-1\n' | chpasswd
chage --lastday "$(date +%F)" lee && chage --lastday "$(date +%F)" park
login lee 'sleep 600' &
sleep 1
as kim demote change lee --access service --reason "담당 변경"
expect_code "변경: 서비스 작업으로" 0 demote
check "변경: 줄인 권한도 개인정보와 비밀 값에 접근할 수 있다고 알린다" grep -q "개인정보와 비밀 값에 접근할 수 있습니다" "$OUT/demote.log"
refuse "변경: 권한을 줄이면 열린 연결이 끊긴다" pgrep -u lee
same "변경: 비밀번호를 잠그고 그룹에서 뺀다" "$(passwd --status lee | awk '{print $2}') $(id -nG lee)" "L lee kasl-operator"
same "변경: 줄인 뒤에도 접속된다" "$(login lee id -un 2>&1)" lee
as kim person change kim --person 김첫째 --reason "이름 기록"
expect_code "변경: 첫 운영자의 사람 이름을 넣는다" 0 person

# --- 점검 -----------------------------------------------------------------------
mkdir -p "/srv/$SITE" /home/kasl/.config/kasl
cp -R /lab/conf "/home/kasl/.config/kasl/$SITE"
chown -R kasl:kasl "/srv/$SITE" /home/kasl/.config
gpasswd --delete ubuntu sudo >/dev/null 2>&1
gpasswd --delete ubuntu admin >/dev/null 2>&1
section_of() { timeout 120 /opt/kasl/server/server-check "$SITE" 2>&1 | sed -n '/^== 운영자 계정/,/^== 사용하지 않는 접속/p' >"$OUT/$1.log"; }
section_of check-clean
same "점검: 기준대로면 문제가 없다" "$(grep '^\[문제\]' "$OUT/check-clean.log")" ""
check "점검: 요약 줄이 나온다" grep -q '^\[확인\] 운영자 4명' "$OUT/check-clean.log"
cp "$WG_CONF" /root/wg0.saved
useradd --create-home --shell /bin/bash stray
useradd --uid 20500 --user-group --shell /bin/bash half
gpasswd --add lee rescue >/dev/null
printf 'lee ALL=(ALL) ALL\n' >/etc/sudoers.d/extra
cat /etc/ssh/kasl-keys/kim >/etc/ssh/kasl-keys/nobody-here
printf '\n[Peer]\nPublicKey = %s\nAllowedIPs = 10.88.3.0/24\n' "$(wg_key)" >>"$WG_CONF"
section_of check-dirty
while IFS='|' read -r name text; do
    check "점검: $name" grep -q "^\[문제\].*$text" "$OUT/check-dirty.log"
done <<'LIST'
만들지 않은 로그인 계정|만들지 않은 로그인 계정이 있습니다: stray
만들다 만 계정|추가를 마치지 못한 운영자 계정이 있습니다: half
rescue 그룹에 든 운영자|lee 이(가) rescue 그룹에 있습니다
정한 파일 밖의 sudo 규칙|정한 파일(/etc/sudoers.d/kasl) 밖의 sudo 규칙: .*extra
운영자가 아닌 키 파일|SSH 키 파일이 있습니다: .*nobody-here
여러 계정에 등록된 키|여러 계정에 등록된 SSH 키가 1개
표시 없는 피어|운영자가 아닌 WireGuard 피어
한 사람의 주소가 아닌 피어|주소(/32)가 아닙니다
실행 중인 상태와 다른 파일|실행 중인 WireGuard의 피어가
LIST
userdel --remove stray 2>/dev/null
gpasswd --delete lee rescue >/dev/null
rm -f /etc/sudoers.d/extra /etc/ssh/kasl-keys/nobody-here
cat /root/wg0.saved >"$WG_CONF"
as kim list-half list
check "목록: 만들다 만 계정이 나온다" grep -q 'half  추가를 끝내지 못한 계정' "$OUT/list-half.log"
userdel half 2>/dev/null

# --- 중간에 죽은 추가 -------------------------------------------------------------
number=0
for victim in useradd wg logger usermod chpasswd; do
    number=$((number + 1))
    account="crash$number"
    crash_key="$(sk_key "$account")"
    crash_wg="$(wg_key)"
    [[ ! -e /usr/local/sbin/$victim ]] || mv "/usr/local/sbin/$victim" "/root/$victim.saved"
    # shellcheck disable=SC2016  # 만드는 스크립트가 푼다
    printf '#!/bin/bash\n[[ "%s" != wg || "$1" == syncconf ]] || exec /usr/bin/wg "$@"\npkill -KILL -f "server-operators add"\nsleep 2\n' "$victim" >"/usr/local/sbin/$victim"
    chmod 755 "/usr/local/sbin/$victim"
    as kim "crash-$victim" add "$account" --person 중단 --access root --ssh-key "$crash_key" --wg-key "$crash_wg" --reason 점검
    first="$code"
    rm -f "/usr/local/sbin/$victim"
    [[ ! -e /root/$victim.saved ]] || mv "/root/$victim.saved" "/usr/local/sbin/$victim"
    sleep 0.5
    if [[ "$victim" == chpasswd ]]; then
        as kim "again-$victim" password "$account" --reason "다시 정하기"
    else
        as kim "again-$victim" add "$account" --person 중단 --access root --ssh-key "$crash_key" --wg-key "$crash_wg" --reason 점검
    fi
    same "중단($victim) 뒤 다시 실행하면 끝난다" "$([[ $first -ne 0 ]] && echo killed) $code $(id -nG "$account" 2>/dev/null) $(records "$account" add) $(grep -c "^# operator: $account" "$WG_CONF")" \
        "killed 0 $account kasl-operator kasl-admin 1 1"
done
same "중단 뒤 WireGuard 임시 파일이 남지 않는다" "$(find /etc/wireguard -mindepth 1 ! -name wg0.conf)" ""
# WireGuard가 받지 않으면 이전 설정으로 되돌리고 계정을 남기지 않는다
# shellcheck disable=SC2016  # 만드는 스크립트가 푼다
printf '#!/bin/bash\n[[ "$1" == syncconf ]] && { echo "leak %s" >&2; exit 1; }\nexec /usr/bin/wg "$@"\n' "$private_key" >/root/wg-refuse
[[ ! -e /usr/local/sbin/wg ]] || mv /usr/local/sbin/wg /root/wg.saved
install -m 0755 /root/wg-refuse /usr/local/sbin/wg
before="$(sha256sum <"$WG_CONF")"
add_new wg-refused refused "$new_key" "$new_wg"
expect_code "WireGuard가 거부하면 추가가 실패한다" 1 wg-refused
same "WireGuard가 거부하면 설정과 계정을 되돌린다" "$(sha256sum <"$WG_CONF") $(getent passwd refused) $(records refused add)" "$before  0"
rm -f /usr/local/sbin/wg
[[ ! -e /root/wg.saved ]] || mv /root/wg.saved /usr/local/sbin/wg

# --- 제외 -----------------------------------------------------------------------
park_uid="$(id -u park)"
last_uid="$(cat /var/lib/kasl-operators/next-uid)"
loginctl enable-linger park
mkdir -p /var/spool/cron/crontabs
echo '* * * * * true' >/var/spool/cron/crontabs/park
install -o park -g park /dev/null /tmp/park-file
install -d -o park -g park /var/tmp/park-dir
printf '#!/bin/sh\n[ -e /root/atrm.log ] || echo "7 Mon Jan  4 03:00:00 2027 a park"\n' >/usr/local/bin/atq
# shellcheck disable=SC2016  # 만드는 스크립트가 푼다
printf '#!/bin/sh\necho "$1" >>/root/atrm.log\n' >/usr/local/bin/atrm
chmod 755 /usr/local/bin/atq /usr/local/bin/atrm
drive "$OUT/park-root-shell.log" "$ssh_park 'sudo bash -c \"exec -a lab-root-shell sleep 600\"'" '[Pp]assword.*: ' park-own-password-1 &
root_shell=$!
for _ in {1..40}; do
    ! pgrep -f '^lab-root-shell' >/dev/null || break
    sleep 0.5
done
check "제외 준비: root 셸이 열려 있다" pgrep -f '^lab-root-shell'
printf '#!/bin/sh\nexit 1\n' >/usr/local/sbin/userdel
chmod 755 /usr/local/sbin/userdel
# 제외와 권한 줄이기는 그 사람의 DB 역할도 없앤다. DB는 가짜다(실제 DB로는 db-operator-lab.sh가 본다)
cat >/usr/local/bin/podman <<'SH'
#!/bin/bash
[[ ! -e /run/lab-db-down ]] || exit 125
echo "$(id -un) $*" >>/tmp/lab-podman.log
case "$*" in *count*) echo 1 ;; *datname*) echo demo ;; esac
SH
chmod 755 /usr/local/bin/podman
dropped() { grep -c "^kasl exec -i $SITE-db psql .*DROP ROLE \"[a-z_]*ops_$1\"" /tmp/lab-podman.log; }
as kim remove-park remove park --reason 퇴사 --yes
same "제외: DB 역할을 kasl의 권한으로 없앤다" "$(dropped park)" 1
check "제외: 역할보다 먼저 로그인을 막고 세션을 끊는다" grep -qzP 'NOLOGIN\n.*pg_terminate_backend.*\n(.*\n)*.*DROP ROLE' /tmp/lab-podman.log
touch /run/lab-db-down
expect_code "제외: 계정을 지우지 못하면 1로 끝난다" 1 remove-park
check "제외: 끝내지 못한 일을 알린다" grep -q "계정 삭제(userdel)" "$OUT/remove-park.log"
rm -f /usr/local/sbin/userdel
refuse "제외: 열어 둔 root 셸이 끝난다" pgrep -f '^lab-root-shell'
wait "$root_shell"
refuse "제외: 같은 키로 접속되지 않는다" login park true
refuse "제외: WireGuard 피어가 없다" grep -q '^# operator: park' "$WG_CONF"
same "제외: 접속을 막은 때에 한 번 기록한다" "$(records park remove)" 1
section_of check-left
check "점검: 제외했는데 남은 계정" grep -q '^\[문제\].*계정이 남아 있습니다: park' "$OUT/check-left.log"
as kim remove-park2 remove park --yes
expect_code "제외: 다시 실행하면 끝난다" 0 remove-park2
same "제외: 다시 실행해도 기록은 한 줄이다" "$(records park remove)" 1
same "제외: 계정·홈·임시 파일·예약·linger가 남지 않는다" \
    "$(getent passwd park)$(getent group park)$(find /tmp /var/tmp /dev/shm /home /var/spool/cron /var/lib/systemd/linger -uid "$park_uid" 2>/dev/null)$(ls -d /home/park /var/spool/cron/crontabs/park /var/lib/systemd/linger/park 2>/dev/null) $(cat /root/atrm.log)" " 7"
check "제외: DB가 멈춰 있으면 알리고 끝까지 간다" grep -q "$SITE: DB 역할(ops_park)을 없애지 못했습니다" "$OUT/remove-park2.log"
rm -f /run/lab-db-down
check "제외: 이어서 할 일이 나온다" grep -q 'sudo passwd rescue' "$OUT/remove-park2.log"
rm -f /usr/local/bin/atq /usr/local/bin/atrm
add_new refuse park "$(sk_key park)" "$new_wg"
expect_code "거부: 제외한 사람의 이름은 다시 쓰지 않는다" 1 refuse
for account in crash1 crash2 crash3 crash4 crash5; do
    as kim "remove-$account" remove "$account" --reason 정리 --yes
    [[ "$code" == 0 ]] || fail "제외: $account" "$(tail -n 2 "$OUT/remove-$account.log")"
done
useradd later
if (($(id -u later) < 20000)); then pass "제외한 uid를 다른 계정이 받지 않는다"; else fail "제외한 uid" "later $(id -u later)"; fi
add_new add-after next "$(sk_key next)" "$(wg_key)"
same "제외한 uid를 새 운영자가 받지 않는다" "$code $(id -u next)" "0 $last_uid"
as rescue last-root remove kim --by-person 홍길동 --reason 점검 --yes
expect_code "거부: 마지막 root 작업 운영자는 제외하지 못한다" 1 last-root
same "거부한 마지막 root 작업 운영자는 그대로 접속된다" "$(login kim id -un 2>&1)" kim

# --- 실패한 뒤에 바로잡기 ----------------------------------------------------------
mv /etc/ssh/ssh_host_ed25519_key.pub /root/host-key.pub
as kim add-nokey add nokey --person 임시로 --access root --ssh-key "$(sk_key nokey)" --wg-key "$(wg_key)" --reason 점검
mv /root/host-key.pub /etc/ssh/ssh_host_ed25519_key.pub
same "추가: 서버의 호스트 키 지문을 읽지 못해도 임시 비밀번호까지 낸다" "$code $(temporary_of add-nokey | wc -l)" "0 1"
as kim remove-nokey remove nokey --reason 정리 --yes
as kim add-flip add flip --person 임시로 --access root --ssh-key "$(sk_key flip)" --wg-key "$(wg_key)" --reason 점검
swap_key flip
as kim flip-service change flip --access service --reason 점검
expect_code "변경: 임시 비밀번호를 바꾸지 않은 운영자를 서비스 작업으로" 0 flip-service
same "변경: 서비스 작업으로 줄이면 DB 역할도 없앤다" "$(dropped flip)" 1
same "변경: 그 운영자가 바로 접속된다" "$(login flip id -un 2>&1)" flip
chage --lastday 0 flip
as kim list-blocked list
check "목록: 비밀번호 변경 표시로 SSH가 막힌 운영자" grep -q '접속 *차단되어 있습니다' "$OUT/list-blocked.log"
section_of check-blocked
check "점검: 비밀번호 변경 표시로 SSH가 막힌 운영자" grep -q '^\[문제\].*flip의 SSH 접속이 차단되어 있습니다' "$OUT/check-blocked.log"
as kim flip-again change flip --access service --reason 점검
same "변경: 안내한 명령으로 풀린다" "$code $(login flip id -un 2>&1)" "0 flip"
flip_uid="$(id -u flip)"
sleep 1
loginctl terminate-user flip 2>/dev/null
pkill -KILL -u "$flip_uid"
sleep 1
userdel --remove flip 2>/dev/null
section_of check-missing
check "점검: 기록에는 있는데 계정이 없는 운영자" grep -q '^\[문제\].*계정이 없습니다: flip' "$OUT/check-missing.log"
as kim remove-missing remove flip --reason 정리 --yes
expect_code "제외: 계정이 이미 없어도 끝까지 간다" 0 remove-missing
same "제외: 그때 남은 키와 피어를 지우고 말소를 한 번 기록한다" \
    "$(ls /etc/ssh/kasl-keys/flip 2>/dev/null)$(grep -c '^# operator: flip' "$WG_CONF") $(records flip remove) $(jq -rR 'fromjson? | select(.account == "flip" and .action == "remove") | .uid' "$HISTORY")" "0 1 $flip_uid"
add_new add-norec norec "$(sk_key norec)" "$(wg_key)"
swap_key norec
printf '#!/bin/sh\nexit 1\n' >/usr/local/sbin/sync
chmod 755 /usr/local/sbin/sync
as kim remove-norec remove norec --reason 정리 --yes
rm -f /usr/local/sbin/sync
same "제외: 기록하지 못하면 접속만 막고 계정을 남긴다" "$code $(getent passwd norec | wc -l) $(login norec true 2>/dev/null; echo $?) $(records norec remove)" "1 1 255 0"
as kim remove-norec2 remove norec --reason 정리 --yes
same "제외: 다시 실행하면 기록하고 지운다" "$code $(getent passwd norec | wc -l) $(records norec remove)" "0 0 1"
# 쓰다 끊긴 줄(줄바꿈 없음)
printf '{"at":"2026-12-01T00:00:00Z","action":"remove","account":"ghost","uid":20777,"per' >>"$HISTORY"
as kim list-broken list
expect_code "깨진 기록: 목록이 나온다" 0 list-broken
check "깨진 기록: 목록이 경고한다" grep -q '^경고: .*읽을 수 없는 줄이 1개' "$OUT/list-broken.log"
add_new refuse ghost "$(sk_key ghost)" "$new_wg"
expect_code "깨진 기록: 그 줄에 나오는 이름은 다시 쓰지 않는다" 1 refuse
add_new add-late late "$(sk_key late)" "$(wg_key)"
same "깨진 기록: 그 줄의 uid를 다시 쓰지 않고, 새 줄은 온전히 적는다" \
    "$code $(id -u late) $(jq -rR 'fromjson? | select(.account == "late") | .action' "$HISTORY")" "0 20778 add"
section_of check-broken
check "점검: 읽을 수 없는 기록" grep -q '^\[문제\].*읽을 수 없는 줄이 1개' "$OUT/check-broken.log"
as kim remove-late remove late --reason 정리 --yes
expect_code "깨진 기록: 제외가 끝까지 간다" 0 remove-late
# server-setup이 SSH를 좁히기 전에 보는 로그인 세션
session='source /opt/kasl/lib/common.sh && kasl_login_session'
check "로그인 세션: 계정과 접속해 온 주소" grep -qE '^kim\|10\.88\.3\.[0-9]+$' <(login kim "$session" 2>&1)
printf 'rescue:rescue-own-password-1\n' | chpasswd
drive "$OUT/session-su.log" "ssh -tt -i /root/keys/kim -o IdentitiesOnly=yes -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o LogLevel=ERROR \
    kim@10.88.3.1 \"su - rescue -c '$session'\"" '[Pp]assword.*: ' rescue-own-password-1
check "로그인 세션: su로 계정을 바꿔도 처음 로그인한 계정이다" grep -qE 'kim\|10\.88\.3\.' "$OUT/session-su.log"

# --- 접속기록 내보내기 -----------------------------------------------------------
sudo -u kasl mkdir -p "/srv/$SITE/status" "/srv/$SITE/export/host" "/srv/$SITE/logs/access" 2>/dev/null ||
    setpriv --reuid "$(id -u kasl)" --regid "$(id -g kasl)" --clear-groups mkdir -p "/srv/$SITE/status" "/srv/$SITE/export/host" "/srv/$SITE/logs/access"
same "이력: 사람이 읽는 말로 보인다" "$("$OPERATORS" history lee | head -n 1 | cut -d' ' -f4-)" "추가  lee  이서비스  서비스 작업  실행 kim  사유 운영 담당 입사"
login lee "logger --tag kasl-operators FORGED-LINE; logger --tag useradd FORGED-LINE" >/dev/null 2>&1
login lee "logger --tag sudo '     kim : TTY=pts/0 ; PWD=/ ; USER=root ; COMMAND=/bin/FORGED-SUDO'; logger --tag sudo 'pam_unix(sudo:session): session opened for user root(uid=0) by kim(uid=20000) FORGED-SUDO'" >/dev/null 2>&1
old="$(date -u -d '1097 days ago' +%Y-%m-%dT%H:%M:%SZ)"
recent="$(date -u -d '1095 days ago' +%Y-%m-%dT%H:%M:%SZ)"
{
    printf '{"at":"%s","action":"add","account":"gone","person":"지난사람","uid":20900}\n{"at":"%s","action":"remove","account":"gone","person":"지난사람","uid":20900}\n' "$old" "$old"
    printf '{"at":"%s","action":"add","account":"stay","person":"보관중","uid":20901}\n{"at":"%s","action":"remove","account":"stay","person":"보관중","uid":20901}\n' "$old" "$recent"
    printf '{"at":"%s","action":"add","account":"lee","person":"이서비스","uid":20001,"access":"service"}\n' "$old"
    cat "$HISTORY"
} >/root/history.new
cat /root/history.new >"$HISTORY"
# 하드닝을 건 진짜 유닛으로도 끝까지 가고(어제 하루치), 보관 기간이 지난 기록을 지울 수 있어야 한다
cp /src/host/systemd/kasl-access-record-export@.service /etc/systemd/system/
systemctl daemon-reload
systemctl start "kasl-access-record-export@$SITE.service"
same "내보내기: 유닛의 제한 안에서 끝까지 실행된다" "$? $(journalctl --no-pager --output cat --unit "kasl-access-record-export@$SITE" | grep '오류' | tail -n 2)" "0 "
today="$(TZ=Asia/Seoul date +%F)"
env -u HOME /opt/kasl/host/kasl-access-record-export "$SITE" "$today" >"$OUT/export.log" 2>&1
same "내보내기: 끝까지 실행된다" "$? $(tail -n 2 "$OUT/export.log")" "0 "
exported="$(find "/srv/$SITE/export/host" -name "access-$today*.jsonl" | head -n 1)"
check "내보내기: 운영자의 추가 기록이 있다" grep -q '"source":"kasl-operators".*\\"account\\":\\"lee\\"' "$exported"
check "내보내기: useradd의 기록이 있다" grep -q '"source":"useradd"' "$exported"
refuse "내보내기: 다른 사용자가 지어낸 줄은 없다" grep -q 'FORGED-LINE' <(grep -v '"source":"sshd\|"source":"sudo' "$exported")
sudo_lines() { jq -r 'select(.source == "sudo") | [(if .claimed_by then "표시" else "그대로" end), .message] | join(" ")' "$exported"; }
same "내보내기: 다른 사람의 것처럼 지어낸 sudo 줄에 표시한다" "$(sudo_lines | grep -c "^표시.*FORGED-SUDO")" 2
same "내보내기: 진짜 sudo 줄에는 표시하지 않는다" "$(sudo_lines | grep -v FORGED-SUDO | grep '^표시')" ""
check "내보내기: 진짜 sudo 줄이 있다" grep -q '^그대로 .*park.*COMMAND=' <(sudo_lines)
check "보관: 읽을 수 없는 줄은 지우지 않는다" grep -q '"account":"ghost"' "$HISTORY"
same "보관: 제외한 지 3년이 지난 사람의 줄만 지운다" "$(grep -c '"gone"' "$HISTORY") $(grep -c '"stay"' "$HISTORY") $(grep -c "$old.*\"lee\"" "$HISTORY") $(stat -c '%U %a' "$HISTORY")" "0 2 1 root 600"

# --- 비밀 값이 새지 않는가 --------------------------------------------------------
journalctl --no-pager --output cat >/root/journal.txt 2>/dev/null
same "WireGuard 개인 키가 출력·journald·기록에 없다" "$(grep -rlF -- "$private_key" "$OUT" /root/journal.txt "$HISTORY")" ""
for temporary in "$park_temporary" "$park_temporary2" "$lee_temporary"; do
    [[ ${#temporary} -eq 23 ]] || fail "임시 비밀번호를 읽지 못했습니다" "${#temporary}자"
    same "임시 비밀번호가 journald와 기록에 없다" "$(grep -lF -- "$temporary" /root/journal.txt "$HISTORY")" ""
done
if ((kernel_wg)); then
    same "실행 중인 WireGuard가 설정 파일과 같다" "$(wg show wg0 allowed-ips | sort)" "$(awk '/^PublicKey/ {key = $3} /^AllowedIPs/ {print key "\t" $3}' "$WG_CONF" | sort)"
else
    echo "skip 실행 중인 WireGuard의 상태 비교: 이 PC의 커널에서 WireGuard를 만들 수 없습니다"
fi
chmod -R a+rwX /lab/out
echo "done"
