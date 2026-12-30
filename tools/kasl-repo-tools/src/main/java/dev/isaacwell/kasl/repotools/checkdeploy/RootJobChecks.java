package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * ⑨ root 작업과 사이트 폴더의 검사.
 *
 * <ul>
 * <li>⑨ 금지 패턴({@link RootJobRules}), root 유닛의 하드닝, 권한 내리기 경로, 재부팅 작업, 악성프로그램 검사의 결과 읽기
 * <li>⑨-2 server-check가 화면에 찍는 값, 설정 파일의 틀린 줄을 알리는 글
 * <li>⑨-3 접속기록의 pgaudit 줄 고르기
 * </ul>
 */
final class RootJobChecks {

    /**
     * server-check의 {@code printable}에 넣어 볼 값과 기대(bash {@code printf %b}로 푸는 글자): C0(ESC, 줄바꿈), DEL, UTF-8로 적힌 C1
     * (U+0080~009F. U+009B는 CSI다), 사이에 C0를 끼워 넣은 C1, 지우면 붙어서 다시 생기는 C1. 한글 같은 보통 글자는 그대로 남아야 한다.
     */
    static final List<String> PRINTABLE_CASES = List.of("ok\\x1b[31m빨강|ok[31m빨강", "줄\\n바꿈\\x7f끝|줄바꿈끝",
            "a\\xc2\\x9b31mb|a31mb", "a\\xc2\\x80b\\xc2\\x85c\\xc2\\x9fd|abcd", "a\\xc2\\x1b\\x9b2Jb|a2Jb",
            "a\\xc2\\xc2\\x9b\\x9b2Jb|a2Jb", "한글 \\xc2\\xa0\\xc3\\xa9 보통 글자|한글 \\xc2\\xa0\\xc3\\xa9 보통 글자");

    /**
     * 접속기록 내보내기가 고를 DB 저널 항목과 기대(고르면 {@code true}). 접두어부터 고정해 비교해야 진짜 pgaudit 줄만 고른다. 오류 줄이나 다른 역할·다른 DB의 줄에 실린
     * {@code AUDIT:}(방문자 입력일 수 있다)는 고르지 않아야 한다.
     */
    static final Map<String, Boolean> PGAUDIT_CASES = pgauditCases();

    private static Map<String, Boolean> pgauditCases() {
        String at = "2026-12-03 01:02:03.456 UTC [42] ";
        Map<String, Boolean> cases = new LinkedHashMap<>();
        cases.put(at + "ops@" + SITE + " LOG:  AUDIT: SESSION,2,1,WRITE,UPDATE,,,update x,<not logged>", true);
        cases.put(at + "ops_kim_a@" + SITE + " LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,\"select name", true);
        // 여러 줄로 쓴 문장의 나머지 줄. PostgreSQL이 탭을 앞에 붙인다
        cases.put("\tfrom kasl.member\",<not logged>", true);
        cases.put(at + SITE + "_ops@" + SITE + " LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,select 1,<not logged>", false);
        cases.put("\tfrom kasl.other", false);
        cases.put(at + "opsx@" + SITE + " LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>", false);
        cases.put(at + "ops_app@" + SITE + "2 LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>", false);
        cases.put(at + SITE + "_app@" + SITE + " CONTEXT:  JSON data, line 1: AUDIT: SESSION,1,1,READ,SELECT,,,x",
                false);
        cases.put(at + SITE + "_app@" + SITE + " DETAIL:  Key (t)=(AUDIT: SESSION,1,1,READ) already exists.", false);
        cases.put(at + SITE + "_app@" + SITE + " LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>", false);
        cases.put(at + SITE + "_app@" + SITE + " ERROR:  x\n" + at + "ops@" + SITE + " LOG:  AUDIT: SESSION,1,1",
                false);
        cases.put(at + "ops@other LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>", false);
        cases.put("AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>", false);
        return cases;
    }

    /** 역할 이름의 접두어가 {@code ops_}인 사이트: 앱의 역할({@code ops_app})은 이름이 비슷해도 운영자의 역할이 아니다. */
    private static Map<String, Boolean> prefixedPgauditCases() {
        String at = "2026-12-03 01:02:03.456 UTC [42] ";
        String line = "@" + SITE + " LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>";
        Map<String, Boolean> cases = new LinkedHashMap<>();
        cases.put(at + "ops_ops" + line, true);
        cases.put(at + "ops_ops_kim" + line, true);
        cases.put(at + "ops_app" + line, false);
        cases.put(at + "ops_backup" + line, false);
        cases.put(at + "ops" + line, false);
        return cases;
    }

    private static final String FAKE_ID = """
            #!/bin/sh
            [ "$*" = "-u" ] && { echo 0; exit 0; }
            exec /usr/bin/id "$@"
            """;

    private final Checker c;
    private final Path root;
    private final BoxPath work;

