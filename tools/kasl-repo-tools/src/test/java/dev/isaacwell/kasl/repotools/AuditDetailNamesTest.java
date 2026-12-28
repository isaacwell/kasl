package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 백엔드 코드가 감사 기록의 상세 값에 글자 그대로 적은 이름({@code .detail("newIp", …)})마다 화면에 보일 이름({@code kasl.audit.field.….newIp})이 어느 모듈의
 * 사전에 있는지 본다. 없으면 감사 로그의 [자세히]에 코드 이름이 그대로 보인다. 작업마다 다른 이름({@code kasl.audit.field.<작업>.<항목>})도 있어 끝이 같은 키가 하나라도 있으면 있는
 * 것으로 본다.
 */
class AuditDetailNamesTest {

    /** 상세 값을 글자로 적은 호출. 이름이 다음 줄에 있어도 찾는다. */
    private static final Pattern DETAIL = Pattern.compile("\\.detail\\(\\s*\"([A-Za-z0-9_]+)\"");

    /** 작업 코드의 상수({@code TWO_STEP_DISABLE("member.two-step.disable"}). 작업을 모은 {@code …AuditAction} 파일에서만 찾는다. */
    private static final Pattern ACTION = Pattern
            .compile("\\b([A-Z][A-Z0-9_]*)\\(\\s*\"([a-z][a-z0-9-]*(?:\\.[a-z0-9-]+)+)\"");

    /** 작업 상수를 글자로 적은 곳부터 그 문장의 끝까지. */
    private static final Pattern ACTION_USE = Pattern.compile("\\b(\\w+AuditAction)\\.([A-Z][A-Z0-9_]*)\\b([^;]*);");

    /** 사전의 상세 값 이름 키 가운데 앞에 작업이나 영역이 붙은 것. */
    private static final Pattern SCOPED_FIELD_KEY = Pattern.compile(
            "(?m)^kasl\\.audit\\.field\\.((?:[A-Za-z0-9_-]+\\.)+)[A-Za-z0-9_]+\\s*=");

    /** 자동 처리의 행위자 이름: 호출({@code AuditActor.system}, 되풀이 알림의 {@code sendIfDue})에 글자로 적은 것과 {@code …ACTOR…} 상수의 값. */
    private static final Pattern SYSTEM_ACTOR = Pattern.compile(
            "(?:AuditActor\\.system\\(\\s*|String [A-Z_]*ACTOR[A-Z_]*\\s*=\\s*|\\.sendIfDue(?:OrNew)?\\([^,]+,\\s*)"
                    + "\"([a-z0-9-]+)\"");

    /** 사전의 자동 처리 이름 키. */
    private static final Pattern SYSTEM_KEY = Pattern.compile("(?m)^kasl\\.audit\\.system\\.([a-z0-9-]+)\\s*=");

    /** 사전의 상세 값 이름 키. */
    private static final Pattern FIELD_KEY = Pattern.compile("(?m)^kasl\\.audit\\.field\\.(?:[A-Za-z0-9_-]+\\.)*"
            + "([A-Za-z0-9_]+)\\s*=");

    /** 코드의 글에서 상세 값의 이름을 모은다. {@code *}나 {@code //}로 시작하는 주석 줄은 넘긴다. */
    static Set<String> detailNames(String source) {
        return matches(DETAIL, withoutComments(source));
    }

    /** 코드의 글에서 자동 처리의 행위자 이름을 모은다. */
    static Set<String> systemActors(String source) {
        return matches(SYSTEM_ACTOR, withoutComments(source));
    }

    private static String withoutComments(String source) {
        return source.lines()
                .filter(line -> {
                    String trimmed = line.strip();
                    return !trimmed.startsWith("*") && !trimmed.startsWith("//") && !trimmed.startsWith("/*");
                })
                .collect(Collectors.joining("\n"));
    }

    /** 사전의 글에서 이름이 있는 상세 값을 모은다. */
    static Set<String> namedDetails(String properties) {
        return matches(FIELD_KEY, properties);
    }

    /** 작업의 상세 값 이름을 화면이 찾는 차례의 키: 작업, 뒤에서 하나씩 줄인 앞부분, 모든 작업. */
    static List<String> fieldKeys(String action, String name) {
        List<String> keys = new ArrayList<>();
        for (String scope = action; !scope.isEmpty(); scope = scope.substring(0, Math.max(scope.lastIndexOf('.'),
                0))) {
            keys.add(scope + "." + name);
        }
        keys.add(name);
        return keys;
    }

