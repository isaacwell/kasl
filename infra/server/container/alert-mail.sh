#!/bin/sh
# alert-mail.sh — 호스트 알림 메일을 SMTP로 바로 보낸다 (curl 이미지 안에서 실행)
# 앱·DB가 멈췄거나 디스크가 차서 앱이 메일을 못 보낼 때의 경로다 (docs/manual/operator/08-alerts-incidents.md "알림이 오는 길").
#
# 환경: KASL_SITE, KASL_ALERT_KIND, KASL_ALERT_SMTP_HOST, KASL_ALERT_SMTP_PORT, KASL_ALERT_FROM, KASL_ALERT_RECIPIENTS(쉼표),
#       KASL_ALERT_CONNECT_ADDRESS(있으면 SMTP 서버 대신 이 주소의 같은 포트로 잇는다: 아웃바운드 프록시. TLS 확인은 원래 이름으로 한다)
# 비밀 값: /run/kasl/secrets/smtp-username, /run/kasl/secrets/smtp-password (앱과 같은 발송 전용 자격 증명)
#
# 제목은 "[사이트] 종류", 본문은 종류와 시각뿐이다. 개인정보와 파일 내용을 넣지 않는다.
set -eu

site="${KASL_SITE:?}"
kind="${KASL_ALERT_KIND:?}"
host="${KASL_ALERT_SMTP_HOST:?}"
port="${KASL_ALERT_SMTP_PORT:-587}"
from="${KASL_ALERT_FROM:?}"
recipients="${KASL_ALERT_RECIPIENTS:?}"
connect_address="${KASL_ALERT_CONNECT_ADDRESS:-}"

case "$kind" in
    disk-80) title="디스크 사용률 80% 초과" ;;
    disk-95) title="디스크 사용률 95% 초과" ;;
    disk-ok) title="디스크 사용률 정상으로 돌아옴" ;;
    restart-loop-*) title="서비스 재시작 반복: ${kind#restart-loop-}" ;;
    restart-ok-*) title="서비스 재시작 반복 해소: ${kind#restart-ok-}" ;;
    reboot-deferred) title="보안 업데이트 뒤 재부팅이 미뤄지고 있음" ;;
    reboot-ok) title="미뤄지던 재부팅 해소" ;;
    reboot-forced) title="미룬 횟수의 상한을 넘겨 재부팅함" ;;
    test) title="호스트 알림 테스트" ;;
    *) title="서비스 실패: $kind" ;;
esac
# 제목과 본문에 줄바꿈이 섞이지 않게 한다(유닛 이름에서 온 값이다)
title="$(printf '%s' "$title" | tr -d '\r\n')"
now="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

subject_b64="$(printf '[%s] %s' "$site" "$title" | base64 | tr -d '\n')"
# 임시 파일을 두는 곳(컨테이너의 tmpfs). 검사(./kasl-repo check deploy)만 다른 곳으로 바꾼다
work="${KASL_ALERT_WORK_DIR:-/tmp}"
message="$work/message"
{
    printf 'From: %s\r\n' "$from"
    printf 'To: %s\r\n' "$recipients"
    printf 'Subject: =?UTF-8?B?%s?=\r\n' "$subject_b64"
    printf 'Date: %s\r\n' "$(date -R)"
    printf 'MIME-Version: 1.0\r\n'
    printf 'Content-Type: text/plain; charset=UTF-8\r\n'
    printf 'Content-Transfer-Encoding: 8bit\r\n'
    printf 'Auto-Submitted: auto-generated\r\n'
    printf '\r\n'
    printf '사이트: %s\r\n' "$site"
    printf '종류: %s\r\n' "$title"
    printf '시각: %s\r\n' "$now"
    printf '\r\n'
    printf '서버에서 앱을 거치지 않고 보낸 알림입니다. 자세한 내용은 서버에서 확인하세요.\r\n'
} >"$message"

# curl 설정 파일의 따옴표 값으로 쓸 수 있게 \ 와 " 를 이스케이프한다(curl은 따옴표 안에서 \\ 와 \" 를 푼다).
# 줄바꿈이 든 값은 받지 않는다: 설정 파일에 줄이 하나 더 생겨 다른 옵션으로 읽힌다.
# 값은 셸 내장 명령(printf)과 파이프로만 지나가므로 프로세스 목록(명령줄 인자)에 나오지 않는다.
conf_value() {
    case "$2" in
        *"$newline"* | *"$carriage_return"*)
            echo "알림 이메일: $1 값에 줄바꿈이 있습니다" >&2
            exit 1
            ;;
    esac
    printf '%s' "$2" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g'
}
newline='
'
carriage_return="$(printf '\r')"

# 자격 증명을 명령줄에 올리지 않게 설정 파일(tmpfs)로 넘긴다. 파일은 이 사용자만 읽는다
secrets="${KASL_ALERT_SECRETS_DIR:-/run/kasl/secrets}"
config="$work/curl.conf"
umask 077
username="$(cat "$secrets/smtp-username")"
case "$username" in
    *:*)
        # curl은 user 값을 첫 ':'에서 사용자와 비밀번호로 나눈다
        echo "알림 이메일: SMTP 사용자 이름에 ':'이 있습니다" >&2
        exit 1
        ;;
esac
# 값을 먼저 변수에 담는다: 대입에서 실패하면(줄바꿈이 든 값) set -e로 여기서 끝난다
conf_host="$(conf_value host "$host")"
conf_port="$(conf_value port "$port")"
conf_from="$(conf_value from "$from")"
conf_recipients="$(conf_value recipients "$recipients")"
conf_connect="$(conf_value connect-address "$connect_address")"
conf_username="$(conf_value smtp-username "$username")"
conf_password="$(conf_value smtp-password "$(cat "$secrets/smtp-password")")"
{
    printf 'url = "smtp://%s:%s"\n' "$conf_host" "$conf_port"
    printf 'ssl-reqd\n'
    # curl --connect-to: 연결할 곳만 아웃바운드 프록시로 바꾸고 STARTTLS의 서버 이름 확인은 URL의 이름으로 한다
    [ -z "$conf_connect" ] || printf 'connect-to = "%s:%s:%s:%s"\n' "$conf_host" "$conf_port" "$conf_connect" "$conf_port"
    printf 'user = "%s:%s"\n' "$conf_username" "$conf_password"
    printf 'mail-from = "%s"\n' "$conf_from"
    old_ifs="$IFS"
    IFS=','
    for recipient in $conf_recipients; do
        printf 'mail-rcpt = "%s"\n' "$recipient"
    done
    IFS="$old_ifs"
    printf 'upload-file = "%s"\n' "$message"
    printf 'max-time = 60\n'
    printf 'silent\nshow-error\n'
} >"$config"
unset username conf_username conf_password

curl --config "$config"
echo "알림 이메일을 보냈습니다: [$site] $title"
