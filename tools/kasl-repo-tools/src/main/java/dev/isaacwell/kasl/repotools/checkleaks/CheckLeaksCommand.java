package dev.isaacwell.kasl.repotools.checkleaks;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;
import dev.isaacwell.kasl.repotools.text.PyText;

/**
 * {@code check leaks}: 공개했을 때 새면 안 되는 것이 지금 트리에 없는지 본다. 두 검사를 차례로 돌린다.
 * <ol>
 * <li>gitleaks({@link Gitleaks}): 비밀 값 유출 검사. 고정 이미지를 받지 못하면 그 검사만 건너뛴 검사({@code SKIPPED:} 줄)로 적고 다음으로 간다.
 * {@code --require-gitleaks}면 실패다.
 * <li>규칙 검사: 저장소에 비밀 값·개인정보 형식, 내부 주소·홈 경로, 실제 고객·기관 이름(금지 단어)이 없는지. gitleaks가 없는 환경에서도 돈다.
 * </ol>
 * 둘 중 하나라도 실패하면 1이다(하나가 실패해도 다른 것은 끝까지 돌린다). {@code --rule}을 주면 규칙 검사의 그 규칙만 돌고 gitleaks는 돌지 않는다.
 *
 * <p>
 * 기본은 <b>지금 트리</b>만 본다. 공개 저장소에서는 push한 커밋이 이력째 공개되므로 CI의 leaks 작업과 push 전 확인에는 {@code --commits <범위>}(예:
 * {@code origin/main..HEAD})를 준다. 그러면 gitleaks가 그 범위의 커밋도 보고({@link Gitleaks}), private-path 규칙이 범위의 커밋이 건드린 파일도 본다.
 *
 * <pre>
 *   ./kasl-repo check leaks [--require-gitleaks] [--with-untracked] [--list-allowed] [--rule &lt;규칙&gt;] [--commits &lt;범위&gt;]
 * </pre>
 *
 * <p>
 * 규칙 검사의 규칙 (찾은 <b>내용은 찍지 않는다</b>: 파일과 줄 번호, 규칙 이름만 낸다):
 * <ul>
 * <li>{@code private-key}: 개인 키 블록의 머리줄
 * <li>{@code token}: 알려진 토큰의 형식(AWS 키 id, GitHub·Slack·OpenAI·Anthropic 토큰, JWT)
 * <li>{@code secret-assign}: 비밀번호·토큰·키·페퍼 같은 이름에 글자 그대로의 값을 넣은 줄
 * <li>{@code private-ip}: 사설 IP 주소(10/8, 172.16/12, 192.168/16, CGNAT 100.64/10)
 * <li>{@code internal-host}: 내부 호스트 이름(.local, .internal, .lan, .corp, .home.arpa)과 개발 PC의 홈 폴더 경로
 * <li>{@code email}: example.com 같은 문서용 도메인이 아닌 이메일 주소
 * <li>{@code resident-number}: 주민등록번호 형식(생년월일 6자리-성별 자리로 시작하는 7자리)
 * <li>{@code phone}: 전화번호 형식(휴대폰, 지역 번호)
 * <li>{@code private-doc}: 공개하지 않는 설계 문서(계획, 결정 기록, 미결 목록, 사람 할 일, 화면 안내 감사, 법령 대조)의 파일 이름이나 설계 폴더 아래의 그 경로. 공개 저장소에는 그
 * 문서가 없어 참조가 깨진다. 다른 폴더의 같은 이름 파일과 설계 폴더의 다른 문서(주제별 설계)는 보지 않는다
 * <li>{@code forbidden-word}: {@code internal-docs/forbidden-words.txt}의 단어(실제 고객·기관·내부 시스템 이름)
 * <li>{@code internal-ref}: 공개할 파일에 남은 내부 설계 기록의 참조(결정 번호 형식, 설계 문서 이름, 내부 문서 폴더의 경로, 결정의 경위). 공개 저장소에서는 그 기록을 찾아갈 수
 * 없으므로 이유는 그 자리에 적는다. 코드 주석·테스트 이름·설정까지 모두 본다. 허용 목록의 주석과 근거 칸도 보되, 그 줄이 허용하는 글자를 근거가 말하는 것은 통과한다. 같은 폴더에 있는
 * {@code NN-이름.md}(설명서의 장 파일)도 통과한다
 * <li>{@code binary}: 글자(UTF-8)로 읽을 수 없는 추적 파일. 안을 볼 수 없으므로(컴파일된 파일에는 개발 PC의 경로가 들어 있을 수 있다) 허용 목록에 근거와 함께 적은 것만 통과한다
 * <li>{@code private-path}: 공개 저장소에 들어오면 안 되는 경로({@link #PRIVATE_PATHS}: 내부 문서 폴더, 사전 검증 코드, 내부 문서 저장소를 잘못 놓은 폴더)에 있는
 * 추적 파일. {@code --commits}면 범위의 커밋이 더하거나 고치거나 지운 파일도 본다. 파일 단위라 줄 번호는 0이고 허용 목록으로 통과시킬 수 없다. 내부
 * 저장소({@link #internalRepo})는 내부 문서 폴더를 일부러 추적하므로 그 폴더만 보지 않는다
 * </ul>
 *
 * <p>
 * 범위:
 * <ul>
 * <li>비밀 값·개인정보 규칙은 추적하는 모든 파일에 건다.
 * <li>forbidden-word, private-doc, internal-ref는 <b>공개할 파일</b>에만 건다: {@code scripts/public/exclude.txt}에 적은 경로(공개 저장소에
 * 넣지 않는 것, 예: 설계 문서와 금지 단어 목록을 담은 내부 문서 폴더 {@code internal-docs/})는 뺀다.
 * <li>잠금 파일({@code package-lock.json}, {@code *.lockfile})도 본다(내부 레지스트리 주소가 resolved에 남는 것을 잡는다). 다만 무결성 해시와 버전 번호가
 * 개인정보 형식(주민등록번호·전화번호·이메일·비밀 값 대입)과 우연히 겹치므로 private-key, token, private-ip, internal-host, forbidden-word만 건다.
 * <li>심볼릭 링크는 가리키는 경로(글자)를 한 줄로 보고 같은 규칙을 건다. 저장소 밖을 가리킬 수 있으므로 내용은 따라가 읽지 않는다(저장소 안의 파일이면 그 파일이 따로 검사된다).
 * <li>바이너리는 내용을 보지 못하므로 binary 규칙으로 따로 다룬다.
 * <li>금지 단어 목록이 없거나 비어 있으면 <b>실패</b>한다(단어 없이 "통과"하지 않는다). 예외는 공개 트리다: exclude.txt에 적은 경로가 트리에 하나도 없으면 목록 자체가 없는 것이
 * 정상이므로 forbidden-word 규칙은 "해당 없음"이다. 건너뛴 검사({@code SKIPPED:})가 아니라서 공개 저장소에서도 {@code check all --strict}가 통과한다. 금지 단어는
 * 내보낼 때({@code build public-tree}) 내부 저장소에서 이미 봤다.
 * </ul>
 *
 * <p>
 * 환경 변수(자기 검사용): {@code KASL_PUBLIC_ROOT=<폴더>}면 그 git 저장소를 본다.
 *
 * <p>
 * 허용 목록({@code scripts/public/allow.txt}): 테스트용 가짜 값처럼 일부러 둔 것을 근거와 함께 적는다. 한 줄의 형식은
 * {@code <규칙> | <경로 glob> | <찾은 글자의 정규식 또는 *> | <근거>}이고, 칸은 앞뒤에 빈칸을 둔 |로 나눈다. 정규식의 {@code \d \w}는 유니코드 기준이다. 내부 문서에만
 * 걸리는 줄은 {@code internal-docs/leaks-allow.txt}(공개 트리에서 빠지는 파일, 있으면 함께 읽는다)에 둔다: 공개 허용 목록에 내부 문서의 이름과 사정이 남지 않고, 공개 트리에서
 * 쓰이지 않는 줄이 생기지 않는다.
 *
 * <p>
 * 허용되지 않은 것이 하나라도 있거나 쓰이지 않은 허용 줄이 있으면(낡은 허용을 남기지 않는다) 종료 코드 1.
 */
