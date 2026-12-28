package dev.isaacwell.kasl.newsite.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class GuideTextTest {

    @Nested
    @DisplayName("columns 테스트")
    class ColumnsTest {

        @Test
        @DisplayName("한글과 한자, 전각 문자는 두 칸, 영문·숫자·가운뎃점은 한 칸으로 센다")
        void columns_mixed_wideIsTwo() {
            // When, Then
            assertThat(GuideText.columns("관리자 a1")).isEqualTo(9);
            assertThat(GuideText.columns("法·ㄱ！")).isEqualTo(7);
            assertThat(GuideText.columns("")).isZero();
        }
    }

    @Nested
    @DisplayName("item 테스트")
    class ItemTest {

        @Test
        @DisplayName("이어진 항목끼리 한글을 두 칸으로 세어 값의 열을 맞추고, 다른 묶음과는 맞추지 않는다")
        void item_group_alignsWithinGroup() {
            // When
            String text = new GuideText().line("제목")
                    .item("사이트", "http://localhost:8080/")
                    .item("ab", "x")
                    .blank()
                    .item("멈추기", "./kasl stop")
                    .toString();

            // Then
            assertThat(text).isEqualTo("제목\n  사이트   http://localhost:8080/\n  ab       x\n\n  멈추기   ./kasl stop");
        }

        @Test
        @DisplayName("긴 경로와 명령은 너비를 넘어도 꺾지 않고, 긴 글은 값의 열에 맞춰 꺾는다")
        void item_longValue_onlyProseWraps() {
            // Given
            String path = "/srv/site/" + "folder/".repeat(12) + "file";

            // When
            String text = new GuideText().item("경로", path)
                    .item("설명", "가나다라 ".repeat(12)
                            .strip())
                    .toString();

            // Then
            assertThat(text.lines()).hasSize(3)
                    .first()
                    .isEqualTo("  경로   " + path);
            assertThat(text.lines()
                    .toList()
                    .getLast()).startsWith("         가나다라");
        }
    }

    @Nested
    @DisplayName("fold 테스트")
    class FoldTest {

        @Test
        @DisplayName("너비 안의 줄은 그대로 둔다")
        void fold_short_unchanged() {
            // Given
            String text = "실패했습니다. 다시 실행하세요\n  기록: a.log";

            // When, Then
            assertThat(GuideText.fold(text)).isEqualTo(text);
        }

        @Test
        @DisplayName("너비를 넘으면 문장마다 줄을 나누고 둘째 문장부터 들여 쓴다")
        void fold_long_oneSentencePerLine() {
            // When
            String text = GuideText.fold("알림: 백엔드의 보고를 받지 못했습니다. 기록 파일에서 까닭을 확인한 뒤 고치세요. 그 뒤에 명령을 다시 실행하세요");

            // Then
            assertThat(text).isEqualTo("알림: 백엔드의 보고를 받지 못했습니다.\n  기록 파일에서 까닭을 확인한 뒤 고치세요.\n  그 뒤에 명령을 다시 실행하세요");
        }

        @Test
        @DisplayName("명령의 가운데에서는 꺾지 않고 명령 앞에서 꺾는다")
        void fold_command_keptTogether() {
            // When
            String text = GuideText
                    .fold("이미 서버 도구를 설치한 서버의 기록을 다시 받으려면 이렇게 합니다: ./kasl ops add server --from-server prod");

            // Then
            assertThat(text.lines()).hasSize(2)
                    .last()
                    .asString()
                    .isEqualTo("  ./kasl ops add server --from-server prod");
        }

        @Test
        @DisplayName("너비를 넘는 줄이 문장 가운데서 끝나면 다음 줄을 이어 접고, 괄호 안의 문장 끝에서는 나누지 않는다")
        void fold_unfinishedLine_joinsNext() {
            // When
            String text = GuideText.fold("""
                    고정 버전(scripts/pins.txt)에 배포 뒤 7일이 지난 새 버전이나 새 빌드가 있는지와 그 뒤의
                    취약점을 봅니다(기록합니다. 고치지 않습니다).
                    다음 줄입니다""".indent(2)
                    .stripTrailing());

            // Then
            assertThat(text).isEqualTo("""
                    고정 버전(scripts/pins.txt)에 배포 뒤 7일이 지난 새 버전이나 새 빌드가
                    있는지와 그 뒤의 취약점을 봅니다(기록합니다. 고치지 않습니다).
                    다음 줄입니다""".indent(2)
                    .stripTrailing());
        }

        @Test
        @DisplayName("이름과 설명을 띄운 줄은 설명의 열에 맞춰 꺾는다")
        void fold_columns_hangsAtDescription() {
            // When
            String text = GuideText.fold("  start      " + "가나다라 ".repeat(12)
                    .strip());

            // Then
            assertThat(text.lines()).hasSize(2)
                    .allSatisfy(line -> assertThat(GuideText.columns(line)).isLessThanOrEqualTo(GuideText.WIDTH))
                    .last()
                    .asString()
                    .startsWith("             가나다라");
        }

        @Test
        @DisplayName("이름이 길어 설명의 너비가 좁으면 설명을 다음 줄로 보낸다")
        void fold_wideName_descriptionBelow() {
            // When
            String text = GuideText
                    .fold("  ./kasl-repo test unit backend [인자…]      ./gradlew test [인자…]  백엔드의 테스트만 실행합니다");

            // Then
            assertThat(text)
                    .isEqualTo("  ./kasl-repo test unit backend [인자…]\n      ./gradlew test [인자…]  백엔드의 테스트만 실행합니다");
        }

        @Test
        @DisplayName("사용법의 선택 인자는 대괄호 앞에서 꺾고 명령 이름 아래에서 잇는다")
        void fold_usage_breaksBeforeBracket() {
            // When
            String text = GuideText.fold(
                    "사용법: ./kasl start [--no-app] [--skip-build] [--setup-link] [--app-port N] [--config x]");

            // Then
            assertThat(text.lines()).hasSize(2)
                    .last()
                    .asString()
                    .isEqualTo("          [--config x]");
        }
    }
}
