package dev.isaacwell.kasl.i18n.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 코어 사전의 영역별 파일: 폴더의 파일과 {@link CoreMessages#FILES}가 같고, 키마다 영역({@code kasl.<영역>.})에 맞는 파일에 있는지 본다. 새 영역을 만들면 아래 표에
 * 적는다(20키 이상이면 자기 파일, 그보다 작으면 뜻이 가까운 파일에 묶는다).
 */
class CoreMessageFilesTest {

    /** 코어 사전 파일의 폴더(이 모듈의 작업 폴더에서 본 자리). */
    private static final Path DIRECTORY = Path.of("src/main/resources", CoreMessages.DIRECTORY);

    /** 파일과 그 파일에 두는 영역. */
    private static final Map<String, List<String>> AREAS = Map.ofEntries(Map.entry("audit", List.of("audit")),
            Map.entry("auth", List.of("auth", "access")),
            Map.entry("content",
                    List.of("web", "html", "publishing", "trash", "tags", "translation", "popupzone", "redirect",
                            "accessibility")),
            Map.entry("error", List.of("error", "validation")),
            Map.entry("files", List.of("files")),
            Map.entry("forms", List.of("forms")),
            Map.entry("incident-notice", List.of("incident-notice")), Map.entry("launch", List.of("launch")),
            Map.entry("mail", List.of("mail")),
            Map.entry("ops", List.of("ops", "host-job", "operator-task", "rekey")),
            Map.entry("policy", List.of("policy")),
            Map.entry("privacy", List.of("privacy", "exposure", "intrusion")),
            Map.entry("retention", List.of("retention", "records")),
            Map.entry("review", List.of("review")),
            Map.entry("sales", List.of("sales")),
            Map.entry("settings", List.of("settings", "maintenance")),
            Map.entry("terms", List.of("terms")),
            Map.entry("type", List.of("type")));

    private static List<Path> files() throws IOException {
        try (Stream<Path> files = Files.list(DIRECTORY)) {
            return files.filter(file -> file.getFileName()
                    .toString()
                    .endsWith(".properties"))
                    .sorted()
                    .toList();
        }
    }

    private static String fileName(Path file) {
        String name = file.getFileName()
                .toString();
        name = name.substring(0, name.length() - ".properties".length());
        int locale = name.indexOf('_');
        return locale < 0 ? name : name.substring(0, locale);
    }

    @Nested
    @DisplayName("코어 사전 파일 테스트")
    class FilesTest {

        @Test
        @DisplayName("폴더의 기본 언어 파일이 CoreMessages.FILES와 같고, 언어 변형은 기본 파일이 있는 것뿐이다")
        void files_directory_matchesList() throws IOException {
            // Given
            TreeSet<String> base = new TreeSet<>();
            TreeSet<String> all = new TreeSet<>();

            // When
            for (Path file : files()) {
                all.add(fileName(file));
                if (file.getFileName()
                        .toString()
                        .indexOf('_') < 0) {
                    base.add(fileName(file));
                }
            }

            // Then
            assertThat(base).containsExactlyElementsOf(new TreeSet<>(CoreMessages.FILES));
            assertThat(all).isEqualTo(base);
            assertThat(AREAS.keySet()).containsExactlyInAnyOrderElementsOf(CoreMessages.FILES);
        }

        @Test
        @DisplayName("키는 모두 자기 영역의 파일에 있다")
        void files_keys_areInTheirAreaFile() throws IOException {
            // Given
            List<String> misplaced = new ArrayList<>();

            // When
            for (Path file : files()) {
                Properties properties = new Properties();
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    properties.load(reader);
                }
                List<String> areas = AREAS.getOrDefault(fileName(file), List.of());
                for (String key : properties.stringPropertyNames()) {
                    String[] parts = key.split("\\.", 3);
                    if (parts.length < 3 || !"kasl".equals(parts[0]) || !areas.contains(parts[1])) {
                        misplaced.add(file.getFileName() + " " + key);
                    }
                }
            }

            // Then
            assertThat(misplaced).isEmpty();
        }
    }
}