public final class CheckLeaksCommand implements Command {

    static final String ALLOW_FILE = "scripts/public/allow.txt";

    /** 내부 문서에만 걸리는 허용 줄. 공개 트리에서 빠진다(없으면 읽지 않는다). */
    static final String INTERNAL_ALLOW_FILE = "internal-docs/leaks-allow.txt";

    /** 공개하지 않는 경로(공개 트리에서 뺀다). */
    public static final String EXCLUDE_FILE = "scripts/public/exclude.txt";

    /** 금지 단어 목록. 실제 이름이 적혀 있어 공개하지 않는 내부 문서 폴더에 둔다. */
    static final String WORDS_FILE = "internal-docs/forbidden-words.txt";

    private static final String USAGE = "사용법: ./kasl-repo check leaks [--require-gitleaks] [--with-untracked] [--list-allowed] [--rule <규칙>] [--commits <범위>]";

    /**
     * 공개 저장소에 있으면 안 되는 경로(폴더는 {@code /}로 끝낸다): 내부 문서 폴더, 사전 검증 코드, 내부 문서 저장소({@code kasl-internal})를 공개 저장소의 작업 사본 안에
     * 잘못 놓은 것.
     */
    static final List<String> PRIVATE_PATHS = List.of("internal-docs/", "spikes/", "kasl-internal/");

    /** 내부 저장소에서만 일부러 추적하는 경로. 내부 저장소에서는 private-path 규칙이 이 경로를 보지 않는다. */
    static final List<String> INTERNAL_REPO_PATHS = List.of("internal-docs/");