    private static Set<String> matches(Pattern pattern, String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Nested
    @DisplayName("detailNames 테스트")
    class DetailNamesTest {

        @Test
        @DisplayName("코드에 글자로 적은 이름은 줄이 바뀌어도 모으고, 주석 줄의 예시와 상수로 넘긴 이름은 넘긴다")
        void detailNames_sourceWithComments_collectsLiteralNames() {
            // Given
            String source = """
                     * .detail("from", "DRAFT")
                    // .detail("old", 1)
                            .detail("newIp", newIp).detail(KEY_IDS, ids)
                            .detail(
                                    "access_handling", handling)
                    """;

            // When
            Set<String> names = detailNames(source);

            // Then
            assertThat(names).containsExactly("access_handling", "newIp");
        }
    }

    @Nested
    @DisplayName("namedDetails 테스트")
    class NamedDetailsTest {

        @Test
        @DisplayName("작업마다 나눈 키도 끝의 이름으로 읽고, 주석과 값의 이름은 읽지 않는다")
        void namedDetails_properties_readsFieldKeys() {
            // Given
            String properties = """
                    # kasl.audit.field.old=주석
                    kasl.audit.field.reason=사유
                    kasl.audit.field.privacy.incident.close.late=기한을 넘김
                    kasl.audit.value.member.mode.OPEN=누구나 가입
                    """;

            // When
            Set<String> named = namedDetails(properties);

            // Then
            assertThat(named).containsExactly("late", "reason");
        }
    }

    @Nested
    @DisplayName("저장소 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("백엔드 코드가 글자로 적은 감사 기록의 상세 값마다 kasl.audit.field 이름이 있다")
        void repository_literalDetails_haveNames() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = TrackedFiles.list(root, "backend/*/src/main/java/*.java");
            List<String> dictionaries = TrackedFiles.list(root, "backend/*/src/main/resources/messages/*.properties");

            // When
            Set<String> names = new TreeSet<>();
            for (String file : sources) {
                names.addAll(detailNames(read(root.resolve(file))));
            }
            Set<String> named = new TreeSet<>();
            for (String file : dictionaries) {
                named.addAll(namedDetails(read(root.resolve(file))));
            }
            Set<String> missing = new TreeSet<>(names);
            missing.removeAll(named);

            // Then
            assertThat(names).isNotEmpty();
            assertThat(missing).as("화면에 보일 이름(kasl.audit.field.<항목>)이 없는 감사 기록의 상세 값. 그 모듈의 사전에 이름을 두세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("작업과 함께 글자로 적은 상세 값은 그 작업에서 찾을 수 있는 키에 이름이 있고, 작업이나 영역을 붙인 키는 실제 작업의 것이다")
        void repository_detailsWithAction_areNamedForThatAction() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = TrackedFiles.list(root, "backend/*/src/main/java/*.java");
            Map<String, String> actions = new TreeMap<>();
            for (String file : sources) {
                String type = file.substring(file.lastIndexOf('/') + 1)
                        .replace(".java", "");
                if (type.endsWith("AuditAction")) {
                    Matcher matcher = ACTION.matcher(withoutComments(read(root.resolve(file))));
                    while (matcher.find()) {
                        actions.put(type + "." + matcher.group(1), matcher.group(2));
                    }
                }
            }
            StringBuilder dictionary = new StringBuilder();
            for (String file : TrackedFiles.list(root, "backend/*/src/main/resources/messages/*.properties")) {
                dictionary.append(read(root.resolve(file)))
                        .append('\n');
            }
            Set<String> fields = matches(Pattern.compile("(?m)^kasl\\.audit\\.field\\.([A-Za-z0-9_.-]+)\\s*="),
                    dictionary.toString());

            // When
            Set<String> unnamed = new TreeSet<>();
            int checked = 0;
            for (String file : sources) {
                Matcher use = ACTION_USE.matcher(withoutComments(read(root.resolve(file))));
                while (use.find()) {
                    String action = actions.get(use.group(1) + "." + use.group(2));
                    if (action == null) {
                        continue;
                    }
                    for (String name : matches(DETAIL, use.group(3))) {
                        checked++;
                        if (fieldKeys(action, name).stream()
                                .noneMatch(fields::contains)) {
                            unnamed.add(action + " " + name);
                        }
                    }
                }
            }
            Set<String> unreachable = new TreeSet<>();
            for (String scope : matches(SCOPED_FIELD_KEY, dictionary.toString())) {
                if (actions.values()
                        .stream()
                        .noneMatch(action -> (action + ".").startsWith(scope))) {
                    unreachable.add(scope);
                }
            }

            // Then
            assertThat(checked).isGreaterThan(300);
            assertThat(unnamed).as("그 작업에서 찾는 키(kasl.audit.field.<작업의 앞부분>.<항목>)에 이름이 없는 상세 값").isEmpty();
            assertThat(unreachable).as("어느 작업에도 맞지 않아 화면이 찾지 못하는 kasl.audit.field 키의 앞부분").isEmpty();
        }

        @Test
        @DisplayName("자동 처리의 행위자마다 kasl.audit.system 이름이 있다")
        void repository_systemActors_haveNames() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = TrackedFiles.list(root, "backend/*/src/main/java/*.java");
            List<String> dictionaries = TrackedFiles.list(root, "backend/*/src/main/resources/messages/*.properties");

            // When
            Set<String> actors = new TreeSet<>();
            for (String file : sources) {
                actors.addAll(systemActors(read(root.resolve(file))));
            }
            Set<String> missing = new TreeSet<>(actors);
            for (String file : dictionaries) {
                missing.removeAll(matches(SYSTEM_KEY, read(root.resolve(file))));
            }

            // Then
            assertThat(actors).contains("audit-purge", "privacy-request-online", "privacy-incident-alert");
            assertThat(missing).as("화면에 보일 이름(kasl.audit.system.<이름>)이 없는 자동 처리. 그 모듈의 사전에 이름을 두세요")
                    .isEmpty();
        }

        private static String read(Path path) throws IOException {
            return Files.isRegularFile(path) ? new String(Files.readAllBytes(path), StandardCharsets.UTF_8) : "";
        }
    }
}
