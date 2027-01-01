#!/bin/bash
# 운영자 계정의 실험(./kasl-repo check deploy ⑫, OperatorChecks). systemd로 띄운 한 번 쓰는 Ubuntu 컨테이너 안에서 root로 돈다.
# 서버 생성 스크립트(user-data.sh)를 그대로 실행한 뒤 진짜 sshd·PAM·sudo-rs·logind·journald로 추가 → 접속 → 변경 → 제외를 해 본다.
#
# 줄마다 결과를 낸다: "ok <이름>", "FAIL <이름>: <까닭>", "skip <이름>: <까닭>". 끝까지 갔으면 마지막 줄이 "done"이다.
# /src: 서버 도구(읽기 전용), /lab: 사이트 설정(conf), 터미널에서 답하는 도구(drive.py), 단계별 출력(out).
# 가짜는 apt-get, 하드웨어 보안 키(같은 형식으로 서명하는 작은 ssh-agent가 대신한다), 휴대폰의 인증 앱(oathtool), WireGuard 커널 모듈이 없을 때의
# wg뿐이다. sshd와 PAM의 설정은 서버에 설치하는 것 그대로다. 키, CA, OTP의 비밀 값은 모두 실행할 때 만든다.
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
# 보안 키의 공개 키. 개인 키(소프트웨어)는 처음 부를 때 만들고 아래의 agent가 서명에 쓴다
sk_key() {
    local pem="/root/keys/$1.pem"
    [[ -e "$pem" ]] || openssl genpkey -algorithm ed25519 -out "$pem" 2>/dev/null
    openssl pkey -in "$pem" -pubout -outform DER | python3 -c '
import base64, struct, sys
pack = lambda b: struct.pack(">I", len(b)) + b
print("sk-ssh-ed25519@openssh.com", base64.b64encode(pack(b"sk-ssh-ed25519@openssh.com") + pack(sys.stdin.buffer.read()[-32:]) + pack(b"ssh:")).decode(), "lab")' |
        tee "/root/keys/$1.pub"
}
cat >/root/sk-agent.py <<'PY'
import base64, glob, hashlib, os, socketserver, struct, subprocess, tempfile
def pack(b): return struct.pack(">I", len(b)) + b
def take(b):
    n = struct.unpack(">I", b[:4])[0]
    return b[4:4 + n], b[4 + n:]
def keys():
    return {base64.b64decode(open(p).read().split()[1]): p[:-4] + ".pem" for p in glob.glob("/root/keys/*.pub") if os.path.exists(p[:-4] + ".pem")}
def sign(pem, data):
    tail = b"\x01" + struct.pack(">I", 1)
    with tempfile.NamedTemporaryFile() as f:
        f.write(hashlib.sha256(b"ssh:").digest() + tail + hashlib.sha256(data).digest())
        f.flush()
        raw = subprocess.run(["openssl", "pkeyutl", "-sign", "-rawin", "-inkey", pem, "-in", f.name], capture_output=True, check=True).stdout
    return pack(b"sk-ssh-ed25519@openssh.com") + pack(raw) + tail
class Handler(socketserver.StreamRequestHandler):
    def handle(self):
        while True:
            head = self.rfile.read(4)
            if len(head) < 4:
                return
            body = self.rfile.read(struct.unpack(">I", head)[0])
            reply = b"\x05"
            if body[0] == 11:
                found = keys()
                reply = b"\x0c" + struct.pack(">I", len(found)) + b"".join(pack(k) + pack(b"lab") for k in found)
            elif body[0] == 13:
                blob, rest = take(body[1:])
                data, _ = take(rest)
                if blob in keys():
                    reply = b"\x0e" + pack(sign(keys()[blob], data))
            self.wfile.write(pack(reply))
class Server(socketserver.ThreadingUnixStreamServer):
    daemon_threads = True
Server("/run/lab-agent.sock", Handler).serve_forever()
PY
python3 /root/sk-agent.py >"$OUT/agent.log" 2>&1 &
wg_key() { wg genkey | wg pubkey; }
SSH_LAB="ssh -o IdentitiesOnly=yes -o IdentityAgent=/run/lab-agent.sock -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o ConnectTimeout=5 -o NumberOfPasswordPrompts=1"
login() {
    local account="$1"
    shift
    $SSH_LAB -n -i "/root/keys/$account.pub" -o BatchMode=yes -o LogLevel=ERROR "$account@10.88.3.1" "$@"
}
temporary_of() { sed -n '/임시 sudo 비밀번호/{n;s/^ *//;p}' "$OUT/$1.log"; }

# 터미널에서 묻고 답하기: drive <출력> <명령> <정규식> <답> …
drive() { python3 /lab/drive.py "$@"; }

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
bad_values "생성 스크립트: 받지 않는 종류의 공개 키를 거부한다" kim "ssh-rsa AAAA kim" "$kim_wg" 3
bad_values "생성 스크립트: 내용이 틀린 일반 키를 거부한다" kim "ssh-ed25519 AAAA kim" "$kim_wg" 3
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
same "생성 스크립트: 권한 부여 기록의 첫 줄" "$(jq -c '[.action, .account, .uid, .access, .login, .by]' "$HISTORY")" '["add","kim",20000,"root","security-key","user-data"]'
for account in kim ubuntu; do
    same "생성 스크립트: $account 의 키를 읽는 자리(확인 전이라 기본 접속도 남는다)" \
        "$(sshd -T -C "user=$account,host=x,addr=10.88.3.2" | grep '^authorizedkeysfile')" "authorizedkeysfile /etc/ssh/kasl-keys/%u .ssh/authorized_keys"
done
same "생성 스크립트: 서버 공개 키를 영문과 한국어로 적어 둔다" "$(grep -cF "$(wg show wg0 public-key)" /root/kasl-wireguard-public-key.txt)" 2

