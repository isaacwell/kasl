package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 줄 끝 규칙: 글 파일은 LF, Windows 배치 파일({@code .cmd}, {@code .bat})만 CRLF다(사이트의 {@code .gitattributes}와 같다). 바이너리 파일은 그대로 둔다.
 */
public final class TextFiles {

    private static final int SNIFF = 8000;

    private TextFiles() {
    }

    /** 바이너리 파일인가: 앞 8000바이트에 NUL이 있다(git과 같은 판단). */
    public static boolean isBinary(byte[] content) {
        int limit = Math.min(content.length, SNIFF);
        for (int i = 0; i < limit; i++) {
            if (content[i] == 0) {
                return true;
            }
        }
        return false;
    }

    /** CRLF로 쓰는 파일인가. */
    public static boolean isCrlf(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".cmd") || lower.endsWith(".bat");
    }

    /** 경로에 맞는 줄 끝으로 바꾼다. */
    public static byte[] normalize(String path, byte[] content) {
        if (isBinary(content)) {
            return content.clone();
        }
        String text = new String(content, StandardCharsets.UTF_8).replace("\r\n", "\n");
        if (isCrlf(path)) {
            text = text.replace("\n", "\r\n");
        }
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** 내용을 비교할 때 쓰는 형태: 글 파일이면 CRLF를 LF로 바꾼다(Windows에서 CRLF로 받은 사본도 같게 본다). */
    public static byte[] comparable(byte[] content) {
        if (isBinary(content)) {
            return content.clone();
        }
        return new String(content, StandardCharsets.UTF_8).replace("\r\n", "\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    /** 실행 비트를 줄 파일인가: {@code #!}로 시작한다. */
    public static boolean isScript(byte[] content) {
        return content.length >= 2 && content[0] == '#' && content[1] == '!';
    }
}
