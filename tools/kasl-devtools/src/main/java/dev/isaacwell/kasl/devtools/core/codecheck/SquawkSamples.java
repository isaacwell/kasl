package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * squawk 설정이 꼭 찾아야 하는 변경의 견본. 설정에서 규칙을 제외하면 그 변경이 알림 없이 통과하므로, 견본마다 규칙이 실제로 찾는지 먼저 확인한다. 견본마다 파일 하나이고 파일 이름이 규칙의 이름이다.
 */
public final class SquawkSamples {

    /** 테이블을 오래 잠그는 변경. */
    private static final Map<String, String> LOCKING = Map.of("require-concurrent-index-creation",
            "CREATE INDEX a_id_ix ON a (id);\n", "constraint-missing-not-valid",
            "ALTER TABLE a ADD CONSTRAINT a_id_ck CHECK (id > 0);\n");

    /** 이전 버전의 앱이 함께 동작하지 못할 수 있는 변경. */
    private static final Map<String, String> INCOMPATIBLE = Map.ofEntries(
            Map.entry("ban-drop-column", "ALTER TABLE a DROP COLUMN b;\n"), Map.entry("ban-drop-table",
                    "DROP TABLE a;\n"),
            Map.entry("renaming-column", "ALTER TABLE a RENAME COLUMN b TO c;\n"),
            Map.entry("renaming-table", "ALTER TABLE a RENAME TO b;\n"),
            Map.entry("changing-column-type", "ALTER TABLE a ALTER COLUMN b TYPE text;\n"),
            Map.entry("adding-not-nullable-field", "ALTER TABLE a ALTER COLUMN b SET NOT NULL;\n"),
            Map.entry("adding-required-field", "ALTER TABLE a ADD COLUMN b text NOT NULL;\n"),
            Map.entry("ban-drop-not-null", "ALTER TABLE a ALTER COLUMN b DROP NOT NULL;\n"),
            Map.entry("ban-drop-default", "ALTER TABLE a ALTER COLUMN b DROP DEFAULT;\n"),
            Map.entry("ban-drop-constraint", "ALTER TABLE a DROP CONSTRAINT a_ck;\n"),
            Map.entry("ban-drop-view", "DROP VIEW a;\n"), Map.entry("ban-drop-function", "DROP FUNCTION a();\n"),
            Map.entry("ban-drop-type", "DROP TYPE a;\n"), Map.entry("ban-drop-sequence", "DROP SEQUENCE a;\n"),
            Map.entry("ban-drop-schema", "DROP SCHEMA a;\n"),
            Map.entry("renaming-object", "ALTER TYPE a RENAME VALUE 'b' TO 'c';\n"),
            Map.entry("ban-set-schema", "ALTER TABLE a SET SCHEMA b;\n"),
            Map.entry("disallowed-unique-constraint", "ALTER TABLE a ADD CONSTRAINT a_uq UNIQUE (b);\n"));

    /** squawk의 출력 형식을 정하는 옵션: 한 줄에 {@code <파일>:<줄>:<열>: <정도>: <규칙> <설명>}. */
    public static final List<String> OPTIONS = List.of("--reporter", "gcc");

    private SquawkSamples() {
    }

    /** 모든 견본: 규칙에서 SQL로. */
    public static Map<String, String> all() {
        Map<String, String> samples = new LinkedHashMap<>(LOCKING);
        samples.putAll(INCOMPATIBLE);
        return samples;
    }

    /** 이전 앱과 함께 동작하지 못할 수 있는 변경의 견본: 규칙에서 SQL로. */
    public static Map<String, String> incompatible() {
        return INCOMPATIBLE;
    }

    /**
     * 견본을 파일로 쓴다.
     *
     * @return 파일 이름
     */
    public static List<String> write(Path dir, Map<String, String> samples) {
        List<String> files = new ArrayList<>();
        try {
            Files.createDirectories(dir);
            for (Map.Entry<String, String> sample : samples.entrySet()) {
                Files.writeString(dir.resolve(fileName(sample.getKey())), sample.getValue(), StandardCharsets.UTF_8);
                files.add(fileName(sample.getKey()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    /**
     * 자기 견본을 찾지 못한 규칙(이름순).
     *
     * @param output
     *            {@link #OPTIONS}로 견본을 검사한 출력
     */
    public static List<String> missed(Map<String, String> samples, String output) {
        List<String> lines = output.lines()
                .toList();
        return samples.keySet()
                .stream()
                .filter(rule -> lines.stream()
                        .noneMatch(line -> line.contains(fileName(rule) + ":") && line.contains(": " + rule + " ")))
                .sorted()
                .toList();
    }

    private static String fileName(String rule) {
        return rule + ".sql";
    }
}