    /**
     * 내부 저장소의 첫 커밋. 이 커밋이 HEAD의 조상이면 내부 저장소다. 공개 저장소는 이력 없는 새 커밋에서 시작하므로 이 커밋을 갖지 않는다. 트리의 파일로 정하지 않는 이유: 공개 저장소에 내부
     * 문서를 잘못 넣으면 "내부 문서가 있으니 내부 저장소"로 읽혀 규칙이 꺼진다. 첫 공개 뒤에는 이 상수와 {@link #INTERNAL_REPO_PATHS}를 지워 규칙을 늘 켠다.
     */
    static final String INTERNAL_ROOT_COMMIT = "bccb1c1aa0e51bf9164ccd8875f618a3b16a500c";

    /** gitleaks의 자기 검사와 지금 트리의 복사본을 두는 폴더. */
    static final String WORK_DIR = "build/check-leaks";

    /** gitleaks 검사를 돌리는 방법. 테스트는 가짜를 끼워 종료 코드의 조합을 본다. */
    @FunctionalInterface
    interface GitleaksRunner {

        /**
         * gitleaks로 {@code root}의 지금 트리를 검사한다.
         *
         * @param root
         *            볼 저장소
         * @return {@link Gitleaks#run}의 종료 코드(통과 0, 실패 1, 건너뜀 77, 중단 신호 128+n)
         */
        int run(Context context, Path root, boolean requireGitleaks, @Nullable String commits, PrintStream out)
                throws IOException;
    }

    private final GitleaksRunner gitleaksRunner;
    private final Predicate<Path> internalRepo;

    public CheckLeaksCommand() {
        this(CheckLeaksCommand::gitleaks, CheckLeaksCommand::internalRepo);
    }

    CheckLeaksCommand(GitleaksRunner gitleaksRunner, Predicate<Path> internalRepo) {
        this.gitleaksRunner = gitleaksRunner;
        this.internalRepo = internalRepo;
    }

    private static int gitleaks(Context context, Path root, boolean requireGitleaks, @Nullable String commits,
            PrintStream out) throws IOException {
        return new Gitleaks(requireGitleaks, CheckImages.image(context.root()
                .resolve(CheckImages.FILE), "IMAGE_GITLEAKS")).run(new ScreenIo(root, out), root.resolve(WORK_DIR),
                        commits);
    }

    /**
     * 내부 저장소인가: {@link #INTERNAL_ROOT_COMMIT}이 HEAD의 조상이다({@code git merge-base --is-ancestor}). 커밋이 없는 저장소, 그 커밋이 없는
     * 저장소(공개 저장소, 얕은 복제)는 내부 저장소가 아니다: 규칙이 켜지는 쪽으로 틀린다.
     */
    static boolean internalRepo(Path root) {
        Path git = Tools.find("git")
                .orElseThrow(() -> DevToolException.fail("git이 설치되어 있지 않습니다"));
        return Proc.of(git.toString(), "-C", root.toString(), "merge-base", "--is-ancestor", INTERNAL_ROOT_COMMIT,
                "HEAD")
                .stdout(Sink.capture())
                .stderr(Sink.capture())
                .run()
                .ok();
    }

    @Override
    public String name() {
        return "check leaks";
    }