# --- 본 설정의 접속 부분 (server-setup 전체는 ⑪이 본다) --------------------------
cp -R /src /opt/kasl
chown -R root:root /opt/kasl
useradd --create-home --shell /usr/sbin/nologin kasl
useradd --create-home --shell /bin/bash rescue
for account in kasl rescue; do
    if (($(id -u "$account") < 20000)); then pass "다른 계정은 운영자의 uid 범위 밖: $account"; else fail "다른 계정의 uid" "$account $(id -u "$account")"; fi
done
install -m 0440 /src/host/etc/sudoers-kasl /etc/sudoers.d/kasl
groupadd kasl-otp
groupadd kasl-otp-pending
for folder in /etc/pam.d /usr/lib/pam.d; do install -D -m 0644 /src/host/etc/pam-kasl-sshd-otp "$folder/kasl-sshd-otp"; done
install -m 0644 /src/host/etc/emergency-notice.sh /etc/profile.d/kasl-emergency.sh
# Lightsail의 이미지처럼 전역 설정의 끝에 CA를 둔다. 스냅샷으로 만든 서버에는 같은 줄이 두 번 있다
ssh-keygen -q -t rsa -b 3072 -N '' -f /root/keys/ca
ssh-keygen -q -t rsa -b 3072 -N '' -f /root/keys/other-ca
install -m 0644 /root/keys/ca.pub /etc/ssh/lightsail_instance_ca.pub
for _ in 1 2; do printf '\nTrustedUserCAKeys /etc/ssh/lightsail_instance_ca.pub\n' >>/etc/ssh/sshd_config; done
(source /opt/kasl/lib/common.sh && kasl_sshd_config /src/host/etc/sshd-kasl.conf.in lightsail 10.88.3.1) >/etc/ssh/sshd_config.d/10-kasl.conf
# 실험은 짧은 동안 여러 번 접속하고 여러 번 거부당한다. 횟수 제한만 풀고 나머지는 서버에 설치하는 설정 그대로다
printf 'MaxStartups 100\nPerSourcePenalties no\n' >/etc/ssh/sshd_config.d/05-lab.conf
check "sshd 설정을 받는다" sshd -t
systemctl restart ssh
printf 'kim:kim-own-password-1\n' | chpasswd
same "첫 운영자가 자기 계정으로 접속한다" "$(login kim id -un 2>&1)" kim
same "WireGuard 밖에서는 운영자를 받지 않는다" "$(sshd -T -C "user=kim,host=x,addr=203.0.113.1" | grep '^allowgroups')" "allowgroups kasl-no-login"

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
ssh_park="$SSH_LAB -tt -i /root/keys/park.pub -o LogLevel=ERROR park@10.88.3.1"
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
    '권한을 입력(\n|.)*> ' admin '다시|입력하세요(\n|.)*> ' service '접속 방식(\n|.)*> ' "" 'SSH 공개 키(\n|.)*> ' "$(sk_key choi)" 'WireGuard 공개 키(\n|.)*> ' "$(wg_key)" \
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
printf '%s\n' "PROVIDER=lightsail" "SITE=$SITE" "WG_ADDRESS=10.88.3.1" >/root/setup.lab
[[ -e /etc/kasl/setup.conf ]] || install -D -m 0644 /root/setup.lab /etc/kasl/setup.conf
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
userdel --remove later 2>/dev/null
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
drive "$OUT/session-su.log" "$SSH_LAB -tt -i /root/keys/kim.pub -o LogLevel=ERROR \
    kim@10.88.3.1 \"su - rescue -c '$session'\"" '[Pp]assword.*: ' rescue-own-password-1
check "로그인 세션: su로 계정을 바꿔도 처음 로그인한 계정이다" grep -qE 'kim\|10\.88\.3\.' "$OUT/session-su.log"

