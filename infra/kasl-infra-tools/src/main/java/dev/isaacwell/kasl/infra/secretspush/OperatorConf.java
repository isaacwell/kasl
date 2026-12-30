package dev.isaacwell.kasl.infra.secretspush;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.infra.site.SiteConf;

/**
 * 운영자 PC의 사람별 설정({@code ~/.kasl/operator.conf}, Windows는 {@code %USERPROFILE%\.kasl\operator.conf}). 보관소 파일, 보관소를 여는
 * YubiKey 슬롯·키 파일, {@code keepassxc-cli}의 자리처럼 서버가 아니라 사람과 그 사람의 PC·키에 딸린 값이다. 저장소 밖에 두어 여러 사이트 저장소에서 함께 쓴다.
 *
 * <p>
 * 형식은 {@code site.conf}와 같다: 한 줄에 {@code 이름=값}, {@code #} 주석, 따옴표와 셸 문법 없음, 모르는 이름은 거부한다. 경로는 {@code ~/}로 시작해도 된다.
 * {@code KEEPASSXC_CLI}만 여러 낱말(Flatpak의 {@code flatpak run --command=keepassxc-cli org.keepassxc.KeePassXC})을 받고, 빈칸이 든
 * 경로는 큰따옴표로 묶는다. 비밀번호는 적지 않는다. 명령 인자({@code --keepass}, {@code --yubikey}, {@code --key-file})가 이 파일보다 앞선다.
 *
 * @param keepassFile
 *            {@code KEEPASS_FILE}: 비밀 값 보관소(KeePassXC) 파일. 없으면 null
 * @param yubikey
 *            {@code KEEPASS_YUBIKEY}: 보관소를 여는 YubiKey challenge-response 슬롯({@code 1}|{@code 2} 또는 {@code 슬롯:시리얼}). 없으면
 *            null
 * @param keyFile
 *            {@code KEEPASS_KEY_FILE}: 보관소에 건 키 파일. 없으면 null
 * @param cli
 *            {@code KEEPASSXC_CLI}: {@code keepassxc-cli}를 부르는 명령(낱말들). 없으면 빈 목록
 */