    @Override
    public String summary() {
        return "공개하면 안 되는 내용을 찾습니다(gitleaks, 비밀 값·개인정보 형식, 내부 주소, 금지 단어)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    /**
     * 명령줄 옵션. {@code requireGitleaks}는 gitleaks에만, {@code commits}는 둘 다에, 나머지는 규칙 검사에만 쓴다. {@code rule}을 주면 gitleaks는
     * 돌지 않는다.
     */
    record Options(boolean requireGitleaks, boolean withUntracked, boolean listAllowed, @Nullable String rule,
            @Nullable String commits) {
    }

    /** 규칙 검사의 기본 옵션. */
    public static final Options DEFAULT = new Options(false, false, false, null, null);

    @Override
    public int run(Context context, List<String> args) throws IOException {
        Options options = parse(args, context.out());
        if (options == null) {
            return Exit.OK;
        }
        String given = context.env("KASL_PUBLIC_ROOT");
        Path root = (given == null
                ? context.root()
                : context.cwd()
                        .resolve(given))
                .toAbsolutePath()
                .normalize();
        PrintStream out = context.out();
        int gitleaks = Exit.OK;
        if (options.rule() == null) {
            out.println("== gitleaks (지금 트리의 비밀 값)");
            out.flush();
            gitleaks = gitleaksRunner.run(context, root, options.requireGitleaks(), options.commits(), out);
            if (gitleaks >= Exit.signal(0)) {
                // 중단 신호는 실패(1)로 바꾸지 않고 그대로 낸다(전체 검사가 중단과 실패를 나눠 적는다). 규칙 검사도 돌리지 않는다
                out.println("check leaks: 중단 신호로 gitleaks 검사를 멈췄습니다");
                return gitleaks;
            }
            out.println();
            out.println("== 규칙 검사 (비밀 값·개인정보 형식, 내부 주소, 금지 단어)");
            out.flush();
        }
        int rules = new Scan(root, options, out, internalRepo.test(root)).run();
        if (gitleaks != Exit.OK && gitleaks != Exit.SKIPPED) {
            out.println("check leaks: gitleaks 검사가 실패했습니다(위 기록)");
            return Exit.FAIL;
        }
        return rules;
    }

    /** {@code check leaks}가 gitleaks를 돌릴 때의 {@link Gitleaks.Io}: 출력은 화면으로 간다. */
    private record ScreenIo(Path root, PrintStream log) implements Gitleaks.Io {

        @Override
        public int exec(List<String> command) {
            log.flush();
            return Proc.of(command)
                    .dir(root)
                    .mergeStderr()
                    .run()
                    .exitCode();
        }

        @Override
        public int exec(List<String> command, Path output) {
            return Proc.of(command)
                    .dir(root)
                    .stdout(Sink.append(output))
                    .mergeStderr()
                    .run()
                    .exitCode();
        }

        @Override
        public boolean terminated() {
            return false;
        }
    }

    /**
     * 옵션을 읽는다. 옵션 이름은 하나로 정해지면 앞부분만 줘도 받고({@code --with} → {@code --with-untracked}), {@code --rule=<규칙>}도 받는다.
     *
     * @return 도움말을 찍었으면 null
     */
    static @Nullable Options parse(List<String> args, PrintStream out) {
        boolean requireGitleaks = false;
        boolean withUntracked = false;
        boolean listAllowed = false;
        String rule = null;
        String commits = null;
        List<String> longOptions = List.of("--help", "--require-gitleaks", "--with-untracked", "--list-allowed",
                "--rule", "--commits");
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            String value = null;
            String name = arg;
            if (arg.startsWith("--") && arg.contains("=")) {
                name = arg.substring(0, arg.indexOf('='));
                value = arg.substring(arg.indexOf('=') + 1);
            }
            if (name.equals("-h")) {
                name = "--help";
            } else if (name.startsWith("--") && name.length() > 2) {
                List<String> candidates = new ArrayList<>();
                for (String option : longOptions) {
                    if (option.equals(name)) {
                        candidates = List.of(option);
                        break;
                    }
                    if (option.startsWith(name)) {
                        candidates.add(option);
                    }
                }
                if (candidates.size() > 1) {
                    throw DevToolException.usage(USAGE + "\ncheck leaks: 오류: 옵션 이름이 여러 옵션과 맞습니다: " + arg);
                }
                if (candidates.size() == 1) {
                    name = candidates.getFirst();
                }
            }
            switch (name) {
                case "--help" -> {
                    out.println(USAGE);
                    out.println();
                    out.println(GuideText.fold("공개하면 안 되는 내용을 찾습니다: gitleaks 뒤에 규칙 검사. 찾은 내용은 출력하지 않습니다"));
                    out.println();
                    out.println("  --require-gitleaks  gitleaks 이미지를 준비하지 못하면 건너뛰지 않고 실패합니다");
                    out.println(GuideText
                            .fold("  --with-untracked    규칙 검사에서 무시하지 않는 새 파일도 봅니다(커밋 전 확인. gitleaks는 늘 봅니다)"));
                    out.println("  --list-allowed      허용 목록으로 통과한 것의 수를 줄마다 보여 줍니다");
                    out.println(GuideText.fold("  --rule <규칙>       규칙 검사의 이 규칙만 봅니다(gitleaks는 돌지 않습니다): "
                            + String.join(", ", Rules.NAMES)));
                    out.println(GuideText.fold(
                            "  --commits <범위>    지금 트리에 더해 이 커밋 범위(예: origin/main..HEAD)도 봅니다: gitleaks가 커밋을 훑고,"));
                    out.println(
                            GuideText.fold("                      private-path 규칙이 범위의 커밋이 건드린 파일도 봅니다(push 전, CI)"));
                    return null;
                }
                case "--require-gitleaks" -> requireGitleaks = flag(arg, value);
                case "--with-untracked" -> withUntracked = flag(arg, value);
                case "--list-allowed" -> listAllowed = flag(arg, value);
                case "--rule" -> {
                    if (value == null) {
                        if (i + 1 >= args.size() || args.get(i + 1)
                                .startsWith("-")) {
                            throw DevToolException.usage(USAGE + "\ncheck leaks: 오류: --rule 에 규칙을 지정하세요");
                        }
                        value = args.get(++i);
                    }
                    if (!Rules.NAMES.contains(value)) {
                        throw DevToolException.usage(USAGE + "\ncheck leaks: 오류: 모르는 규칙: " + value + " (고를 수 있는 것: "
                                + String.join(", ", Rules.NAMES) + ")");
                    }
                    rule = value;
                }
                case "--commits" -> {
                    if (value == null) {
                        if (i + 1 >= args.size() || args.get(i + 1)
                                .startsWith("-")) {
                            throw DevToolException
                                    .usage(USAGE + "\ncheck leaks: 오류: --commits 에 커밋 범위를 지정하세요(예: origin/main..HEAD)");
                        }
                        value = args.get(++i);
                    }
                    String problem = CommitRange.problem(value);
                    if (problem != null) {
                        throw DevToolException.usage(USAGE + "\ncheck leaks: 오류: --commits: " + problem);
                    }
                    commits = value;
                }
                default -> throw DevToolException.usage(USAGE + "\ncheck leaks: 오류: 모르는 인자: " + arg);
            }
        }
        return new Options(requireGitleaks, withUntracked, listAllowed, rule, commits);
    }