# --- OTP 방식의 운영자 -----------------------------------------------------------
OTP=/var/lib/kasl-operators/otp
# 서버 자신의 다른 WireGuard 주소에서 접속해, 앞선 접속의 유예(주소별 300초)가 걸리지 않은 상태로 본다. 203.0.113.5는 WireGuard 밖이다
for ((last = 100; last < 160; last++)); do ip address add "10.88.3.$last/32" dev lo 2>/dev/null; done
ip address add 203.0.113.5/32 dev lo
# 접속마다 새 주소를 쓴다. $(…) 안에서도 이어지도록 파일에 둔다. 쓴 주소는 /root/source에 있다
echo 100 >/root/source
next_source() { echo $(($(</root/source) + 1)) >/root/source && echo "10.88.3.$(</root/source)"; }
plain_key() {
    [[ -e "/root/keys/$1.plain" ]] || ssh-keygen -q -t ed25519 -N '' -C '' -f "/root/keys/$1.plain"
    cat "/root/keys/$1.plain.pub"
}
# 계정의 지금 번호. 둘째 인자는 시각의 차이(초)
otp_code() { head -n 1 "$OTP/$1" | oathtool --totp --base32 --now "$(date -u -d "${2:-0} seconds" '+%F %T UTC')" -; }
# 사용한 번호와 유예의 기록을 지운다(30초를 기다리지 않고 다음 접속을 본다)
otp_forget() {
    local secret
    secret="$(head -n 1 "$OTP/$1")"
    printf '%s\n" RATE_LIMIT 3 30\n" WINDOW_SIZE 3\n" DISALLOW_REUSE\n" TOTP_AUTH\n' "$secret" >"$OTP/.lab" && chmod 0600 "$OTP/.lab" && mv -f "$OTP/.lab" "$OTP/$1"
}
# try <계정> <답> [ssh 옵션 …]: 새 주소에서 일반 키로 접속해 OTP의 물음에 답한다. 들어갔으면 in, 아니면 out
try() {
    local account="$1" answer="$2"
    shift 2
    [[ " $* " == *" -b "* ]] || set -- -b "$(next_source)" "$@"
    drive "$OUT/try.log" "$SSH_LAB -i /root/keys/$account.plain $* $account@10.88.3.1 'echo entered-\$(id -un)'" 'OTP code' "$answer" >/dev/null
    if grep -q "entered-$account" "$OUT/try.log"; then echo in; else echo out; fi
}
# 등록 화면에서 키를 문자로 보고 인증 앱처럼 번호를 계산한다
# shellcheck disable=SC2016  # drive가 띄운 bash가 푼다
APP='!grep -aoE "([A-Z2-7]{4} ){8}" | tail -n 1 | tr -d " \n" | oathtool --totp --base32 -'
# enroll <출력> <계정> <등록 번호> [답 …]
enroll() {
    local log="$1" account="$2" number="$3"
    shift 3
    [[ $# -gt 0 ]] || set -- '\(QR을.*k\): ' k '키 .*(\n|.)*\(QR을.*k\): ' "$APP"
    drive "$OUT/$log.log" "$SSH_LAB -tt -b $(next_source) -i /root/keys/$account.plain $account@10.88.3.1 'echo entered-\$(id -un)'" \
        'OTP code' "$number" 'Enter를' '' "$@" >/dev/null
}
registration_of() { sed -n '/OTP 등록 번호 (지금/{n;s/ //g;p}' "$OUT/$1.log"; }

as kim refuse add seo --person 서오티 --access service --ssh-key "$(plain_key seo)" --wg-key "$new_wg" --reason 점검
expect_code "OTP: 접속 방식을 주지 않으면 일반 키를 거부한다" 2 refuse
as kim refuse add seo --person 서오티 --access service --login otp --ssh-key "$(sk_key seo)" --wg-key "$new_wg" --reason 점검
expect_code "OTP: OTP 방식에는 보안 키를 등록하지 않는다" 2 refuse
as kim add-seo add seo --person 서오티 --access service --login otp --ssh-key "$(plain_key seo)" --wg-key "$(wg_key)" --reason "OTP 운영자"
expect_code "OTP: 추가" 0 add-seo
seo_number="$(registration_of add-seo)"
first_secret="$(head -n 1 "$OTP/seo")"
same "OTP: 등록 번호 8자리가 한 번 나오고, 등록 전 그룹에 들고, 파일은 root만 읽는다" \
    "${#seo_number} $(id -nG seo) $(stat -c '%U %a' "$OTP/seo" "$OTP" | tr '\n' ' ')$(jq -nrR '[inputs | fromjson? | select(.account == "seo")][-1].login' "$HISTORY")" \
    "8 seo kasl-operator kasl-otp kasl-otp-pending root 600 root 700 otp"
as kim list-otp list
check "OTP: 목록에 등록 전이라고 나온다" grep -q '접속 방식   OTP (등록 전' "$OUT/list-otp.log"
same "OTP: 등록 명령의 sudo 규칙은 예상한 것이고, 인자를 주면 실행되지 않는다" \
    "$(bash -c 'source /opt/kasl/lib/common.sh; kasl_nopasswd_findings /opt/kasl/host/etc/sudoers-kasl' 2>&1 | grep -c server-otp-enroll) $(
        su seo -c 'sudo -n /opt/kasl/server/server-otp-enroll' 2>&1 | grep -c 'OTP를 아직 등록하지 않았습니다') $(
        su seo -c 'sudo -n /opt/kasl/server/server-otp-enroll x' >"$OUT/enroll-args.log" 2>&1; echo $?; grep -c 'OTP\|사용법' "$OUT/enroll-args.log")" $'0 1 1\n0'
plain="$SSH_LAB -n -i /root/keys/seo.plain -o BatchMode=yes seo@10.88.3.1"
# 물음에는 답하지 못하지만 유예면 들어간다(BatchMode는 유예여도 OTP 단계를 시도하지 않는다)
graced="$SSH_LAB -n -i /root/keys/seo.plain seo@10.88.3.1"
$plain true >"$OUT/key-only.log" 2>&1
same "OTP: 등록 전에는 키만으로 접속되지 않는다" "$? $(grep -c 'Permission denied (keyboard-interactive)' "$OUT/key-only.log")" "255 1"
same "OTP: 틀린 등록 번호를 거부한다" "$(try seo 12345678)" out
# 등록 화면을 건너뛰려고 홈에 미리 둔 파일
# shellcheck disable=SC2016  # 접속한 셸이 푼다
printf 'echo skipped-$(id -un)\nexec sleep 3\n' | tee /home/seo/.bashrc >/home/seo/.profile
install -d -o seo -g seo /home/seo/.ssh
echo 'echo skipped-rc' >/home/seo/.ssh/rc
chown -R seo: /home/seo
enroll enroll-seo seo "$seo_number"
same "OTP: 등록 번호로 접속하면 요청한 명령과 홈의 설정이 아니라 등록 화면만 실행된다" \
    "$(grep -c 'OTP를 등록했습니다: seo' "$OUT/enroll-seo.log") $(grep -c 'entered-\|skipped-' "$OUT/enroll-seo.log")" "1 0"
rm -f /home/seo/.bashrc /home/seo/.profile /home/seo/.ssh/rc
seo_secret="$(head -n 1 "$OTP/seo")"
same "OTP: 등록하면 새 비밀 값이고, 등록 번호가 남지 않고, 등록 전 그룹에서 빠지고, 기록한다" \
    "$([[ "$seo_secret" != "$first_secret" ]] && echo new) $(grep -cE '^[0-9]{8}$' "$OTP/seo") $(id -nG seo) $(jq -nrR 'inputs | fromjson? | select(.account == "seo" and .action == "otp-enroll") | .by' "$HISTORY")" \
    "new 0 seo kasl-operator kasl-otp seo"
$plain true >"$OUT/key-only.log" 2>&1
same "OTP: 등록한 뒤에도 키만으로는 접속되지 않는다" "$? $(grep -c 'Permission denied (keyboard-interactive)' "$OUT/key-only.log")" "255 1"
used="$(sed -n 's/^" DISALLOW_REUSE //p' "$OTP/seo")"
same "OTP: 등록할 때 입력한 번호는 다시 쓸 수 없다" \
    "$(try seo "$(head -n 1 "$OTP/seo" | oathtool --totp --base32 --now "$(date -u -d "@$((used * 30))" '+%F %T UTC')" -)")" out
otp_forget seo
code_now="$(otp_code seo)"
same "OTP: 키와 번호로 접속한다" "$(try seo "$code_now")" in
known="10.88.3.$(</root/source)"
same "OTP: 같은 번호를 다른 주소에서 다시 쓰면 거부한다" "$(try seo "$code_now")" out
same "OTP: 유예: 확인한 주소에서는 번호를 다시 묻지 않는다" "$($graced -b "$known" id -un 2>/dev/null)" seo
otp_forget seo
same "OTP: 표준 입력이 파이프여도 번호는 터미널에서 묻고 데이터는 명령에 간다" "$(
    drive "$OUT/pipe.log" "echo piped-data | $SSH_LAB -b 10.88.3.159 -i /root/keys/seo.plain seo@10.88.3.1 'sed s/^/got-/'" 'OTP code' "$(otp_code seo)" >/dev/null
    grep -c 'got-piped-data' "$OUT/pipe.log"
)" 1
echo 'seo:seo-own-password-1' | chpasswd
otp_forget seo
same "OTP: 번호 대신 계정 비밀번호를 주면 거부한다" "$(try seo seo-own-password-1)" out
drive "$OUT/password.log" "$SSH_LAB -b 10.88.3.158 -o PubkeyAuthentication=no seo@10.88.3.1 true" >/dev/null
same "OTP: 키 없이 비밀번호로는 접속되지 않는다" "$? $(grep -c 'Permission denied (publickey)' "$OUT/password.log")" "255 1"
otp_forget seo
same "OTP: WireGuard 밖에서는 키와 번호가 맞아도 거부한다" "$(try seo "$(otp_code seo)" -b 203.0.113.5)" out
otp_forget seo
same "OTP: 90초 전의 번호는 거부한다" "$(try seo "$(otp_code seo -90)")" out
otp_forget seo
same "OTP: 30초 안에 세 번 틀리면 맞는 번호도 거부한다" \
    "$(try seo 000000) $(try seo 000000) $(try seo 000000) $(try seo "$(otp_code seo)")" "out out out out"
