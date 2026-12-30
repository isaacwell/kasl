package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * {@code keepassxc-cli export --format csv}의 출력에서 그룹의 값 고르기. 칸 모양은 keepassxc-cli 2.7.4에서 본 것과 같다: 10칸, 모든 칸을 따옴표로 감싸고
 * 안의 따옴표는 두 번, 줄바꿈은 따옴표 안에 그대로, Group 칸 앞에 root 그룹 이름. 값은 테스트용 글자다.
 */
class KeePassExportTest {

    private static final String HEADER = "\"Group\",\"Title\",\"Username\",\"Password\",\"URL\",\"Notes\",\"TOTP\",\"Icon\","
            + "\"Last Modified\",\"Created\"\n";

    private static String row(String group, String title, String password, String notes) {
        return "\"" + group + "\",\"" + title + "\",\"\",\"" + password + "\",\"\",\"" + notes
                + "\",\"\",\"0\",\"2026-12-16T00:00:00Z\",\"2026-12-16T00:00:00Z\"\n";
    }

    private static SecretBytes createCsv(String text) {
        SecretBytes bytes = new SecretBytes(16);
        bytes.append(text.getBytes(StandardCharsets.UTF_8));
        return bytes;
    }

    private static String text(byte @Nullable [] value) {
        return new String(Objects.requireNonNull(value), StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("select 테스트")
    class SelectTest {

        @Test
        @DisplayName("root 그룹 이름을 떼고 전체 경로가 같은 그룹만 고른다: demo/prod2·휴지통·다른 사이트는 고르지 않고 센다")
        void select_exactGroup_only() {
            // Given
            String csv = HEADER + row("Passwords/demo/prod", "tunnel.token", "v-tunnel", "")
                    + row("Passwords/demo/prod2", "tunnel.token", "v-other", "")
                    + row("Passwords/Recycle Bin", "db.backup-password", "v-deleted", "")
                    + row("Passwords/demo/prod", "db.backup-password", "v-backup", "메모")
                    + row("Passwords/other/prod", "tunnel.token", "v-site2", "")
                    + row("Passwords", "개인", "v-me", "");

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(createCsv(csv), "demo", "demo/prod",
                    List.of("db.backup-password", "tunnel.token"))) {

                // Then
                assertThat(selection.values()
                        .keySet()).containsExactly("db.backup-password", "tunnel.token");
                assertThat(text(selection.values()
                        .get("tunnel.token"))).isEqualTo("v-tunnel");
                assertThat(text(selection.values()
                        .get("db.backup-password"))).isEqualTo("v-backup");
                assertThat(selection.others()).isEqualTo(4);
                assertThat(selection.outsideSite()).isEqualTo(3);
                assertThat(selection.missing()).isEmpty();
            }
        }

        @Test
        @DisplayName("keepassxc-cli 2.7.4가 실제로 낸 CSV(테스트용 값, 컨테이너의 보관소에서 만듦)에서 휴지통·다른 그룹을 빼고 참조는 따로 알린다")
        void select_realExport_2_7_4() throws IOException {
            // Given
            SecretBytes csv;
            try (InputStream in = KeePassExportTest.class.getResourceAsStream("keepassxc-2.7.4-export.csv")) {
                csv = SecretBytes.read(Objects.requireNonNull(in));
            }

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(csv, "demo", "demo/prod",
                    List.of("tunnel.token", "db.backup-password", "spring.mail.password", "deleted.one"))) {

                // Then
                assertThat(selection.values()
                        .keySet()).containsExactly("tunnel.token", "db.backup-password");
                assertThat(text(selection.values()
                        .get("db.backup-password"))).isEqualTo("v,\"backup\" x");
                assertThat(selection.references()).containsExactly("spring.mail.password");
                assertThat(selection.missing()).containsExactly("deleted.one");
                assertThat(selection.others()).isEqualTo(4);
                assertThat(selection.outsideSite()).isEqualTo(3);
            }
        }

        @Test
        @DisplayName("따옴표 안의 쉼표·두 번 쓴 따옴표·줄바꿈·앞뒤 빈칸을 값 그대로 읽는다")
        void select_quotedValues_keptAsIs() {
            // Given
            String csv = HEADER + row("Root/demo/prod", "db.ca-cert", "-----BEGIN-----\nab,c\"\"d\n-----END-----", "")
                    + row("Root/demo/prod", "spring.mail.username", " user ", "");

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(createCsv(csv), "demo", "/demo/prod/",
                    List.of("db.ca-cert", "spring.mail.username"))) {

                // Then
                assertThat(text(selection.values()
                        .get("db.ca-cert"))).isEqualTo("-----BEGIN-----\nab,c\"d\n-----END-----");
                assertThat(text(selection.values()
                        .get("spring.mail.username"))).isEqualTo(" user ");
            }
        }

