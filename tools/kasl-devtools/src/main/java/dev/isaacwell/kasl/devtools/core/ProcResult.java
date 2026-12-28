package dev.isaacwell.kasl.devtools.core;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * 끝난 하위 프로세스의 결과.
 *
 * @param display
 *            알림에 쓰는 명령의 표시({@link Proc#label(String)}이 있으면 그것)
 * @param exitCode
 *            종료 코드. 시간 제한을 넘겨 끈 경우 {@link Exit#TIMEOUT}
 * @param stdout
 *            {@link Sink#capture()}로 모은 표준 출력(모으지 않았으면 빈 문자열)
 * @param stderr
 *            {@link Sink#capture()}로 모은 표준 오류(모으지 않았으면 빈 문자열)
 * @param timedOut
 *            시간 제한을 넘겨 끈 경우
 */
public record ProcResult(String display, int exitCode, String stdout, String stderr, boolean timedOut) {

    public boolean ok() {
        return exitCode == 0;
    }

    /** 끝의 줄바꿈을 뗀 표준 출력. bash의 {@code $(…)}와 같다. */
    public String out() {
        return stripTrailingNewlines(stdout);
    }

    /** 표준 출력의 줄들. */
    public List<String> lines() {
        String text = out();
        if (text.isEmpty()) {
            return List.of();
        }
        return text.lines()
                .toList();
    }

    /** 표준 출력의 첫 줄({@code | head -n 1}). 없으면 null. */
    public @Nullable String firstLine() {
        List<String> lines = lines();
        return lines.isEmpty() ? null : lines.getFirst();
    }

    /** 실패면 {@link DevToolException}을 던진다. {@code set -e}처럼 종료 코드를 그대로 넘긴다. */
    public ProcResult orThrow() {
        if (!ok()) {
            String reason = timedOut ? "시간 제한을 넘겼습니다" : "종료 코드 " + exitCode;
            throw new DevToolException(exitCode, "명령이 실패했습니다(" + reason + "): " + display);
        }
        return this;
    }

    static String stripTrailingNewlines(String text) {
        int end = text.length();
        while (end > 0 && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) {
            end--;
        }
        return text.substring(0, end);
    }
}
