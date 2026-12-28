package dev.isaacwell.kasl.repotools.checkdeploy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * ⑨ root 작업과 사이트 폴더. root로 도는 호스트 스크립트는 사이트 폴더(서비스 사용자 소유)의 경로를 root 권한으로 읽거나 쓰지 않는다. 그 경로에 닿는 줄은 권한을 내리는
 * 함수({@code kasl_site_run}·{@code kasl_site_write}·{@code kasl_site_read})를 거쳐야 한다.
 *
 * <p>
 * {@code kasl-kr-ip-fetch}는 systemd-run의 {@code User=}로 서비스 사용자가 실행하므로 뺀다. 범위: {@code infra/server/host}의 작업,
 * {@code infra/server/server}의 server-check·server-setup, {@code infra/server/tools}의 도구(서비스 사용자로 도는지), common.sh의 결과
 * 파일 함수.
 */
final class RootJobRules {

    private static final int FLAGS = Pattern.UNICODE_CHARACTER_CLASS;
    /** 사이트 폴더와 서비스 사용자의 홈(설정 폴더 {@code ~/.config/kasl}, 유닛 폴더). 둘 다 서비스 사용자의 것이다. */
    private static final Pattern SITE_PATH = Pattern.compile(
            "\\$\\{?(site_dir|out_dir|summary|target|list|file|tmp|conf_dir|service_home)\\b|\\$\\(kasl_site_dir|\\$\\(_kasl_status_file|\\$\\(kasl_conf_dir|/srv/",
            FLAGS);
    private static final Pattern COMMAND = Pattern.compile(
            "(^|[;&|(]|\\bthen\\b|\\bdo\\b|\\belse\\b|!)\\s*(install|cp|mv|cat|chmod|chown|rm|ln|tee|sed|jq|cmp|find|touch|truncate|dd|tr|head|tail|grep|kasl_read_conf)\\b|\\bkasl_read_(role|db)_settings\\b",
            FLAGS);
    private static final Pattern REDIRECT = Pattern.compile(
            "[<>]\\s*\"?\\$\\{?(site_dir|out_dir|summary|target|list|file|tmp)\\b|[<>]\\s*\"?\\$\\(kasl_site_dir|[<>]\\s*\"?/srv/",
            FLAGS);
    private static final Pattern HELPER = Pattern.compile("\\bkasl_site_(run|write|read)\\b|\\bas_service\\b", FLAGS);
    private static final Pattern SWITCHES = Pattern.compile("^(kasl_as_service_user \"\\$@\"|kasl_refuse_root)$",
            FLAGS | Pattern.MULTILINE | Pattern.UNIX_LINES);

    /** 사이트 폴더의 맨 위({@code /srv/<사이트>})는 root가 만든다. {@code /srv}는 root의 것이라 서비스 사용자가 그 경로를 바꿔치울 수 없다. */
    private static final Set<Map.Entry<String, String>> ALLOWED = Set.of(Map.entry("server-setup",
            "install -d -m 0750 -o \"$service_user\" -g \"$service_user\" \"/srv/$site\""));

    /** 검사 결과: 찍을 줄들과 문제 수. */
    record Result(List<String> lines, int bad) {
    }

    private RootJobRules() {
    }

    private record Line(int number, String text) {
    }

    static Result check(Path root) {
        List<String> out = new ArrayList<>();
        int bad = 0;
        List<Path> scripts = new ArrayList<>();
        for (Path path : sortedFiles(root.resolve("infra/server/host"))) {
            String name = name(path);
            if (name.startsWith("kasl-") && !name.equals("kasl-kr-ip-fetch")) {
                scripts.add(path);
            }
        }
        // root로 실행하는 서버 스크립트(server-check, server-setup)도 같은 규칙이다
        for (Path path : sortedFiles(root.resolve("infra/server/server"))) {
            if (Files.isRegularFile(path) && name(path).startsWith("server-")) {
                scripts.add(path);
            }
        }
        // 서버 도구(infra/server/tools)는 서비스 사용자로 돈다: 스스로 서비스 사용자로 바꿔 다시 실행하거나(kasl_as_service_user)
        // root를 거부해야(kasl_refuse_root) 한다. 둘 다 아닌 도구(root 유닛도 부르는 kasl-status)는 줄마다 본다
        List<Path> tools = sortedFiles(root.resolve("infra/server/tools")).stream()
                .filter(Files::isRegularFile)
                .toList();
        List<Path> lineChecked = tools.stream()
                .filter(path -> !SWITCHES.matcher(read(path))
                        .find())
                .toList();
        List<String> lineCheckedNames = lineChecked.stream()
                .map(RootJobRules::name)
                .toList();
        if (!lineCheckedNames.equals(List.of("kasl-status"))) {
            out.add("서비스 사용자로 바꾸지도 root를 거부하지도 않는 도구: " + Texts.quotedList(lineCheckedNames));
            bad++;
        }
        scripts.addAll(lineChecked);
        for (Path path : scripts) {
            List<Line> lines = new ArrayList<>();
            int number = 0;
            for (String line : Texts.splitLines(read(path))) {
                number++;
                if (!ALLOWED.contains(Map.entry(name(path), line.strip()))) {
                    lines.add(new Line(number, line));
                }
            }
            bad += check(root, path, lines, out);
        }
        // common.sh의 작업 결과 파일 함수(root 작업도 부른다)도 같은 규칙이다. 권한을 내리는 함수 자신은 그 앞에 있다
        Path common = root.resolve("infra/server/lib/common.sh");
        List<String> commonLines = Texts.splitLines(read(common));
        int start = -1;
        for (int i = 0; i < commonLines.size(); i++) {
            if (commonLines.get(i)
                    .startsWith("# --- 작업 결과 파일")) {
                start = i + 1;
                break;
            }
        }
        if (start < 0) {
            throw new IllegalStateException("common.sh에 '# --- 작업 결과 파일' 줄이 없습니다");
        }
        List<Line> after = new ArrayList<>();
        for (int i = start; i < commonLines.size(); i++) {
            after.add(new Line(i + 1, commonLines.get(i)));
        }
        bad += check(root, common, after, out);
        out.add("root 스크립트 " + scripts.size() + "개(호스트 작업, 서버 스크립트, kasl-status), 서버 도구 " + tools.size()
                + "개, common.sh의 결과 파일 함수: 문제 " + bad + "개");
        return new Result(out, bad);
    }

    private static int check(Path root, Path path, List<Line> lines, List<String> out) {
        int bad = 0;
        for (Line line : lines) {
            String code = codeOf(line.text());
            if (code.isEmpty() || code.startsWith("#") || !SITE_PATH.matcher(code)
                    .find()
                    || HELPER.matcher(code)
                            .find()) {
                continue;
            }
            if (REDIRECT.matcher(code)
                    .find()
                    || COMMAND.matcher(code)
                            .find()) {
                // 저장소 안의 위치라 OS와 상관없이 /로 적는다
                out.add(root.relativize(path)
                        .toString()
                        .replace('\\', '/') + ":" + line.number() + ": " + code);
                bad++;
            }
        }
        return bad;
    }

    /** 줄 끝 주석({@code " #"} 뒤)과 앞뒤 빈칸을 뗀 코드. */
    static String codeOf(String line) {
        int comment = line.indexOf(" #");
        return (comment < 0 ? line : line.substring(0, comment)).strip();
    }

    private static List<Path> sortedFiles(Path directory) {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String name(Path path) {
        Path name = path.getFileName();
        return name == null ? "" : name.toString();
    }
}
