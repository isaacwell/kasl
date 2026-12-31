#!/bin/bash
# user-data.sh — 서버 생성 때 넣는 시작 스크립트 (Lightsail·EC2 user data)
# docs/manual/operator/02-server-setup.md "서버 만들기". 첫 운영자의 계정과 공개 키, WireGuard 설치와 서버 키 생성, 최소 방화벽.
# 비밀 값을 넣지 않는다(인스턴스 메타데이터로 남는다). 아래 값은 모두 공개해도 되는 값이다. 운영자의 실제 이름도 넣지 않는다.
# WireGuard 서버 키는 서버에서 만들고 서버 밖으로 내보내지 않는다. 공개 키만 확인해 PC에 등록한다.
# 값이 틀리면 아무것도 바꾸지 않고 /root/kasl-user-data-error.txt에 이유를 남긴다(클라우드의 기본 접속은 그대로다). 중간에 실패해도 같은 파일에 남긴다.
#
# 본문은 bash로 작성했지만 이 파일이 bash로 실행된다고 보지 않는다. 클라우드가 자기 스크립트(#!/bin/sh)를 앞에 붙이면 첫 줄이 달라져
# sh(Ubuntu는 dash)가 전체를 실행한다. 그래서 아래의 본문을 파일로 저장해 bash로 실행한다. 이 겉부분은 POSIX sh의 문법만 쓴다.
# 앞에 붙은 스크립트가 set -e나 set -u를 켜 두었어도 동작한다. 본문의 검사(shellcheck, bash -n)는 ./kasl-repo check deploy가 꺼내서 한다.
kasl_script="$(mktemp /root/kasl-user-data.XXXXXX)"
cat >"$kasl_script" <<'KASL_USER_DATA'
#!/bin/bash
set -euo pipefail
# 어느 줄에서 멈췄는지 남긴다. 값이 틀린 때처럼 이유를 적고 끝내는 곳(exit)에는 걸리지 않는다
# (비상 접속의 브라우저 화면은 한글을 표시하지 못할 수 있어, 남기는 파일에는 영문을 먼저 적는다)
trap 'printf "The start script failed (line %s, exit code %s): %s\nDelete this server and create it again. Log: /var/log/cloud-init-output.log\n시작 스크립트가 중간에 실패했습니다(본문 %s번째 줄, 종료 코드 %s): %s\n이 서버를 삭제하고 다시 만드세요. 자세한 기록: /var/log/cloud-init-output.log\n" "$LINENO" "$?" "$BASH_COMMAND" "$LINENO" "$?" "$BASH_COMMAND" | tee /root/kasl-user-data-error.txt >&2' ERR

# --- 서버를 만들기 전에 채운다 (서버를 만드는 사람이 첫 운영자다) -----------------
# 이 서버에서 쓸 자기 계정 이름 (영문 소문자로 시작, 소문자·숫자·-, 2~31자. 예: kim). 여러 사람이 함께 쓰는 이름은 쓰지 않는다
FIRST_OPERATOR=""
# 자기 SSH 공개 키. 키의 종류가 접속 방식이 된다:
#   sk-ssh-ed25519@openssh.com AAAA…  하드웨어 보안 키(권장)
#   ssh-ed25519 AAAA…                 일반 키. 휴대폰 인증 앱의 OTP가 함께 필요하고, OTP는 첫 server-setup이 등록한다(여기에 비밀 값을 넣지 않는다)
FIRST_OPERATOR_SSH_KEY=""
# 자기 PC의 WireGuard 공개 키
FIRST_OPERATOR_WG_KEY=""
# 서버 번호(0~255): WireGuard 대역 10.88.<번호>.0/24 (서버 .1, 첫 운영자 .2). 운영자 PC가 여러 서버(개발·운영, 여러 사이트)에 함께 연결하므로
# 서버마다 다른 번호를 쓴다. 운영자 PC의 서버 파일(deploy/servers/<별칭>.conf)의 WG_ADDRESS=10.88.<번호>.1과 같다
SERVER_NUMBER=""
WG_PORT="51820"
# ---------------------------------------------------------------------------------

# 값의 형식부터 본다: 틀린 채로 진행하면 아무도 들어갈 수 없는 서버가 된다
problem=""
key_pattern='^(sk-ssh-ed25519@openssh\.com|ssh-ed25519) [A-Za-z0-9+/]+=*( [^[:cntrl:]]*)?$'
if [[ ! "$FIRST_OPERATOR" =~ ^[a-z][a-z0-9-]{1,30}$ ]]; then
    problem="FIRST_OPERATOR는 영문 소문자로 시작하고 소문자·숫자·-로 2~31자여야 합니다"
elif [[ " root kasl rescue ubuntu ssm-user op ops admin operator operators team dev " == *" $FIRST_OPERATOR "* ]] ||
    getent passwd "$FIRST_OPERATOR" >/dev/null || getent group "$FIRST_OPERATOR" >/dev/null; then
    [[ -e /etc/ssh/kasl-keys/$FIRST_OPERATOR ]] || problem="FIRST_OPERATOR로 사용할 수 없는 이름입니다(이미 있거나 여러 사람이 함께 사용하는 이름)"
