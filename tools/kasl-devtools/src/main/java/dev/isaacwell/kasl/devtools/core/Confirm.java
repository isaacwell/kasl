package dev.isaacwell.kasl.devtools.core;

import java.io.ByteArrayOutputStream;
import java.io.Console;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;

/**
 * 사람에게 되묻기. 운영자 PC의 명령(배포, 서버 추가)이 서버를 바꾸기 전에 쓴다.
 *
 * <pre>{@code
 * Confirm.ask(context, stdin, Confirm.isTerminal(), "오류: "); // y·Y가 아니면 "오류: 그만둡니다"(1)로 멈춘다
 * }</pre>
 */
public final class Confirm {

    private Confirm() {
    }

    /** 표준 입출력이 터미널인가. JDK 22부터 {@link System#console()}은 입출력을 돌려도 null이 아닐 수 있어 {@link Console#isTerminal()}로 본다. */
    @SuppressWarnings("SystemConsoleNull") // NullAway는 null일 수 있다고 본다(JDK 주석)
    public static boolean isTerminal() {
        Console console = System.console();
        return console != null && console.isTerminal();
    }

    /**
     * {@code 계속할까요? [y/N]}를 묻고 {@code y}·{@code Y}가 아니면 멈춘다. 답 없이 입력이 끝났으면 알림 없이 1로 멈춘다.
     *
     * @param stdin
     *            답을 읽을 곳. 한 바이트씩 읽어 답 뒤의 입력을 하위 프로세스(ssh)에 남긴다
     * @param terminal
     *            표준 입력이 터미널인가. 터미널일 때만 묻는 글을 찍는다
     * @param prefix
     *            그만둘 때 알림의 머리(예: {@code "오류: "})
     * @throws DevToolException
     *             그만둘 때
     */
    public static void ask(Context context, InputStream stdin, boolean terminal, String prefix) {
        if (terminal) {
            context.err()
                    .print("계속할까요? [y/N] ");
            context.err()
                    .flush();
        }
        String answer = readAnswer(stdin);
        if (answer == null) {
            throw DevToolException.fail("");
        }
        if (!answer.equals("y") && !answer.equals("Y")) {
            throw DevToolException.fail(prefix + "그만둡니다");
        }
    }

    /**
     * 한 줄을 읽고 앞뒤의 빈칸·탭을 뗀다. 입력이 끝났으면(줄바꿈 전에 끝나도) null. 한 바이트씩 읽어 그 뒤의 입력을 남긴다.
     */
    public static @Nullable String readAnswer(InputStream stdin) {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        try {
            int b;
            while ((b = stdin.read()) >= 0) {
                if (b == '\n') {
                    return strip(line.toString(StandardCharsets.UTF_8));
                }
                line.write(b);
            }
        } catch (IOException e) {
            return null;
        }
        // 줄바꿈 없이 끝난 입력은 답으로 보지 않는다(읽은 것이 있어도)
        return null;
    }

    private static String strip(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && (text.charAt(start) == ' ' || text.charAt(start) == '\t')) {
            start++;
        }
        while (end > start && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == '\t')) {
            end--;
        }
        return text.substring(start, end);
    }
}
