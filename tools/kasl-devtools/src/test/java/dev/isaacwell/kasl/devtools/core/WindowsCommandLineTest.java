package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * {@link WindowsCommandLine}의 막는 장치와 그 근거. Windows의 명령줄을 흉내 낸다: JDK의 옛 방식 합치기(JDK 25
 * {@code java/lang/ProcessImpl.java}(windows)의 {@code createCommandLine}, {@code VERIFICATION_LEGACY}: 빈칸·공백 문자가 있거나 빈
 * 인자는 큰따옴표로 감싸고 끝의 역빗금을 두 배로 하되 안의 큰따옴표는 그대로 둔다. 이미 큰따옴표로 시작하고 끝나는 인자는 감싸지 않는다)와 Go 프로그램(podman)의 나누기(Go
 * {@code os/exec_windows.go}의 {@code commandLineToArgv}: 빈칸·탭으로 나누고, 역빗금 2n개+{@code "}는 역빗금 n개와 따옴표 전환,
 * 2n+1개+{@code "}는 글자 {@code "}, 따옴표 안의 {@code ""}는 글자 {@code "}).
 */
class WindowsCommandLineTest {

    /** Windows에서 명령줄로 넘기면 쪼개지는 셸 스크립트의 예(큰따옴표, {@code ${line#* - }}의 빈칸). */
    private static final String PROBE_LIKE = """

            while IFS= read -r line; do
                set -- $line
                mount_point="$5"
                rest="${line#* - }"
                case "${rest%% *}" in proc | sysfs) continue ;; esac
                printf "MOUNT %s\\n" "$mount_point"
            done </proc/self/mountinfo""";

    @Nested
    @DisplayName("requirePortable 테스트")
    class RequirePortableTest {

        @Test
        @DisplayName("인자에 큰따옴표가 하나라도 있으면 멈추고 표준 입력으로 넘기라고 알린다")
        void requirePortable_doubleQuote_throws() {
            // Given
            List<String> command = List.of("podman", "exec", "c", "/bin/bash", "-c", PROBE_LIKE);

            // When, Then
            assertThatThrownBy(() -> WindowsCommandLine.requirePortable(command))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("큰따옴표")
                    .hasMessageContaining("bash -s");
        }

        @Test
        @DisplayName("큰따옴표가 없으면 빈칸·줄바꿈·역빗금·작은따옴표·한글이 있어도 지나간다")
        void requirePortable_noDoubleQuote_passes() {
            // Given
            List<String> command = List.of("podman", "exec", "c", "sh", "-c", "touch /tmp/a && printf 'x\\n'\nls",
                    "C:\\Program Files\\", "", "가나");

            // When, Then
            assertThatCode(() -> WindowsCommandLine.requirePortable(command)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Proc는 띄우기 전에 막는 장치를 지나므로 리눅스에서도 큰따옴표가 든 인자로 프로세스를 띄우지 않는다")
        void requirePortable_procStart_throwsBeforeLaunch() {
            // Given
            Proc proc = Proc.of("git", "log", "--format=\"%H\"")
                    .quiet();

            // When, Then
            assertThatThrownBy(proc::run).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("큰따옴표");
        }
    }

    @Nested
    @DisplayName("Windows 명령줄 흉내 테스트")
    class WindowsRoundTripTest {

        @Test
        @DisplayName("큰따옴표가 든 스크립트는 Windows의 명령줄을 지나며 쪼개져 -가 $0이 된다")
        void roundTrip_quotedScript_splits() {
            // Given
            List<String> command = List.of("podman", "exec", "c", "/bin/bash", "-c", PROBE_LIKE);

            // When
            List<String> received = goArgv(legacyCommandLine(command));

            // Then
            assertThat(received).hasSizeGreaterThan(command.size());
            assertThat(received.get(5)).doesNotContain("\"")
                    .endsWith("rest=${line#*");
            assertThat(received.get(6)).isEqualTo("-");
        }

        @Test
        @DisplayName("큰따옴표가 없는 인자는 빈칸·줄바꿈·탭·역빗금(끝 포함)·빈 값·셸 글자·한글이 있어도 그대로 닿는다(막는 장치가 큰따옴표만 보는 근거)")
        void roundTrip_noDoubleQuote_unchanged() {
            // Given
            List<String> command = List.of("podman", "exec", "-i", "c", "/bin/bash", "-s", "--", "a b", "x\ny\tz",
                    "C:\\Program Files\\", "C:\\dir\\\\", "\\\\server\\share", "", "${line#* - }", "'%s\\n' $5", "가 나",
                    "{{.State.Running}}", "a|b&c<d>e^f");

            // When
            List<String> received = goArgv(legacyCommandLine(command));

            // Then
            assertThat(received).containsExactlyElementsOf(command);
        }
    }

    /** JDK 옛 방식({@code VERIFICATION_LEGACY})의 {@code createCommandLine}. 실행 파일 경로는 빈칸이 없다고 본다. */
    static String legacyCommandLine(List<String> command) {
        StringBuilder line = new StringBuilder(command.getFirst());
        for (String arg : command.subList(1, command.size())) {
            line.append(' ');
            if (needsEscaping(arg)) {
                line.append('"')
                        .append(arg);
                line.append("\\".repeat(trailingBackslashes(arg)));
                line.append('"');
            } else {
                line.append(arg);
            }
        }
        return line.toString();
    }

    private static boolean needsEscaping(String arg) {
        if (arg.isEmpty()) {
            return true;
        }
        boolean quoted = arg.length() >= 2 && arg.startsWith("\"") && arg.endsWith("\"");
        if (quoted) {
            return false;
        }
        for (int i = 0; i < arg.length(); i++) {
            char ch = arg.charAt(i);
            if (!Character.isLetterOrDigit(ch) && (Character.isSpaceChar(ch) || Character.isWhitespace(ch))) {
                return true;
            }
        }
        return false;
    }

    private static int trailingBackslashes(String arg) {
        int count = 0;
        for (int i = arg.length() - 1; i >= 0 && arg.charAt(i) == '\\'; i--) {
            count++;
        }
        return count;
    }

    /** Go의 {@code commandLineToArgv}(Windows). */
    static List<String> goArgv(String line) {
        List<String> args = new ArrayList<>();
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c == ' ' || c == '\t') {
                i++;
                continue;
            }
            StringBuilder arg = new StringBuilder();
            boolean inQuote = false;
            int slashes = 0;
            boolean ended = false;
            for (; i < line.length(); i++) {
                c = line.charAt(i);
                if ((c == ' ' || c == '\t') && !inQuote) {
                    i++;
                    ended = true;
                    break;
                }
                if (c == '"') {
                    arg.append("\\".repeat(slashes / 2));
                    if (slashes % 2 == 0) {
                        if (inQuote && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                            arg.append('"');
                            i++;
                        }
                        inQuote = !inQuote;
                    } else {
                        arg.append('"');
                    }
                    slashes = 0;
                    continue;
                }
                if (c == '\\') {
                    slashes++;
                    continue;
                }
                arg.append("\\".repeat(slashes));
                slashes = 0;
                arg.append(c);
            }
            arg.append("\\".repeat(slashes));
            args.add(arg.toString());
            if (!ended) {
                break;
            }
        }
        return args;
    }
}
