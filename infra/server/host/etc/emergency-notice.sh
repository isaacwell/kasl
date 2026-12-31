# /etc/profile.d/kasl-emergency.sh — 비상 계정 rescue로 로그인하면 영문 안내를 표시한다 (docs/manual/operator/08-alerts-incidents.md)
# server-setup이 설치한다. 브라우저의 SSH 화면(Lightsail)은 한글을 표시하지 못할 수 있어 이 안내만 영문이다.
case "$-" in
    *i*)
        if [ "$(id -un)" = rescue ]; then
            cat <<'NOTICE'

Emergency account (rescue). Korean text may look broken in this terminal.
Copy it into an editor on your PC to read it.

Give every option on the command line, and type the values in English:
  sudo server-operators list
  sudo server-operators otp reset <account> --by-person "<your name>" --reason "<reason>"
  sudo server-operators key add <account> --ssh-key "<public key>" --by-person "<your name>" --reason "<reason>"
  sudo server-operators password <account> --by-person "<your name>" --reason "<reason>"
  sudo server-check <site>
When you finish, close SSH port 22 in the AWS firewall.

NOTICE
        fi
        ;;
esac
