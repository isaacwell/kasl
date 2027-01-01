package dev.isaacwell.kasl.newsite;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 새 사이트 생성기의 명령줄.
 *
 * <pre>
 *   java -jar kasl-new-site-&lt;버전&gt;.jar &lt;폴더&gt; [--set 이름=값 …] [--answers &lt;파일&gt;] [--yes] [--kasl-repo &lt;폴더&gt;] [--npm-dir &lt;폴더&gt;] [--no-git]
 *   java -jar kasl-new-site-&lt;버전&gt;.jar --answers-template &lt;파일&gt;
 * </pre>
 *
 * <ul>
 * <li>{@code --answers}: 한 줄에 {@code 이름=값}인 UTF-8 파일({@code #}로 시작하는 줄과 빈 줄은 버린다). 같은 이름을 {@code --set}으로도 주면
 * {@code --set}을 쓴다.</li>
 * <li>{@code --answers-template <파일>}: 모든 질문의 설명·값·기본값을 답변 파일 견본으로 쓰고 끝난다(사이트를 만들지 않는다). 파일이 있으면 덮어쓰지 않는다.</li>
 * <li>Java 패키지는 묻지 않고 본 사이트 도메인에서 만든다({@link SitePackages}). {@code --set package_name=…}으로 주면 그 값을 쓴다.</li>
 * <li>{@code --yes}: 묻지 않고 기본값을 쓴다. 기본값이 없는 값(사이트 코드, 도메인, 운영 주체의 종류 등)이 빠지면 사용법 오류로 멈추고, 빠진 값을 모두 설명과 받는 값까지 알린다.</li>
 * <li>운영 주체의 종류가 {@code public}(공공기관·학교)이면 지원 대상이 아니라는 안내와 근거를 찍고, 아무것도 쓰지 않고 값 검증 오류(4)로 멈춘다. 대화형과 {@code --yes}가
 * 같다.</li>
 * <li>{@code --kasl-repo}: 공개 저장소에 아직 없는 KASL을 받을 Maven 폴더 저장소. 사이트의 {@code gradle.properties}에 {@code kaslRepo}로
 * 적는다.</li>
 * <li>{@code --npm-dir}: npm 패키지 파일({@code isaacwell-kasl-<버전>.tgz})이 있는 폴더. OS의 경로를 받는다(상대 경로는 작업 폴더 기준).</li>
 * <li>{@code --no-git}: git 저장소를 만들지 않는다.</li>
 * </ul>
 *
 * <p>
 * 명령줄 인자의 문자 인코딩({@code sun.jnu.encoding})이 UTF-8이 아니면 {@code java} 명령이 그 인코딩에 없는 글자를 {@code ?}로 바꿔 넘긴다(Windows는 ANSI
 * 코드 페이지, 한국어는 MS949). 그런 환경에서 {@code --set} 값에 {@code ?}나 U+FFFD가 있으면 글자가 바뀐 값일 수 있다. 그 값으로 사이트를 만들지 않도록 값 검증 오류(4)로
 * 멈추고 답변 파일로 주라고 알린다.
 * </p>
 *
 * <p>
 * 질문의 답(표준 입력)은 {@code stdin.encoding}의 문자셋으로 읽는다({@link StdinCharset}). 한국어 Windows 콘솔에서 친 한글은 MS949 바이트로 온다.
 * </p>
 *
 * 종료 코드: 0 만들었다, 2 사용법, 4 값 검증(공공기관·학교 포함), 1 그 밖(대상 폴더가 비어 있지 않음, 쓰기 실패).
 */
public final class NewSiteCli {

    /** 답변 파일 견본을 쓰는 옵션. */
    static final String ANSWERS_TEMPLATE = "--answers-template";

    static final String USAGE = "사용법: kasl-new-site <폴더> [--set 이름=값 …] [--answers <파일>] [--yes] [--kasl-repo <폴더>]"
            + " [--npm-dir <폴더>] [--no-git]\n       kasl-new-site " + ANSWERS_TEMPLATE
            + " <파일>   (모든 질문의 설명·값·기본값을 답변 파일 샘플로 저장합니다)";

    private final InputStream in;
    private final PrintStream out;
    private final PrintStream err;
    private final Path cwd;
    private final BeforeWrite beforeWrite;
    private final String argumentEncoding;
    private final Charset inputCharset;

    /**
     * 질문을 마친 뒤, 파일을 쓰기 전에 하는 일. KASL 저장소의 {@code ./kasl-repo new site}가 이 자리에서 KASL 패키지({@code build/repo}·
     * {@code build/npm})를 만든다. 공개 jar는 아무것도 하지 않는다.
     */
    public interface BeforeWrite {

        /** 아무것도 하지 않는다. */
        BeforeWrite NONE = () -> 0;

        /**
         * 돌린다.
         *
         * @return 종료 코드. 0이 아니면 사이트를 쓰지 않고 그 코드로 끝낸다
         */
        int run();

        /** 이 일이 {@code dir}를 만드는가(그렇다면 "아직 없습니다" 알림을 찍지 않는다). */
        default boolean fills(Path dir) {
            return false;
        }
    }

    public NewSiteCli(InputStream in, PrintStream out, PrintStream err, Path cwd) {
        this(in, out, err, cwd, BeforeWrite.NONE);
    }

    public NewSiteCli(InputStream in, PrintStream out, PrintStream err, Path cwd, BeforeWrite beforeWrite) {
        this(in, out, err, cwd, beforeWrite, System.getProperty("sun.jnu.encoding", "UTF-8"), StdinCharset.current());
    }

    /**
     * 테스트용: 명령줄 인자와 표준 입력의 문자 인코딩을 준다.
     *
     * @param argumentEncoding
     *            {@code java} 명령이 명령줄 인자를 바꾼 인코딩({@code sun.jnu.encoding}의 값)
     * @param inputCharset
     *            질문의 답을 읽을 표준 입력의 문자셋({@link StdinCharset})
     */
    NewSiteCli(InputStream in, PrintStream out, PrintStream err, Path cwd, BeforeWrite beforeWrite,
            String argumentEncoding, Charset inputCharset) {
        this.in = in;
        this.out = out;
        this.err = err;
        this.cwd = cwd;
        this.beforeWrite = beforeWrite;
        this.argumentEncoding = argumentEncoding;
        this.inputCharset = inputCharset;
    }

    public static void main(String[] args) {
        int code = new NewSiteCli(System.in, System.out, System.err, Path.of("")
                .toAbsolutePath()).run(List.of(args), KaslNewSiteVersion.current());
        System.exit(code);
    }

    /** 해석한 인자. */
    record Arguments(Path target, Map<String, String> given, boolean yes, @Nullable Path kaslRepo,
            @Nullable Path npmDir, boolean git) {
    }

    /**
     * 돌린다.
     *
     * @param version
     *            만드는 사이트의 KASL 버전(이 jar의 버전). null이면 버전을 알 수 없어 멈춘다
     * @return 종료 코드
     */
    public int run(List<String> args, @Nullable String version) {
        try {
            if (args.contains("-h") || args.contains("--help")) {
                out.println(GuideText.fold(USAGE));
                return 0;
            }
            int template = args.indexOf(ANSWERS_TEMPLATE);
            if (template >= 0) {
                String file = value(args, template + 1, ANSWERS_TEMPLATE);
                if (args.size() != 2) {
                    throw NewSiteException.usage(ANSWERS_TEMPLATE + "는 파일 하나만 받고 다른 인자와 함께 사용하지 않습니다(사이트는 만들지 않습니다)");
                }
                return writeAnswersTemplate(absolute(file));
            }
            Arguments parsed = parse(args);
            if (version == null) {
                throw NewSiteException.fail("이 생성기의 KASL 버전을 알 수 없습니다(빌드한 jar로 실행하세요)");
            }
            return create(parsed, version);
        } catch (NewSiteException e) {
            err.println(GuideText.fold("오류: " + e.getMessage()));
            if (e.exitCode() == NewSiteException.USAGE) {
                err.println(GuideText.fold(USAGE));
            }
            return e.exitCode();
        } catch (TemplateException e) {
            err.println("오류: 템플릿 원본이 틀렸습니다: " + e.getMessage());
            return NewSiteException.FAIL;
        } catch (IOException | UncheckedIOException e) {
            err.println("오류: " + e.getMessage());
            return NewSiteException.FAIL;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            err.println("오류: 중단되었습니다");
            return NewSiteException.FAIL;
        }
    }

    private int create(Arguments parsed, String version) throws IOException, InterruptedException {
        Path target = parsed.target();
        SiteWriter.requireEmpty(target);
        Map<String, String> given = new LinkedHashMap<>(parsed.given());
        if (parsed.npmDir() != null) {
            given.put(SiteQuestions.KASL_NPM_DIR, parsed.npmDir()
                    .toString());
            if (!Files.isDirectory(parsed.npmDir()) && !beforeWrite.fills(parsed.npmDir())) {
                err.println(new GuideText().line("알림: npm 패키지 파일 폴더가 아직 없습니다.")
                        .item("폴더", parsed.npmDir()
                                .toString())
                        .text("사이트의 프론트 의존성을 설치하기 전에 만들어야 합니다."));
            }
        }
        String kaslRepo = null;
        if (parsed.kaslRepo() != null) {
            kaslRepo = parsed.kaslRepo()
                    .toUri()
                    .toString();
            if (!Files.isDirectory(parsed.kaslRepo()) && !beforeWrite.fills(parsed.kaslRepo())) {
                err.println(new GuideText().line("알림: KASL 폴더 저장소가 아직 없습니다.")
                        .item("폴더", parsed.kaslRepo()
                                .toString())
                        .text("사이트를 빌드하기 전에 만들어야 합니다."));
            }
        }
        Map<String, String> answers = SiteQuestions.resolve(given, parsed.yes() ? null : new ConsolePrompter());
        SiteRequest request = SiteRequest.of(answers, version, kaslRepo);
        int prepared = beforeWrite.run();
        if (prepared != 0) {
            return prepared;
        }
        List<SiteFile> files = SiteGenerator.generate(request);
        SiteWriter.write(target, files);
        SiteInit.Result init = SiteInit.apply(target, request.adminPath(), request.adminUsername());
        out.println(new GuideText().blank()
                .line("새 사이트를 만들었습니다 (파일 " + files.size() + "개, KASL " + version + ")")
                .item("폴더", target.toString()));
        if (parsed.yes() && !given.containsKey(SiteQuestions.PACKAGE_NAME)) {
            // 대화형은 도메인을 받은 직후 알렸다. 묻지 않는 실행은 여기서 알린다
            for (String notice : SitePackages.fromDomain(request.siteDomain(), request.siteCode())
                    .commandNotices()) {
                out.println(GuideText.fold(notice));
            }
        }
        if (init.adminPathGenerated() || init.adminUsernameGenerated()) {
            out.println(new GuideText().blank()
                    .line("관리자 주소와 첫 관리자 아이디를 이 PC에서 무작위로 정했습니다.")
                    .item("기재된 곳", "kasl.admin (backend/src/main/resources/application.yaml)"));
        }
        if (parsed.git()) {
            SiteWriter.GitInit git = SiteWriter.gitInit(target, files, out);
            if (git == SiteWriter.GitInit.DONE) {
                out.println(new GuideText().blank()
                        .line("git 저장소를 만들고 파일을 스테이징했습니다(git add).")
                        .text("첫 커밋은 README.md의 \"처음 한 번\"을 마친 뒤에 하세요."));
            } else {
                err.println(noRepositoryNotice(git, SiteWriter.posix(target)));
            }
        } else if (!SiteWriter.posix(target)) {
            err.println(new GuideText().line("알림: 이 파일 시스템에는 실행 비트가 없습니다. git add 뒤에 아래 명령을 실행하세요.")
                    .command("git update-index --chmod=+x gradlew kasl"));
        }
        out.println(new GuideText().blank()
                .line("이어서 할 일")
                .text("README.md의 \"처음 한 번\"을 차례로 하세요.")
                .blank());
        out.println(infraNextStep(request));
        out.println();
        out.println(ciNextStep(request));
        out.println();
        for (String line : LegalQuestionTexts.nextSteps(request)) {
            out.println(line);
        }
        return 0;
    }

    /** git 저장소를 만들지 못했을 때의 알림. */
    static String noRepositoryNotice(SiteWriter.GitInit result, boolean posix) {
        String reason = result == SiteWriter.GitInit.NO_GIT ? "git이 없어" : "git init이 실패해(위의 git 출력을 확인하세요)";
        GuideText notice = new GuideText().line("알림: " + reason + " 저장소를 만들지 않았습니다.")
                .text("나중에 아래 명령을 차례로 실행하세요.")
                .command("git init")
                .command("git add --all");
        if (!posix) {
            notice.command("git update-index --chmod=+x gradlew kasl");
        }
        return notice.toString();
    }

    private int writeAnswersTemplate(Path file) throws IOException {
        try {
            // 있는 파일은 덮어쓰지 않는다: 확인과 만들기를 한 번에 한다
            Files.writeString(file, SiteQuestions.answersTemplate(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE);
        } catch (FileAlreadyExistsException e) {
            throw NewSiteException.fail("파일이 이미 있습니다(덮어쓰지 않습니다): " + file);
        }
        out.println(new GuideText().line("답변 파일 샘플을 만들었습니다.")
                .item("파일", file.toString())
                .blank()
                .text("값을 채우고 줄 맨 앞의 #을 삭제한 뒤(#이 있는 줄은 읽지 않습니다) 새 사이트를 만들 때 아래 옵션을 붙입니다.")
                .command("--answers " + file + " --yes"));
        return 0;
    }

    /** 권장 인프라의 구성에 따른 다음 할 일. */
    static String infraNextStep(SiteRequest request) {
        if (request.recommendedInfra()) {
            return new GuideText().line("운영 서버: 권장 인프라를 사용합니다 (kaslInfra=recommended)")
                    .text("deploy/site.conf를 만들었습니다. 자체 장비나 외부 DB를 사용하면 그 파일의 역할 스위치를 수정하세요.")
                    .item("site.conf 확인", "./kasl ops check site-conf")
                    .item("서버 등록", "./kasl ops add server <별칭>")
                    .toString();
        }
        return new GuideText().line("운영 서버: 권장 인프라를 사용하지 않습니다 (kaslInfra=none)")
                .text("운영 서버와 배포는 자체 방식으로 갖추세요.")
                .text("앱에 필요한 조건과 법적 의무는 KASL 문서의 \"운영 환경 조건\"에 있습니다.")
                .command("docs/environment/README.md")
                .toString();
    }

    /** 고른 CI에 따른 다음 할 일. */
    static String ciNextStep(SiteRequest request) {
        return switch (request.ci()) {
            case GITHUB ->
                new GuideText().line("CI: GitHub Actions를 사용합니다 (kaslCi=github)")
                        .item("만든 파일", ".github/workflows/ci.yml")
                        .text("GitHub이 제공하는 러너(ubuntu-24.04)에서 main push와 pull request마다 ./kasl check all의 단계를 실행합니다.")
                        .text("비공개 저장소는 사용 시간에 따라 요금이 발생할 수 있습니다.")
                        .toString();
            case FORGEJO ->
                new GuideText().line("CI: Forgejo Actions를 사용합니다 (kaslCi=forgejo)")
                        .item("만든 파일", ".forgejo/workflows/ci.yml")
                        .item("", ".forgejo/actionlint.yaml")
                        .text("직접 운영하는 러너(라벨 docker)에 JDK 25, Node.js, uv, tar와 루트 없는 Podman 소켓이 있어야 합니다.")
                        .toString();
            case NONE -> new GuideText().line("CI: KASL이 만든 CI 파일이 없습니다 (kaslCi=none)")
                    .text("직접 둔 CI가 없다면 push 전에 아래 명령을 실행하세요.")
                    .command("./kasl check all")
                    .text("나중에 CI를 두려면 gradle.properties의 kaslCi를 수정한 뒤 아래 명령을 실행합니다.")
                    .command("./kasl upgrade")
                    .toString();
        };
    }

    Arguments parse(List<String> args) throws IOException {
        Path target = null;
        Map<String, String> fromFile = new LinkedHashMap<>();
        Map<String, String> fromSet = new LinkedHashMap<>();
        boolean yes = false;
        boolean git = true;
        Path kaslRepo = null;
        Path npmDir = null;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--yes", "-y" -> yes = true;
                case "--no-git" -> git = false;
                case "--set" -> addSetPair(fromSet, value(args, ++i, arg));
                case "--answers" -> fromFile.putAll(readAnswers(cwd.resolve(value(args, ++i, arg))));
                case "--kasl-repo" -> kaslRepo = absolute(value(args, ++i, arg));
                case "--npm-dir" -> npmDir = absolute(value(args, ++i, arg));
                default -> {
                    if (arg.startsWith("--set=")) {
                        addSetPair(fromSet, arg.substring("--set=".length()));
                    } else if (arg.startsWith("-")) {
                        throw NewSiteException.usage("모르는 옵션: " + arg);
                    } else if (target == null) {
                        target = absolute(arg);
                    } else {
                        throw NewSiteException.usage("폴더는 하나만 지정하세요: " + arg);
                    }
                }
            }
        }
        if (target == null) {
            throw NewSiteException.usage("만들 폴더를 지정하세요");
        }
        Map<String, String> given = new LinkedHashMap<>(fromFile);
        given.putAll(fromSet);
        return new Arguments(target, given, yes, kaslRepo, npmDir, git);
    }

    private Path absolute(String path) {
        return cwd.resolve(path)
                .toAbsolutePath()
                .normalize();
    }

    private static String value(List<String> args, int index, String option) {
        if (index >= args.size()) {
            throw NewSiteException.usage(option + "에 값이 없습니다");
        }
        return args.get(index);
    }

    /** {@code --set}의 값. 명령줄에서 바뀌었을 수 있는 값은 받지 않는다(클래스 설명). */
    private void addSetPair(Map<String, String> into, String pair) {
        addPair(into, pair);
        int separator = pair.indexOf('=');
        String value = pair.substring(separator + 1);
        if (!utf8Arguments() && (value.indexOf('?') >= 0 || value.indexOf('\uFFFD') >= 0)) {
            throw NewSiteException.invalid("--set " + pair.substring(0, separator) + "의 값에 '?'가 있습니다. 명령줄은 "
                    + argumentEncoding + " 인코딩으로 전달되어 그 인코딩에 없는 글자가 '?'로 바뀌었을 수 있습니다."
                    + " 이 값은 UTF-8 답변 파일로 주세요(한 줄에 이름=값, --answers <파일>)");
        }
    }

    private boolean utf8Arguments() {
        try {
            return Charset.forName(argumentEncoding)
                    .equals(StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void addPair(Map<String, String> into, String pair) {
        int separator = pair.indexOf('=');
        if (separator <= 0) {
            throw NewSiteException.usage("--set은 이름=값 모양입니다: " + pair);
        }
        into.put(pair.substring(0, separator), pair.substring(separator + 1));
    }

    /** 답변 파일: 한 줄에 {@code 이름=값}. {@code #}로 시작하는 줄과 빈 줄은 버리고, 줄 끝의 CR은 뗀다. */
    static Map<String, String> readAnswers(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw NewSiteException.usage("답변 파일이 없습니다: " + file);
        }
        Map<String, String> answers = new LinkedHashMap<>();
        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.isBlank() || line.stripLeading()
                    .startsWith("#")) {
                continue;
            }
            addPair(answers, line);
        }
        return answers;
    }

    /** 표준 입력으로 묻는다. 답은 표준 입력의 문자셋으로 읽는다(한국어 Windows 콘솔은 MS949, {@link StdinCharset}). */
    private final class ConsolePrompter implements SiteQuestions.Prompter {

        private final BufferedReader reader = new BufferedReader(new InputStreamReader(in, inputCharset));

        @Override
        public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
            out.println();
            out.println(QuestionText.help(question));
            String hint = defaultValue != null ? " [" + defaultValue + "]" : question.secret() ? " [비우면 무작위]" : "";
            out.print(question.name() + hint + ": ");
            out.flush();
            try {
                String line = reader.readLine();
                return line == null ? null : line.strip();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public void error(SiteQuestion question, String message) {
            err.println(GuideText.fold("  " + message));
        }

        @Override
        public void skipped(String notice) {
            out.println(GuideText.fold(notice));
        }
    }
}
