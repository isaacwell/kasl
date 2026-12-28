package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * 점검이 보는 이 PC: OS, 리눅스 배포판, 환경 변수, 홈 폴더, 명령 실행기. 테스트는 가짜 값으로 만든다.
 *
 * @param os
 *            OS
 * @param release
 *            리눅스 배포판({@code /etc/os-release}). 리눅스가 아니거나 읽지 못하면 {@link Release#UNKNOWN}
 * @param env
 *            환경 변수
 * @param home
 *            사용자 홈 폴더
 * @param runner
 *            확인용 명령 실행기
 */
public record Host(Os os, Release release, Map<String, String> env, Path home, Runner runner) {

    /** 이 PC. */
    public static Host system(Context context) {
        Os os = Os.current();
        Release release = os == Os.LINUX ? Release.read(Path.of("/etc/os-release")) : Release.UNKNOWN;
        return new Host(os, release, context.env(), Path.of(System.getProperty("user.home", "")), Runner.system());
    }

    /** 환경 변수. 없거나 비었으면 null. */
    public @Nullable String env(String name) {
        String value = env.get(name);
        return value == null || value.isEmpty() ? null : value;
    }

    /**
     * 리눅스 배포판({@code /etc/os-release}의 {@code ID}, {@code ID_LIKE}, {@code PRETTY_NAME}).
     *
     * @param id
     *            예: {@code fedora}, {@code ubuntu}. 모르면 빈 글
     * @param idLike
     *            비슷한 배포판(예: Rocky는 {@code rhel centos fedora})
     * @param prettyName
     *            사람이 읽는 이름
     */
    public record Release(String id, List<String> idLike, String prettyName) {

        public static final Release UNKNOWN = new Release("", List.of(), "");

        /** 파일을 읽는다. 없거나 읽지 못하면 {@link #UNKNOWN}. */
        public static Release read(Path file) {
            try {
                return parse(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException e) {
                return UNKNOWN;
            }
        }

        /** {@code KEY=값} 줄을 읽는다. 값의 따옴표는 뗀다. */
        public static Release parse(String text) {
            Map<String, String> values = new LinkedHashMap<>();
            for (String line : text.split("\n", -1)) {
                String trimmed = line.strip();
                int equals = trimmed.indexOf('=');
                if (trimmed.startsWith("#") || equals <= 0) {
                    continue;
                }
                String value = trimmed.substring(equals + 1)
                        .strip();
                boolean quoted = (value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'"));
                if (value.length() >= 2 && quoted) {
                    value = value.substring(1, value.length() - 1);
                }
                values.put(trimmed.substring(0, equals), value);
            }
            String id = values.getOrDefault("ID", "")
                    .toLowerCase(Locale.ROOT);
            List<String> like = Arrays.stream(values.getOrDefault("ID_LIKE", "")
                    .toLowerCase(Locale.ROOT)
                    .split("\\s+"))
                    .filter(word -> !word.isEmpty())
                    .toList();
            return new Release(id, like, values.getOrDefault("PRETTY_NAME", id));
        }

        /** Fedora와 그 계열(RHEL, Rocky 등): 패키지는 dnf로 설치한다. */
        public boolean fedoraFamily() {
            return is("fedora") || is("rhel");
        }

        /** Ubuntu·Debian과 그 계열: Playwright가 패키지 목록을 안다({@code npx playwright install-deps}). */
        public boolean debianFamily() {
            return is("ubuntu") || is("debian");
        }

        private boolean is(String name) {
            return id.equals(name) || idLike.contains(name);
        }
    }
}
