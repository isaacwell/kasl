# ./kasl-repo check deploy의 파일 통로. 리눅스 검사 컨테이너 안에서 한 번 띄워 두고, 이 PC의 검사(Java)가 표준 입력으로 보낸 요청마다 컨테이너 안의
# 작업 폴더(리눅스 파일 시스템)의 파일을 읽고 쓴다. 이 PC의 공유 폴더를 거치지 않으므로 Windows에서도 권한(0777)과 경로(C:\…)가 섞이지 않는다.
#
# 요청: 한 줄. 첫 낱말은 동작 이름, 나머지는 "a" 뒤에 base64로 바꾼 인자(공백으로 나눔).
# 답: "ok <base64 결과>" 또는 "err <base64 오류>" 한 줄.
# 모든 경로(링크의 대상 포함)는 루트 폴더(인자 하나, 기본 /kasl: 실행마다 만든 볼륨) 안이어야 한다. 링크를 따라 밖으로 나가는 경로는 거부한다.
import base64
import os
import shutil
import stat
import sys


def dec(text):
    # 인자는 앞에 "a"를 붙여 온다: 빈 값도 공백으로 나눌 때 사라지지 않는다
    return base64.b64decode(text[1:].encode("ascii"))


def enc(data):
    return base64.b64encode(data).decode("ascii")


ROOT = os.path.realpath(sys.argv[1] if len(sys.argv) > 1 else "/kasl")


def inside(real):
    return real == ROOT or real.startswith(ROOT + os.sep)


def confine(p, follow=True):
    # follow: 끝의 링크까지 따라간 곳을 본다. 아니면 링크 자신(부모 폴더를 따라간 곳 + 이름)을 본다(지우기, 링크 만들기)
    if not os.path.isabs(p):
        raise ValueError("절대 경로가 아닙니다: " + p)
    if follow:
        real = os.path.realpath(p)
    else:
        real = os.path.join(os.path.realpath(os.path.dirname(p)), os.path.basename(p))
    if not inside(real):
        raise ValueError("루트 폴더(" + ROOT + ") 밖의 경로입니다: " + p)
    return p


def path(arg, follow=True):
    return confine(dec(arg).decode("utf-8"), follow)


def raw(arg):
    return dec(arg).decode("utf-8")


def kind(p, follow):
    try:
        st = os.stat(p) if follow else os.lstat(p)
    except FileNotFoundError:
        return b"-"
    except NotADirectoryError:
        return b"-"
    if stat.S_ISLNK(st.st_mode):
        return b"l"
    if stat.S_ISREG(st.st_mode):
        return b"f"
    if stat.S_ISDIR(st.st_mode):
        return b"d"
    return b"o"


def unlock(p):
    # rm -rf가 권한을 잠근 폴더(chmod 000)를 지울 수 있게 먼저 푼다
    for top, dirs, _files in os.walk(p):
        for name in dirs:
            full = os.path.join(top, name)
            if not os.path.islink(full):
                try:
                    os.chmod(full, 0o750)
                except OSError:
                    pass


def remove(p):
    if os.path.islink(p) or (os.path.exists(p) and not os.path.isdir(p)):
        os.unlink(p)
    elif os.path.isdir(p):
        try:
            os.chmod(p, 0o750)
        except OSError:
            pass
        unlock(p)
        shutil.rmtree(p)


def parent(p):
    directory = os.path.dirname(p)
    if directory:
        os.makedirs(directory, exist_ok=True)


def put(path_arg, data_arg, mode_arg):
    p = path(path_arg, False)
    parent(p)
    if os.path.lexists(p):
        remove(p)
    with open(p, "wb") as f:
        f.write(dec(data_arg))
    os.chmod(p, int(raw(mode_arg), 8))


def handle(op, args):
    if op == "read":
        with open(path(args[0]), "rb") as f:
            return f.read()
    if op == "write" or op == "append":
        p = path(args[0])
        parent(p)
        with open(p, "ab" if op == "append" else "wb") as f:
            f.write(dec(args[1]))
        return b""
    if op == "put":
        put(args[0], args[1], args[2])
        return b""
    if op == "putmany":
        # put을 여러 번(인자 셋씩). 이 PC의 파일을 넣을 때 요청 수를 줄인다(Windows의 podman machine에서는 요청 하나가 느리다)
        if len(args) % 3 != 0:
            raise ValueError("putmany의 인자는 셋씩입니다")
        for i in range(0, len(args), 3):
            put(args[i], args[i + 1], args[i + 2])
        return b""
    if op == "kind":
        follow = raw(args[1]) == "1"
        return kind(path(args[0], follow), follow)
    if op == "list":
        p = path(args[0])
        if not os.path.isdir(p):
            return b""
        return "\n".join(sorted(os.listdir(p))).encode("utf-8")
    if op == "walk":
        p = path(args[0])
        found = []
        if os.path.isdir(p):
            for top, dirs, files in os.walk(p):
                dirs.sort()
                for name in files:
                    full = os.path.join(top, name)
                    if os.path.isfile(full) and not os.path.islink(full):
                        found.append(os.path.relpath(full, p))
        return "\n".join(sorted(found)).encode("utf-8")
    if op == "mkdirs":
        os.makedirs(path(args[0]), exist_ok=True)
        return b""
    if op == "delete":
        remove(path(args[0], False))
        return b""
    if op == "touch":
        p = path(args[0])
        parent(p)
        with open(p, "ab"):
            pass
        os.utime(p, None)
        return b""
    if op == "chmod":
        os.chmod(path(args[0]), int(raw(args[1]), 8))
        return b""
    if op == "mode":
        try:
            return format(stat.S_IMODE(os.stat(path(args[0])).st_mode), "o").encode("ascii")
        except FileNotFoundError:
            return b""
    if op == "size":
        p = path(args[0])
        return str(os.path.getsize(p) if os.path.isfile(p) else -1).encode("ascii")
    if op == "copy":
        source, target = path(args[0]), path(args[1])
        parent(target)
        if raw(args[2]) == "1":
            shutil.copy2(source, target, follow_symlinks=False)
        else:
            shutil.copyfile(source, target)
        return b""
    if op == "copytree":
        source, target = path(args[0]), path(args[1])
        parent(target)
        shutil.copytree(source, target, symlinks=True, dirs_exist_ok=True)
        return b""
    if op == "move":
        source, target = path(args[0], False), path(args[1], False)
        parent(target)
        if os.path.isdir(target) and not os.path.islink(target):
            remove(target)
        os.replace(source, target)
        return b""
    if op == "symlink":
        link = path(args[0], False)
        target = raw(args[1])
        # 링크의 대상도 루트 폴더 안이어야 한다(상대 대상은 링크가 있는 폴더에서 본다)
        confine(os.path.join(os.path.dirname(link), target))
        parent(link)
        os.symlink(target, link)
        return b""
    if op == "ping":
        return b"pong"
    raise ValueError("모르는 동작: " + op)


def main():
    stdin = sys.stdin.buffer
    stdout = sys.stdout.buffer
    for raw in stdin:
        words = raw.decode("ascii").split()
        if not words:
            continue
        try:
            result = handle(words[0], words[1:])
            stdout.write(b"ok " + enc(result).encode("ascii") + b"\n")
        except Exception as e:  # noqa: BLE001 - 어떤 실패든 Java 쪽에 돌려준다
            message = type(e).__name__ + ": " + str(e)
            stdout.write(b"err " + enc(message.encode("utf-8")).encode("ascii") + b"\n")
        stdout.flush()


main()