    private static boolean flag(String arg, @Nullable String value) {
        if (value != null) {
            throw DevToolException.usage(USAGE + "\ncheck leaks: 오류: 값을 받지 않는 옵션입니다: " + arg);
        }
        return true;
    }

    /** 허용 목록의 한 줄. {@code used}는 이 줄로 통과한 곳의 수. */
    static final class Allow {

        final String rule;
        final String glob;
        final Pattern globPattern;
        final @Nullable Pattern pattern;
        final String reason;
        int used;

        Allow(String rule, String glob, @Nullable Pattern pattern, String reason) {
            this.rule = rule;
            this.glob = glob;
            this.globPattern = Glob.compile(glob);
            this.pattern = pattern;
            this.reason = reason;
        }
    }

    /** 한 번의 검사. */
    static final class Scan {

        private final Path root;
        private final Path conf;
        private final Options options;
        private final PrintStream out;
        private final boolean internalRepo;

        /**
         * @param internalRepo
         *            내부 저장소인가({@link CheckLeaksCommand#internalRepo}). 그러면 private-path 규칙이
         *            {@link #INTERNAL_REPO_PATHS}를 보지 않는다
         */
        Scan(Path root, Options options, PrintStream out, boolean internalRepo) {
            this.root = root;
            this.conf = root.resolve("scripts/public");
            this.options = options;
            this.out = out;
            this.internalRepo = internalRepo;
        }

        int run() {
            List<String> excluded = readConfLines(root.resolve(EXCLUDE_FILE));
            List<String> words = readConfLines(root.resolve(WORDS_FILE));
            Pattern wordRule = words.isEmpty() ? null : Rules.forbiddenWords(words);
            List<String> allowLines = new ArrayList<>(readConfLines(conf.resolve("allow.txt")));
            allowLines.addAll(readConfLines(root.resolve(INTERNAL_ALLOW_FILE)));
            List<Allow> allow = loadAllow(allowLines);
            Map<String, List<String>> findings = new LinkedHashMap<>();
            int scanned = 0;
            List<String> names = gitFiles();
            Set<String> tracked = Set.copyOf(names);
            String only = options.rule();
            if (wordRule == null && (only == null || only.equals(Rules.FORBIDDEN_WORD))) {
                // 목록 없이 통과하지 않는다. 공개 트리(공개하지 않는 경로가 하나도 없다)에서만 해당 없음이다
                if (publicTree(excluded, names)) {
                    out.println(GuideText
                            .fold("금지 단어: 해당 없음(공개 트리: 공개하지 않는 경로가 빠져 금지 단어 목록도 없습니다. 내보낼 때 내부 저장소에서 확인했습니다)"));
                } else {
                    out.println("규칙 검사 실패: 금지 단어 목록(" + WORDS_FILE + ")이 없거나 비어 있습니다");
                    out.println(GuideText.fold("실제 고객·기관·내부 시스템 이름을 한 줄에 하나씩 적으세요. 이 파일은 공개하지 않습니다(exclude.txt)"));
                    out.flush();
                    return Exit.FAIL;
                }
            }
            if (only == null || only.equals(Rules.PRIVATE_PATH)) {
                privatePaths(names, findings);
            }
            if ((only == null || only.equals(Rules.INTERNAL_REF)) && tracked.contains(ALLOW_FILE)) {
                allowFileRefs(findings);
            }
            for (String name : names) {
                // 허용 목록은 통과시킬 값의 정규식을 담고 있어 스스로 걸린다: 주석과 근거 칸의 internal-ref(위)만 본다
                if (name.equals(ALLOW_FILE) || name.equals(INTERNAL_ALLOW_FILE)) {
                    continue;
                }
                Path path = root.resolve(name);
                String fileName = baseName(name);
                boolean lock = Rules.LOCK_NAMES.contains(fileName) || Rules.LOCK_SUFFIXES.stream()
                        .anyMatch(name::endsWith);
                byte[] data;
                if (Files.isSymbolicLink(path)) {
                    // 가리키는 경로의 글자만 본다(따라가 읽지 않는다)
                    data = readLink(path).getBytes(StandardCharsets.UTF_8);
                } else if (!Files.isRegularFile(path)) {
                    continue;
                } else {
                    data = readBytes(path);
                }
                String text = decode(data);
                if (text == null) {
                    // 읽을 수 없는 파일은 조용히 넘기지 않는다: 근거와 함께 허용한 것만 통과한다
                    if ((only == null || only.equals(Rules.BINARY)) && !allowed(allow, Rules.BINARY, name, "")) {
                        findings.computeIfAbsent(Rules.BINARY, rule -> new ArrayList<>())
                                .add(name + ":0");
                    }
                    continue;
                }
                List<String> lines = PyText.splitlines(text);
                scanned++;
                boolean isPublic = excluded.stream()
                        .noneMatch(entry -> under(name, entry));
                Map<String, Pattern> rules = new LinkedHashMap<>(Rules.PATTERNS);
                if (isPublic) {
                    rules.put(Rules.PRIVATE_DOC, Rules.PRIVATE_DOC_PATTERN);
                }
                if (wordRule != null && isPublic) {
                    rules.put(Rules.FORBIDDEN_WORD, wordRule);
                }
                // SVG의 경로 데이터(영문 대문자 뒤의 숫자)는 결정 번호와 형식이 같다
                if (isPublic && !name.endsWith(".svg")) {
                    rules.put(Rules.INTERNAL_REF, Rules.INTERNAL_REF_PATTERN);
                }
                if (lock) {
                    rules.keySet()
                            .retainAll(Rules.LOCK_RULES);
                }
                boolean config = Rules.CONFIG_SUFFIXES.stream()
                        .anyMatch(name::endsWith);
                int number = 0;
                for (String line : lines) {
                    number++;
                    // 공개하지 않는 경로의 목록에는 그 경로를 적을 수밖에 없다(주석은 본다)
                    boolean excludeEntry = name.equals(EXCLUDE_FILE) && excluded.contains(PyText.strip(line));
                    for (Map.Entry<String, Pattern> rule : rules.entrySet()) {
                        String ruleName = rule.getKey();
                        if ((only != null && !ruleName.equals(only))
                                || (excludeEntry && ruleName.equals(Rules.INTERNAL_REF))) {
                            continue;
                        }
                        List<MatchResult> matches = findAll(rule.getValue(), line);
                        if (ruleName.equals(Rules.ASSIGNMENT) && config && matches.isEmpty()) {
                            matches = findAll(Rules.PLAIN_ASSIGN, line);
                        }
                        for (MatchResult match : matches) {
                            String found = ruleName.equals(Rules.ASSIGNMENT) ? Rules.group1(match) : match.group();
                            if (Rules.builtinOk(ruleName, match) || siblingDoc(ruleName, name, found, tracked)
                                    || allowed(allow, ruleName, name, found)) {
                                continue;
                            }
                            findings.computeIfAbsent(ruleName, key -> new ArrayList<>())
                                    .add(name + ":" + number);
                        }
                    }
                }
            }
            return report(findings, allow, scanned, words.size(), excluded.size());
        }

