# /etc/profile.d/kasl-emergency.sh — 비상 계정 rescue로 로그인하면 영문 안내를 표시한다 (docs/manual/operator/08-alerts-incidents.md)
# server-setup이 설치한다. 브라우저의 SSH 화면(Lightsail)은 한글을 표시하지 못할 수 있어 이 안내만 영문이다.
# 이 파일은 sh도 읽는다(/etc/profile). bash에만 있는 문법을 쓰지 않는다.
#
# systemd의 80-systemd-osc-context.sh는 물음마다 터미널에 문맥(OSC 3008)을 보낸다. 이것을 모르는 브라우저의 화면에는 machine-id를 포함한 글자로
# 나타나고 복사된다. 비상 계정과 거기서 sudo -i로 연 root 셸에서만 그 함수를 비운다. PROMPT_COMMAND와 PS0은 지우지 않는다: 다른 파일이 넣은 값이
# 있을 수 있다. 80-보다 뒤에 읽혀야 하므로 이 파일의 이름은 글자로 시작한다.
# sudo를 실행할 때 pam_systemd가 세션의 시작과 끝에 한 번씩 보내는 것은 여기서 막을 수 없다.
case "$-" in
    *i*)
        kasl_emergency_user="$(id -un)"
        if [ "$kasl_emergency_user" = rescue ] || { [ "$kasl_emergency_user" = root ] && [ "${SUDO_USER:-}" = rescue ]; }; then
            __systemd_osc_context_precmdline() { :; }
            __systemd_osc_context_ps0() { :; }
        fi
        if [ "$kasl_emergency_user" = rescue ]; then
            # su로 전환할 때 pam_systemd도 한 번 보낸다. 셸이 시작하기 전이라 화면을 지운다
            [ "${TERM:-dumb}" = dumb ] || printf '\033[H\033[2J'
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
        unset kasl_emergency_user
        ;;
esac