fi
if [[ -z "$problem" && ! "$FIRST_OPERATOR_SSH_KEY" =~ $key_pattern ]] ||
    { [[ -z "$problem" ]] && ! ssh-keygen -l -f - <<<"$FIRST_OPERATOR_SSH_KEY" >/dev/null 2>&1; }; then
    problem="FIRST_OPERATOR_SSH_KEY는 SSH 공개 키 한 줄(보안 키 sk-ssh-ed25519@openssh.com AAAA… 또는 OTP와 함께 사용하는 일반 키 ssh-ed25519 AAAA…)이어야 합니다"
elif [[ -z "$problem" && ! "$FIRST_OPERATOR_WG_KEY" =~ ^[A-Za-z0-9+/]{42}[AEIMQUYcgkosw048]=$ ]]; then
    problem="FIRST_OPERATOR_WG_KEY는 WireGuard 공개 키(44자)여야 합니다"
elif [[ -z "$problem" && ! "$SERVER_NUMBER" =~ ^(0|[1-9][0-9]?|1[0-9][0-9]|2[0-4][0-9]|25[0-5])$ ]]; then
    problem="SERVER_NUMBER는 0~255여야 합니다"
elif [[ -z "$problem" ]] && { [[ ! "$WG_PORT" =~ ^[1-9][0-9]{0,4}$ ]] || ((WG_PORT > 65535)); }; then
    problem="WG_PORT는 1~65535여야 합니다"
fi
if [[ -n "$problem" ]]; then
    [[ "$problem" =~ ^[A-Z_]+ ]]
    printf 'A value in the start script is wrong (%s), so nothing was changed. Delete this server, correct the value and create it again.\n시작 스크립트의 값이 올바르지 않아 아무것도 변경하지 않았습니다: %s\n이 서버를 삭제하고 값을 수정해 다시 만드세요.\n' "${BASH_REMATCH[0]}" "$problem" |
        tee /root/kasl-user-data-error.txt >&2
    exit 1
fi

export DEBIAN_FRONTEND=noninteractive
apt-get update -q
packages=(wireguard-tools nftables)
groups=kasl-operator,kasl-admin
login=security-key
if [[ "$FIRST_OPERATOR_SSH_KEY" == ssh-ed25519\ * ]]; then
    # OTP 방식: OTP를 확인하는 PAM 모듈과, 첫 server-setup의 등록 화면이 쓰는 QR 도구
    login=otp
    packages+=(libpam-google-authenticator qrencode)
    groups+=,kasl-otp,kasl-otp-pending
fi
apt-get install -y -q --no-install-recommends "${packages[@]}"

# 첫 운영자. 이름·그룹·uid 범위·파일의 자리와 형식은 서버 도구(lib/common.sh "운영자 계정", server-operators)와 같아야 한다
groupadd --force kasl-operator
groupadd --force kasl-admin
if [[ "$login" == otp ]]; then
    groupadd --force kasl-otp
    groupadd --force kasl-otp-pending
fi
# 다른 계정(kasl, rescue, ssm-user)이 운영자의 uid 범위(20000~29999)를 쓰지 않게 한다
sed -i -E 's/^(UID_MAX|GID_MAX)[[:space:]].*/\1 19999/' /etc/login.defs
if ! id "$FIRST_OPERATOR" >/dev/null 2>&1; then
    groupadd --key GID_MAX=29999 --gid 20000 "$FIRST_OPERATOR"
    useradd --key UID_MAX=29999 --uid 20000 --gid "$FIRST_OPERATOR" --create-home --shell /bin/bash "$FIRST_OPERATOR"
fi
day="$(TZ=Asia/Seoul date +%Y-%m-%d)"
read -r key_type key_data _ <<<"$FIRST_OPERATOR_SSH_KEY"
install -d -m 0755 /etc/ssh/kasl-keys
printf '%s %s %s %s\n' "$key_type" "$key_data" "$FIRST_OPERATOR" "$day" >"/etc/ssh/kasl-keys/$FIRST_OPERATOR"
chmod 0644 "/etc/ssh/kasl-keys/$FIRST_OPERATOR"
# sshd가 그 폴더도 읽게 한다. 클라우드가 넣은 기본 계정의 키(홈의 authorized_keys)도 아직 함께 읽는다:
# 첫 운영자가 실제로 들어올 수 있는지 확인되기 전이다. 좁히는 것은 그 운영자가 들어와 실행한 server-setup이 한다
printf '%s\n' 'AuthorizedKeysFile /etc/ssh/kasl-keys/%u .ssh/authorized_keys' >/etc/ssh/sshd_config.d/10-kasl.conf
mkdir -p /run/sshd
if ! sshd -t; then
    rm -f /etc/ssh/sshd_config.d/10-kasl.conf
    printf 'The sshd configuration is not valid. Delete this server and create it again.\nsshd 설정이 올바르지 않습니다. 이 서버를 삭제하고 다시 만드세요.\n' | tee /root/kasl-user-data-error.txt >&2
    exit 1
