package dev.isaacwell.kasl.i18n;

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
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 백엔드 모듈의 이메일 제목 문구가 사이트 표시로 시작하지 않는지 본다. 제목 앞의 {@code [example.org]}는 {@code MailComposer}가 붙이므로, 문구에도 있으면 받는 사람에게 두 번
 * 보인다.
 */
class MessageMailSubjectTest {

    private static final String SUBJECT_KEY_END = ".subject";

    /** 이메일 제목인 메시지. "파일 키: 값". */
    private static List<String> subjects() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path file : MessageDecisionNumberTest.bundles()) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            for (String key : properties.stringPropertyNames()) {
                if (key.endsWith(SUBJECT_KEY_END)) {
                    found.add(file.getFileName() + " " + key + ": " + properties.getProperty(key));
                }
            }
        }
        return found;
    }

    /** {@code MailTemplate.builder(제목 키, 인자…)}에 사이트 표시를 넘기는 소스. */
    private static final Pattern LABEL_ARGUMENT = Pattern
            .compile("MailTemplate\\s*\\.builder\\((?:[^()]|\\([^()]*\\))*?siteLabel\\(");

    /** 메일을 만드는 소스 파일과 그 내용. */
    private static Map<Path, String> mailSources() throws IOException {
        Map<Path, String> sources = new TreeMap<>();
        // repo-walk-allowed: 소스 폴더라 빌드·테스트가 그 안에 파일을 만들지 않는다
        try (Stream<Path> modules = Files.list(Path.of(".."))) {
            for (Path module : modules.toList()) {
                Path root = module.resolve("src/main/java");
                if (!Files.isDirectory(root)) {
                    continue;
                }
                // repo-walk-allowed: 소스 폴더라 빌드·테스트가 그 안에 파일을 만들지 않는다
                try (Stream<Path> files = Files.walk(root)) {
                    for (Path file : files.filter(found -> found.toString()
                            .endsWith(".java"))
                            .toList()) {
                        String source = Files.readString(file);
                        if (source.contains("MailTemplate.builder(")) {
                            sources.put(file, source);
                        }
                    }
                }
            }
        }
        return sources;
    }

    @Nested
    @DisplayName("mailSources 테스트")
    class MailSourcesTest {

        @Test
        @DisplayName("제목의 인자로 사이트 표시를 넘기는 메일이 없다(대괄호 없이 문구에 넣어도 두 번 보인다)")
        void mailSources_allModules_passNoSiteLabelToSubject() throws IOException {
            // Given
            Map<Path, String> sources = mailSources();

            // When
            List<String> labelled = sources.entrySet()
                    .stream()
                    .filter(entry -> LABEL_ARGUMENT.matcher(entry.getValue())
                            .find())
                    .map(entry -> entry.getKey()
                            .getFileName()
                            .toString())
                    .toList();

            // Then
            assertThat(sources.keySet()).extracting(file -> file.getFileName()
                    .toString())
                    .contains("MemberMails.java", "CommentMails.java", "RetentionHoldNotices.java");
            assertThat(labelled).isEmpty();
        }
    }

    @Nested
    @DisplayName("subjects 테스트")
    class SubjectsTest {

        @Test
        @DisplayName("이메일 제목 문구는 대괄호로 시작하지 않는다(사이트 표시는 보낼 때 한 번 붙는다)")
        void subjects_allModules_haveNoSiteLabel() throws IOException {
            // Given
            List<String> subjects = subjects();

            // When
            List<String> labelled = subjects.stream()
                    .filter(subject -> subject.contains(": ["))
                    .toList();

            // Then
            assertThat(labelled).isEmpty();
        }

        @Test
        @DisplayName("코어·회원·댓글·신고의 두 언어 제목을 모두 찾는다")
        void subjects_allModules_findsEveryBundle() throws IOException {
            // Given
            // When
            List<String> subjects = subjects();

            // Then
            assertThat(subjects).anyMatch(subject -> subject.startsWith("mail.properties "))
                    .anyMatch(subject -> subject.startsWith("mail_en.properties "))
                    .anyMatch(subject -> subject.startsWith("kasl-member_en.properties "))
                    .anyMatch(subject -> subject.startsWith("kasl-comment_en.properties "))
                    .anyMatch(subject -> subject.startsWith("kasl-moderation.properties "));
        }
    }
}