otp_forget seo
drive "$OUT/tries.log" "ssh -o NumberOfPasswordPrompts=9 ${SSH_LAB#ssh} -b $(next_source) -i /root/keys/seo.plain seo@10.88.3.1 true" \
    'OTP code' 000000 'OTP code' 000000 'OTP code' 000000 'OTP code' 000000 >/dev/null
same "OTP: 한 접속에서 세 번 틀리면 연결을 닫는다" "$(grep -c 'OTP code' "$OUT/tries.log") $(grep -c 'Too many authentication failures' "$OUT/tries.log")" "3 1"
otp_forget seo
try seo "$(otp_code seo)" >/dev/null
known="10.88.3.$(</root/source)"
$graced -b "$known" -L 127.0.0.1:2224:127.0.0.1:22 sleep 20 >"$OUT/forward-otp.log" 2>&1 &
forward=$!
for _ in {1..20}; do ss -Hltn 'sport = :2224' | grep -q . && break || sleep 0.5; done
same "OTP: 접속한 뒤의 포트 전달을 거부한다(-L)" \
    "$(ss -Hltn 'sport = :2224' | wc -l) $(timeout 3 bash -c 'exec 3<>/dev/tcp/127.0.0.1/2224 && head -c 3 <&3' 2>/dev/null)" "1 "
kill "$forward" 2>/dev/null
wait "$forward" 2>/dev/null
# agent에 키가 많으면 파일로 지정한 키를 마지막에 보내 MaxAuthTries에 걸린다. 안내하는 설정(IdentitiesOnly)이면 그 키만 보낸다
eval "$(ssh-agent -a /run/lab-many.sock)" >/dev/null
for number in 1 2 3 4; do
    ssh-keygen -q -t ed25519 -N '' -f "/root/keys/many-$number.key"
    ssh-add -q "/root/keys/many-$number.key"
done
many="ssh -n -b $known -o IdentityAgent=/run/lab-many.sock -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -i /root/keys/seo.plain"
same "OTP: agent에 키가 많아도 IdentitiesOnly면 접속된다" \
    "$($many seo@10.88.3.1 id -un 2>&1 | grep -c 'Too many authentication failures') $($many -o IdentitiesOnly=yes seo@10.88.3.1 id -un 2>/dev/null)" "1 seo"
ssh-agent -k >/dev/null
unset SSH_AUTH_SOCK SSH_AGENT_PID

