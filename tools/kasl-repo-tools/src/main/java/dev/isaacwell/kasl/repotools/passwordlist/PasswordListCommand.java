package dev.isaacwell.kasl.repotools.passwordlist;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code update password-list}: 회원 비밀번호 검사(kasl-member {@code PasswordPolicy})에 넣을 흔한·유출 비밀번호 목록을 만든다.
 *
 * <pre>
 *   ./kasl-repo update password-list [--from &lt;폴더&gt;] [--date &lt;YYYY-MM-DD&gt;]
 * </pre>
 *
 * <p>
 * 원본은 라이선스가 자유로운 공개 목록이고 커밋과 SHA-256으로 고정한다({@link #SOURCES}). 원본이 바뀌었으면 멈춘다(사람이 확인하고 고정값을 고친다). 받은 파일(약 100MB)은
 * {@code build/} 아래의 새 임시 폴더에 두고 끝나면 지운다. {@code --from}을 주면 받지 않고 그 폴더의 같은 이름 파일을 쓴다.
 *
 * <p>
 * 고르는 규칙(비밀번호 작성 규칙과 맞춘다): 출력 가능한 ASCII만, 15~128자(최소 길이 미만은 길이 규칙이 먼저 막는다), 소문자로 바꿔 비교한다(대소문자만 다른 비밀번호도 막는다). 앞뒤 공백은
 * 자르지 않는다(비밀번호도 자르지 않는다). 대소문자를 바꿔도 두 종류 조합이 될 수 없는 것(숫자만, 특수문자만)은 조합 규칙이 먼저 막으므로 뺀다.
 *
 * <p>
 * 결과는 비밀번호가 아니라 해시다: 소문자로 바꾼 비밀번호의 UTF-8 SHA-256 앞 8바이트(big-endian long)를 정렬해 둔다. 파일 형식은 {@code "KASLPW01"}, 머리말
 * 길이(int)와 머리말(UTF-8: 출처·라이선스·만든 날짜), 개수(int), 정렬한 long들이다. 출처와 라이선스 원문은 고지 파일 {@value #NOTICE}에도 쓴다(오픈소스 고지가 모은다). 고지
 * 파일의 글은 머리말과 따로 만든다({@link #notice}): 머리말을 바꾸면 목록 파일이 바뀐다.
 */
public final class PasswordListCommand implements Command {

    static final String USAGE = "./kasl-repo update password-list [--from <폴더>] [--date <YYYY-MM-DD>]";

    /** 목록 파일(kasl-member의 리소스). */
    static final String LIST = "backend/kasl-member/src/main/resources/kasl/member/breached-passwords.bin";

    /** 출처·라이선스 고지 파일(kasl-member jar의 {@code META-INF/kasl/third-party/}). */
    static final String NOTICE = "backend/kasl-member/src/main/resources/META-INF/kasl/third-party/breached-passwords.txt";

    static final byte[] MAGIC = "KASLPW01".getBytes(StandardCharsets.US_ASCII);

    /** 고지에서 라이선스 원문 하나가 시작되는 줄의 앞부분. 뒤에 원문의 주소가 온다. */
    static final String LICENSE_MARKER = "라이선스 원문: ";

    static final int MIN_LENGTH = 15;

    static final int MAX_LENGTH = 128;

    private static final String SECLISTS = "https://raw.githubusercontent.com/danielmiessler/SecLists/"
            + "c4a05c45d5d2120bad53a2e9decdb860b0b516d3/";

    private static final String PWDB = "https://raw.githubusercontent.com/ignis-sec/Pwdb-Public/"
            + "9b53917431ed5cd57cd6cbec8c3a19cf9a5cd8dd/";

    /** 비밀번호 목록 원본. */
    static final List<Source> SOURCES = List.of(
            new Source("xato-net-10-million-passwords-1000000.txt",
                    SECLISTS + "Passwords/Common-Credentials/xato-net-10-million-passwords-1000000.txt",
                    "424a3e03a17df0a2bc2b3ca749d81b04e79d59cb7aeec8876a5a3f308d0caf51"),
            new Source("Pwdb_top-10000000.txt", SECLISTS + "Passwords/Common-Credentials/Pwdb_top-10000000.txt",
                    "18dc49ca32b62455a61e3398f4ab9f93eb700ff142fa0d4b9fd11a727f3b80e4"));

    /** 고지에 원문을 넣는 라이선스 파일. */
    static final List<Source> LICENSES = List.of(
            new Source("SecLists-LICENSE", SECLISTS + "LICENSE",
                    "3dbdc93d5f8829de0941744841730a09c106d0732e5ae0e98ca1d77be7ded66c"),
            new Source("Pwdb-Public-LICENSE", PWDB + "LICENSE",
                    "4088d581cba171b1aa6f880ad3fb5327e2d6de415621cf8b80685ac506c0cae1"));

    @Override
    public String name() {
        return "update password-list";
    }

    @Override
    public String summary() {
        return "회원 비밀번호 검사의 흔한·유출 비밀번호 목록을 공개 목록에서 다시 만듭니다";
    }

    @Override
    public String usage() {
        return "사용법: " + USAGE;
    }

    @Override
    public Section section() {
        return Section.REPO;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        @Nullable
        Path from = null;
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Seoul"));
        for (int index = 0; index < args.size(); index++) {
            String arg = args.get(index);
            if (index + 1 >= args.size()) {
                throw DevToolException.usage(USAGE);
            }
            if ("--from".equals(arg)) {
                from = context.cwd()
                        .resolve(args.get(++index));
            } else if ("--date".equals(arg)) {
                date = LocalDate.parse(args.get(++index));
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        boolean downloaded = from == null;
        Path folder = from == null
                ? Files.createTempDirectory(Files.createDirectories(context.root()
                        .resolve("build")), "password-list-")
                : from;
        if (downloaded) {
            download(context, folder);
        }
        try {
            for (Source source : SOURCES) {
                verify(folder.resolve(source.fileName()), source);
            }
            for (Source license : LICENSES) {
                verify(folder.resolve(license.fileName()), license);
            }
            long started = System.nanoTime();
            long[] hashes = build(SOURCES.stream()
                    .map(source -> folder.resolve(source.fileName()))
                    .toList());
            String header = header(date, hashes.length);
            Path list = context.root()
                    .resolve(LIST);
            Files.createDirectories(list.getParent());
            Files.write(list, encode(header, hashes));
            Path notice = context.root()
                    .resolve(NOTICE);
            Files.createDirectories(notice.getParent());
            Files.writeString(notice, notice(date, hashes.length, licenseTexts(folder)), StandardCharsets.UTF_8);
            context.out()
                    .printf("%d개, %d바이트, %dms: %s%n", hashes.length, Files.size(list),
                            Duration.ofNanos(System.nanoTime() - started)
                                    .toMillis(),
                            LIST);
            context.out()
                    .println("고지: " + NOTICE);
        } finally {
            if (downloaded) {
                FileOps.deleteRecursively(folder);
            }
        }
        return Exit.OK;
    }

    private static void download(Context context, Path folder) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        List<Source> all = new ArrayList<>(SOURCES);
        all.addAll(LICENSES);
        for (Source source : all) {
            context.out()
                    .println("받는 중: " + source.url());
            HttpRequest request = HttpRequest.newBuilder(URI.create(source.url()))
                    .timeout(Duration.ofMinutes(10))
                    .GET()
                    .build();
            HttpResponse<Path> response = client.send(request,
                    HttpResponse.BodyHandlers.ofFile(folder.resolve(source.fileName())));
            if (response.statusCode() != 200) {
                throw DevToolException.fail("원본 목록을 받지 못했습니다(" + response.statusCode() + "): " + source.url());
            }
        }
    }

    private static void verify(Path file, Source source) {
        if (!Files.isRegularFile(file)) {
            throw DevToolException.fail("원본 파일이 없습니다: " + file);
        }
        String actual = FileOps.sha256(file);
        if (!actual.equals(source.sha256())) {
            throw DevToolException.fail("원본의 SHA-256이 고정값과 다릅니다(원본을 확인한 뒤 고정값을 직접 고치세요): " + source.fileName()
                    + " " + actual);
        }
    }

    /**
     * 목록 파일들에서 고른 비밀번호의 해시를 정렬해 돌려준다(겹친 것은 하나만).
     *
     * @param lists
     *            한 줄에 비밀번호 하나인 텍스트 파일들
     */
    static long[] build(List<Path> lists) throws IOException {
        Set<String> words = new HashSet<>();
        for (Path list : lists) {
            // 바이트를 그대로 글자 하나로 읽는다(ASCII가 아닌 줄은 keep이 뺀다)
            try (BufferedReader reader = Files.newBufferedReader(list, StandardCharsets.ISO_8859_1)) {
                String line = reader.readLine();
                while (line != null) {
                    if (keep(line)) {
                        words.add(line.toLowerCase(Locale.ROOT));
                    }
                    line = reader.readLine();
                }
            }
        }
        long[] hashes = words.stream()
                .mapToLong(PasswordListCommand::hash)
                .sorted()
                .distinct()
                .toArray();
        return hashes;
    }

    /** 목록에 넣을 줄인가. 줄 끝의 CR은 readLine이 뗀 뒤다. */
    static boolean keep(String line) {
        if (line.length() < MIN_LENGTH || line.length() > MAX_LENGTH) {
            return false;
        }
        boolean letter = false;
        boolean digit = false;
        boolean special = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (character < 0x20 || character > 0x7E) {
                return false;
            }
            if ((character >= 'A' && character <= 'Z') || (character >= 'a' && character <= 'z')) {
                letter = true;
            } else if (character >= '0' && character <= '9') {
                digit = true;
            } else {
                special = true;
            }
        }
        return letter || (digit && special);
    }

    /**
     * 소문자로 바꾼 비밀번호의 해시: UTF-8 SHA-256의 앞 8바이트(big-endian). kasl-member {@code PasswordPolicy}와 같아야 한다.
     */
    static long hash(String lowered) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(lowered.getBytes(StandardCharsets.UTF_8));
            long value = 0;
            for (int index = 0; index < Long.BYTES; index++) {
                value = (value << 8) | (digest[index] & 0xFF);
            }
            return value;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String header(LocalDate date, int count) {
        StringBuilder text = new StringBuilder();
        text.append("KASL 흔한·유출 비밀번호 목록. 만든 날짜: ")
                .append(date)
                .append(", 개수: ")
                .append(count)
                .append('\n');
        text.append("만든 명령: ./kasl-repo update password-list (tools/kasl-repo-tools, PasswordListCommand)\n");
        text.append("규칙: 출력 가능한 ASCII 15~128자, 소문자로 바꿔 SHA-256 앞 8바이트. 숫자만·특수문자만인 것은 뺐다\n");
        text.append("출처:\n");
        for (Source source : SOURCES) {
            text.append("- ")
                    .append(source.url())
                    .append(" (SHA-256 ")
                    .append(source.sha256())
                    .append(")\n");
        }
        text.append("라이선스: SecLists는 MIT(Copyright (c) 2018 Daniel Miessler). ")
                .append("xato-net 목록의 원 자료는 Mark Burnett가 퍼블릭 도메인으로 공개했다")
                .append("(https://web.archive.org/web/20150211131735/https://xato.net/passwords/ten-million-passwords/). ")
                .append("Pwdb 목록의 원 자료는 Pwdb-Public, MIT(Copyright (c) 2020 Ata Hakçıl, ")
                .append("https://github.com/ignis-sec/Pwdb-Public)\n");
        return text.toString();
    }

    static byte[] encode(String header, long[] hashes) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(16 + header.length() * 3 + hashes.length * Long.BYTES);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);
            out.write(MAGIC);
            out.writeInt(headerBytes.length);
            out.write(headerBytes);
            out.writeInt(hashes.length);
            for (long hash : hashes) {
                out.writeLong(hash);
            }
        }
        return bytes.toByteArray();
    }

    /** 받은 폴더의 라이선스 원문({@link #LICENSES} 순서). */
    private static List<String> licenseTexts(Path folder) throws IOException {
        List<String> texts = new ArrayList<>();
        for (Source license : LICENSES) {
            try (InputStream input = Files.newInputStream(folder.resolve(license.fileName()))) {
                texts.add(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return texts;
    }

    /**
     * 오픈소스 고지에 들어가는 출처·라이선스 고지. {@code .bin}의 머리말({@link #header})과 따로 둔다: 머리말은 목록 파일의 일부라 바꾸면 목록 파일이 바뀐다. 사이트 관리자가 읽는
     * 글이라 만든 명령, 파일 경로를 적지 않는다. 사이트 Gradle 플러그인의 고지 생성기({@code Notices.kt})가 읽는 형식이다: 첫 줄이 이름, 그 뒤가 설명,
     * {@value #LICENSE_MARKER}로 시작하는 줄 뒤가 원문이다.
     *
     * @param date
     *            만든 날짜
     * @param count
     *            해시 개수
     * @param licenseTexts
     *            라이선스 원문({@link #LICENSES} 순서)
     */
    static String notice(LocalDate date, int count, List<String> licenseTexts) {
        StringBuilder text = new StringBuilder();
        text.append("흔한·유출 비밀번호 목록(회원 비밀번호 검사용)\n");
        text.append("만든 날짜: ")
                .append(date)
                .append(", 개수: ")
                .append(String.format(Locale.ROOT, "%,d", count))
                .append("개\n");
        text.append("15~128자 비밀번호만 골라 해시로 바꿔 저장했습니다. 비밀번호 글자는 담지 않습니다.\n");
        text.append("출처(커밋을 고정한 주소와 SHA-256):\n");
        for (Source source : SOURCES) {
            text.append("- ")
                    .append(source.url())
                    .append(" (SHA-256 ")
                    .append(source.sha256())
                    .append(")\n");
        }
        text.append("라이선스: SecLists는 MIT(Copyright (c) 2018 Daniel Miessler)입니다. ")
                .append("xato-net 목록의 원 자료는 Mark Burnett가 퍼블릭 도메인으로 공개했습니다")
                .append("(https://web.archive.org/web/20150211131735/https://xato.net/passwords/ten-million-passwords/). ")
                .append("Pwdb 목록의 원 자료는 Pwdb-Public이고 MIT(Copyright (c) 2020 Ata Hakçıl, ")
                .append("https://github.com/ignis-sec/Pwdb-Public)입니다.\n");
        for (int index = 0; index < LICENSES.size(); index++) {
            text.append('\n')
                    .append(LICENSE_MARKER)
                    .append(LICENSES.get(index)
                            .url())
                    .append("\n\n")
                    .append(licenseTexts.get(index)
                            .strip())
                    .append('\n');
        }
        return text.toString();
    }

    /**
     * 받을 파일 하나.
     *
     * @param fileName
     *            폴더 안의 이름({@code --from}의 폴더에도 이 이름으로 둔다)
     * @param url
     *            커밋을 고정한 주소
     * @param sha256
     *            내용의 SHA-256
     */
    record Source(String fileName, String url, String sha256) {
    }
}