        /** private-path: 추적 파일과(범위를 주면) 범위의 커밋이 건드린 파일 가운데 공개 저장소에 있으면 안 되는 경로. */
        private void privatePaths(List<String> names, Map<String, List<String>> findings) {
            List<String> checked = PRIVATE_PATHS.stream()
                    .filter(entry -> !internalRepo || !INTERNAL_REPO_PATHS.contains(entry))
                    .toList();
            List<String> candidates = new ArrayList<>(names);
            String commits = options.commits();
            if (commits != null) {
                candidates.addAll(CommitRange.touchedFiles(root, CommitRange.resolve(root, commits)));
            }
            for (String name : candidates) {
                if (checked.stream()
                        .anyMatch(entry -> under(name, entry))) {
                    findings.computeIfAbsent(Rules.PRIVATE_PATH, key -> new ArrayList<>())
                            .add(name + ":0");
                }
            }
            if (internalRepo) {
                out.println(GuideText
                        .fold("공개하면 안 되는 경로: 내부 저장소라 " + String.join(", ", INTERNAL_REPO_PATHS) + "는 보지 않습니다(나머지 "
                                + String.join(", ", checked) + "는 봅니다)"));
            }
        }

        /** 허용 목록의 주석과 근거 칸에 남은 내부 기록의 참조. 경로와 정규식 칸은 보지 않는다(통과시킬 값이 적혀 있다). */
        private void allowFileRefs(Map<String, List<String>> findings) {
            Path file = root.resolve(ALLOW_FILE);
            if (!Files.isRegularFile(file)) {
                return;
            }
            String text = decode(readBytes(file));
            if (text == null) {
                return;
            }
            int number = 0;
            for (String line : PyText.splitlines(text)) {
                number++;
                String stripped = PyText.strip(line);
                Allow entry = stripped.isEmpty() || stripped.startsWith("#")
                        ? null
                        : loadAllow(List.of(stripped)).getFirst();
                for (MatchResult match : findAll(Rules.INTERNAL_REF_PATTERN, entry == null ? line : entry.reason)) {
                    if (entry == null || !entry.rule.equals(Rules.INTERNAL_REF) || entry.pattern == null
                            || !entry.pattern.matcher(match.group())
                                    .matches()) {
                        findings.computeIfAbsent(Rules.INTERNAL_REF, rule -> new ArrayList<>())
                                .add(ALLOW_FILE + ":" + number);
                    }
                }
            }
        }

        /**
         * internal-ref의 {@code NN-이름.md}가 같은 폴더에 있는 추적 파일이면 공개 문서의 장 파일을 가리키는 링크다(설명서의 {@code 04-deploy.md} 등). 내부 설계
         * 기록이 아니므로 허용 목록 없이 통과한다.
         */
        private static boolean siblingDoc(String rule, String name, String found, Set<String> tracked) {
            if (!rule.equals(Rules.INTERNAL_REF) || !found.endsWith(".md")) {
                return false;
            }
            int slash = name.lastIndexOf('/');
            return tracked.contains(name.substring(0, slash + 1) + found);
        }

