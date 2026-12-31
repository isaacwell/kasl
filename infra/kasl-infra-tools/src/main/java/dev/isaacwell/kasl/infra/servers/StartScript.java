package dev.isaacwell.kasl.infra.servers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * 서버를 만들 때 넣는 시작 스크립트(서버 도구 번들의 {@code server/user-data.sh})의 값: 이름, 형식 검사, 채우기, 채운 파일에서 되읽기.
 *
 * <p>
 * 형식의 규칙은 스크립트가 서버에서 보는 것과 같다(테스트가 원본의 글과 대조한다). 서버에서 틀린 값이 드러나면 서버를 지우고 다시 만들어야 하므로 PC에서 먼저 본다.
 *
 * <p>
 * 채운 스크립트는 서버 파일 옆({@code deploy/servers/<별칭>.user-data.sh})에 둔다. 그 폴더는 {@code .gitignore}에 있고, {@code ops add server}가
 * 이 파일에서 서버 번호·계정·포트를 읽는다. 답을 다른 곳에 한 번 더 적지 않으므로 서버에 넣은 값과 어긋나지 않는다.
 */
final class StartScript {

    /** 서버 도구 번들 안의 자리. */
    static final String ENTRY = "kasl-infra-server/server/user-data.sh";

    static final String OPERATOR = "FIRST_OPERATOR";
    static final String SSH_KEY = "FIRST_OPERATOR_SSH_KEY";
    static final String WG_KEY = "FIRST_OPERATOR_WG_KEY";
    static final String NUMBER = "SERVER_NUMBER";
    static final String PORT = "WG_PORT";

    /** 이름의 차례(스크립트와 같다). */
    static final List<String> KEYS = List.of(OPERATOR, SSH_KEY, WG_KEY, NUMBER, PORT);

    static final String OPERATOR_FORMAT = "^[a-z][a-z0-9-]{1,30}$";
    static final String WG_KEY_FORMAT = "^[A-Za-z0-9+/]{42}[AEIMQUYcgkosw048]=$";
    static final String NUMBER_FORMAT = "^(0|[1-9][0-9]?|1[0-9][0-9]|2[0-4][0-9]|25[0-5])$";

    /** 여러 사람이 함께 쓰는 이름과 KASL·클라우드의 계정(스크립트의 목록과 같다). */
    static final String RESERVED = "root kasl rescue ubuntu ssm-user op ops admin operator operators team dev";

    /**
     * Ubuntu 서버에 처음부터 있는 사용자·그룹과 시작 스크립트가 만드는 그룹. 스크립트는 서버의 목록({@code getent})으로 거부하므로 흔한 이름을 미리 알린다. 빠진 이름은 서버가 거부한다.
     */
    private static final Set<String> SYSTEM = Set.of("daemon", "bin", "sys", "sync", "games", "man", "lp", "mail",
            "news", "uucp", "proxy", "www-data", "backup", "list", "irc", "nobody", "nogroup", "adm", "tty", "disk",
            "kmem", "dialout", "fax", "voice", "cdrom", "floppy", "tape", "sudo", "audio", "dip", "src", "shadow",
            "utmp", "video", "sasl", "plugdev", "staff", "users", "input", "crontab", "sgx", "clock", "kvm", "render",
            "messagebus", "syslog", "uuidd", "tcpdump", "landscape", "fwupd-refresh", "polkitd", "netdev", "lxd",
            "sshd", "tss", "dhcpcd", "pollinate", "systemd-network", "systemd-resolve", "systemd-timesync",
            "systemd-journal", "kasl-admin", "kasl-operator", "kasl-otp", "kasl-otp-pending");

    /** 접속 방식마다 받는 SSH 키의 종류. 스크립트는 키의 종류로 접속 방식을 정하므로 방식을 따로 적지 않는다. */
    enum Login {
        SECURITY_KEY("security-key", "sk-ssh-ed25519@openssh.com"), OTP("otp", "ssh-ed25519");

        private final String id;
        private final String keyType;

        Login(String id, String keyType) {
            this.id = id;
            this.keyType = keyType;
        }

        String id() {
            return id;
        }

        String keyType() {
            return keyType;
        }

        /** 공개 키 한 줄의 종류로 정해지는 접속 방식. 받지 않는 종류면 null. */
        static @Nullable Login of(String sshKey) {
            for (Login login : values()) {
                if (sshKey.startsWith(login.keyType + " ")) {
                    return login;
                }
            }
            return null;
        }
    }

