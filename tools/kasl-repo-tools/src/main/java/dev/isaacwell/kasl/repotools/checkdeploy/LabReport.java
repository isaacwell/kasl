package dev.isaacwell.kasl.repotools.checkdeploy;

import java.util.List;

import dev.isaacwell.kasl.devtools.core.ProcResult;

/**
 * 실험 시나리오({@code tools/kasl-repo-tools/src/main/linux-check/*-lab.sh})가 내는 줄을 읽는다: {@code ok}, {@code FAIL},
 * {@code skip}, 끝까지 갔으면 {@code done}.
 */
final class LabReport {

    private LabReport() {
    }

    /**
     * @param step
     *            건너뛴 검사 앞에 붙이는 단계 번호
     * @param label
     *            실패와 결과 앞에 붙이는 이름
     * @param place
     *            단계별 출력이 남는 곳
     * @param passedMessage
     *            모두 통과했을 때의 글. {@code %d}에 확인한 수가 들어간다
     */
    static void read(Checker c, String step, String label, String place, ProcResult result, String passedMessage) {
        List<String> lines = result.out()
                .lines()
                .toList();
        long passed = lines.stream()
                .filter(line -> line.startsWith("ok "))
                .count();
        List<String> failed = lines.stream()
                .filter(line -> line.startsWith("FAIL "))
                .toList();
        lines.stream()
                .filter(line -> line.startsWith("skip "))
                .map(line -> line.substring("skip ".length())
                        .split(": ", 2))
                .forEach(parts -> c.skip(step + " " + parts[0], parts.length > 1 ? parts[1] : ""));
        failed.forEach(line -> c.fail(label + ": " + line.substring("FAIL ".length())));
        if (lines.isEmpty() || !lines.getLast()
                .equals("done")) {
            c.print(result);
            c.fail(label + ": 시나리오가 끝까지 가지 않았습니다(출력은 " + place + ")");
        } else if (failed.isEmpty()) {
            c.say(label + ": " + passedMessage.formatted(passed));
        }
    }
}
