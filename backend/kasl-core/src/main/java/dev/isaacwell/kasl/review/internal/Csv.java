package dev.isaacwell.kasl.review.internal;

import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;

/**
 * 엑셀에서 바로 열리는 CSV(UTF-8 BOM, 줄 끝 CRLF)를 만든다.
 *
 * <p>
 * 글자 값이 {@code =}, {@code +}, {@code -}, {@code @}, 탭, 줄 바꿈 문자로 시작하면 앞에 작은따옴표를 붙여 표 프로그램이 수식으로 실행하지 않게 한다(수식 주입 방지).
 * 숫자로 넘긴 값은 그대로 쓴다.
 */
public final class Csv {

    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private final StringBuilder text = new StringBuilder();

    private int rows;

    /** 한 줄을 더한다. */
    public Csv row(@Nullable Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                text.append(',');
            }
            text.append(cell(cells[i]));
        }
        text.append("\r\n");
        rows++;
        return this;
    }

    /** 빈 줄을 더한다. */
    public Csv blank() {
        text.append("\r\n");
        return this;
    }

    /** 지금까지 더한 줄 수(빈 줄 제외). */
    public int rows() {
        return rows;
    }

    /** BOM을 붙인 UTF-8 바이트. */
    public byte[] bytes() {
        byte[] body = text.toString()
                .getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[BOM.length + body.length];
        System.arraycopy(BOM, 0, result, 0, BOM.length);
        System.arraycopy(body, 0, result, BOM.length, body.length);
        return result;
    }

    /** 칸 하나의 글. */
    static String cell(@Nullable Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number number) {
            return number.toString();
        }
        String raw = value.toString();
        if (!raw.isEmpty() && "=+-@\t\r\n".indexOf(raw.charAt(0)) >= 0) {
            raw = "'" + raw;
        }
        boolean quote = raw.indexOf(',') >= 0 || raw.indexOf('"') >= 0 || raw.indexOf('\n') >= 0
                || raw.indexOf('\r') >= 0;
        return quote ? "\"" + raw.replace("\"", "\"\"") + "\"" : raw;
    }
}