# 다른 운영자의 번호, 보안 키 운영자
as kim add-yun add yun --person 윤오티 --access service --login otp --ssh-key "$(plain_key yun)" --wg-key "$(wg_key)" --reason "OTP 운영자"
yun_number="$(registration_of add-yun)"
drive "$OUT/no-terminal.log" "$SSH_LAB -b 10.88.3.157 -i /root/keys/yun.plain yun@10.88.3.1 true" 'OTP code' "$yun_number" >/dev/null
same "OTP: 등록 전에 터미널 없이 부르면 등록하는 방법을 알리고 3으로 끝난다" "$? $(grep -c '다음 명령으로 접속하세요: ssh yun@10.88.3.1' "$OUT/no-terminal.log")" "3 1"
same "OTP: 등록 번호는 한 번만 쓸 수 있다" "$(try yun "$yun_number"; grep -c '접속하세요' "$OUT/try.log")" $'out\n0'
as kim reset-yun otp reset yun --reason "다시 발급"
sed -i -E '$s/"at":"[^"]*"/"at":"'"$(date -u -d '73 hours ago' +%Y-%m-%dT%H:%M:%SZ)"'"/' "$HISTORY"
enroll expired-yun yun "$(registration_of reset-yun)"
check "OTP: 유효 시간이 지난 등록 번호로는 등록하지 못한다" grep -q '유효 시간(72시간)이 지났습니다' "$OUT/expired-yun.log"
as kim reset-yun2 otp reset yun --reason "다시 발급"
number="$(registration_of reset-yun2)"
enroll wrong-yun yun "$number" 'k\): ' 000000 'k\): ' 000000 'k\): ' 000000 'k\): ' 000000 'k\): ' 000000
same "OTP: 앱의 번호가 다섯 번 틀리면 등록하지 않는다" "$(grep -c 'OTP를 등록하지 못했습니다' "$OUT/wrong-yun.log") $(id -nG yun | grep -c kasl-otp-pending) $(find "$OTP" -name '.*' -type f | wc -l)" "1 1 0"
known="10.88.3.$(</root/source)"
pending="$SSH_LAB -b $known -i /root/keys/yun.plain"
# sshd는 하위 시스템의 오류 출력을 보내지 않는다: 등록 명령의 종료 코드(3)로 본다
$pending -n -s yun@10.88.3.1 sftp >"$OUT/sftp-yun.log" 2>/dev/null
same "OTP: 등록 전에는 sftp를 요청해도 등록 명령만 실행된다" "$? $(stat -c %s "$OUT/sftp-yun.log")" "3 0"
$pending -tt -L 127.0.0.1:2225:127.0.0.1:22 yun@10.88.3.1 >"$OUT/forward-yun.log" 2>&1 </dev/ptmx &
forward=$!
for _ in {1..20}; do grep -q '준비했으면' "$OUT/forward-yun.log" && break || sleep 0.5; done
same "OTP: 등록 전에도 포트 전달을 거부한다(-L)" \
    "$(ss -Hltn 'sport = :2225' | wc -l) $(timeout 3 bash -c 'exec 3<>/dev/tcp/127.0.0.1/2225 && head -c 3 <&3' 2>/dev/null)" "1 "
kill "$forward" 2>/dev/null
wait "$forward" 2>/dev/null
# 등록 화면을 건너뛰게 하는 설정을 다른 파일이 먼저 정한 서버
sshd_section() { timeout 120 /opt/kasl/server/server-check "$SITE" 2>&1 | sed -n '/^== sshd/,/^== 운영자 계정/p' | grep '^\[문제\]' >"$OUT/$1.log"; }
printf 'AcceptEnv LANG BASH_*\nMatch User yun\n    PermitUserRC yes\n    SetEnv LAB=1\n    ForceCommand /bin/true\n' >/etc/ssh/sshd_config.d/05-lab.conf
sshd_section check-pending
rm /etc/ssh/sshd_config.d/05-lab.conf
same "점검: 등록 화면을 건너뛸 수 있는 sshd 설정" \
    "$(grep -c 'yun.*forcecommand /usr/bin/sudo -n /opt/kasl/server/server-otp-enroll, permituserrc no, setenv SHLVL=1, acceptenv BASH_\*\|yun.*acceptenv BASH_\*, forcecommand /usr/bin/sudo -n /opt/kasl/server/server-otp-enroll, permituserrc no, setenv SHLVL=1' "$OUT/check-pending.log")" 1
sshd_section check-pending-clean
same "점검: 등록 전 운영자가 있어도 기준대로면 sshd에 문제가 없다" "$(cat "$OUT/check-pending-clean.log")" ""
# 등록하는 동안 다른 접속 시도가 RATE_LIMIT 줄을 바꿔도 등록한다
drive "$OUT/again-yun.log" "$SSH_LAB -tt -b 10.88.3.$(</root/source) -i /root/keys/yun.plain yun@10.88.3.1" 'Enter를' '' 'k\): ' k '키 .*(\n|.)*k\): ' "!sed -i 's/RATE_LIMIT 3 30.*/RATE_LIMIT 3 30 1/' $OTP/yun; ${APP#!}" >/dev/null
check "OTP: 5분 안에 같은 PC에서 다시 접속하면 이어서 등록한다" grep -q 'OTP를 등록했습니다: yun' "$OUT/again-yun.log"
otp_forget seo
same "OTP: 다른 운영자의 번호를 거부한다" "$(try seo "$(otp_code yun)")" out
cp /etc/ssh/kasl-keys/kim /root/kim.keys
plain_key kim >>/etc/ssh/kasl-keys/kim
cp "$OTP/yun" "$OTP/kim"
$SSH_LAB -n -i /root/keys/kim.plain -o BatchMode=yes kim@10.88.3.1 true >"$OUT/kim-plain.log" 2>&1
same "OTP: 보안 키 운영자의 계정에 일반 키와 OTP 파일이 있어도 일반 키를 받지 않는다" "$? $(grep -c 'Permission denied (publickey)' "$OUT/kim-plain.log")" "255 1"
section_of check-otp-dirty
check "점검: 접속 방식과 다른 종류의 키" grep -q '^\[경고\].*kim의 키 파일에 접속 방식과 다른' "$OUT/check-otp-dirty.log"
check "점검: 보안 키 운영자에게 남은 OTP 파일" grep -q '^\[경고\].*kim의 OTP 파일이나 그룹이 남아' "$OUT/check-otp-dirty.log"
cat /root/kim.keys >/etc/ssh/kasl-keys/kim
rm -f "$OTP/kim"