        private int report(Map<String, List<String>> findings, List<Allow> allow, int scanned, int wordCount,
                int excludedCount) {
            int total = 0;
            for (String rule : Rules.NAMES) {
                List<String> places = findings.getOrDefault(rule, List.of());
                if (places.isEmpty()) {
                    continue;
                }
                TreeSet<String> unique = new TreeSet<>(PLACE_ORDER);
                unique.addAll(places);
                total += unique.size();
                out.println("== " + rule + ": " + unique.size() + "곳");
                for (String place : unique) {
                    out.println("  " + place);
                }
            }
            if (options.listAllowed()) {
                out.println("== 허용 목록으로 통과한 것");
                for (Allow entry : allow) {
                    out.printf("  %5d  %s | %s | %s%n", entry.used, entry.rule, entry.glob, entry.reason);
                }
            }
            List<Allow> unused = new ArrayList<>();
            for (Allow entry : allow) {
                if (entry.used == 0 && (options.rule() == null || entry.rule.equals(options.rule()))) {
                    unused.add(entry);
                }
            }
            for (Allow entry : unused) {
                out.println("쓰이지 않은 허용 줄(지우세요): " + entry.rule + " | " + entry.glob);
            }
            int passed = 0;
            for (Allow entry : allow) {
                passed += entry.used;
            }
            out.println();
            out.println(GuideText
                    .fold("파일 " + scanned + "개, 금지 단어 " + wordCount + "개, 공개하지 않는 경로 " + excludedCount + "개, 허용으로 통과 "
                            + passed
                            + "곳"));
            if (total > 0 || !unused.isEmpty()) {
                out.println(GuideText.fold("규칙 검사 실패: 확인할 곳 " + total + "곳"
                        + (unused.isEmpty() ? "" : ", 쓰이지 않은 허용 줄 " + unused.size() + "개")));
                out.println(
                        GuideText.fold("고치거나, 일부러 둔 값이면 scripts/public/allow.txt에 근거와 함께 적으세요. 찾은 내용은 여기에 출력하지 않습니다"));
                out.flush();
                return Exit.FAIL;
            }
            out.println("규칙 검사 통과");
            out.flush();
            return Exit.OK;
        }

        private List<String> gitFiles() {
            Path git = Tools.find("git")
                    .orElseThrow(() -> DevToolException.fail("git이 설치되어 있지 않습니다"));
            List<String> command = new ArrayList<>(List.of(git.toString(), "-C", root.toString(), "ls-files", "-z"));
            TreeSet<String> names = new TreeSet<>(PyText.CODE_POINT_ORDER);
            names.addAll(nulSeparated(command));
            if (options.withUntracked()) {
                // 무시하지 않는 새 파일(곧 커밋할 것)까지. 무시된 파일(빌드 산출물, 상태 파일)은 언제나 보지 않는다
                command.addAll(List.of("--others", "--exclude-standard"));
                names.addAll(nulSeparated(command));
            }
            return List.copyOf(names);
        }

        private static List<String> nulSeparated(List<String> command) {
            ProcResult result = Proc.of(command)
                    .stdout(Sink.capture())
                    .stderr(Sink.capture())
                    .run();
            if (!result.ok()) {
                throw DevToolException.fail("git ls-files가 실패했습니다(종료 코드 " + result.exitCode() + "): " + result.stderr()
                        .strip());
            }
            List<String> names = new ArrayList<>();
            for (String name : result.stdout()
                    .split("\0", -1)) {
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
            return names;
        }
    }

    /**
     * 공개 트리인가: 공개하지 않는 경로가 적혀 있고 그 가운데 어느 것도 트리에 없다(내보낸 트리에는 제외 목록의 경로가 모두 빠져 있다).
     *
     * @param names
     *            트리의 파일(저장소 루트에 대한 경로)
     */
    static boolean publicTree(List<String> excluded, List<String> names) {
        return !excluded.isEmpty() && names.stream()
                .noneMatch(name -> excluded.stream()
                        .anyMatch(entry -> under(name, entry)));
    }

    /**
     * 공개 트리를 꺼내기 전에 내부 저장소의 지금 트리에 규칙 검사를 돌린다(gitleaks 없이, {@code build public-tree}). 출력과 종료 코드는 {@code check leaks}의
     * 규칙 검사와 같다. 내보내기는 내부 저장소에서만 하는 일이므로 첫 커밋을 보지 않고 늘 내부 저장소로 본다: 얕은 복제처럼 첫 커밋이 없어도 내보내기를 막지 않는다. 내부 문서 폴더는 제외 목록으로
     * 빠지고, 꺼낸 트리는 {@code check all --public-tree}가 다시 본다.
     *
     * @return 통과 0, 실패 1
     */
    public static int rules(Path root, PrintStream out) {
        return new Scan(root, DEFAULT, out, true).run();
    }

