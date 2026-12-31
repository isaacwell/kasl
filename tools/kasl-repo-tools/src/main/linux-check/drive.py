"""터미널에서 묻고 답하는 명령을 대신 실행한다(check deploy의 실험).

drive.py <출력 파일> <명령> [<물음의 정규식> <답>]…
답이 "!명령"이면 지금까지의 화면을 표준 입력으로 주고 그 출력을 답한다. 종료 코드는 명령의 것이고, 답하지 못한 물음이 남으면 90이다.
"""
import os, pty, re, select, subprocess, sys, time
log, command, steps = sys.argv[1], sys.argv[2], sys.argv[3:]
pid, fd = pty.fork()
if pid == 0:
    os.execvp("bash", ["bash", "-c", command])
seen, mark, screen, end = b"", 0, 0, time.time() + 120
while time.time() < end:
    if steps and re.search(steps[0].encode(), seen[mark:]):
        mark = len(seen)
        time.sleep(0.2)
        answer = steps[1].encode()
        if answer.startswith(b"!"):
            # 화면을 읽어 답을 정한다
            answer = subprocess.run(["bash", "-c", answer[1:]], input=seen[screen:], capture_output=True).stdout.strip()
            screen = len(seen)
        os.write(fd, answer + b"\n")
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