# OTP 파일과 PAM 설정이 틀린 상태
broken() { otp_forget seo && "${@:2}" && same "OTP: $1 거부한다" "$(try seo "$(printf '%s\n' "$seo_secret" | oathtool --totp --base32 -)")" out; }
broken "다른 사용자가 읽을 수 있는 OTP 파일은" chmod 0644 "$OTP/seo"
broken "본인이 소유한 OTP 파일은" chown seo "$OTP/seo"
broken "OTP 파일이 없으면" rm "$OTP/seo"
section_of check-otp-missing
check "점검: OTP 파일이 없는 운영자" grep -q '^\[문제\].*seo의 OTP 파일이 없거나' "$OUT/check-otp-missing.log"
printf '%s\n' "$seo_secret" >"$OTP/seo" && chmod 0600 "$OTP/seo"
otp_forget seo
mv /etc/pam.d/kasl-sshd-otp /root/pam.saved
same "OTP: /etc의 PAM 설정이 없어져도 계정 비밀번호를 받지 않는다" "$(try seo seo-own-password-1)" out
otp_forget seo
same "OTP: 그때도 번호로는 접속된다" "$(try seo "$(otp_code seo)")" in
section_of check-pam
check "점검: 없어진 PAM 설정" grep -q '^\[문제\] OTP를 확인하는 PAM 설정(/etc/pam.d/kasl-sshd-otp)' "$OUT/check-pam.log"
mv /root/pam.saved /etc/pam.d/kasl-sshd-otp
section_of check-otp
same "점검: OTP 운영자가 있어도 기준대로면 문제가 없다" "$(grep '^\[문제\]' "$OUT/check-otp.log" | grep -v '읽을 수 없는 줄')" ""
timeout 120 /opt/kasl/server/server-check "$SITE" 2>&1 | sed -n '/^== sshd/,/^== 운영자 계정/p' >"$OUT/check-sshd.log"
same "점검: 두 접속 방식의 sshd 설정을 확인한다" "$(grep -c '^\[확인\] sshd: \(보안 키\|OTP\) 방식의 운영자' "$OUT/check-sshd.log") $(grep '^\[문제\]' "$OUT/check-sshd.log")" "2 "

# 재발급과 접속 방식의 변경
otp_forget seo
same "OTP: 재발급하기 전에는 유예로 접속된다" "$(try seo "$(otp_code seo)") $($graced -b "10.88.3.$(</root/source)" id -un 2>/dev/null)" "in seo"
known="10.88.3.$(</root/source)"
# 발급이 중간에 실패한 재발급. 번호는 앞에서 사용하지 않은 다음 시간 단계의 것이다(앞뒤 한 단계까지 받는다)
printf '#!/bin/sh\nexit 1\n' >/usr/local/sbin/shuf
chmod 755 /usr/local/sbin/shuf
as kim refuse otp reset seo --reason "휴대폰 분실"
rm -f /usr/local/sbin/shuf
$graced -b "$known" true >/dev/null 2>&1
same "OTP: 재발급이 중간에 실패해도 유예와 예전 휴대폰의 번호로 등록 화면에 들어갈 수 없다" \
    "$code $? $(try seo "$(printf '%s\n' "$seo_secret" | oathtool --totp --base32 --now "$(date -u -d '30 seconds' '+%F %T UTC')" -)") $(grep -c '준비했으면\|아직 등록하지' "$OUT/try.log")" "1 255 out 0"
printf '#!/bin/sh\nexit 1\n' >/usr/local/sbin/sync
chmod 755 /usr/local/sbin/sync
as kim refuse otp reset seo --reason "휴대폰 분실"
rm -f /usr/local/sbin/sync
same "OTP: 기록하지 못하면 등록 번호를 표시하지 않는다" "$code $(registration_of refuse)" "1 "
as kim reset-seo otp reset seo --reason "휴대폰 분실"
expect_code "OTP: 재발급" 0 reset-seo
same "OTP: 재발급하면 예전 휴대폰의 번호를 거부한다" "$(try seo "$(printf '%s\n' "$seo_secret" | oathtool --totp --base32 -)")" out
$graced -b "$known" true >/dev/null 2>&1
same "OTP: 재발급하면 유예도 없어진다" "$?" 255
enroll again-seo seo "$(registration_of reset-seo)"
otp_forget seo
same "OTP: 실패한 재발급을 다시 실행하면 새로 등록해 접속된다" "$(grep -c 'OTP를 등록했습니다: seo' "$OUT/again-seo.log") $(try seo "$(otp_code seo)")" "1 in"
as kim to-key change seo --login security-key --ssh-key "$(sk_key seo)" --reason "보안 키 구매"
same "접속 방식: 보안 키로 변경하면 OTP 파일과 그룹이 없어지고 새 키로만 접속된다" \
    "$code $(id -nG seo) $(ls "$OTP/seo" 2>/dev/null)$(wc -l </etc/ssh/kasl-keys/seo) $(login seo id -un 2>&1) $($plain true >/dev/null 2>&1; echo $?)" \
    "0 seo kasl-operator 1 seo 255"
printf '#!/bin/sh\nexit 1\n' >/usr/local/sbin/sync
chmod 755 /usr/local/sbin/sync
as kim refuse change seo --login otp --ssh-key "$(plain_key seo)" --reason 점검
rm -f /usr/local/sbin/sync
same "접속 방식: 기록하지 못하면 이전 방식으로 되돌린다" "$code $(id -nG seo) $(ls "$OTP/seo" 2>/dev/null) $(login seo id -un 2>&1)" "1 seo kasl-operator  seo"
as kim to-otp change seo --login otp --ssh-key "$(plain_key seo)" --reason "보안 키 분실"
same "접속 방식: OTP로 변경하면 등록 번호가 나오고 보안 키로는 접속되지 않는다" \
    "$code $(registration_of to-otp | wc -c) $(id -nG seo) $(login seo id -un >/dev/null 2>&1; echo $?)" "0 9 seo kasl-operator kasl-otp kasl-otp-pending 255"
same "이력: 접속 방식의 변경이 나온다" "$("$OPERATORS" history seo | grep '접속 방식 변경' | awk -F'  ' '{print $6}' | tr '\n' ' ')" "보안 키 OTP "