    RootJobChecks(Checker checker) {
        this.c = checker;
        this.root = checker.root();
        this.work = checker.work();
    }

    void run() {
        c.step("⑨ root 작업과 사이트 폴더");
        RootJobRules.Result rules = RootJobRules.check(root);
        rules.lines()
                .forEach(c::say);
        if (rules.bad() > 0) {
            c.fail("root 스크립트가 사이트 폴더의 경로를 직접 읽거나 씁니다");
        }
        c.step("⑨-2 server-check가 화면에 찍는 값 (제어 문자를 지우는지)");
        if (c.linux()) {
            printable();
            confLineNotice();
        }
        hardening();
        if (c.linux()) {
            privilegeDrop();
            lockedStatus();
            scanResults();
        }
        c.step("⑨-3 접속기록의 pgaudit 줄 고르기 (접두어부터 고정)");
        if (c.linux()) {
            pgauditSelect("ops", PGAUDIT_CASES);
            pgauditSelect("ops_ops", prefixedPgauditCases());
            pgauditPieces();
        }
        if (!Checker.hasLine(root.resolve("infra/server/host/systemd/kasl-reboot-if-needed@.service"),
                "StateDirectory=kasl-reboot")) {
            c.fail("kasl-reboot-if-needed@.service: 미룬 날 수를 둘 StateDirectory가 없습니다");
        }
    }

    /** 스크립트에서 함수 하나의 정의만 꺼낸다. server-check의 다른 줄은 실행하지 않는다. */
    static String functionSource(List<String> lines, String name) {
        StringBuilder source = new StringBuilder();
        boolean inside = false;
        for (String line : lines) {
            if (!inside && line.equals(name + "() {")) {
                inside = true;
            }
            if (inside) {
                source.append(line)
                        .append('\n');
                if (line.equals("}")) {
                    inside = false;
                }
            }
        }
        return source.toString();
    }