    /**
     * 글에 금지 단어가 있는 줄의 번호(1부터). 단어가 출력에 찍히지 않게 번호만 돌려준다. 목록이 없거나 비면 예외다(단어 없이 통과하지 않는다).
     *
     * @param root
     *            금지 단어 목록이 있는 저장소
     */
    public static List<Integer> forbiddenWordLines(Path root, String text) {
        List<String> words = readConfLines(root.resolve(WORDS_FILE));
        if (words.isEmpty()) {
            throw DevToolException.fail("금지 단어 목록(" + WORDS_FILE + ")이 없거나 비어 있습니다");
        }
        Pattern rule = Rules.forbiddenWords(words);
        List<Integer> found = new ArrayList<>();
        int number = 0;
        for (String line : PyText.splitlines(text)) {
            number++;
            if (rule.matcher(line)
                    .find()) {
                found.add(number);
            }
        }
        return found;
    }

    /** 공개하지 않는 경로({@code scripts/public/exclude.txt}의 줄). 파일이 없으면 빈 목록. */
    public static List<String> excludedPaths(Path root) {
        return readConfLines(root.resolve(EXCLUDE_FILE));
    }

    /** {@code <경로>:<줄>}을 경로(문자 코드 순서), 줄 번호(수) 순서로. */
    static final Comparator<String> PLACE_ORDER = Comparator
            .comparing((String place) -> place.substring(0, place.lastIndexOf(':')), PyText.CODE_POINT_ORDER)
            .thenComparingLong(place -> Long.parseLong(place.substring(place.lastIndexOf(':') + 1)));

    /** 경로가 exclude.txt의 항목(파일, 또는 {@code /}로 끝나는 폴더)이거나 그 아래인가. */
    public static boolean under(String name, String entry) {
        return name.equals(entry) || name.startsWith(stripTrailingSlashes(entry) + "/");
    }

    private static String stripTrailingSlashes(String text) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '/') {
            end--;
        }
        return text.substring(0, end);
    }

    /** 허용 목록의 줄을 읽는다. 칸은 {@code " | "}(앞뒤 빈칸)로 나눈다: 정규식 안의 |와 섞이지 않는다. */
    static List<Allow> loadAllow(List<String> lines) {
        List<Allow> entries = new ArrayList<>();
        for (String line : lines) {
            String[] raw = line.split(Pattern.quote(" | "), 4);
            List<String> parts = new ArrayList<>();
            for (String part : raw) {
                parts.add(PyText.strip(part));
            }
            if (parts.size() != 4 || !Rules.NAMES.contains(parts.get(0)) || parts.get(3)
                    .isEmpty()) {
                throw DevToolException.fail("scripts/public/allow.txt의 줄을 읽을 수 없습니다(규칙 | 경로 | 정규식 | 근거): " + line);
            }
            if (parts.get(0)
                    .equals(Rules.PRIVATE_PATH)) {
                throw DevToolException.fail("private-path는 허용 목록에 적을 수 없습니다(그 경로는 공개 저장소에 두지 않습니다): " + line);
            }
            Pattern pattern;
            try {
                pattern = parts.get(2)
                        .equals("*") ? null : Pattern.compile(parts.get(2), PyText.UNICODE);
            } catch (PatternSyntaxException e) {
                throw DevToolException
                        .fail("scripts/public/allow.txt의 정규식이 잘못되었습니다: " + line + " (" + e.getDescription() + ")");
            }
            entries.add(new Allow(parts.get(0), parts.get(1), pattern, parts.get(3)));
        }
        return entries;
    }

    static boolean allowed(List<Allow> entries, String rule, String path, String text) {
        for (Allow entry : entries) {
            if (entry.rule.equals(rule) && entry.globPattern.matcher(path)
                    .matches()
                    && (entry.pattern == null || entry.pattern.matcher(text)
                            .matches())) {
                entry.used++;
                return true;
            }
        }
        return false;
    }

    private static List<MatchResult> findAll(Pattern pattern, String line) {
        return pattern.matcher(line)
                .results()
                .toList();
    }

    /** UTF-8로 읽은 글. NUL이 있거나 UTF-8이 아니면 null(바이너리). */
    public static @Nullable String decode(byte[] data) {
        for (byte b : data) {
            if (b == 0) {
                return null;
            }
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /** 주석과 빈 줄을 뺀 설정 줄(앞뒤 빈칸을 뗀다). 파일이 없으면 빈 목록. */
    public static List<String> readConfLines(Path path) {
        if (!Files.exists(path)) {
            return List.of();
        }
        String text;
        try {
            text = Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<String> lines = new ArrayList<>();
        for (String line : PyText.splitlines(text)) {
            String stripped = PyText.strip(line);
            if (!stripped.isEmpty() && !PyText.lstrip(line)
                    .startsWith("#")) {
                lines.add(stripped);
            }
        }
        return lines;
    }

    private static String readLink(Path path) {
        try {
            return Files.readSymbolicLink(path)
                    .toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] readBytes(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String baseName(String name) {
        int slash = name.lastIndexOf('/');
        return slash < 0 ? name : name.substring(slash + 1);
    }
}