public record OperatorConf(@Nullable Path keepassFile, @Nullable String yubikey, @Nullable Path keyFile,
        List<String> cli) {

    /** 화면과 문서에 적는 자리. */
    public static final String DISPLAY_PATH = "~/.kasl/operator.conf";

    /** 받는 이름. */
    static final Set<String> KEYS = Set.of("KEEPASS_FILE", "KEEPASS_YUBIKEY", "KEEPASS_KEY_FILE", "KEEPASSXC_CLI");

    /** YubiKey 슬롯: {@code 1}|{@code 2}, 키를 여러 개 꽂을 때 {@code 슬롯:시리얼}({@code keepassxc-cli --yubikey}와 같은 형식). */
    static final Pattern YUBIKEY = Pattern.compile("[12](:[0-9]{1,10})?");

    /** 파일이 없을 때 화면에 보이는 견본. */
    static final String SAMPLE = """
            # 운영자 PC의 설정(사람마다 다릅니다). 비밀번호는 기재하지 않습니다.
            # 비밀 값 보관소(KeePassXC) 파일
            KEEPASS_FILE=~/vaults/site.kdbx
            # 보관소를 YubiKey challenge-response로 잠갔을 때: 슬롯(1|2) 또는 슬롯:시리얼(키를 여러 개 꽂을 때)
            KEEPASS_YUBIKEY=
            # 보관소에 키 파일도 걸었을 때
            KEEPASS_KEY_FILE=
            # keepassxc-cli가 PATH에 없을 때(macOS의 /Applications/KeePassXC.app은 스스로 찾습니다)
            KEEPASSXC_CLI=
            """;

    public OperatorConf {
        cli = List.copyOf(cli);
    }

    /** 값이 하나도 없는 설정(파일이 없을 때). */
    public static OperatorConf empty() {
        return new OperatorConf(null, null, null, List.of());
    }

    /** 이 사용자의 설정 파일 자리({@code <홈>/.kasl/operator.conf}). */
    public static Path defaultPath() {
        return home().resolve(".kasl")
                .resolve("operator.conf");
    }

    private static Path home() {
        return Path.of(System.getProperty("user.home", ""));
    }

    /**
     * 설정 파일을 읽는다. 없으면 {@link #empty()}.
     *
     * @throws DevToolException
     *             형식이 틀렸거나 모르는 이름·틀린 값이 있으면 {@code 오류: …}(1)
     */
    public static OperatorConf load(Path file) {
        if (!Files.isRegularFile(file)) {
            return empty();
        }
        if (Os.isPosix()) {
            Path dir = file.toAbsolutePath()
                    .getParent();
            List<String> problems = new ArrayList<>();
            if (dir != null) {
                problems.addAll(permissionProblems(dir, System.getProperty("user.name", "")));
            }
            problems.addAll(permissionProblems(file, System.getProperty("user.name", "")));
            if (!problems.isEmpty()) {
                throw DevToolException
                        .fail("오류: 보관소를 여는 설정을 다른 사용자가 변경할 수 있어 읽지 않습니다(keepassxc-cli의 경로를 바꿔치기할 수 있습니다):\n  "
                                + String.join("\n  ", problems));
            }
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8), file.toString(), home());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 글을 읽는다.
     *
     * @param label
     *            알림에 쓸 파일 이름
     * @param home
     *            {@code ~/}를 풀 홈 폴더
     */
    static OperatorConf parse(String text, String label, Path home) {
        List<String> problems = new ArrayList<>();
        Map<String, String> values = SiteConf.parse(text, problems);
        for (String key : values.keySet()) {
            if (!KEYS.contains(key)) {
                problems.add("모르는 이름입니다: " + key
                        + " (받는 이름: KEEPASS_FILE, KEEPASS_YUBIKEY, KEEPASS_KEY_FILE, KEEPASSXC_CLI)");
            }
        }
        String yubikey = blankToNull(values.get("KEEPASS_YUBIKEY"));
        if (yubikey != null && !YUBIKEY.matcher(yubikey)
                .matches()) {
            problems.add(yubikeyProblem("KEEPASS_YUBIKEY", yubikey));
        }
        List<String> cli = List.of();
        String cliText = blankToNull(values.get("KEEPASSXC_CLI"));
        if (cliText != null) {
            try {
                cli = words(cliText);
            } catch (IllegalArgumentException e) {
                problems.add("KEEPASSXC_CLI: " + e.getMessage());
            }
        }
        if (!problems.isEmpty()) {
            throw DevToolException.fail("오류: " + label + "에 문제가 있습니다:\n  " + String.join("\n  ", problems));
        }
        return new OperatorConf(path(values.get("KEEPASS_FILE"), home), yubikey,
                path(values.get("KEEPASS_KEY_FILE"), home), cli);
    }

    /**
     * 파일이나 폴더를 이 사용자만 바꿀 수 있는지 본다(POSIX). 소유자가 다르거나 그룹·다른 사용자에게 쓰기 권한이 있으면 고치는 명령과 함께 알린다.
     *
     * @param user
     *            이 사용자의 이름
     */
    static List<String> permissionProblems(Path path, String user) {
        List<String> problems = new ArrayList<>();
        try {
            String owner = Files.getOwner(path, LinkOption.NOFOLLOW_LINKS)
                    .getName();
            if (!owner.equals(user)) {
                problems.add(path + "의 소유자가 " + owner + "입니다(수정 방법: sudo chown " + user + " " + path + ")");
            }
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS);
            if (permissions.contains(PosixFilePermission.GROUP_WRITE)
                    || permissions.contains(PosixFilePermission.OTHERS_WRITE)) {
                problems.add(path + "를 그룹이나 다른 사용자가 수정할 수 있습니다(수정 방법: chmod go-w " + path + ")");
            }
        } catch (IOException | UnsupportedOperationException e) {
            problems.add(path + "의 권한을 읽지 못했습니다");
        }
        return problems;
    }

    /** {@code --yubikey}·{@code KEEPASS_YUBIKEY}의 형식이 틀렸을 때의 알림. */
    static String yubikeyProblem(String where, String value) {
        return where + "는 슬롯 번호(1 또는 2)나 슬롯:시리얼(예: 2:12345678)이어야 합니다: " + value;
    }

    /**
     * {@code ~/}로 시작하면 홈 폴더에 대해 푼다. 비었으면 null. 상대 경로는 그대로 둔다(부르는 쪽이 작업 폴더에 대해 푼다).
     */
    static @Nullable Path path(@Nullable String value, Path home) {
        String text = blankToNull(value);
        if (text == null) {
            return null;
        }
        if (text.equals("~")) {
            return home;
        }
        if (text.startsWith("~/") || text.startsWith("~\\")) {
            return home.resolve(text.substring(2));
        }
        return Path.of(text);
    }

    /**
     * 빈칸으로 나눈 낱말들. 큰따옴표로 묶은 부분은 빈칸을 포함해 한 낱말이다({@code "C:\Program Files\KeePassXC\keepassxc-cli.exe"}). 역빗금은 그대로
     * 둔다(Windows 경로).
     *
     * @throws IllegalArgumentException
     *             따옴표가 닫히지 않았을 때
     */
    static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean quoted = false;
        boolean started = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                quoted = !quoted;
                started = true;
            } else if (!quoted && (c == ' ' || c == '\t')) {
                if (started) {
                    words.add(word.toString());
                    word.setLength(0);
                    started = false;
                }
            } else {
                word.append(c);
                started = true;
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("큰따옴표가 닫히지 않았습니다: " + text);
        }
        if (started) {
            words.add(word.toString());
        }
        return List.copyOf(words);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
