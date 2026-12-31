package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 스키마 변경 파일의 첫 줄에 작성하는 표시와 squawk의 무시 주석. {@code check schema-sql}(KASL 저장소)과 {@code check code}(사이트)가 함께 사용한다. 표시의 뜻과
 * 실행할 때의 동작은 {@code kasl-core}의 {@code KaslMigrator}가 정한다.
 */
public final class MigrationMarks {

    /** 점검 모드에서 적용해야 하는 변경(오래 잠그거나 이전 앱과 함께 동작할 수 없는 변경). squawk가 보지 않는다. */
    public static final String MAINTENANCE = "-- kasl:maintenance-required";

    /** 적용한 뒤에도 이전 앱이 함께 동작한다는 선언. 뒤에 이유를 작성한다. */
    public static final String COMPATIBLE = "-- kasl:compatible-with-previous-app:";

    /** squawk가 규칙을 건너뛰게 하는 주석({@code squawk-ignore <규칙>}, {@code squawk-ignore-file})에 든 글. */
    private static final String SQUAWK_IGNORE = "squawk-ignore";

    private MigrationMarks() {
    }

    /** 점검 표시가 있는가. */
    public static boolean maintenance(String sql) {
        return MAINTENANCE.equals(firstLine(sql));
    }

    /** 이전 앱과 함께 동작한다는 표시와 이유가 있는가. 이유가 없으면 배포할 때 선언으로 보지 않는다. */
    public static boolean compatible(String sql) {
        String line = firstLine(sql);
        return line.startsWith(COMPATIBLE) && !line.substring(COMPATIBLE.length())
                .isBlank();
    }

    /**
     * squawk의 무시 주석이 있는가. 무시하면 이전 앱과 함께 동작할 수 없는 변경(열 삭제 등)이 표시 없이 검사를 통과하므로 허용하지 않는다. 규칙을 피해야 하는 변경은 점검 표시를 사용한다.
     */
    public static boolean ignoresSquawk(String sql) {
        return sql.contains(SQUAWK_IGNORE);
    }

    /** 스키마 변경 파일의 글. */
    public static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String firstLine(String sql) {
        int end = sql.indexOf('\n');
        String line = end < 0 ? sql : sql.substring(0, end);
        return line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
    }
}
