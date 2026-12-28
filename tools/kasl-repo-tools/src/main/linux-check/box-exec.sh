#!/bin/bash
# ./kasl-repo check deploy가 리눅스 검사 컨테이너에 넣는 명령의 진입점. 이 PC는 명령의 낱말을 모두 "a" 뒤에 base64로 바꿔 넘긴다(podman exec의 인자).
# Windows의 Java는 인자 안의 큰따옴표를 이스케이프하지 않아(sh -c 스크립트, podman의 --format 템플릿) 그대로 넘기면 낱말이 깨진다. base64 글자만
# 넘기면 OS와 상관없이 같은 낱말이 컨테이너에 닿는다.
#
# 풀면: [cd=<폴더>] [in=<파일>] [out=<파일>|append=<파일>|both=<파일>] [err=<파일>] [env=<이름=값>]... -- <명령> <인자>...
# 폴더와 파일은 컨테이너 안의 경로다(작업 폴더의 볼륨). 입출력을 컨테이너 안의 파일로 리다이렉트하는 것도 여기서 한다.
set -u

dec() {
    local value
    value=$(printf '%s' "${1#a}" | base64 -d && printf x) || {
        echo "box-exec: 낱말을 풀지 못했습니다" >&2
        exit 126
    }
    REPLY=${value%x}
}

cd_dir=
in_file=
out_file=
out_append=0
merge=0
err_file=
envs=()
while [ "$#" -gt 0 ]; do
    dec "$1"
    shift
    case $REPLY in
        --) break ;;
        cd=*) cd_dir=${REPLY#cd=} ;;
        in=*) in_file=${REPLY#in=} ;;
        out=*) out_file=${REPLY#out=} out_append=0 ;;
        append=*) out_file=${REPLY#append=} out_append=1 ;;
        both=*) out_file=${REPLY#both=} out_append=0 merge=1 ;;
        err=*) err_file=${REPLY#err=} ;;
        env=*) envs+=("${REPLY#env=}") ;;
        *)
            echo "box-exec: 모르는 설정입니다: $REPLY" >&2
            exit 126
            ;;
    esac
done
args=()
for word in "$@"; do
    dec "$word"
    args+=("$REPLY")
done
if [ "${#args[@]}" -eq 0 ]; then
    echo "box-exec: 명령이 없습니다" >&2
    exit 126
fi
if [ -n "$cd_dir" ]; then
    cd "$cd_dir" || exit 126
fi
if [ -n "$in_file" ]; then
    exec <"$in_file" || exit 126
fi
if [ -n "$out_file" ]; then
    mkdir -p "$(dirname "$out_file")" || exit 126
    if [ "$out_append" = 1 ]; then
        exec >>"$out_file" || exit 126
    else
        exec >"$out_file" || exit 126
    fi
    if [ "$merge" = 1 ]; then
        exec 2>&1
    fi
fi
if [ -n "$err_file" ]; then
    mkdir -p "$(dirname "$err_file")" || exit 126
    exec 2>"$err_file" || exit 126
fi
# 환경 변수는 마지막에 정한다: 테스트가 가짜 명령 폴더를 앞에 붙인 PATH를 주어도 위의 mkdir·base64는 진짜를 쓴다
for assignment in "${envs[@]}"; do
    case $assignment in
        [A-Za-z_]*=*) ;;
        *)
            echo "box-exec: 환경 변수의 모양이 틀렸습니다: ${assignment%%=*}" >&2
            exit 126
            ;;
    esac
    export "${assignment?}" || {
        echo "box-exec: 환경 변수를 정하지 못했습니다: ${assignment%%=*}" >&2
        exit 126
    }
done
exec "${args[@]}"