fi
# server-setup을 처음 실행할 sudo 권한. 본 규칙(host/etc/sudoers-kasl)은 server-setup이 넣는다
sudoers_draft="$(mktemp)"
printf '%%kasl-admin ALL=(ALL) ALL\n' >"$sudoers_draft"
visudo --check --quiet --file "$sudoers_draft"
install -m 0440 "$sudoers_draft" /etc/sudoers.d/kasl
rm -f "$sudoers_draft"

# WireGuard: 서버 키는 여기서 만든다. 개인 키를 wg0.conf에 두어(0600, 폴더 0700) 설정을 다시 읽어도(wg syncconf) 키가 남는다
umask 077
install -d -m 0700 /etc/wireguard
if [[ ! -s /etc/wireguard/wg0.conf ]]; then
    cat >/etc/wireguard/wg0.conf <<CONF
[Interface]
PrivateKey = $(wg genkey)
Address = 10.88.${SERVER_NUMBER}.1/24
ListenPort = ${WG_PORT}

[Peer]
# operator: ${FIRST_OPERATOR}
PublicKey = ${FIRST_OPERATOR_WG_KEY}
AllowedIPs = 10.88.${SERVER_NUMBER}.2/32
CONF
fi

# 권한 부여 기록의 첫 줄(「개인정보의 안전성 확보조치 기준」 제5조 제3항). 사람 이름은 server-setup 뒤에 server-operators change로 더한다
install -d -m 0700 /var/lib/kasl-operators
if [[ ! -s /var/lib/kasl-operators/history.jsonl ]]; then
    fingerprint="$(ssh-keygen -l -f "/etc/ssh/kasl-keys/$FIRST_OPERATOR" | awk '{print $2}')"
    printf '{"at":"%s","action":"add","account":"%s","person":"","uid":%s,"access":"root","login":"%s","by":"user-data","approved_by":"","reason":"서버 생성","ssh_fingerprints":["%s"],"wg_addresses":["10.88.%s.2"]}\n' \
        "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$FIRST_OPERATOR" "$(id -u "$FIRST_OPERATOR")" "$login" "$fingerprint" "$SERVER_NUMBER" \
        >/var/lib/kasl-operators/history.jsonl
    printf '20001\n' >/var/lib/kasl-operators/next-uid
fi
# 권한은 기록을 쓴 뒤에 준다. sudo 비밀번호는 비상 접속으로 처음 들어와 정한다(여기에 넣지 않는다)
usermod --append --groups "$groups" "$FIRST_OPERATOR"
systemctl reload-or-restart ssh
systemctl enable --now wg-quick@wg0

# 최소 방화벽: WireGuard와 22번(비상 접속. 평소에는 AWS 방화벽이 닫는다)만 받는다. server-setup이 본 규칙으로 바꾼다
cat >/etc/nftables.conf <<CONF
#!/usr/sbin/nft -f
flush ruleset
table inet kasl {
	chain input {
		type filter hook input priority filter; policy drop;
		ct state established,related accept
		iif lo accept
		udp dport ${WG_PORT} accept
		tcp dport 22 accept
		icmp type echo-request limit rate 10/second accept
		icmpv6 type { echo-request, nd-neighbor-solicit, nd-neighbor-advert, nd-router-advert } accept
	}
	chain forward {
		type filter hook forward priority filter; policy drop;
	}
}
CONF
systemctl enable --now nftables
nft -f /etc/nftables.conf

# ② 서버 공개 키 확인: 브라우저 SSH(Lightsail)나 SSM(EC2)으로 한 번 들어와 아래 파일을 본다.
# 이 파일은 끝까지 실행했다는 표시이기도 하다(server-setup이 본다). 마지막에 만든다. cloud-init status는 재부팅하면 done으로 바뀌어 표시가 되지 못한다
server_key="$(wg show wg0 public-key)"
printf 'WireGuard server public key: %s\nWireGuard 서버 공개 키: %s\n' "$server_key" "$server_key" >/root/kasl-wireguard-public-key.txt
KASL_USER_DATA
if bash "$kasl_script" </dev/null; then
    rm -f "$kasl_script"
else
    rm -f "$kasl_script"
    if [ ! -s /root/kasl-user-data-error.txt ]; then
        echo "The start script did not finish. Delete this server and create it again. Log: /var/log/cloud-init-output.log" >/root/kasl-user-data-error.txt
        echo "시작 스크립트가 끝까지 실행되지 않았습니다. 이 서버를 삭제하고 다시 만드세요. 자세한 기록: /var/log/cloud-init-output.log" >>/root/kasl-user-data-error.txt
    fi
    exit 1
fi