# root 작업까지 하는 OTP 운영자: 임시 비밀번호와 등록이 한 접속에서 끝난다. 마지막 접속 수단의 보호
as kim add-min add min --person 민루트 --access root --login otp --ssh-key "$(plain_key min)" --wg-key "$(wg_key)" --reason "OTP 운영자"
min_number="$(registration_of add-min)"
min_temporary="$(temporary_of add-min)"
drive "$OUT/enroll-min.log" "$SSH_LAB -tt -b 10.88.3.156 -i /root/keys/min.plain min@10.88.3.1" 'OTP code' "$min_number" \
    '[Cc]urrent.*: ' "$min_temporary" '[Nn]ew.*: ' 'Min-own-word-77' '[Rr]etype.*: ' 'Min-own-word-77' \
    'Enter를' '' 'k\): ' k '키 .*(\n|.)*k\): ' "$APP" >/dev/null
same "OTP root: 임시 비밀번호를 변경하고 비밀번호 없이 등록 명령이 실행된다" "$(grep -c 'OTP를 등록했습니다: min' "$OUT/enroll-min.log") $(id -nG min)" "1 min kasl-operator kasl-admin kasl-otp"
as min last-kim change kim --login otp --ssh-key "$(plain_key kim)" --reason 점검
same "OTP root: 등록을 마친 root 작업 운영자가 있으면 다른 사람의 접속 방식을 변경할 수 있다" "$code" 0
as min refuse otp reset min --reason 점검
same "마지막 접속 수단: 본인이어도 터미널에서 확인하지 않으면 거부한다" "$code $(grep -c '마지막 root 작업 운영자' "$OUT/refuse.log") $(id -nG min | grep -c pending)" "1 1 0"
as kim refuse otp reset min --reason 점검
same "마지막 접속 수단: 새로 접속할 수 없는 다른 운영자가 실행하면 거부한다" "$code $(id -nG min | grep -c pending)" "1 0"
drive "$OUT/last-min.log" "SUDO_USER=min SUDO_UID=$(id -u min) $OPERATORS otp reset min --reason 휴대폰변경" '계정 이름을 입력' min >/dev/null
same "마지막 접속 수단: 본인이 확인하면 재발급한다" "$? $(id -nG min | grep -c pending)" "0 1"
as rescue rescue-min otp reset min --by-person 홍길동 --reason "휴대폰 분실"
same "마지막 접속 수단: 비상 계정은 재발급할 수 있고 영문을 함께 표시한다" "$code $(grep -c 'OTP registration number for min' "$OUT/rescue-min.log")" "0 1"
as rescue refuse otp reset nobody --by-person 홍길동 --reason 점검
check "비상 계정: 실패하면 영문 한 줄을 덧붙인다" grep -q '^Failed\. The reason above is in Korean' "$OUT/refuse.log"
as rescue kim-key change kim --login security-key --ssh-key "$(sk_key kim)" --by-person 홍길동 --reason "점검 끝"
same "접속 방식: 되돌린 첫 운영자가 다시 접속된다" "$code $(login kim id -un 2>&1)" "0 kim"
for account in seo yun min; do
    as kim "remove-$account" remove "$account" --reason 정리 --yes
    same "제외: OTP 파일도 지운다($account)" "$code $(ls "$OTP/$account" 2>/dev/null)" "0 "
done

# --- Lightsail의 비상 접속 --------------------------------------------------------
cert() { # cert <이름> <principal> <CA> [ecdsa의 비트]
    ssh-keygen -q -t ecdsa -b "${4:-256}" -N '' -f "/root/keys/$1"
    ssh-keygen -q -s "/root/keys/$3" -I lab -n "$2" -V -1m:+13m -t rsa-sha2-256 "/root/keys/$1.pub"
}
cert browser ubuntu ca
cert forged ubuntu other-ca
cert wide ubuntu ca 384
cert as-kim kim ca
cert as-rescue rescue ca
printf 'rescue:rescue-own-password-1\n' | chpasswd
browser="$SSH_LAB -i /root/keys/browser -o CertificateFile=/root/keys/browser-cert.pub"
drive "$OUT/emergency.log" "$browser -tt -b 203.0.113.5 ubuntu@10.88.3.1" '[Pp]assword.*: ' rescue-own-password-1 '\$ ' "echo user-\$(id -un)" 'user-rescue' 'sudo -n true; exit' >/dev/null
same "비상 접속: 인증서로 접속하면 rescue의 비밀번호를 묻고 rescue의 셸과 영문 안내가 나온다" \
    "$(grep -c 'user-rescue' "$OUT/emergency.log") $(grep -c 'Korean text may look broken' "$OUT/emergency.log")" "1 1"
# 브라우저의 화면은 OSC 3008을 글자로 표시한다. 셸이 물음마다 보내는 것이 비상 계정과 거기서 연 root 셸에는 없고, 다른 운영자에게는 그대로 있다
# (su와 sudo가 세션의 시작과 끝에 pam_systemd로 한 번씩 보내는 것은 셸의 설정으로 막을 수 없어 세지 않는다)
drive "$OUT/emergency-osc.log" "TERM=xterm $browser -tt -b 203.0.113.5 ubuntu@10.88.3.1" '[Pp]assword.*: ' rescue-own-password-1 \
    'rescue@.*\$ ' 'echo user-$(id -un)' 'user-rescue(\n|.)*\$ ' 'sudo -i' '[Pp]assword.*: ' rescue-own-password-1 \
    'root@.*# ' 'echo user-$(id -un)' 'user-root(\n|.)*# ' 'exit' '\$ ' exit >/dev/null
same "비상 접속: rescue와 sudo -i의 root 셸은 물음마다 화면에 OSC 3008을 보내지 않는다" \
    "$(tr -d '\r' <"$OUT/emergency-osc.log" | grep -caE '^(.*l)?user-(rescue|root)$') $(grep -acE '3008;[^\\]*type=(shell|command)' "$OUT/emergency-osc.log")" "2 0"
