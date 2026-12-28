package dev.isaacwell.kasl.repotools.taskqueue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.ChildOutput;

/** 작업 기록 파일을 읽는다. */
public final class TaskLogs {

    /** 실패한 작업의 기록에서 찍는 마지막 줄 수. */
    public static final int TAIL = 15;

    private TaskLogs() {
    }

    /**
     * 기록의 줄. 깨진 UTF-8이 있어도 읽는다. 하위 명령이 붙인 줄은 Windows에서 MS949일 수 있어 줄마다 문자셋을 고른다({@link ChildOutput}). 마지막 줄바꿈 뒤의 빈 줄은
     * 줄로 세지 않는다. 작업은 println(Windows는 CRLF)으로 적으므로 줄 끝의 {@code \r}은 줄에 넣지 않는다.
     */
    public static List<String> readLines(Path log) {
        String text;
        try {
            text = Files.exists(log) ? ChildOutput.decode(Files.readAllBytes(log)) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (text.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(Arrays.asList(text.split("\r?\n", -1)));
        if (text.endsWith("\n")) {
            lines.removeLast();
        }
        return lines;
    }

    /** 기록의 마지막 {@value #TAIL}줄을 네 칸 들여 쓴 것. */
    public static List<String> tail(Path log) {
        List<String> lines = readLines(log);
        List<String> result = new ArrayList<>();
        for (String line : lines.subList(Math.max(0, lines.size() - TAIL), lines.size())) {
            result.add("    " + line);
        }
        return result;
    }
}