        @Test
        @DisplayName("없는 항목, 빈 값, 같은 제목이 둘인 항목을 이름으로 알리고, 같은 제목이 둘이면 먼저 고른 값도 넣지 않는다")
        void select_missingEmptyDuplicate_reported() {
            // Given
            String csv = HEADER + row("P/demo/prod", "a.one", "v1", "") + row("P/demo/prod", "a.one", "v2", "")
                    + row("P/demo/prod", "a.two", "", "");

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(createCsv(csv), "demo", "demo/prod",
                    List.of("a.one", "a.two", "a.three"))) {

                // Then
                assertThat(selection.values()).isEmpty();
                assertThat(selection.duplicates()).containsExactly("a.one");
                assertThat(selection.empty()).containsExactly("a.two");
                assertThat(selection.missing()).containsExactly("a.three");
            }
        }

        @Test
        @DisplayName("항목 참조({REF:…})는 CSV에서 풀리지 않으므로 고르지 않고 따로 알린다")
        void select_reference_listedSeparately() {
            // Given
            String csv = HEADER + row("P/demo/prod", "spring.mail.password", "{REF:P@I:0123456789ABCDEF}", "");

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(createCsv(csv), "demo", "demo/prod",
                    List.of("spring.mail.password"))) {

                // Then
                assertThat(selection.values()).isEmpty();
                assertThat(selection.references()).containsExactly("spring.mail.password");
                assertThat(selection.missing()).isEmpty();
            }
        }

        @Test
        @DisplayName("머리 줄에 필요한 칸이 없거나 따옴표가 닫히지 않으면 값을 넣지 않고 모양이 다르다고 멈춘다")
        void select_malformed_fails() {
            // When, Then
            assertThatThrownBy(() -> KeePassExport.select(createCsv("\"Title\",\"Password\"\n\"a\",\"b\"\n"), "demo",
                    "demo/prod", List.of("a")))
                    .hasMessageStartingWith("오류: keepassxc-cli가 출력한 CSV의 형식이 예상과 다릅니다(머리 줄에");
            assertThatThrownBy(() -> KeePassExport.select(createCsv(HEADER + "\"P/demo/prod\",\"a\",\"\",\"b"), "demo",
                    "demo/prod", List.of("a"))).hasMessageContaining("따옴표가 닫히지 않았습니다")
                    .hasMessageNotContaining("\"b");
        }

        @Test
        @DisplayName("앞의 BOM, CRLF 줄 끝, 빈 줄을 받고 빈 줄은 항목으로 세지 않는다")
        void select_bomCrlfBlankLines_accepted() {
            // Given
            String csv = "\uFEFF"
                    + (HEADER + "\n" + row("P/demo/prod", "a.one", "v1", "") + "\n\n").replace("\n", "\r\n");

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(createCsv(csv), "demo", "demo/prod",
                    List.of("a.one"))) {

                // Then
                assertThat(text(selection.values()
                        .get("a.one"))).isEqualTo("v1");
                assertThat(selection.others()).isZero();
            }
        }

        @Test
        @DisplayName("칸 수가 머리 줄과 다른 줄이 있으면 값을 넣지 않고 멈춘다")
        void select_columnCountDiffers_fails() {
            // Given
            String csv = HEADER + "\"P/demo/prod\",\"a.one\",\"\",\"v1\"\n";

            // When, Then
            assertThatThrownBy(() -> KeePassExport.select(createCsv(csv), "demo", "demo/prod", List.of("a.one")))
                    .hasMessageContaining("열 수가 머리 줄과 다른 줄이 있습니다");
        }

        @Test
        @DisplayName("값의 중간에 있는 항목 참조도 따로 알린다")
        void select_referenceInside_listedSeparately() {
            // Given
            String csv = HEADER + row("P/demo/prod", "a.one", "pre-{REF:P@I:00}-post", "");

            // When
            try (KeePassExport.Selection selection = KeePassExport.select(createCsv(csv), "demo", "demo/prod",
                    List.of("a.one"))) {

                // Then
                assertThat(selection.references()).containsExactly("a.one");
            }
        }

        @Test
        @DisplayName("다 쓰면 고른 값을 0으로 덮는다")
        void close_selection_wipesValues() {
            // Given
            KeePassExport.Selection selection = KeePassExport.select(
                    createCsv(HEADER + row("P/demo/prod", "a.one", "v1", "")), "demo", "demo/prod", List.of("a.one"));
            byte[] value = selection.values()
                    .get("a.one");

            // When
            selection.close();

            // Then
            assertThat(value).containsOnly(0);
        }
    }

    @Nested
    @DisplayName("withoutRoot 테스트")
    class WithoutRootTest {

        @Test
        @DisplayName("Group 칸의 첫 세그먼트(보관소마다 다른 root 그룹 이름)만 뗀다")
        void withoutRoot_firstSegment_removed() {
            // When, Then
            assertThat(Map.of("Passwords/demo/prod", KeePassExport.withoutRoot("Passwords/demo/prod"), "Root",
                    KeePassExport.withoutRoot("Root"))).containsEntry("Passwords/demo/prod", "demo/prod")
                    .containsEntry("Root", "");
        }
    }
}
