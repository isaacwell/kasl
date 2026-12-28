package dev.isaacwell.kasl.repotools.passwordlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Workspace;

class PasswordListCommandTest {

    @Nested
    @DisplayName("keep 테스트")
    class KeepTest {

        @ParameterizedTest
        @ValueSource(strings = {"passwordstandard", "PerAsperaAdAstra", " leading-space-pw", "123456789012345-"})
        @DisplayName("15자 이상이고 대소문자를 바꾸면 두 종류가 될 수 있는 ASCII 줄은 넣는다")
        void keep_candidate_isKept(String line) {
            // When
            boolean kept = PasswordListCommand.keep(line);

            // Then
            assertThat(kept).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"shortpasswd-12", "123456789012345", "!!!!!!!!!!!!!!!!", "비밀번호비밀번호비밀번호비밀번호",
                "tab\tseparated-password"})
        @DisplayName("14자 이하, 숫자만·특수문자만, ASCII가 아닌 글자나 제어 문자가 든 줄은 뺀다")
        void keep_nonCandidate_isDropped(String line) {
            // When
            boolean kept = PasswordListCommand.keep(line);

            // Then
            assertThat(kept).isFalse();
        }
    }

    @Nested
    @DisplayName("hash 테스트")
    class HashTest {

        @Test
        @DisplayName("소문자의 UTF-8 SHA-256 앞 8바이트다(kasl-member PasswordPolicyTest와 같은 값)")
        void hash_knownPassword_isFixedValue() {
            // When
            long hash = PasswordListCommand.hash("passwordstandard");

            // Then
            assertThat(hash).isEqualTo(0xb51d7bea6d0269aaL);
        }
    }

    @Nested
    @DisplayName("build·encode 테스트")
    class BuildTest {

        @Test
        @DisplayName("여러 목록을 소문자로 합쳐 겹친 것을 하나로 하고 정렬한다. CRLF 줄도 읽는다")
        void build_twoLists_mergesLowercasedSorted(@TempDir Path dir) throws IOException {
            // Given
            Path first = dir.resolve("a.txt");
            Path second = dir.resolve("b.txt");
            Files.writeString(first, "PasswordStandard\r\nshort\n123456789012345\n");
            Files.writeString(second, "passwordstandard\nperasperaadastra\n");

            // When
            long[] hashes = PasswordListCommand.build(List.of(first, second));

            // Then
            assertThat(hashes).containsExactlyInAnyOrder(PasswordListCommand.hash("passwordstandard"),
                    PasswordListCommand.hash("perasperaadastra"));
            assertThat(hashes[0]).isLessThan(hashes[1]);
        }

        @Test
        @DisplayName("파일은 표지, 머리말, 개수, 정렬한 해시 순서다")
        void encode_headerAndHashes_roundTrips() throws IOException {
            // Given
            String header = PasswordListCommand.header(LocalDate.of(2026, 12, 3), 2);

            // When
            byte[] bytes = PasswordListCommand.encode(header, new long[]{-5L, 7L});

            // Then
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes));
            assertThat(data.readNBytes(8)).isEqualTo(PasswordListCommand.MAGIC);
            byte[] headerBytes = data.readNBytes(data.readInt());
            assertThat(new String(headerBytes, StandardCharsets.UTF_8)).contains("2026-12-03", "MIT", "퍼블릭 도메인");
            assertThat(data.readInt()).isEqualTo(2);
            assertThat(data.readLong()).isEqualTo(-5L);
            assertThat(data.readLong()).isEqualTo(7L);
        }
    }

    @Nested
    @DisplayName("notice 테스트")
    class NoticeTest {

        private static final Path ROOT = Path.of("../..");

        /** 커밋된 고지 파일에서 라이선스 원문들을 꺼낸다(표지 줄 뒤의 글). */
        private static List<String> committedLicenses(String notice) {
            List<StringBuilder> blocks = new ArrayList<>();
            for (String line : notice.split("\n", -1)) {
                if (line.startsWith(PasswordListCommand.LICENSE_MARKER)) {
                    blocks.add(new StringBuilder());
                } else if (!blocks.isEmpty()) {
                    blocks.getLast()
                            .append(line)
                            .append('\n');
                }
            }
            return blocks.stream()
                    .map(StringBuilder::toString)
                    .toList();
        }

        @Test
        @DisplayName("커밋된 고지 파일은 생성 코드가 목록 파일(.bin)의 날짜·개수와 원문으로 만든 글과 같다")
        void notice_committedFile_matchesGenerated() throws IOException {
            // Given
            String committed = Files.readString(ROOT.resolve(PasswordListCommand.NOTICE));
            byte[] list = Files.readAllBytes(ROOT.resolve(PasswordListCommand.LIST));
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(list));
            data.readNBytes(PasswordListCommand.MAGIC.length);
            String header = new String(data.readNBytes(data.readInt()), StandardCharsets.UTF_8);
            Matcher matcher = Pattern.compile("만든 날짜: (\\d{4}-\\d{2}-\\d{2}), 개수: (\\d+)")
                    .matcher(header);
            assertThat(matcher.find()).isTrue();
            List<String> licenses = committedLicenses(committed);

            // When
            String generated = PasswordListCommand.notice(LocalDate.parse(matcher.group(1)),
                    Integer.parseInt(matcher.group(2)), licenses);

            // Then
            assertThat(generated).isEqualTo(committed);
        }

        @Test
        @DisplayName("커밋된 고지 파일의 라이선스 원문은 고정한 SHA-256의 원문 그대로다")
        void notice_committedLicenses_matchPinnedSha256(@TempDir Path dir) throws IOException {
            // Given
            String committed = Files.readString(ROOT.resolve(PasswordListCommand.NOTICE));

            // When
            List<String> licenses = committedLicenses(committed);

            // Then
            assertThat(licenses).hasSize(PasswordListCommand.LICENSES.size());
            for (int index = 0; index < licenses.size(); index++) {
                Path file = dir.resolve("license-" + index);
                Files.writeString(file, licenses.get(index)
                        .strip() + "\n");
                assertThat(FileOps.sha256(file)).isEqualTo(PasswordListCommand.LICENSES.get(index)
                        .sha256());
            }
        }

        @Test
        @DisplayName("고지의 설명(원문 밖)은 합니다체이고 결정 번호, KASL, 명령·파일 경로가 없다")
        void notice_description_followsStyle() {
            // Given
            String notice = PasswordListCommand.notice(LocalDate.of(2026, 12, 3), 129380, List.of("A", "B"));

            // When
            String description = notice.substring(0, notice.indexOf(PasswordListCommand.LICENSE_MARKER));

            // Then
            assertThat(description).contains("개수: 129,380개")
                    .doesNotContain("KASL", "kasl-dev", ".bin", "PasswordListCommand")
                    .doesNotContainPattern("(?<![A-Za-z0-9])[A-Z]{1,2}[0-9]{1,3}(?![A-Za-z0-9-])")
                    .doesNotContainPattern("[가-힣&&[^니]]다\\.");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("--from 폴더의 원본이 고정한 SHA-256과 다르면 멈추고 목록을 쓰지 않는다")
        void run_tamperedSource_failsWithoutWriting(@TempDir Path root) throws IOException {
            // Given
            Path from = root.resolve("from");
            Files.createDirectories(from);
            for (PasswordListCommand.Source source : PasswordListCommand.SOURCES) {
                Files.writeString(from.resolve(source.fileName()), "passwordstandard\n");
            }
            PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), sink, sink,
                    new Cleanups());

            // When, Then
            assertThatThrownBy(() -> new PasswordListCommand().run(context, List.of("--from", from.toString())))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("SHA-256");
            assertThat(root.resolve(PasswordListCommand.LIST)).doesNotExist();
        }
    }
}
