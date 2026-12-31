package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * 백엔드 코드가 감사 로그의 대상 종류를 글자나 상수로 적은 곳({@code .target("work-hours", id)}, {@code .target(TARGET, code)})마다 그 종류의
 * 이름({@code kasl.type.<종류>})이 어느 모듈의 사전에 있는지 본다. 이름이 없으면 감사 로그 화면과 대시보드의 최근 활동에 종류 키가 그대로 보인다(예: "work-hours 1번").
 *
 * <p>
 * 이름을 다른 곳에 등록하는 종류({@link #REGISTERED})와 실행할 때 정해지는 종류({@link #DYNAMIC})는 까닭과 함께 적는다. 목록은 코드와 정확히 같아야 하므로 새로 생긴 것은 이름이
 * 있는지 확인한 뒤에만 더하게 된다.
 */
class AuditTargetTypeNamesTest {

    /** 대상 종류와 번호를 함께 주는 호출. 첫 인수가 대상 종류다. 주석(Javadoc 예시)의 줄은 빼고 본다. */
    private static final Pattern TARGET = Pattern.compile("\\.target\\(\\s*(\"[^\"]*\"|[\\w.]+(?:\\(\\))?)\\s*,");

    /** 글자 상수. 인터페이스의 상수처럼 앞의 말이 없는 것도 읽는다. */
    private static final Pattern CONSTANT = Pattern
            .compile("\\bString\\s+([A-Z][A-Z0-9_]*)\\s*=\\s*(\"[^\"]*\"|[\\w.]+)\\s*;");

    /** 사전의 {@code kasl.type}이 아니라 {@code TypeNameSource}로 이름을 등록하는 종류와 등록하는 곳. */
    private static final Map<String, String> REGISTERED = Map.of("board-post", "콘텐츠 종류", "comment-settings", "관리자 메뉴",
            "legal-request", "법적 보류의 종류", "privacy-incidents", "최고관리자 메뉴");

    /** 대상 종류를 실행할 때 정하는 곳(파일 이름과 인수). 등록한 종류나 메뉴의 키, 또는 이 검사가 보는 종류만 넘긴다. 이름이 같은 다른 메서드(메일, 댓글 설정)도 함께 걸린다. */
    private static final Set<String> DYNAMIC = Set.of("AuditLogController: targetType", "CommentAdmin: ownerType",
            "CommentLifecycle: type", "ContentPurges: owner.type()", "ContractSupport: targetType",
            "DataSubjectController: context.target()", "ExposureService: owner.type()",
            "ExposureService: row.targetType()", "InitialContents: content.type()",
            "KaslCommentAutoConfiguration: contentTypes", "LegalRequests: builder",
            "PersonalDataAccessAdvice: targetType", "PrivacyRequests: type", "Publishing: type.type()",
            "ScheduledPublisher: type.type()", "Tags: owner.type()", "Translations: type",
            "TrashOperations: type.type()", "VideoDescriptionAudit: owner.type()");

    /** 사전의 종류 이름 키. */
    private static final Pattern TYPE_KEY = Pattern.compile("(?m)^kasl\\.type\\.([a-z0-9-]+)\\s*=");

    /** 코드의 글에서 대상 종류로 넘긴 인수(글자, 상수, 식)를 모은다. {@code *}나 {@code //}로 시작하는 주석 줄은 넘긴다. */
    static Set<String> targetArguments(String source) {
        return TARGET.matcher(withoutComments(source))
                .results()
                .map(found -> found.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** 코드의 글에 있는 글자 상수: {@code 클래스.이름} → 값(글자는 따옴표째, 다른 상수를 가리키면 그 이름). */
    static Map<String, String> constants(String className, String source) {
        Map<String, String> constants = new TreeMap<>();
        CONSTANT.matcher(withoutComments(source))
                .results()
                .forEach(found -> constants.put(className + "." + found.group(1), found.group(2)));
        return constants;
    }

    /** 인수가 뜻하는 대상 종류. 글자나 글자 상수가 아니면 빈 값이다. */
    static Optional<String> resolve(String className, String argument, Map<String, String> constants) {
        if (argument.startsWith("\"")) {
            return Optional.of(argument.substring(1, argument.length() - 1));
        }
        String key = argument.contains(".") ? argument : className + "." + argument;
        String value = constants.get(key);
        return value == null ? Optional.empty() : resolve(key.substring(0, key.indexOf('.')), value, constants);
    }

    private static String withoutComments(String source) {
        return source.lines()
                .filter(line -> !line.strip()
                        .startsWith("*")
                        && !line.strip()
                                .startsWith("//")
                        && !line.strip()
                                .startsWith("/*"))
                .collect(Collectors.joining("\n"));
    }

    /** 사전의 글에서 종류 이름이 있는 종류를 모은다. */
    static Set<String> namedTypes(String properties) {
        Set<String> types = new TreeSet<>();
        Matcher matcher = TYPE_KEY.matcher(properties);
        while (matcher.find()) {
            types.add(matcher.group(1));
        }
        return types;
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("글자, 같은 클래스의 상수, 다른 클래스의 상수를 종류로 풀고, 실행할 때 정해지는 식은 풀지 않는다")
        void resolve_literalConstantAndExpression_findsKnownTypes() {
            // Given
            String source = """
                     * .target("notice", notice.getId(), notice.getTitle())
                    // .target("old-type", id)
                    private static final String TYPE = "launch-step";
                            .target("work-hours", id)
                            .target(TYPE, id).target(Other.ALIAS, name, label)
                            .target(
                                    row.type(), id)
                    """;
            Map<String, String> constants = new TreeMap<>(constants("Sample", source));
            constants.putAll(constants("Other", "String KEY = \"ops-command\";\nString ALIAS = KEY;"));

            // When
            Set<String> arguments = targetArguments(source);
            List<Optional<String>> types = arguments.stream()
                    .map(argument -> resolve("Sample", argument, constants))
                    .toList();

            // Then
            assertThat(arguments).containsExactly("\"work-hours\"", "Other.ALIAS", "TYPE", "row.type()");
            assertThat(types).containsExactly(Optional.of("work-hours"), Optional.of("ops-command"),
                    Optional.of("launch-step"), Optional.empty());
        }
    }

    @Nested
    @DisplayName("namedTypes 테스트")
    class NamedTypesTest {

        @Test
        @DisplayName("사전에서 주석이 아닌 kasl.type 키만 종류 이름으로 읽는다")
        void namedTypes_properties_readsOnlyTypeKeys() {
            // Given
            String properties = """
                    # kasl.type.comment=주석
                    kasl.type.work-hours=근무 시간 설정
                    kasl.audit.action.x=동작
                    """;

            // When
            Set<String> named = namedTypes(properties);

            // Then
            assertThat(named).containsExactly("work-hours");
        }
    }

    @Nested
    @DisplayName("저장소 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("백엔드 코드가 글자나 상수로 적은 감사 대상 종류마다 kasl.type 이름이나 등록한 이름이 있다")
        void repository_targetTypes_haveTypeNames() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Map<String, String> sources = new TreeMap<>();
            for (String file : TrackedFiles.list(root, "backend/*/src/main/java/*.java")) {
                sources.put(file, read(root.resolve(file)));
            }
            Map<String, String> constants = new TreeMap<>();
            sources.forEach((file, source) -> constants.putAll(constants(className(file), source)));
            Set<String> named = new TreeSet<>();
            for (String file : TrackedFiles.list(root, "backend/*/src/main/resources/messages/*.properties")) {
                named.addAll(namedTypes(read(root.resolve(file))));
            }

            // When
            Set<String> types = new TreeSet<>();
            Set<String> dynamic = new TreeSet<>();
            sources.forEach((file, source) -> {
                for (String argument : targetArguments(source)) {
                    resolve(className(file), argument, constants).ifPresentOrElse(types::add,
                            () -> dynamic.add(className(file) + ": " + argument));
                }
            });
            Set<String> missing = new TreeSet<>(types);
            missing.removeAll(named);

            // Then
            assertThat(types).contains("work-hours", "launch-step");
            assertThat(missing).as("이름(kasl.type.<종류>)이 없는 감사 대상 종류. 그 모듈의 사전에 이름을 두세요")
                    .containsExactlyInAnyOrderElementsOf(REGISTERED.keySet());
            assertThat(dynamic).as("대상 종류를 글자나 상수로 알 수 없는 곳. 이름이 있는 종류만 넘기는지 확인한 뒤 DYNAMIC에 더하세요")
                    .containsExactlyInAnyOrderElementsOf(DYNAMIC);
        }

        private static String className(String file) {
            return file.substring(file.lastIndexOf('/') + 1, file.length() - ".java".length());
        }

        private static String read(Path path) throws IOException {
            return Files.isRegularFile(path) ? new String(Files.readAllBytes(path), StandardCharsets.UTF_8) : "";
        }
    }
}
