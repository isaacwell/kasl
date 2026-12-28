# shellcheck shell=bash
# kasl-shell이 여는 셸의 시작 파일. 쓰지 않는 접속을 끊는 설정을 읽고, 프롬프트로 kasl임을 보인다.
# bash가 이보다 먼저 읽는 /etc/bash.bashrc가 프롬프트를 바꾸므로 여기서 정한다
# shellcheck source=../host/etc/idle-timeout.sh
source "$(dirname "${BASH_SOURCE[0]}")/../host/etc/idle-timeout.sh"
PS1='[kasl@\h \W]\$ '
