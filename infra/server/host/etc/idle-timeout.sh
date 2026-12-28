# /etc/profile.d/kasl-idle-timeout.sh — 쓰지 않는 서버 접속을 끊는다 (docs/environment/roles/server-access.md "쓰지 않는 접속")
# server-setup이 놓고 /etc/bash.bashrc의 한 줄(로그인 셸이 아닌 root 셸 등)과 kasl-shell도 이 파일을 읽는다. server-check가 확인한다.
#
# 개인정보의 안전성 확보조치 기준 제6조 제4항: 일정 시간 이상 업무처리를 하지 않으면 접속이 자동으로 차단되게 한다. 시간은 기준에 숫자가 없어
# 스스로 정한다. 관리자 화면의 비활동 시간과 같은 15분이다.
# - bash는 프롬프트를 보인 뒤 이 시간 동안 입력 줄이 없으면 끝난다. 명령(배포, 복구, 백업)이 도는 동안은 재지 않는다.
# - 대화형 셸에만 건다. 내보내지 않는다: 내보내면 셸에서 부른 스크립트의 read도 이 시간에 끊긴다.
# - 셸 안에서 값을 바꾸거나 지울 수 없다(readonly). 새 bash를 설정 파일 없이 띄우는 것까지 막지는 못한다.
case "$-" in
    *i*)
        if [ -n "${BASH_VERSION:-}" ]; then
            # 두 번 읽히면(로그인 셸은 bash.bashrc와 profile.d를 모두 읽는다) 이미 readonly라 조용히 넘어간다
            { export -n TMOUT && readonly TMOUT=900; } 2>/dev/null || :
        fi
        ;;
esac
