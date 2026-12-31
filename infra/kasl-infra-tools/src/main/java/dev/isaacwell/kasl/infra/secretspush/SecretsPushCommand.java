package dev.isaacwell.kasl.infra.secretspush;

import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Pipeline;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.WindowsCommandLine;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.infra.servers.ProductionConfirm;
import dev.isaacwell.kasl.infra.servers.ServerInfo;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.servers.SshTarget;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 운영자 PC의 비밀 값 보관소에서 값을 읽어 서버의 Podman secret으로 바로 넣는다({@code ./kasl ops push secrets}). 절차는
 * {@code docs/manual/operator/03-secrets.md}에 있다.
 *
 * <p>
 * 보관소는 KeePassXC({@code keepassxc-cli} {@value KeePassCli#MIN_VERSION} 이상)이고, {@code export --format csv}로 한 번만 연다(비밀번호
 * 입력·YubiKey 터치 한 번). 항목은 {@code <그룹>/<이름>}이고 값은 Password 칸에 둔다. 항목 참조({@code {REF:…}})는 CSV에서 풀리지 않아 그 항목만
 * {@code show}로 따로 연다(값은 OS 파이프로만 지난다).
 *
 * <p>
 * 값은 이 프로세스의 메모리를 잠깐 지나 SSH 표준 입력으로 서버의 {@code kasl-secret set-batch}에 간다. PC 디스크에는 남지 않는다. 메모리에서는 {@code String}으로 바꾸지
 * 않고 {@code byte[]}로만 다루며 다 쓰면 0으로 덮는다({@link KeePassExport}, {@link SecretBytes}). JVM은 attach·core dump를 끈 채
 * 돈다({@link MemoryGuard}). 보관소의 다른 항목도 함께 지나가므로 그 수를 화면에 알린다(사이트마다 보관소 파일을 나누면 줄어든다).
 *
 * <pre>
 *   ./kasl ops push secrets &lt;서버 별칭&gt; [--keepass &lt;파일&gt;] [--yubikey &lt;슬롯[:시리얼]&gt;] [--key-file &lt;파일&gt;]
 *       [--group &lt;그룹&gt;] [--only &lt;이름&gt;]…
 *   예: ./kasl ops push secrets prod            (보관소 파일·YubiKey 슬롯은 ~/.kasl/operator.conf)
 * </pre>
 *
 * <ul>
 * <li>보관소 파일, YubiKey 슬롯, 키 파일, {@code keepassxc-cli}의 자리는 사람별 설정 {@link OperatorConf}({@code ~/.kasl/operator.conf})에
 * 두고, 명령 인자가 그보다 앞선다. {@code --no-yubikey}·{@code --no-key-file}은 이번만 설정의 슬롯·키 파일을 쓰지 않는다(다른 보관소를 열 때). 키 파일은 경로만 넘기고
 * 읽지 않는다. 암호 없는 보관소({@code --no-password})는 받지 않는다.
 * <li>항목의 그룹은 {@code <사이트>/<서버 별칭>}이다(예: {@code demo/prod}. 서버마다 값을 따로 둔다: 개발 서버가 운영의 DB 비밀번호·백업 암호를 함께 쓰지 않게). 다르게 둔
 * 보관소는 {@code --group}으로 준다. 사이트마다 보관소 파일을 따로 두기를 권한다(운영자 설명서 "비밀 값 넣기와 변경하기").
 * <li>서버는 별칭으로 부른다: 접속 정보는 서버 파일, 사이트 코드는 {@code site.conf}에서 읽는다. 서버에 닿으면 먼저 서버의 기록(사이트, 별칭, 운영 서버인지)을 대조한다
 * ({@code kasl-deploy info}, 목록과 같은 접속). 운영 서버에 {@code --only}(이미 있는 값을 덮어쓴다)를 줄 때만 별칭을 입력해 확인한다.
 * <li>{@code keepassxc-cli}가 보관소 비밀번호를 한 번 묻는다(터미널을 그대로 쓴다). 이름 목록은 서버의 {@code kasl-secret list}가 이 PC의
 * {@code site.conf}로 정한다. 그룹에 없는 항목, 빈 값, 같은 제목이 둘인 항목이 하나라도 있으면 서버에 아무것도 넣지 않는다. 서버도 모든 줄을 확인한 뒤에 넣는다.
 * <li>{@code --only}가 없으면 서버에 없는 것만 넣는다(서버의 {@code kasl-secret list}에서 {@code 없음}인 줄). 목록 명령은 모두 있으면 0, 없는 것이 있으면 1로
 * 끝난다. 그 밖의 종료 코드(ssh 접속 실패 255 등)나 {@code 있음}·{@code 없음} 줄이 하나도 없는 출력(sudo 실패 등)은 목록을 읽지 못한 것으로 보고 멈춘다.
 * <li>종료 코드: 0 성공, 1 오류({@code 오류: …}), 2 사용법. 목록을 읽지 못하면 ssh의 종료 코드(0·1이면 1), 값 넣기가 실패하면 그 종료 코드(pipefail)로 끝난다.
 * </ul>
 */
public final class SecretsPushCommand implements Command {

    static final String USAGE = "사용법: ./kasl ops push secrets <서버 별칭> [--keepass <파일>] [--yubikey <슬롯[:시리얼]>]"
            + " [--key-file <파일>]"
            + " [--no-yubikey] [--no-key-file] [--group <그룹>] [--only <이름>]…";
    static final String REMOTE = "sudo -u kasl -H /opt/kasl/tools/kasl-secret";

    private static final Pattern FIELDS = Pattern.compile("[ \\t]+");
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9.-]{1,80}");

    @Override
    public String name() {
        return "ops push secrets";
    }

    @Override
    public String summary() {
        return "비밀 값을 보관소(KeePassXC)에서 서버의 Podman secret으로 등록합니다(운영자 PC)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.OPS;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    /**
     * @param alias
     *            서버 별칭
     * @param keepass
     *            {@code --keepass}: 보관소 파일(받은 그대로. 상대 경로는 작업 폴더 기준). 없으면 null({@code KEEPASS_FILE})
     * @param yubikey
     *            {@code --yubikey}: YubiKey 슬롯. 없으면 null({@code KEEPASS_YUBIKEY})
     * @param keyFile
     *            {@code --key-file}: 키 파일. 없으면 null({@code KEEPASS_KEY_FILE})
     * @param group
     *            {@code --group}: 항목의 그룹. 없으면 null({@code <사이트>/<별칭>})
     * @param only
     *            {@code --only}로 준 이름들
     * @param noYubikey
     *            {@code --no-yubikey}: 이번만 설정의 {@code KEEPASS_YUBIKEY}를 쓰지 않는다
     * @param noKeyFile
     *            {@code --no-key-file}: 이번만 설정의 {@code KEEPASS_KEY_FILE}을 쓰지 않는다
     */
    record Args(String alias, @Nullable String keepass, @Nullable String yubikey, @Nullable String keyFile,
            @Nullable String group, List<String> only, boolean noYubikey, boolean noKeyFile) {

        static Args parse(List<String> args) {
            if (args.isEmpty() || args.getFirst()
                    .startsWith("-")) {
                throw new DevToolException(Exit.USAGE, USAGE);
            }
            String group = null;
            String keepass = null;
            String yubikey = null;
            String keyFile = null;
            List<String> only = new ArrayList<>();
            boolean noYubikey = false;
            boolean noKeyFile = false;
            for (int i = 1; i < args.size(); i++) {
                String arg = args.get(i);
                switch (arg) {
                    case "--keepass" -> keepass = value(args, ++i, arg);
                    case "--yubikey" -> {
                        yubikey = value(args, ++i, arg);
                        if (!OperatorConf.YUBIKEY.matcher(yubikey)
                                .matches()) {
                            throw die(OperatorConf.yubikeyProblem("--yubikey", yubikey));
                        }
                    }
                    case "--key-file" -> keyFile = value(args, ++i, arg);
                    case "--group" -> group = value(args, ++i, arg);
                    case "--only" -> only.add(value(args, ++i, arg));
                    case "--no-yubikey" -> noYubikey = true;
                    case "--no-key-file" -> noKeyFile = true;
                    default -> throw die("모르는 인자: " + arg);
                }
            }
            if (noYubikey && yubikey != null) {
                throw die("--yubikey와 --no-yubikey를 함께 사용할 수 없습니다");
            }
            if (noKeyFile && keyFile != null) {
                throw die("--key-file과 --no-key-file을 함께 사용할 수 없습니다");
            }
            return new Args(args.getFirst(), keepass, yubikey, keyFile, group, List.copyOf(only), noYubikey,
                    noKeyFile);
        }

        /** 값이 없거나 비면 멈춘다(종료 코드 1). */
        private static String value(List<String> args, int index, String option) {
            String value = index < args.size() ? args.get(index) : "";
            if (value.isEmpty()) {
                throw die(option + "에 값이 없습니다");
            }
            return value;
        }

        /** 항목의 그룹: {@code --group}, 없으면 {@code <사이트>/<별칭>}. */
        String group(String site) {
            return group != null ? group : site + "/" + alias;
        }

        /**
         * 보관소를 여는 방법: 인자가 {@code operator.conf}보다 앞선다.
         *
         * @throws DevToolException
         *             보관소 파일이 어디에도 없으면 설정 견본과 함께 {@code 오류: …}(1)
         */
        KeePassCli keePass(OperatorConf conf, Path cwd, List<String> command) {
            Path database = keepass != null ? cwd.resolve(keepass) : conf.keepassFile();
            if (database == null) {
                throw die("비밀 값 보관소(KeePassXC) 파일을 정하지 않았습니다. --keepass <파일>을 주거나, 다음부터 묻지 않으려면 "
                        + OperatorConf.DISPLAY_PATH + "를 만들어 KEEPASS_FILE=을 기재하세요. 샘플:\n"
                        + OperatorConf.SAMPLE.strip());
            }
            // 인자가 설정보다 앞서고, --no-yubikey·--no-key-file은 이번만 설정의 값을 쓰지 않는다
            Path key = keyFile != null ? cwd.resolve(keyFile) : noKeyFile ? null : conf.keyFile();
            String slot = yubikey != null ? yubikey : noYubikey ? null : conf.yubikey();
            return new KeePassCli(command, cwd.resolve(database), slot, key);
        }
    }

    /** 서버의 목록 명령. 표준 입력으로 받은 {@code site.conf}로 목록을 정한다. */
    static String listCommand(String site) {
        return REMOTE + " list " + site + " --site-conf";
    }

    /** 값 하나를 넣는 서버 명령. 값은 표준 입력으로 간다. */
    static String setCommand(String site, String name) {
        return REMOTE + " set " + site + " " + name;
    }

    /**
     * 서버 정보와(목록이 필요하면) 목록을 한 접속에서 묻는 서버 명령. 둘 다 비밀번호 없는 sudo 규칙({@code sudo -u kasl -H /opt/kasl/tools/…}) 안이다. 표준 입력은
     * 목록 명령이 읽는 {@link #siteConfText}다: 앞의 명령이 먼저 읽지 않게 한다.
     */
    static String queryCommand(String site, boolean list) {
        return ServerInfo.command(site) + (list ? " </dev/null && " + listCommand(site) : "");
    }

    /**
     * 서버가 목록을 정할 때 읽을 {@code site.conf}. 이 PC의 것을 보낸다: 비밀 값은 사이트 설치보다 먼저 넣으므로 처음에는 서버에 {@code site.conf}가 없고, 서버의 것으로
     * 정하면 선택 모듈과 사이트 기능의 값이 알림 없이 빠진다. 비밀 값이 아니다.
     */
    static String siteConfText(Map<String, String> site) {
        StringBuilder text = new StringBuilder();
        new TreeMap<>(site).forEach((key, value) -> text.append(key)
                .append('=')
                .append(value)
                .append('\n'));
        return text.toString();
    }

    /** 값 여럿을 한 번에 넣는 서버 명령. 줄마다 {@code 이름 base64값}을 표준 입력으로 받는다. */
    static String setBatchCommand(String site) {
        return REMOTE + " set-batch " + site;
    }

    /** 이 PC에서 프로세스를 부르는 일. 테스트가 가짜로 바꾼다. */
    interface Io {

        /** 표준 출력을 받는다(표준 입력·오류는 이 터미널). 비밀 값이 아닌 출력에만 쓴다. */
        ProcResult capture(List<String> command);

        /** 비밀이 아닌 글을 표준 입력으로 주고 표준 출력을 받는다(표준 오류는 이 터미널). */
        ProcResult query(List<String> command, String input);

        /**
         * 보관소를 내보낸다(표준 입력·오류는 이 터미널: 보관소 비밀번호와 YubiKey 안내). 표준 출력을 {@link SecretBytes}로만 받는다.
         *
         * @throws DevToolException
         *             {@code keepassxc-cli}가 실패하면 그 종료 코드(받은 것은 0으로 덮었다)
         */
        SecretBytes export(List<String> command);

        /** {@code input}을 표준 입력으로 주고 끝날 때까지 기다린다. 종료 코드. */
        int send(List<String> command, SecretBytes input);

        /** 두 명령을 OS 파이프로 잇는다. 명령마다의 종료 코드. */
        List<Integer> pipe(List<String> producer, List<String> consumer);

        /** 보관소를 열기 전에 JVM의 메모리 보호를 본다({@link MemoryGuard}). */
        void guardMemory();
    }

    @Override
    public int run(Context context, List<String> rawArgs) {
        Args args = Args.parse(rawArgs);
        Path root = context.root();
        Map<String, String> site = SiteConf.load(root);
        ServersConf.Server server = ServersConf.require(root, args.alias(), site);
        OperatorConf conf = OperatorConf.load(OperatorConf.defaultPath());
        KeePassCli keePass = args.keePass(conf, context.cwd(), KeePassCli.find(conf.cli()));
        if (!Files.isReadable(keePass.database())) {
            throw die("KeePass 파일을 읽을 수 없습니다: " + keePass.database());
        }
        Path keyFile = keePass.keyFile();
        if (keyFile != null && !Files.isReadable(keyFile)) {
            throw die("키 파일을 읽을 수 없습니다: " + keyFile);
        }
        try (SshTarget ssh = SshTarget.open(server, Os.current(), Path.of(System.getProperty("user.home")),
                context.err())) {
            return push(context, args, site, server, keePass, ssh, new FileInputStream(FileDescriptor.in),
                    Confirm.isTerminal(), new SystemIo(context.cwd()));
        }
    }

    /**
     * 서버에 닿은 뒤의 일: 서버의 기록 대조, 넣을 이름 정하기, 보관소를 한 번 열어 그룹의 값을 고르기, 한 접속으로 넣기.
     *
     * @return 종료 코드
     */
    static int push(Context context, Args args, Map<String, String> site, ServersConf.Server server,
            KeePassCli keePass, SshTarget ssh, InputStream stdin, boolean terminal, Io io) {
        String siteCode = site.getOrDefault("SITE", "");
        String group = KeePassExport.strip(args.group(siteCode));
        PrintStream out = context.out();

        // 서버의 기록을 대조하고, --only가 없으면 같은 접속에서 서버에 없는 이름을 받는다
        ProcResult queried = args.only()
                .isEmpty()
                        ? io.query(ssh.command(queryCommand(siteCode, true)), siteConfText(site))
                        : io.capture(ssh.command(queryCommand(siteCode, false)));
        ServerInfo.requireConnected(queried);
        ServerInfo.parse(queried.stdout())
                .verifyIdentity(siteCode, server);

        List<String> names = args.only();
        if (names.isEmpty()) {
            names = missingNames(queried.exitCode(), queried.stdout());
        } else if (server.production()) {
            // 이미 있는 값을 덮어쓴다
            ProductionConfirm.confirm(context, server, siteCode, site.getOrDefault("SITE_DOMAIN", ""),
                    "비밀 값(" + String.join(", ", names) + ")을 덮어씁니다.", false, stdin, terminal);
        }
        if (names.isEmpty()) {
            out.println("서버에 등록할 비밀 값이 없습니다(모두 있습니다)");
            return Exit.OK;
        }
        for (String name : names) {
            if (!NAME.matcher(name)
                    .matches()) {
                throw die("이름의 형식이 올바르지 않습니다: " + name);
            }
        }

        // 보관소를 한 번만 연다: 비밀번호 입력·YubiKey 터치가 한 번이다
        io.guardMemory();
        ProcResult version = io.capture(keePass.version());
        KeePassCli.requireVersion(version.ok() ? version.stdout() : "");
        out.println(new GuideText().line("보관소의 비밀 값을 서버에 등록합니다.")
                .blank()
                .item("보관소 그룹", group + " (값 " + names.size() + "개)")
                .item("서버", server.alias() + " (" + server.display() + ")")
                .blank()
                .text("보관소를 한 번 엽니다." + (keePass.yubikey() != null ? " YubiKey가 깜박이면 터치하세요." : "")));
        out.flush();
        SecretBytes csv;
        try {
            csv = io.export(keePass.export());
        } catch (DevToolException e) {
            KeePassCli.failureHint(e.exitCode())
                    .forEach(context.err()::println);
            throw e;
        }
        List<String> references;
        try (csv; KeePassExport.Selection selection = KeePassExport.select(csv, siteCode, group, names)) {
            csv.wipe();
            notices(out, siteCode, group, selection);
            List<String> problems = problems(group, selection);
            if (!problems.isEmpty()) {
                throw die("보관소에서 값을 선택하지 못했습니다. 서버에는 아무것도 등록하지 않았습니다:\n  " + String.join("\n  ", problems)
                        + "\n  항목 제목은 서버의 이름과 같아야 합니다(./kasl ops push secrets는 서버의 kasl-secret list의 이름으로 찾습니다)."
                        + " 그룹이 다르면 --group <그룹>");
            }
            references = selection.references();
            if (!selection.values()
                    .isEmpty()) {
                out.println("등록합니다: " + String.join(", ", selection.values()
                        .keySet()));
                out.flush();
                int code;
                try (SecretBytes payload = SecretBatch.payload(selection.values())) {
                    selection.wipe();
                    code = io.send(ssh.command(setBatchCommand(siteCode)), payload);
                }
                if (code != 0) {
                    throw new DevToolException(code, "");
                }
            }
        }

        // 항목 참조는 CSV에서 풀리지 않으므로 show로 하나씩 넣는다(값은 OS 파이프로만 지난다)
        for (String name : references) {
            out.println(name + " … (항목 참조라 보관소를 한 번 더 엽니다)");
            out.flush();
            List<Integer> codes = io.pipe(keePass.show(group + "/" + name), ssh.command(setCommand(siteCode, name)));
            int cliCode = codes.getFirst();
            if (cliCode != 0) {
                KeePassCli.failureHint(cliCode)
                        .forEach(context.err()::println);
                throw new DevToolException(cliCode, "");
            }
            int setCode = codes.getLast();
            if (setCode != 0) {
                throw new DevToolException(setCode, "");
            }
        }
        return Exit.OK;
    }

    /** 고르는 동안 다른 항목도 메모리를 지났다는 것을 숨기지 않고 알린다. */
    static void notices(PrintStream out, String site, String group, KeePassExport.Selection selection) {
        if (selection.others() > 0) {
            out.println(GuideText.fold("알림: 이 보관소에는 그룹 " + group + " 밖의 항목이 " + selection.others()
                    + "개 있습니다. 보관소를 한 번에 읽으므로 그 값도 이 명령의 메모리를 잠깐 지났습니다(디스크에는 남기지 않고 바로 삭제했습니다)."));
            if (selection.outsideSite() > 0) {
                out.println(GuideText.fold("  그 가운데 " + selection.outsideSite() + "개는 사이트 " + site
                        + "의 그룹 밖(다른 사이트나 개인 항목)입니다. 사이트마다 보관소 파일을 나누면 다른 사이트의 값이 지나가지 않습니다(운영자 설명서 \"비밀 값 넣기와 변경하기\")."));
            }
        }
    }

    /** 넣기 전에 멈출 까닭(이름만). */
    static List<String> problems(String group, KeePassExport.Selection selection) {
        List<String> problems = new ArrayList<>();
        if (!selection.missing()
                .isEmpty()) {
            problems.add("그룹 " + group + "에 없는 항목: " + String.join(", ", selection.missing()));
        }
        if (!selection.empty()
                .isEmpty()) {
            problems.add("값(Password 항목)이 빈 항목: " + String.join(", ", selection.empty()));
        }
        if (!selection.duplicates()
                .isEmpty()) {
            problems.add("그룹 " + group + "에 같은 제목이 둘 이상인 항목(하나만 남기세요): " + String.join(", ", selection.duplicates()));
        }
        return problems;
    }

    /** 실제 프로세스. */
    private record SystemIo(Path cwd) implements Io {

        @Override
        public ProcResult capture(List<String> command) {
            return Proc.of(command)
                    .dir(cwd)
                    .stdinInherit()
                    .capture()
                    .run();
        }

        @Override
        public ProcResult query(List<String> command, String input) {
            return Proc.of(command)
                    .dir(cwd)
                    .stdin(input)
                    .capture()
                    .run();
        }

        @Override
        public SecretBytes export(List<String> command) {
            WindowsCommandLine.requirePortable(command);
            Process process = start(new ProcessBuilder(command).redirectInput(ProcessBuilder.Redirect.INHERIT)
                    .redirectError(ProcessBuilder.Redirect.INHERIT));
            SecretBytes csv;
            try (InputStream in = process.getInputStream()) {
                csv = SecretBytes.read(in);
            } catch (IOException e) {
                process.destroy();
                throw new UncheckedIOException(e);
            }
            int code = waitFor(process);
            if (code != 0) {
                csv.close();
                throw new DevToolException(code, "");
            }
            return csv;
        }

        @Override
        public int send(List<String> command, SecretBytes input) {
            WindowsCommandLine.requirePortable(command);
            Process process = start(new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.INHERIT)
                    .redirectError(ProcessBuilder.Redirect.INHERIT));
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(input.array(), 0, input.length());
            } catch (IOException e) {
                // ssh가 먼저 끝났다(접속 실패 등). 까닭은 ssh가 찍었고 종료 코드로 알린다
            }
            return waitFor(process);
        }

        @Override
        public List<Integer> pipe(List<String> producer, List<String> consumer) {
            return Pipeline.of(List.of(producer, consumer))
                    .run()
                    .exitCodes();
        }

        @Override
        public void guardMemory() {
            MemoryGuard.check();
        }

        private Process start(ProcessBuilder builder) {
            try {
                return builder.directory(cwd.toFile())
                        .start();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static int waitFor(Process process) {
            try {
                return process.waitFor();
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
                process.destroy();
                throw DevToolException.fail("오류: 중단했습니다");
            }
        }
    }

    /**
     * 목록 명령의 결과에서 서버에 없는 이름. 종료 코드가 0·1이 아니거나 {@code 있음}·{@code 없음} 줄이 하나도 없으면 목록을 읽지 못한 것으로 보고 멈춘다.
     *
     * @throws DevToolException
     *             {@code 오류: 서버의 비밀 값 목록을 읽지 못했습니다(ssh 종료 코드 N). …}. 종료 코드는 N(0·1이면 1)
     */
    static List<String> missingNames(int exitCode, String listed) {
        boolean recognized = listed.lines()
                .map(line -> FIELDS.splitAsStream(line.strip())
                        .findFirst()
                        .orElse(""))
                .anyMatch(first -> first.equals("있음") || first.equals("없음"));
        if ((exitCode != 0 && exitCode != 1) || !recognized) {
            throw new DevToolException(exitCode == 0 || exitCode == 1 ? Exit.FAIL : exitCode,
                    "오류: 서버의 비밀 값 목록을 읽지 못했습니다(ssh 종료 코드 " + exitCode
                            + "). SSH 접속과 서버의 kasl-secret list를 확인하세요");
        }
        return missingNames(listed);
    }

    /** {@code kasl-secret list}의 출력에서 첫 칸이 {@code 없음}인 줄의 둘째 칸(이름). 칸은 공백으로 나눈다. */
    static List<String> missingNames(String listed) {
        List<String> names = new ArrayList<>();
        for (String line : listed.split("\n", -1)) {
            List<String> fields = FIELDS.splitAsStream(line.strip())
                    .toList();
            if (!fields.isEmpty() && fields.getFirst()
                    .equals("없음")) {
                names.add(fields.size() >= 2 ? fields.get(1) : "");
            }
        }
        return names;
    }

    static DevToolException die(String message) {
        return DevToolException.fail("오류: " + message);
    }
}