drive "$OUT/kim-osc.log" "TERM=xterm $SSH_LAB -tt -i /root/keys/kim.pub -o LogLevel=ERROR kim@10.88.3.1" '\$ ' exit >/dev/null
same "비상 접속: 다른 운영자의 셸은 변경하지 않는다" "$(grep -acE '3008;[^\\]*type=shell' "$OUT/kim-osc.log" | sed 's/^[1-9].*/yes/')" "yes"
drive "$OUT/emergency-wrong.log" "$browser -tt -b 203.0.113.5 ubuntu@10.88.3.1 'echo user-\$(id -un)'" '[Pp]assword.*: ' wrong-password >/dev/null
same "비상 접속: 비밀번호가 틀리면 셸 없이 끝나고 요청한 명령도 실행되지 않는다" "$([[ $? -ne 0 ]] && echo closed) $(grep -c '^user-' "$OUT/emergency-wrong.log")" "closed 0"
# 브라우저 SSH가 화면용 연결과 함께 만드는 SFTP 연결. 터미널이 없으면 su를 실행하지 않아 인증 실패가 기록되지 않는다
su_records() { journalctl --sync && journalctl --no-pager --output cat _COMM=su | wc -l; }
before="$(su_records)"
timeout 20 $browser -n -s -b 203.0.113.5 ubuntu@10.88.3.1 sftp >"$OUT/emergency-sftp.log" 2>&1
same "비상 접속: 터미널이 없는 SFTP 연결은 바로 끝나고 su의 기록을 남기지 않는다" \
    "$? $(grep -c 'Password' "$OUT/emergency-sftp.log") $((before > 0)) $(($(su_records) - before))" "1 0 1 0"
timeout 20 $browser -T -b 203.0.113.5 ubuntu@10.88.3.1 'id -un' >"$OUT/emergency-notty.log" 2>&1 <<<rescue-own-password-1
same "비상 접속: 터미널 없이 비밀번호와 명령을 보내도 실행되지 않는다" "$? $(grep -c 'rescue\|ubuntu$' "$OUT/emergency-notty.log")" "1 0"
# 전달: 인증서는 모두 허용하지만 sshd가 거부한다. 접속은 su가 비밀번호를 묻는 동안 열려 있다
$browser -tt -b 203.0.113.5 -L 127.0.0.1:2222:127.0.0.1:22 -R 127.0.0.1:2223:127.0.0.1:22 ubuntu@10.88.3.1 >"$OUT/forward.log" 2>&1 </dev/ptmx &
forward=$!
for _ in {1..20}; do ss -Hltn 'sport = :2222' | grep -q . && break || sleep 0.5; done
sleep 1
same "비상 접속: 포트 전달을 거부한다(-L, -R)" \
    "$(timeout 3 bash -c 'exec 3<>/dev/tcp/127.0.0.1/2222 && head -c 3 <&3' 2>/dev/null) $(ss -Hltn 'sport = :2223' | wc -l) $(grep -c 'remote port forwarding failed' "$OUT/forward.log")" " 0 1"
kill "$forward" 2>/dev/null
wait "$forward" 2>/dev/null
denied() { # denied <이름> <키> <계정> <출발지>
    $SSH_LAB -n -o BatchMode=yes -i "/root/keys/$2" -o "CertificateFile=/root/keys/$2-cert.pub" -b "$4" "$3@10.88.3.1" true >"$OUT/denied.log" 2>&1
    same "비상 접속: $1 거부한다" "$? $(grep -c 'Permission denied' "$OUT/denied.log")" "255 1"
}
denied "WireGuard 안에서는 ubuntu의 인증서를" browser ubuntu 10.88.3.150
denied "다른 CA의 인증서를" forged ubuntu 203.0.113.5
denied "정한 종류가 아닌 인증서(P-384)를" wide ubuntu 203.0.113.5
denied "운영자 이름의 인증서를 WireGuard 안에서" as-kim kim 10.88.3.150
denied "운영자 이름의 인증서를 WireGuard 밖에서" as-kim kim 203.0.113.5
denied "rescue 이름의 인증서를" as-rescue rescue 203.0.113.5
timeout 120 /opt/kasl/server/server-check "$SITE" 2>&1 | sed -n '/^== 비상 접속/,/^== 방화벽/p' >"$OUT/check-emergency.log"
same "점검: 비상 접속의 설정을 확인한다" "$(grep -c '^\[확인\]' "$OUT/check-emergency.log") $(grep '^\[문제\]' "$OUT/check-emergency.log")" "3 "

# --- 접속기록 내보내기 -----------------------------------------------------------
sudo -u kasl mkdir -p "/srv/$SITE/status" "/srv/$SITE/export/host" "/srv/$SITE/logs/access" 2>/dev/null ||
    setpriv --reuid "$(id -u kasl)" --regid "$(id -g kasl)" --clear-groups mkdir -p "/srv/$SITE/status" "/srv/$SITE/export/host" "/srv/$SITE/logs/access"
same "이력: 사람이 읽는 말로 보인다" "$("$OPERATORS" history lee | head -n 1 | cut -d' ' -f4-)" "추가  lee  이서비스  서비스 작업  보안 키  실행 kim  사유 운영 담당 입사"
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
for hidden in "$first_secret" "$seo_secret" "$seo_number" "$yun_number" "$min_number"; do
    [[ ${#hidden} -ge 8 ]] || fail "OTP의 값을 읽지 못했습니다" "${#hidden}자"
    same "OTP의 비밀 값과 등록 번호가 journald와 기록에 없다" "$(grep -lF -- "$hidden" /root/journal.txt "$HISTORY")" ""
done
if ((kernel_wg)); then
    same "실행 중인 WireGuard가 설정 파일과 같다" "$(wg show wg0 allowed-ips | sort)" "$(awk '/^PublicKey/ {key = $3} /^AllowedIPs/ {print key "\t" $3}' "$WG_CONF" | sort)"
else
    echo "skip 실행 중인 WireGuard의 상태 비교: 이 PC의 커널에서 WireGuard를 만들 수 없습니다"
fi
chmod -R a+rwX /lab/out
echo "done"