    /** {@link #PRINTABLE_CASES}가 쓰는 표기({@code \xHH}, {@code \n})를 바이트로 푼다. */
    static byte[] unescape(String text) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i);
            if (ch == '\\' && i + 1 < text.length() && text.charAt(i + 1) == 'x' && i + 3 < text.length()) {
                bytes.write(Integer.parseInt(text.substring(i + 2, i + 4), 16));
                i += 4;
            } else if (ch == '\\' && i + 1 < text.length() && text.charAt(i + 1) == 'n') {
                bytes.write('\n');
                i += 2;
            } else {
                int end = i + Character.charCount(text.codePointAt(i));
                bytes.writeBytes(text.substring(i, end)
                        .getBytes(StandardCharsets.UTF_8));
                i = end;
            }
        }
        return bytes.toByteArray();
    }

    /** 값을 표준 입력으로 주고 {@code printable} 함수를 돌린 출력 바이트. */
    private byte[] printableOf(String source, byte[] input) {
        BoxPath in = work.resolve("printable.in");
        BoxPath out = work.resolve("printable.out");
        c.writeBytes(in, input);
        c.linuxProc("bash", "-c", source + "\nprintable")
                .via(c.io(BoxIo.NONE.stdinFrom(in).stdoutTo(out)))
                .run();
        byte[] bytes = c.readBytes(out);
        c.delete(in);
        c.delete(out);
        return bytes;
    }

    private void printable() {
        String source = functionSource(Checker.lines(root.resolve("infra/server/server/server-check")), "printable");
        if (source.isEmpty()) {
            c.fail("server-check에서 printable 함수를 찾지 못했습니다");
            return;
        }
        int bad = 0;
        for (String entry : PRINTABLE_CASES) {
            byte[] input = unescape(entry.substring(0, entry.lastIndexOf('|')));
            byte[] expected = unescape(entry.substring(entry.lastIndexOf('|') + 1));
            byte[] actual = stripTrailingNewlines(printableOf(source, input));
            if (!Arrays.equals(actual, expected)) {
                c.fail("printable: " + Texts.shellQuote(input) + " → " + Texts.shellQuote(actual) + " (기대 "
                        + Texts.shellQuote(expected) + ")");
                bad++;
            }
        }
        byte[] longValue = "x".repeat(400)
                .getBytes(StandardCharsets.UTF_8);
        if (printableOf(source, longValue).length != 300) {
            c.fail("printable: 300바이트에서 자르지 않았습니다");
        }
        c.say("printable: 제어 문자 사례 " + PRINTABLE_CASES.size() + "가지 중 어긋남 " + bad + "개, 길이 제한 300바이트");
    }

    /**
     * 설정 파일의 틀린 줄을 알릴 때 줄 번호만 내는지. {@code kasl_read_conf}가 멈출 때의 알림에 그 줄의 글자와 제어 문자(ESC, C1의 U+009B)가 하나도 없어야 한다: 비밀번호
     * 없이 부르는 도구가 받은 경로의 파일 내용을 보여 주는 통로가 되지 않게 한다.
     */
    private void confLineNotice() {
        BoxPath conf = work.resolve("bad-site.conf");
        c.writeBytes(conf, unescape("# 주석\\n\\nSITE=demo\\n\\x1b[2J\\xc2\\x9b31m가짜 [확인] 줄\\n"));
        ProcResult result = c
                .proc("bash", "-c", "source \"$1\"\ndeclare -A values=()\nkasl_read_conf values \"$2\"", "_",
                        c.src("infra/server/lib/common.sh").toString(),
                        conf.toString())
                .mergeStderr()
                .capture()
                .run();
        String notice = result.out();
        if (result.ok() || notice.indexOf('\u001b') >= 0 || notice.indexOf('\u009b') >= 0 || notice.contains("가짜")
                || notice.contains("[확인]")
                || !notice.contains("4번째 줄")) {
            c.say(notice);
            c.fail("kasl_read_conf: 틀린 줄의 알림에 줄 번호가 없거나 줄의 내용이 있거나, 멈추지 않았습니다");
        } else {
            c.say("kasl_read_conf: 틀린 줄을 알릴 때 줄 번호만 내고 내용은 내지 않습니다");
        }
        c.delete(conf);
    }

    private static byte[] stripTrailingNewlines(byte[] bytes) {
        int end = bytes.length;
        while (end > 0 && bytes[end - 1] == '\n') {
            end--;
        }
        return Arrays.copyOf(bytes, end);
    }

    /**
     * root 유닛의 하드닝: 모두 새 권한 금지, 읽기 전용 파일 시스템, capability 제한을 갖는다. 사이트 폴더에 root 권한으로 쓰게 하는 CAP_DAC_OVERRIDE·CAP_FOWNER는
     * freshclam을 돌리는 두 유닛에만 남긴다.
     */
    private void hardening() {
        Path systemd = root.resolve("infra/server/host/systemd");
        Pattern writable = Pattern
                .compile(
                        "^(/srv/%i/(status|export/host|logs/access)|/var/lib/clamav|/var/log/clamav|/var/lib/kasl-operators)$");
        for (Path unit : Checker.list(systemd)) {
            String name = unit.getFileName()
                    .toString();
            if (!name.startsWith("kasl-") || !name.endsWith(".service")) {
                continue;
            }
            // 전체 검사의 유닛은 서버의 /tmp를 보아야 해서 PrivateTmp를 쓰지 않는다(ScanUnitRules가 따로 본다)
            List<String> required = ScanUnitRules.SCAN_UNITS.contains(name)
                    ? List.of("NoNewPrivileges=yes", "ProtectSystem=strict")
                    : List.of("NoNewPrivileges=yes", "ProtectSystem=strict", "PrivateTmp=yes");
            for (String line : required) {
                if (!Checker.hasLine(unit, line)) {
                    c.fail(name + ": " + line + " 가 없습니다");
                }
            }
            if (!Checker.grep(unit, "^CapabilityBoundingSet=")) {
                c.fail(name + ": CapabilityBoundingSet이 없습니다");
            }
            if (!name.equals("kasl-signature-update@.service") && !name.equals("kasl-clamd-recover@.service")
                    && Checker.grep(unit, "^CapabilityBoundingSet=.*CAP_(DAC_OVERRIDE|FOWNER|CHOWN)")) {
                c.fail(name + ": 사이트 폴더에 root로 쓰는 권한이 남아 있습니다");
            }
            // root 유닛이 쓸 수 있는 곳은 사이트 폴더의 status/, export/host, logs/access(지우기만)와 ClamAV 폴더, 운영자 기록 폴더뿐이다.
            // 앞에 붙은 -(없어도 되는 경로)는 떼고 본다
            boolean unexpected = Checker.matching(unit, "^ReadWritePaths=")
                    .stream()
                    .flatMap(line -> Arrays.stream(line.replace('=', ' ')
                            .split(" ")))
                    .map(token -> token.startsWith("-") ? token.substring(1) : token)
                    .filter(token -> token.startsWith("/"))
                    .anyMatch(token -> !writable.matcher(token)
                            .matches());
            if (unexpected) {
                c.fail(name + ": ReadWritePaths에 예상하지 않은 경로가 있습니다");
            }
        }
        long count;
        try (Stream<Path> walk = Files.walk(systemd)) {
            count = walk.filter(path -> {
                String name = path.getFileName()
                        .toString();
                return name.startsWith("kasl-") && name.endsWith(".service");
            })
                    .count();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        c.say("root 유닛 " + count + "개: 하드닝 확인");
        List<String> scan = ScanUnitRules.problems(root);
        scan.forEach(c::fail);
        if (scan.isEmpty()) {
            c.say("악성프로그램 검사: clamd는 권한이 없고, 검사 작업이 연 파일을 넘깁니다");
        }
    }

    /** 리눅스 검사 컨테이너에서 본 사용자({@code id}). 서버 스크립트가 보는 사용자와 같다. */
    private String id(String option) {
        return c.linuxProc("/usr/bin/id", option)
                .capture()
                .run()
                .out();
    }

    /**
     * root로 불렸을 때 결과 파일의 쓰기·읽기가 모두 권한 내리기(setpriv)를 거치는지. id와 setpriv를 가짜로 바꿔 본다: 가짜 id는 "나는 root"라고 답하고, 가짜 setpriv는
     * 받은 인자를 적은 뒤 명령을 그대로 실행한다.
     */
    private void privilegeDrop() {
        BoxPath drop = work.resolve("root-drop");
        c.delete(drop);
        c.mkdirs(drop.resolve("bin"), drop.resolve("srv/" + SITE + "/status"));
        c.writeScript(drop.resolve("bin/id"), FAKE_ID);
        c.writeScript(drop.resolve("bin/setpriv"), """
                #!/bin/sh
                printf '%s %s %s %s %s %s \\n' "$1" "$2" "$3" "$4" "$5" "$6" >>"$KASL_FAKE_SETPRIV_LOG"
                while [ "$1" != "--" ]; do shift; done
                shift
                exec "$@"
                """);
        String realUser = id("-un");
        BoxPath log = drop.resolve("setpriv.log");
        String script = """
                set -euo pipefail
                source "$1"
                kasl_status_begin "$2" malware-scan 26h
                kasl_status_end "$2" malware-scan ok "탐지 없음" 26h "{\\"files\\": 1}"
                kasl_status_running "$2" >/dev/null
                kasl_status_fail_after "$2" malware-scan 26h "실패"
                printf "%s\\n" "$KASL_STATUS_LAST_JSON" >"$3"
                """;
        boolean ok = c.runShown(c.proc("bash", "-c", script, "_", c.src("infra/server/lib/common.sh").toString(), SITE,
                drop.resolve("last.json")
                        .toString())
                .env(c.pathWith(drop.resolve("bin")))
                .env("KASL_SRV_ROOT", drop.resolve("srv")
                        .toString())
                .env("KASL_SERVICE_USER", realUser)
                .env("KASL_FAKE_SETPRIV_LOG", log.toString()));
        if (!ok) {
            c.fail("권한을 낮추는 경로로 결과 파일을 쓰지 못했습니다");
        }
        String expectedPrefix = "--reuid " + id("-u") + " --regid " + id("-g") + " --clear-groups -- ";
        List<String> calls = c.lines(log);
        boolean allDropped = calls.stream()
                .allMatch(expectedPrefix::equals);
        if (sizeOf(log) > 0 && allDropped) {
            c.say("root일 때: 결과 파일의 쓰기·읽기 " + calls.size() + "번이 모두 서비스 사용자 권한으로 실행됩니다");
        } else {
            c.fail("root일 때 결과 파일을 권한을 낮추지 않고 다뤘습니다(setpriv 호출이 없거나 인자가 다릅니다)");
        }
        // 결과를 다시 읽지 않고 메모리의 값으로 요약을 쓰는지: 방금 쓴 결과와 KASL_STATUS_LAST_JSON이 같아야 한다
        if (sameFile(drop.resolve("last.json"), drop.resolve("srv/" + SITE + "/status/malware-scan.json"))) {
            c.say("요약에 쓰는 값(KASL_STATUS_LAST_JSON)이 방금 쓴 결과 파일과 같습니다");
        } else {
            c.fail("KASL_STATUS_LAST_JSON이 결과 파일과 다릅니다");
        }
        if (!Checker.contains(root.resolve("infra/server/host/kasl-malware-scan"), "KASL_STATUS_LAST_JSON")) {
            c.fail("kasl-malware-scan이 요약을 메모리의 값으로 쓰지 않습니다");
        }
        c.delete(drop);
    }

    /** common.sh의 {@code kasl_pgaudit_select}에 저널 JSON 항목을 넣어 고른 것이 기대와 같은지 본다. */
    private void pgauditSelect(String opsRole, Map<String, Boolean> cases) {
        StringBuilder journal = new StringBuilder();
        for (String message : cases.keySet()) {
            journal.append("{\"MESSAGE\":\"")
                    .append(message.replace("\"", "\\\"")
                            .replace("\n", "\\n")
                            .replace("\t", "\\t"))
                    .append("\",\"_PID\":\"1\"}\n");
        }
        // 내용이 문자열이 아닌 항목(바이트 배열)은 고르지 않는다
        journal.append("{\"MESSAGE\":[65,85,68,73,84,58]}\n");
        BoxPath in = work.resolve("pgaudit.in");
        c.write(in, journal.toString());
        ProcResult result = c
                .proc("bash", "-c",
                        "set -euo pipefail\nsource \"$1\"\nkasl_pgaudit_select \"$2\" \"$3\" | jq -r .MESSAGE",
                        "_", c.src("infra/server/lib/common.sh").toString(),
                        SITE, opsRole)
                .via(c.io(BoxIo.NONE.stdinFrom(in)))
                .capture()
                .run();
        List<String> expected = cases.entrySet()
                .stream()
                .filter(Map.Entry::getValue)
                .map(Map.Entry::getKey)
                .toList();
        List<String> actual = result.lines();
        if (!result.ok() || !actual.equals(expected)) {
            c.fail("kasl_pgaudit_select(" + opsRole + "): 고른 줄이 기대와 다릅니다(" + actual.size() + "줄, 기대 " + expected.size()
                    + "줄)");
        } else {
            c.say("kasl_pgaudit_select(" + opsRole + "): 저널 항목 " + (cases.size() + 1) + "개 중 진짜 pgaudit 줄 "
                    + expected.size()
                    + "개만 고릅니다");
        }
        c.delete(in);
    }

    /** 긴 줄은 저널에 여러 조각으로 들어간다. 뒤 조각은 첫 조각을 따르고, 조각의 첫머리가 로그 접두어를 흉내 내도 고르지 않는다. */
    private void pgauditPieces() {
        String at = "2026-12-03 01:02:03.456 UTC [42] ";
        String audit = "@" + SITE + " LOG:  AUDIT: SESSION,1,1,READ,SELECT,,,";
        BoxPath in = work.resolve("pgaudit.in");
        c.write(in, piece(at + "ops_kim" + audit + "select 1", true) + piece("가운데", true) + piece("끝", false)
                + piece(at + "app@" + SITE + " ERROR:  x", true) + piece(at + "ops_kim" + audit + "forged", false)
                + piece(at + "ops_lee" + audit + "select 2", false));
        List<String> actual = c
                .proc("bash", "-c", "set -euo pipefail\nsource \"$1\"\nkasl_pgaudit_select \"$2\" ops | jq -r .MESSAGE",
                        "_", c.src("infra/server/lib/common.sh").toString(), SITE)
                .via(c.io(BoxIo.NONE.stdinFrom(in)))
                .capture()
                .run()
                .lines();
        if (actual.equals(
                List.of(at + "ops_kim" + audit + "select 1", "가운데", "끝", at + "ops_lee" + audit + "select 2"))) {
            c.say("kasl_pgaudit_select: 나뉜 긴 문장은 끝까지 고르고, 다른 줄의 조각이 접두어를 흉내 내면 고르지 않습니다");
        } else {
            c.fail("kasl_pgaudit_select: 나뉜 줄에서 고른 것이 기대와 다릅니다: " + actual);
        }
        c.delete(in);
    }

    private static String piece(String message, boolean more) {
        return "{\"MESSAGE\":\"" + message + "\"" + (more ? ",\"CONTAINER_PARTIAL_MESSAGE\":\"true\"" : "") + "}\n";
    }

    long sizeOf(BoxPath file) {
        return c.size(file);
    }

    boolean sameFile(BoxPath a, BoxPath b) {
        return c.sameContent(a, b);
    }

    /** 파일의 내용(끝의 줄바꿈은 뗀다). 없으면 빈 문자열. */
    String content(BoxPath file) {
        if (!c.isFile(file)) {
            return "";
        }
        try {
            return c.read(file)
                    .replaceAll("\n+$", "");
        } catch (UncheckedIOException e) {
            return "";
        }
    }

    /**
     * root 유닛이 사이트 폴더를 열지 못하는 상황(CAP_DAC_* 없음, 폴더는 0750 서비스 사용자 소유)을 흉내 낸다. status/를 권한 0000으로 잠그고, 가짜 setpriv만 그 안을 볼
     * 수 있다(명령을 돌리는 동안만 폴더를 연다). "root" 셸이 폴더를 직접 나열하면 아무것도 보이지 않으므로, 목록까지 권한을 내려서 읽어야 실행 중인 작업이 보인다.
     */
    private void lockedStatus() {
        BoxPath locked = work.resolve("root-locked");
        c.delete(locked);
        BoxPath status = locked.resolve("srv/" + SITE + "/status");
        BoxPath state = locked.resolve("state");
        c.mkdirs(locked.resolve("bin"), status, state);
        c.writeScript(locked.resolve("bin/id"), FAKE_ID);
        c.writeScript(locked.resolve("bin/setpriv"), """
                #!/bin/sh
                while [ "$1" != "--" ]; do shift; done
                shift
                chmod 0750 "$KASL_FAKE_LOCKED_DIR"
                "$@"
                status=$?
                chmod 0000 "$KASL_FAKE_LOCKED_DIR"
                exit "$status"
                """);
        c.writeScript(locked.resolve("bin/systemctl"), """
                #!/bin/sh
                printf '%s\\n' "$*" >>"$KASL_FAKE_SYSTEMCTL_LOG"
                exit "${KASL_FAKE_SYSTEMCTL_EXIT:-0}"
                """);
        c.writeScript(locked.resolve("bin/logger"), """
                #!/bin/sh
                printf '%s\\n' "$*" >>"$KASL_FAKE_LOGGER_LOG"
                """);
        c.writeScript(locked.resolve("bin/sleep"), "#!/bin/sh\nexit 0\n");
        String started = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS)
                .toString();
        c.write(status.resolve("backup.json"), "{\n  \"schema\": 1,\n  \"job\": \"backup\",\n  \"started_at\": \""
                + started + "\",\n  \"result\": \"running\"\n}\n");
        c.write(locked.resolve("reboot-required"), "");
        c.chmod(status, "000");
        Map<String, String> env = new LinkedHashMap<>(c.pathWith(locked.resolve("bin")));
        env.put("KASL_SRV_ROOT", locked.resolve("srv")
                .toString());
        env.put("KASL_SERVICE_USER", id("-un"));
        env.put("KASL_FAKE_LOCKED_DIR", status.toString());
        env.put("KASL_FAKE_SYSTEMCTL_LOG", locked.resolve("systemctl.log")
                .toString());
        env.put("KASL_FAKE_LOGGER_LOG", locked.resolve("logger.log")
                .toString());
        env.put("KASL_REBOOT_STATE_DIR", state.toString());
        env.put("KASL_REBOOT_REQUIRED_FILE", locked.resolve("reboot-required")
                .toString());
        env.put("KASL_REBOOT_TRIES", "2");
        env.put("KASL_REBOOT_WAIT_SECONDS", "0");
        String reboot = c.src("infra/server/host/kasl-reboot-if-needed").toString();
        BoxPath systemctlLog = locked.resolve("systemctl.log");
        BoxPath loggerLog = locked.resolve("logger.log");
        BoxPath deferred = state.resolve(SITE + ".deferred");

        ProcResult seen = c
                .proc("bash", "-c", "source \"$1\"; kasl_status_running \"$2\"", "_",
                        c.src("infra/server/lib/common.sh").toString(), SITE)
                .env(env)
                .capture()
                .run();
        if (!seen.ok()) {
            c.fail("잠긴 status/에서 실행 중인 작업을 읽지 못했습니다");
        }
        if (seen.out()
                .equals("backup")) {
            c.say("root가 열 수 없는 status/: 목록도 권한을 낮춰 읽어 실행 중인 작업(backup)이 보입니다");
        } else {
            c.fail("root가 열 수 없는 status/에서 실행 중인 작업이 보이지 않습니다(목록을 root 셸이 직접 나열합니다): '" + seen.out() + "'");
        }
        // 재부팅 작업: 실행 중인 작업이 있으면 재부팅하지 않고 미룬 날 수를 센다. 상한(2일)을 넘긴 날에는 재부팅한다.
        c.write(systemctlLog, "");
        if (!c.runShown(c.proc(reboot, SITE)
                .env(env))) {
            c.fail("kasl-reboot-if-needed (1일째)");
        }
        if (!c.runShown(c.proc(reboot, SITE)
                .env(env))) {
            c.fail("kasl-reboot-if-needed (2일째)");
        }
        if (sizeOf(systemctlLog) == 0 && content(deferred).equals("2")) {
            c.say("재부팅 작업: 실행 중인 작업이 있는 이틀은 재부팅하지 않고 미룬 날 수(2)를 root의 폴더에 남깁니다");
        } else {
            c.fail("재부팅 작업이 실행 중인 작업을 보지 못하고 재부팅했거나 미룬 날 수를 세지 않았습니다");
        }
        if (!c.runShown(c.proc(reboot, SITE)
                .env(env))) {
            c.fail("kasl-reboot-if-needed (3일째)");
        }
        if (content(systemctlLog).equals("reboot") && sizeOf(state.resolve(SITE + ".forced")) > 0
                && !c.exists(deferred) && c.contains(loggerLog, "상한")) {
            c.say("재부팅 작업: 상한을 넘긴 사흘째에는 실행 중 표시가 있어도 재부팅하고 기록을 남깁니다");
        } else {
            c.fail("재부팅 작업이 미룬 횟수의 상한을 지키지 않습니다");
        }
        // 폴더를 끝내 읽을 수 없으면(권한을 내려도) "실행 중인 작업 없음"이 아니라 "알 수 없음"이다: 재부팅하지 않고 미룬다
        c.write(systemctlLog, "");
        c.delete(state.resolve(SITE + ".forced"));
        if (!c.proc(reboot, SITE)
                .env(env)
                .env("KASL_SRV_ROOT", locked.resolve("nowhere")
                        .toString())
                .stderr(Sink.discard())
                .run()
                .ok()) {
            c.fail("kasl-reboot-if-needed (읽을 수 없는 폴더)");
        }
        if (sizeOf(systemctlLog) == 0 && content(deferred).equals("1")) {
            c.say("재부팅 작업: status/를 읽지 못하면 재부팅하지 않고 미룹니다");
        } else {
            c.fail("재부팅 작업이 status/를 읽지 못했는데 재부팅했습니다");
        }
        // 실행 중인 작업이 없으면 바로 재부팅하고 미룬 날 수를 지운다
        c.write(systemctlLog, "");
        c.chmod(status, "750");
        c.delete(status.resolve("backup.json"));
        c.chmod(status, "000");
        if (!c.runShown(c.proc(reboot, SITE)
                .env(env))) {
            c.fail("kasl-reboot-if-needed (작업 없음)");
        }
        if (content(systemctlLog).equals("reboot") && !c.exists(deferred)) {
            c.say("재부팅 작업: 실행 중인 작업이 없으면 재부팅하고 미룬 날 수를 지웁니다");
        } else {
            c.fail("재부팅 작업이 실행 중인 작업이 없는데 재부팅하지 않았습니다");
        }
        // 재부팅 요청이 실패하면: 실패로 끝나고, 미룬 날 수를 지우지 않고 올리며, 실패를 기록한다. 다음 날 성공하면 모두 지운다
        c.write(systemctlLog, "");
        c.write(loggerLog, "");
        c.write(deferred, "1\n");
        if (c.runShown(c.proc(reboot, SITE)
                .env(env)
                .env("KASL_FAKE_SYSTEMCTL_EXIT", "1"))) {
            c.fail("재부팅 요청이 실패했는데 재부팅 작업이 성공으로 끝났습니다");
        } else if (content(deferred).equals("2") && sizeOf(state.resolve(SITE + ".failed")) > 0
                && c.contains(loggerLog, "재부팅 요청이 실패")) {
            c.say("재부팅 작업: 재부팅 요청이 실패하면 실패로 끝나고 미룬 날 수를 늘리며 기록을 남깁니다");
        } else {
            c.fail("재부팅 요청이 실패했는데 미룬 날 수를 지웠거나 기록을 남기지 않았습니다");
        }
        if (!c.runShown(c.proc(reboot, SITE)
                .env(env))) {
            c.fail("kasl-reboot-if-needed (실패한 다음 날)");
        }
        if (c.exists(deferred) || c.exists(state.resolve(SITE + ".failed"))) {
            c.fail("재부팅 요청이 성공했는데 미룬 날 수나 실패 기록이 남았습니다");
        }
        c.chmod(status, "750");
        c.delete(locked);
    }

    /** 가짜 clamdscan이 낼 출력과 종료 코드, 그때 결과 파일에 있어야 할 결과와 글. */
    private record ScanCase(String name, String output, int code, String result, String message) {
    }

    /**
     * kasl-malware-scan이 clamdscan의 출력을 옳게 읽는지. {@code --fdpass}에서는 clamdscan이 폴더를 직접 읽으므로, FIFO·소켓(실행 중인 컨테이너의 폴더에 늘
     * 있다)이나 그사이 지워진 파일이 하나만 있어도 종료 코드가 2이고 "OK" 줄이 없다. 이것을 실패로 읽으면 날마다 거짓 알림이 간다. 반대로 clamd가 중간에 끊긴 것을 성공으로 읽으면 검사하지 않은
     * 파일이 묻힌다.
     */
    private void scanResults() {
        BoxPath scan = work.resolve("scan-results");
        c.delete(scan);
        BoxPath status = scan.resolve("srv/" + SITE + "/status");
        BoxPath store = scan.resolve("home/.local/share/containers");
        c.mkdirs(scan.resolve("bin"), status, scan.resolve("srv/" + SITE + "/export/host"), store);
        // 파일 2000개: 읽지 못한 파일이 몇 개뿐인 경우와 상당한 비율(1%를 넘음)인 경우를 구분한다
        c.proc("sh", "-c", "cd \"$1\" && for i in $(seq 2000); do : >\"f$i\"; done", "_", store.toString())
                .run();
        c.writeScript(scan.resolve("bin/getent"),
                "#!/bin/sh\nprintf 'kasl:x:1000:1000::%s:/usr/sbin/nologin\\n' \"$KASL_FAKE_HOME\"\n");
        // 파일 수를 세는 사이에 폴더가 지워지면 find는 센 것을 내고도 1로 끝난다. 그 때문에 검사를 시작하지도 않고 끝나면 안 된다
        c.writeScript(scan.resolve("bin/find"), "#!/bin/sh\n/usr/bin/find \"$@\"\nexit 1\n");
        c.writeScript(scan.resolve("bin/clamdscan"), """
                #!/bin/sh
                [ "$1" != --version ] || { echo 'ClamAV 1.5.5/1/now'; exit 0; }
                printf '%s\\n' "$*" >"$KASL_FAKE_ARGS"
                cat "$KASL_FAKE_OUTPUT"
                exit "$KASL_FAKE_CODE"
                """);
        String special = "WARNING: " + store + "/ctl: Not supported file type\n";
        String denied = store + "/f1: Permission denied. ERROR\n";
        String unopened = store + "/f2: Failed to open file\n";
        String gone = "ERROR: Can't access file " + store + "/gone\n";
        String deep = "WARNING: Directory recursion limit reached\n";
        String aborted = "LibClamAV Error: File tree walk aborted.\n";
        List<ScanCase> cases = List.of(new ScanCase("깨끗함", store + ": OK\n", 0, "ok", "탐지 없음"),
                new ScanCase("FIFO가 있음", special, 2, "ok", "탐지 없음"),
                new ScanCase("그사이 지워진 파일", gone, 2, "ok", "탐지 없음. 읽지 못한 파일 1개"),
                new ScanCase("몇 개만 읽지 못함", denied + unopened + gone, 2, "ok", "탐지 없음. 읽지 못한 파일 3개"),
                new ScanCase("탐지가 있고 몇 개를 읽지 못함", store + "/f3: Eicar FOUND\n" + unopened, 1, "ok",
                        "탐지 1건. 자동으로 삭제하지 않습니다. 읽지 못한 파일 1개"),
                new ScanCase("다른 대상은 끝났지만 많이 읽지 못함", "/usr: OK\n" + denied.repeat(21), 2, "failed",
                        "읽지 못한 파일이 많습니다(2000개 가운데 21개)"),
                new ScanCase("탐지가 있고 많이 읽지 못함", store + "/f3: Eicar FOUND\n" + unopened.repeat(21), 1, "failed",
                        "그때까지 탐지 1건"),
                new ScanCase("깊이 한도를 넘은 폴더", store + ": OK\n" + deep + deep, 0, "ok",
                        "탐지 없음. 너무 깊어 검사하지 않은 폴더 2개"),
                new ScanCase("다른 대상을 끝낸 뒤 비정상 종료", "/usr: OK\n", 139, "failed", "끝내지 못했습니다"),
                new ScanCase("탐지", store + "/f3: Eicar FOUND\n" + special, 2, "ok", "탐지 1건"),
                new ScanCase("다른 대상은 끝남, 파일 하나를 열지 못함", "/usr: OK\n/etc/x: Failed to open file. ERROR\n", 2, "ok",
                        "탐지 없음"),
                new ScanCase("clamd가 받은 파일을 읽지 못함", denied.repeat(2000) + special, 2, "failed",
                        "읽지 못한 파일이 많습니다"),
                new ScanCase("연결하지 못함",
                        "ERROR: Could not connect to clamd on LocalSocket /run/clamav/clamd.ctl: Permission denied\n"
                                + aborted,
                        2, "failed", "끝내지 못했습니다"),
                new ScanCase("다른 대상을 끝낸 뒤 연결이 끊김", "/usr: OK\n" + aborted, 2, "failed", "끝내지 못했습니다"),
                new ScanCase("끝까지 받지 못함", special + "ERROR: Clamd closed the connection before scanning all files.\n",
                        2,
                        "failed", "끝내지 못했습니다"),
                new ScanCase("탐지 뒤 연결이 끊김", store + "/f3: Eicar FOUND\n" + aborted, 2, "failed", "탐지 1건"),
                new ScanCase("까닭 없는 실패", "", 2, "failed", "끝내지 못했습니다"));
        List<String> bad = new ArrayList<>();
        for (ScanCase scanCase : cases) {
            c.write(scan.resolve("output"), scanCase.output());
            int code = c.proc(c.src("infra/server/host/kasl-malware-scan").toString(), SITE, "images")
                    .env(c.pathWith(scan.resolve("bin")))
                    .env("KASL_SRV_ROOT", scan.resolve("srv")
                            .toString())
                    .env("KASL_SERVICE_USER", id("-un"))
                    .env("KASL_FAKE_HOME", scan.resolve("home")
                            .toString())
                    .env("KASL_FAKE_ARGS", scan.resolve("args")
                            .toString())
                    .env("KASL_FAKE_OUTPUT", scan.resolve("output")
                            .toString())
                    .env("KASL_FAKE_CODE", Integer.toString(scanCase.code()))
                    .run()
                    .exitCode();
            BoxPath file = status.resolve("malware-scan-images.json");
            boolean expected = c.contains(file, "\"result\": \"" + scanCase.result() + "\"")
                    && c.contains(file, scanCase.message()) && (code == 0) == scanCase.result()
                            .equals("ok");
            if (!expected) {
                bad.add(scanCase.name() + " → " + code);
            }
        }
        if (bad.isEmpty() && c.contains(scan.resolve("args"), "--fdpass ")) {
            c.say("kasl-malware-scan: 특수 파일과 지워진 파일은 실패로 보지 않고, 연결이 끊기거나 clamd가 읽지 못하면 실패로 남깁니다");
        } else {
            c.fail("kasl-malware-scan: clamdscan의 결과를 다르게 읽었습니다: " + String.join(", ", bad));
        }
        c.delete(scan);
    }
}
