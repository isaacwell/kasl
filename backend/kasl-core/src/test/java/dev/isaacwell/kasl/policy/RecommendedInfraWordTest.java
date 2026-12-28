package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 관리자와 방문자는 "권장 인프라"가 무엇인지 모른다(사이트를 배포하는 개발자의 선택이다). 서버 구성에 따라 달라지는 값은 서버를 관리하는 담당자에게 확인한다고 적는다.
 */
class RecommendedInfraWordTest {

    private static final Path MESSAGES = Path.of("src/main/resources/messages/kasl");

    @Test
    @DisplayName("화면과 문서 초안의 문구에 '권장 인프라'(영어 문구는 recommended infrastructure)라는 말이 없다")
    void messages_doNotMentionRecommendedInfra() throws IOException {
        // Given
        List<Path> files;
        // repo-walk-allowed: 소스의 문구 폴더라 빌드·테스트가 그 안에 파일을 만들지 않는다
        try (Stream<Path> found = Files.walk(MESSAGES)) {
            files = found.filter(file -> file.toString()
                    .endsWith(".properties"))
                    .toList();
        }

        // When
        List<String> mentions = new ArrayList<>();
        for (Path file : files) {
            for (String line : Files.readAllLines(file)) {
                String text = line.toLowerCase(Locale.ROOT);
                if (!line.startsWith("#") && (text.contains("권장 인프라") || text.contains("recommended infra"))) {
                    mentions.add(file.getFileName() + ": " + line);
                }
            }
        }

        // Then
        assertThat(files).isNotEmpty();
        assertThat(mentions).as("서버 구성에 따라 달라지는 값은 권장 인프라 대신 서버를 관리하는 담당자에게 물어보라고 적으세요")
                .isEmpty();
    }
}