    private static final Pattern SSH_KEY_LINE = Pattern
            .compile("(sk-ssh-ed25519@openssh\\.com|ssh-ed25519) ([A-Za-z0-9+/]+=*)( [^\\p{Cntrl}]*)?");
    private static final Pattern LINE = Pattern.compile("(?m)^([A-Z_]+)=\"([^\"\\n]*)\"$");
    private static final String SUFFIX = ".user-data.sh";

    private StartScript() {
    }

    /** 채운 스크립트의 자리. */
    static Path file(Path root, String alias) {
        return ServersConf.dir(root)
                .resolve(alias + SUFFIX);
    }

    /** 화면에 보이는 자리. */
    static String display(String alias) {
        return ServersConf.DIR + "/" + alias + SUFFIX;
    }

    /**
     * 값 하나의 문제(없으면 null). 키의 값은 글에 넣지 않는다: 개인 키를 잘못 붙였을 때 화면과 기록에 한 번 더 남기지 않는다.
     */
    static @Nullable String problem(String key, String value) {
        if (value.isEmpty()) {
            return key + "가 없습니다(" + meaning(key) + ")";
        }
        return switch (key) {
            case OPERATOR -> operatorProblem(value);
            case SSH_KEY -> sshKeyProblem(value);
            case WG_KEY -> value.matches(WG_KEY_FORMAT)
                    ? null
                    : WG_KEY + "는 WireGuard 공개 키(44자, =로 끝남)여야 합니다";
            case NUMBER -> value.matches(NUMBER_FORMAT) ? null : NUMBER + "는 0~255여야 합니다: " + value;
            case PORT -> ServersConf.validPort(value) ? null : PORT + "는 1~65535의 포트 번호여야 합니다: " + value;
            default -> "알 수 없는 이름입니다: " + key;
        };
    }

    private static @Nullable String operatorProblem(String value) {
        if (!value.matches(OPERATOR_FORMAT)) {
            return OPERATOR + "는 영문 소문자로 시작하고 소문자·숫자·-로 2~31자여야 합니다: " + value;
        }
        if (List.of(RESERVED.split(" "))
                .contains(value)) {
            return OPERATOR + "에 여러 사람이 함께 사용하는 이름이나 시스템 계정의 이름은 사용할 수 없습니다: " + value;
        }
        if (SYSTEM.contains(value)) {
            return OPERATOR + "에 서버에 이미 있는 사용자나 그룹의 이름은 사용할 수 없습니다: " + value;
        }
        return null;
    }

    private static @Nullable String sshKeyProblem(String value) {
        if (value.contains("PRIVATE KEY")) {
            return SSH_KEY + "에 개인 키를 입력했습니다. 이름이 .pub로 끝나는 공개 키 파일의 내용을 입력하세요";
        }
        Matcher matcher = SSH_KEY_LINE.matcher(value);
        if (matcher.matches() && isComplete(matcher.group(1), matcher.group(2))) {
            return null;
        }
        if (Login.of(value) == null
                && (value.startsWith("ssh-") || value.startsWith("ecdsa-") || value.startsWith("sk-ecdsa-"))) {
            return SSH_KEY
                    + "는 ed25519 키만 됩니다(보안 키: ssh-keygen -t ed25519-sk, OTP와 함께 사용하는 일반 키: ssh-keygen -t ed25519)";
        }
        return SSH_KEY + "는 공개 키 한 줄(" + Login.SECURITY_KEY.keyType() + " AAAA… 또는 " + Login.OTP.keyType()
                + " AAAA…)이어야 합니다. 줄이 잘리지 않았는지 확인하세요";
    }

    /** 공개 키의 내용이 온전한지: 종류, 32바이트 키, (보안 키면) 애플리케이션 이름이 차례로 있고 남는 것이 없다(서버의 {@code ssh-keygen -l}이 거부할 잘린 키를 가려낸다). */
    private static boolean isComplete(String keyType, String base64) {
        if (base64.length() % 4 != 0) {
            return false;
        }
        try {
            ByteBuffer data = ByteBuffer.wrap(Base64.getDecoder()
                    .decode(base64));
            byte[] type = field(data);
            byte[] key = field(data);
            boolean application = keyType.equals(Login.OTP.keyType()) || field(data) != null;
            return type != null && key != null && application
                    && new String(type, StandardCharsets.US_ASCII).equals(keyType)
                    && key.length == 32
                    && !data.hasRemaining();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte @Nullable [] field(ByteBuffer data) {
        if (data.remaining() < Integer.BYTES) {
            return null;
        }
        int length = data.getInt();
        if (length < 0 || length > data.remaining()) {
            return null;
        }
        byte[] value = new byte[length];
        data.get(value);
        return value;
    }

    /**
     * WireGuard 개인 키일 수 있는 값인가. {@code wg genkey}가 만든 개인 키는 정해진 비트(첫 바이트의 아래 3비트가 0, 마지막 바이트의 위 2비트가 01)를 늘 지킨다. 진짜 공개
     * 키도 16개에 하나쯤은 우연히 이 모양이라 거부하지 않고 확인을 받는다.
     *
     * @param value
     *            {@link #problem}을 지난 값
     */
    static boolean looksLikePrivateKey(String value) {
        byte[] key = Base64.getDecoder()
                .decode(value);
        return (key[0] & 0x07) == 0 && (key[31] & 0xC0) == 0x40;
    }

    /**
     * 원본의 값 줄을 채운다. SSH 공개 키의 설명(셋째 낱말부터)은 넣지 않는다: 서버도 쓰지 않고, 따옴표나 {@code $}가 있으면 스크립트가 깨진다.
     *
     * @param values
     *            모두 {@link #problem}을 지난 값
     */
    static String fill(String original, Map<String, String> values) {
        String text = original;
        for (String key : KEYS) {
            String value = ServersConf.get(values, key);
            String problem = problem(key, value);
            if (problem != null) {
                throw new IllegalStateException(problem);
            }
            if (key.equals(SSH_KEY)) {
                String[] words = value.split(" ", 3);
                value = words[0] + " " + words[1];
            }
            Matcher line = Pattern.compile("(?m)^" + key + "=\"[^\"\\n]*\"$")
                    .matcher(text);
            if (line.results()
                    .count() != 1) {
                throw DevToolException
                        .fail("오류: 서버 도구 번들의 시작 스크립트에서 " + key + " 줄을 찾지 못했습니다. kaslVersion과 서버 도구의 버전이 같은지 확인하세요");
            }
            text = line.replaceFirst(Matcher.quoteReplacement(key + "=\"" + value + "\""));
        }
        return text;
    }

    /** 이 PC에서 채워 둔 스크립트의 값. 파일이 없으면 빈 목록이고, 형식이 틀린 값은 뺀다(손으로 고친 파일). */
    static Map<String, String> read(Path root, String alias) {
        Path file = file(root, alias);
        Map<String, String> values = new LinkedHashMap<>();
        if (!Files.isRegularFile(file)) {
            return values;
        }
        Matcher matcher = LINE.matcher(ServersConf.read(file));
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = matcher.group(2);
            if (KEYS.contains(key) && problem(key, value) == null) {
                values.putIfAbsent(key, value);
            }
        }
        return values;
    }

    /** 이 PC의 다른 서버가 쓰는 번호(번호 → 별칭). 서버 파일과, 서버 파일을 아직 만들지 않은 시작 스크립트를 함께 본다. */
    static Map<Integer, String> otherNumbers(Path root, Map<String, String> site, String alias) {
        Map<Integer, String> numbers = new LinkedHashMap<>();
        ServersConf.checkAll(root, site)
                .forEach((other, checked) -> {
                    Integer number = ServersConf.wgNumber(ServersConf.get(checked.values(), "WG_ADDRESS"));
                    if (number != null && !other.equals(alias)) {
                        numbers.put(number, other);
                    }
                });
        for (String other : prepared(root)) {
            String number = read(root, other).get(NUMBER);
            if (number != null && !other.equals(alias)) {
                numbers.putIfAbsent(Integer.valueOf(number), other);
            }
        }
        return numbers;
    }

    private static List<String> prepared(Path root) {
        Path dir = ServersConf.dir(root);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(file -> file.getFileName()
                    .toString())
                    .filter(name -> name.endsWith(SUFFIX))
                    .map(name -> name.substring(0, name.length() - SUFFIX.length()))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 이 PC에 등록된 다른 서버의 번호를 알리는 글. */
    static String describe(Map<Integer, String> others) {
        return others.isEmpty()
                ? "이 PC에 등록된 다른 서버가 없습니다."
                : "이 PC에 등록된 다른 서버의 번호: " + String.join(", ", others.entrySet()
                        .stream()
                        .map(entry -> entry.getKey() + "(" + entry.getValue() + ")")
                        .toList());
    }

    private static String meaning(String key) {
        return switch (key) {
            case OPERATOR -> "이 서버에서 사용할 자기 계정 이름";
            case SSH_KEY -> "자기 SSH 공개 키";
            case WG_KEY -> "자기 PC의 WireGuard 공개 키";
            case NUMBER -> "서버 번호 0~255";
            default -> "WireGuard 포트";
        };
    }
}
