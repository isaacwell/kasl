package dev.isaacwell.kasl.devtools.release;

import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.SiteCiSetting;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeGate;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeNotes;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 운영에 쓰는 이미지를 만들고, 검사하고, 운영자 PC의 Podman에 올린다. 릴리스 빌드 VM과 운영자 PC에서 사람이 직접 실행한다. 안내는
 * {@code docs/site-guide/release-deploy.md}에 있다.
 *
 * <p>
 * CI가 만든 이미지는 운영에 쓰지 않는다. 배포할 커밋을 릴리스 빌드 VM(깨끗한 이미지에서 새로 만든 VM)에서 다시 빌드해 운영자가 직접 배포한다.
 *
 * <pre>
 *   ./kasl release build &lt;태그&gt;            [릴리스 빌드 VM] 태그한 커밋을 다시 빌드해 앱 이미지 파일, 실행 jar, (확장이 더한 이미지), 기록 파일을 만듭니다
 *   ./kasl release scan &lt;이미지 파일&gt;      [릴리스 빌드 VM] 만든 이미지들과 화면 패키지(npm)를 trivy 컨테이너로 검사합니다(check image와 같다)
 *   ./kasl release verify &lt;이미지 파일&gt;    [어디서나] 이미지 파일들(과 옮겼으면 jar)이 기록 파일의 체크섬과 같은지 확인합니다
 *   ./kasl release load &lt;이미지 파일&gt;      [운영자 PC] 체크섬을 확인하고 Podman에 올린 뒤, 이미지 id가 기록과 같은지 본다(리눅스·macOS·Windows)
 * </pre>
 *
 * <ul>
 * <li>사이트 코드는 {@code application.yaml}의 {@code kasl.site.code}다({@link SiteCode}. 배포 템플릿 {@code deploy/}는 보지 않는다).
 * <li>실행 jar: 이미지에 넣은 jar를 {@code <사이트>-<버전>.jar}로 이미지 파일 곁에 남기고 기록에 이름과 체크섬을 적는다. 컨테이너 없이 배포하는 곳이 쓴다.
 * <li>확장({@link ReleaseExtension}): 클래스패스의 확장이 이미지를 더한다. 권장 인프라의 개발 도구가 pgaudit이 든 DB 이미지를 더한다. 확장이 없으면 앱 이미지와 jar만
 * 만든다.
 * <li>앱 이미지의 Containerfile은 KASL 기본값(리소스)이다. 사이트 루트에 {@code Containerfile}이 있으면 그것을 쓰고 경고하며 기록에
 * {@code CONTAINERFILE=site}로 남긴다(기본값이면 {@code kasl}). 빌드 문맥은 실행 jar 하나만 든 임시 폴더다.
 * <li>차례: ① 배포할 커밋(태그)의 CI 결과가 통과인지 확인 ② 릴리스 빌드 VM에서 {@code release build v1.4.0} →
 * {@code release scan release/<사이트>-1.4.0.tar} ③ 이미지 파일들과 SBOM, {@code .release} 파일을 운영자 PC로 옮긴다 ④ 운영자 PC에서
 * {@code release load <사이트>-1.4.0.tar} → 확장이 안내하는 다음 명령. ②의 build는 컴파일, 포맷 검사, 프론트 빌드, 실행 jar 만들기까지만 하고 테스트는 돌리지 않는다.
 * <li>CI 결과(차례 ①)는 사이트의 {@code kaslCi}에 따라 다르다. github·forgejo는 그 CI의 결과를 사람이 확인한다. {@code none}이면 확인할 CI 결과가 없으므로 긴
 * 빌드에 앞서(작업 트리·태그 확인 직후) "이 커밋에서 {@code ./kasl check all --strict}(또는 직접 둔 CI)가 통과했는가"를 묻는다. 묻지 않는 실행은
 * {@code --checks-passed}를 준다. 이것은 실행한 사람의 자기 확인이고 검증이 아니다(릴리스 빌드 VM에는 컨테이너 소켓이 없어 테스트를 직접 돌리지 않는다).
 * <li>기록 파일(이름=값)에 적는 것. 비밀 값은 없다.
 * <ul>
 * <li>사이트, 태그, 커밋, 이미지 이름·id, CPU 종류, 만든 시각
 * <li>검사용 건너뛰기를 썼는지({@code DIRTY}, {@code SKIP_BUILD}), 프론트 의존성을 새로 설치했는지({@code FRONTEND_CLEAN})
 * <li>사이트의 CI({@code CI=<kaslCi>}). {@code none}이면 위 확인을 받았다는 {@code CHECKS_CONFIRMED=1}도 적는다
 * <li>이미지 파일의 sha256, 실행 jar의 이름·sha256, 앱 Containerfile의 출처
 * <li>SBOM의 파일 이름과 체크섬({@code SBOM_<종류>}, {@code SBOM_<종류>_SHA256}), 이미지 SBOM을 건너뛰었는지({@code SKIP_IMAGE_SBOM}). 백엔드·프론트
 * SBOM은 실행 jar에서 꺼내고 이미지 SBOM은 trivy 컨테이너로 만든다
 * <li>끝에 확장이 더한 줄
 * </ul>
 * <li>build는 남아 있는 {@code frontend/node_modules}·{@code frontend/dist}를 지우고 프론트를 새로 설치한다.
 * <li>load는 검사용 릴리스를 거부한다({@link ReleaseRecord#testBuild()}).
 * <li>기록 파일에는 서명이 없다: 옮기는 경로를 믿는다는 전제다. 체크섬은 옮기다 깨진 것을 잡을 뿐 바꿔치기를 막지 못한다.
 * <li>환경 변수(build): {@code KASL_RELEASE_DIR}(기본 {@code release}, 사이트 루트에 대해), {@code KASL_IMAGE_PLATFORM}(기본
 * {@code linux/amd64}), {@code KASL_RELEASE_SKIP_BUILD=1}(검사용), {@code KASL_RELEASE_ALLOW_DIRTY=1}(검사용),
 * {@code KASL_RELEASE_SKIP_IMAGE_SBOM=1}(이미지 SBOM을 건너뛴다, 검사용). 환경 변수(load): {@code KASL_RELEASES_DIR}(기록과 SBOM의 보관소,
 * {@link ReleaseStore}), {@code KASL_RELEASE_ALLOW_TEST_BUILD=1}(검사용 릴리스도 올린다. KASL의 템플릿 검사만 쓴다).
 * <li>scan·verify·load의 이미지 파일은 작업 폴더에 대해 푼다.
 * <li>종료 코드: 0, 1({@code 오류: …}), 2(사용법). Gradle·podman·trivy가 실패하면 그 종료 코드. trivy는 다이제스트로 고정한 컨테이너로 돈다({@link Trivy}).
 * </ul>
 */
public final class ReleaseCommand implements CommandAction {

    /** 커밋하는 생성 파일의 폴더(릴리스 빌드 뒤에 바뀌지 않았는지 본다). */
    static final String GENERATED_DIR = "frontend/src/generated";

    static final String USAGE = """
            사용법: ./kasl release build <태그> [--checks-passed]  [릴리스 빌드 VM] 태그한 커밋을 다시 빌드해 이미지 파일, 실행 jar, 기록 파일을 만듭니다
                   ./kasl release scan <이미지 파일>       [릴리스 빌드 VM] 만든 이미지들과 화면 패키지의 취약점을 검사합니다
                   ./kasl release verify <이미지 파일>     [어디서나] 이미지 파일들이 기록 파일의 체크섬과 같은지 확인합니다
                   ./kasl release load <이미지 파일>       [운영자 PC] 체크섬을 확인하고 Podman으로 불러옵니다
              KASL이 만든 CI가 없는 사이트(kaslCi=none)는 build가 빌드 전에 이 커밋에서 ./kasl check all --strict(또는 직접 둔 CI)가
              통과했는지 묻습니다. --checks-passed는 묻지 않고 통과했다고 답합니다. 실행한 사람의 확인일 뿐 검증이 아닙니다""";

    static final Pattern TAG = Pattern.compile("v[0-9]+\\.[0-9]+\\.[0-9]+([.-][A-Za-z0-9.]+)?");

    static final Pattern SITE = Pattern.compile("[a-z][a-z0-9]{0,30}");

    private static final DateTimeFormatter BUILT_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(ZoneOffset.UTC);

    private final Containers containers;
    private final List<ReleaseExtension> extensions;
    private final Supplier<List<UpgradeNotes>> upgradeNotes;
    private final ChecksQuestion checksQuestion;

    /** {@code kaslCi=none} 사이트의 검사 통과 확인을 묻는다(테스트가 바꿔 끼운다). */
    interface ChecksQuestion {

        /**
         * 묻고 답을 받는다. 통과했다고 답하지 않으면 던진다.
         *
         * @throws DevToolException
         *             그만둘 때
         */
        void ask(Context context);

        /** 터미널이면 묻고, 아니면 {@code --checks-passed}를 안내하며 멈춘다. */
        ChecksQuestion TERMINAL = context -> {
            if (!Confirm.isTerminal()) {
                throw ReleaseRecord
                        .die("이 사이트는 KASL이 만든 CI가 없습니다(kaslCi=none). 이 커밋에서 ./kasl check all --strict(또는 직접 둔 CI)가"
                                + " 통과했으면 --checks-passed를 주세요(표준 입력이 터미널이 아닙니다)");
            }
            context.err()
                    .print(CHECKS_PROMPT);
            context.err()
                    .flush();
            String answer = Confirm.readAnswer(new FileInputStream(FileDescriptor.in));
            if (!"y".equals(answer) && !"Y".equals(answer)) {
                throw ReleaseRecord.die("검사가 통과했다고 답하지 않아 그만둡니다. ./kasl check all --strict를 통과한 뒤 다시 실행하세요");
            }
        };
    }

    /** {@code kaslCi=none} 사이트에 묻는 글. */
    static final String CHECKS_PROMPT = "이 사이트는 KASL이 만든 CI가 없습니다(kaslCi=none). 이 커밋(태그)에서 ./kasl check all --strict"
            + "(또는 직접 둔 CI)가 통과했습니까? [y/N] ";

    /** 묻지 않는 실행에서 검사 통과를 답하는 옵션. */
    static final String CHECKS_PASSED = "--checks-passed";

    public ReleaseCommand() {
        this(Containers.podman(), loadExtensions());
    }

    /** 이미지 도구와 확장을 바꿔 끼운다(테스트, 확장의 테스트). */
    public ReleaseCommand(Containers containers, List<ReleaseExtension> extensions) {
        this(containers, extensions, UpgradeGate::bundled);
    }

    /** 업그레이드 안내도 바꿔 끼운다(테스트: 이 도구에 든 안내에 필수 항목이 없을 때 거부를 확인한다). */
    ReleaseCommand(Containers containers, List<ReleaseExtension> extensions,
            Supplier<List<UpgradeNotes>> upgradeNotes) {
        this(containers, extensions, upgradeNotes, ChecksQuestion.TERMINAL);
    }

    /** 검사 통과 확인의 물음도 바꿔 끼운다(테스트). */
    ReleaseCommand(Containers containers, List<ReleaseExtension> extensions,
            Supplier<List<UpgradeNotes>> upgradeNotes, ChecksQuestion checksQuestion) {
        this.containers = containers;
        this.extensions = List.copyOf(extensions);
        this.upgradeNotes = upgradeNotes;
        this.checksQuestion = checksQuestion;
    }

    /** 등록할 경로: {@code release build|scan|verify|load}. 하위 명령은 고정 인자로 넘긴다. */
    public static List<Command> commands() {
        ReleaseCommand release = new ReleaseCommand();
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        return List.of(
                new Alias("release build", release, List.of("build"), "태그한 커밋을 다시 빌드해 운영 이미지 파일과 기록을 만듭니다(릴리스 빌드 VM)",
                        USAGE, Section.RELEASE, site),
                new Alias("release scan", release, List.of("scan"), "만든 운영 이미지들과 화면 패키지의 취약점을 검사합니다(릴리스 빌드 VM)", USAGE,
                        Section.RELEASE, site),
                new Alias("release verify", release, List.of("verify"), "이미지 파일들이 기록 파일의 체크섬과 같은지 확인합니다", USAGE,
                        Section.RELEASE, site),
                new Alias("release load", release, List.of("load"), "체크섬을 확인하고 운영 이미지를 Podman으로 불러옵니다(운영자 PC)", USAGE,
                        Section.RELEASE, site));
    }

    /** 클래스패스의 확장({@code ServiceLoader}). 이름 순이다. */
    public static List<ReleaseExtension> loadExtensions() {
        List<ReleaseExtension> found = new ArrayList<>();
        ServiceLoader.load(ReleaseExtension.class, ReleaseCommand.class.getClassLoader())
                .forEach(found::add);
        found.sort((a, b) -> a.name()
                .compareTo(b.name()));
        return found;
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        if (!args.isEmpty() && args.getFirst()
                .equals("build")) {
            List<String> rest = new ArrayList<>(args.subList(1, args.size()));
            boolean checksPassed = rest.remove(CHECKS_PASSED);
            if (rest.size() != 1 || rest.contains(CHECKS_PASSED)) {
                throw DevToolException.usage(USAGE);
            }
            return build(context, rest.getFirst(), checksPassed);
        }
        if (args.size() != 2) {
            throw DevToolException.usage(USAGE);
        }
        String argument = args.get(1);
        return switch (args.getFirst()) {
            case "scan" -> scan(context, record(context, argument));
            case "verify" -> {
                verify(record(context, argument), context.out());
                yield Exit.OK;
            }
            case "load" -> load(context, record(context, argument));
            default -> throw DevToolException.usage(USAGE);
        };
    }

    /**
     * 빌드가 커밋하는 생성 파일({@value #GENERATED_DIR})을 다시 썼으면 멈춘다. 시작할 때 작업 트리가 깨끗했으므로 그 폴더의 변경은 이 빌드가 만든 것이다: 커밋된 파일이
     * 원본(application.yaml)과 어긋난 채로 태그했다는 뜻이다. 릴리스 빌드는 테스트를 돌리지 않아 API 타입은 다시 만들지 않으므로 여기서는 {@code build-settings.ts}만
     * 걸린다(API 타입은 같은 커밋의 CI가 본다). 작업 트리 확인을 건너뛰는 {@code KASL_RELEASE_ALLOW_DIRTY}면 이것도 건너뛰고 알린다.
     */
    static void requireGeneratedCommitted(Context context, Path root, boolean allowDirty) {
        if (allowDirty) {
            context.out()
                    .println(GuideText.fold(
                            "KASL_RELEASE_ALLOW_DIRTY: 커밋된 생성 파일(" + GENERATED_DIR + ")이 다시 만든 것과 같은지 확인하지 않았습니다"));
            return;
        }
        ProcResult status = git(root, "status", "--porcelain", "--", GENERATED_DIR);
        if (!status.ok()) {
            throw ReleaseRecord.die("git status를 읽지 못했습니다");
        }
        List<String> changed = status.out()
                .lines()
                // 작업 트리 쪽 상태(둘째 글자)만 본다: 빌드가 쓴 것은 색인에 올라가지 않는다
                .filter(line -> line.length() > 3 && line.charAt(1) != ' ')
                .map(line -> line.substring(3))
                .toList();
        if (!changed.isEmpty()) {
            throw ReleaseRecord.die("커밋된 생성 파일이 다시 만든 것과 다릅니다: " + String.join(", ", changed)
                    + ". ./kasl build 뒤 커밋하세요");
        }
    }

    private static ReleaseRecord record(Context context, String argument) {
        return new ReleaseRecord(context.cwd()
                .resolve(argument), argument);
    }

    // ---- build ----

    private int build(Context context, String tag, boolean checksPassed) throws IOException {
        if (!TAG.matcher(tag)
                .matches()) {
            throw ReleaseRecord.die("태그의 모양이 틀렸습니다(예: v1.4.0): " + tag);
        }
        Path root = context.root();
        PrintStream out = context.out();
        if (!containers.available()) {
            throw ReleaseRecord.die("도구가 없습니다: podman");
        }
        if (!Tools.has("git")) {
            throw ReleaseRecord.die("도구가 없습니다: git");
        }
        String readSite = SiteCode.read(root);
        String site = readSite == null ? "" : readSite;
        if (!SITE.matcher(site)
                .matches()) {
            throw ReleaseRecord.die(SiteCode.APPLICATION_YAML + "의 " + SiteCode.KEY + "를 읽을 수 없습니다");
        }
        // 올린 KASL 버전의 업그레이드 안내에 남은 필수 항목이 있으면 만들지 않는다
        List<String> pending;
        try {
            pending = UpgradeGate.pendingRequired(root, upgradeNotes.get());
        } catch (IllegalStateException e) {
            throw ReleaseRecord.die(String.valueOf(e.getMessage()));
        }
        if (!pending.isEmpty()) {
            pending.forEach(context.err()::println);
            throw ReleaseRecord.die("업그레이드 안내의 필수 항목이 남았습니다: ./kasl upgrade");
        }
        boolean allowDirty = context.flag("KASL_RELEASE_ALLOW_DIRTY");
        boolean skipBuild = context.flag("KASL_RELEASE_SKIP_BUILD");
        if (!allowDirty) {
            // 태그한 커밋 그대로여야 한다: 작업 트리에 다른 것이 섞이면 무엇을 배포했는지 알 수 없다
            ProcResult status = git(root, "status", "--porcelain");
            if (!status.ok() || !status.out()
                    .isEmpty()) {
                throw ReleaseRecord.die("작업 트리가 깨끗하지 않습니다. 태그를 새로 받아 빌드하세요");
            }
            ProcResult head = git(root, "rev-parse", "HEAD");
            ProcResult tagged = git(root, "rev-parse", tag + "^{commit}");
            if (!head.ok() || !tagged.ok() || !head.out()
                    .equals(tagged.out())) {
                throw ReleaseRecord.die("현재 커밋이 태그 " + tag + " 와 다릅니다(git checkout " + tag + ")");
            }
        }
        // 같은 커밋의 검사 결과: CI가 없는 사이트는 긴 빌드에 앞서 사람의 확인을 받는다(자기 확인이고 검증이 아니다)
        String ci = SiteCiSetting.requireValue(root);
        boolean noCi = ci.equals(SiteCiSetting.NONE);
        if (noCi) {
            if (checksPassed) {
                out.println(GuideText.fold("--checks-passed: 이 커밋에서 검사가 통과했다고 답했습니다(기록에 CHECKS_CONFIRMED=1)"));
            } else {
                checksQuestion.ask(context);
            }
        } else if (checksPassed) {
            out.println(GuideText.fold("--checks-passed: kaslCi=" + ci + " 사이트는 묻지 않습니다(같은 커밋의 CI 결과를 확인하세요)"));
        }
        ProcResult head = git(root, "rev-parse", "HEAD");
        String commit = head.ok() ? head.out() : "unknown";
        // 프론트 의존성은 잠금 파일대로 새로 설치한 것만 쓴다: frontend/node_modules는 git이 보지 않는 폴더라
        // "작업 트리가 깨끗하다"는 확인을 지나가고, 남아 있으면 Gradle이 설치(npm ci)를 건너뛸 수 있다.
        // 남은 것은 지우고 기록에 남긴다(FRONTEND_CLEAN=1: 이 빌드가 새로 설치했다)
        String frontendClean = "0";
        if (!skipBuild) {
            Path nodeModules = root.resolve("frontend/node_modules");
            Path dist = root.resolve("frontend/dist");
            if (Files.exists(nodeModules) || Files.exists(dist)) {
                out.println(GuideText.fold("남아 있는 frontend/node_modules·frontend/dist를 삭제합니다(릴리스는 깨끗한 설치로만 만듭니다)"));
                out.flush();
                FileOps.deleteRecursively(nodeModules);
                FileOps.deleteRecursively(dist);
            }
            // CI의 결과물과 캐시를 가져오지 않는다. 컨테이너 소켓을 쓰는 테스트는 돌리지 않는다(같은 커밋의 CI 결과를 확인한다)
            // 릴리스 태그와 커밋은 jar의 릴리스 정보(META-INF/kasl/release.properties)에 들어가 관리자 화면의 버전 정보가 된다
            ProcResult current = git(root, "rev-parse", "HEAD");
            Containers.orExit(Proc.of(Tools.gradlew(root)
                    .toString(), "clean", "bootJar", "spotlessCheck", "--no-daemon", "--no-build-cache",
                    "-Pkasl.release.tag=" + tag, "-Pkasl.release.commit=" + (current.ok() ? current.out() : "unknown"))
                    .dir(root)
                    .run());
            if (!Files.isDirectory(nodeModules)) {
                throw ReleaseRecord.die("빌드 뒤에 frontend/node_modules가 없습니다(프론트 설치가 돌지 않았습니다)");
            }
            frontendClean = "1";
            requireGeneratedCommitted(context, root, allowDirty);
        }
        List<String> jars = AppImage.executableJars(root);
        if (jars.size() != 1) {
            throw ReleaseRecord.die("실행 jar가 하나가 아닙니다: " + AppImage.describe(jars));
        }
        String jar = jars.getFirst();
        // 프론트 산출물이 jar에 들어 있어야 한다: 없으면 운영 환경의 앱이 시작하지 않는다
        String missing = AppImage.missingFrontendEntry(root.resolve(jar));
        if (missing != null) {
            throw ReleaseRecord.die("실행 jar에 프론트 산출물이 없습니다: " + missing + " (프론트 빌드를 건너뛰지 않았는지 확인하세요)");
        }
        String version = tag.substring(1);
        String image = "localhost/" + site + ":" + version;
        String platform = context.env("KASL_IMAGE_PLATFORM", "linux/amd64");
        String outDir = context.env("KASL_RELEASE_DIR", "release");
        Files.createDirectories(root.resolve(outDir));
        String archiveName = outDir + "/" + site + "-" + version + ".tar";
        Path archive = root.resolve(archiveName);
        Path record = root.resolve(archiveName + ".release");

        Path temp = AppImage.tempDir(root, "release-");
        context.cleanups()
                .register("릴리스 빌드 문맥 삭제", () -> FileOps.deleteRecursively(temp));
        ReleaseResources.Choice containerfile = AppImage.build(containers, root, jar, platform, image,
                temp.resolve("app"), context.err());
        AppImage.deleteIfExists(archive);
        AppImage.deleteIfExists(record);
        containers.save(image, archive);
        String builtId = containers.imageId(image);
        if (!ReleaseRecord.SHA256.matcher(builtId)
                .matches()) {
            throw ReleaseRecord.die("만든 이미지의 id를 읽을 수 없습니다: " + image);
        }

        // 실행 jar: 이미지에 넣은 것과 같은 jar를 이미지 파일 곁에 남긴다(컨테이너 없이 배포하는 곳이 쓴다)
        String jarName = site + "-" + version + ".jar";
        Path jarCopy = root.resolve(outDir)
                .resolve(jarName);
        Files.copy(root.resolve(jar), jarCopy, StandardCopyOption.REPLACE_EXISTING);

        // SBOM: 실행 jar의 백엔드·프론트 SBOM을 꺼내고, 이미지 파일의 SBOM(OS 패키지)을 trivy 컨테이너로 만든다
        Map<String, Path> sboms = new LinkedHashMap<>();
        Map<String, String> inJar = new LinkedHashMap<>();
        inJar.put("BACKEND", Sboms.JAR_BACKEND);
        inJar.put("FRONTEND", Sboms.JAR_FRONTEND);
        for (Map.Entry<String, String> entry : inJar.entrySet()) {
            Path sbom = root.resolve(outDir)
                    .resolve(Sboms.fileName(site, version, entry.getKey()));
            if (!Sboms.extract(jarCopy, entry.getValue(), sbom)) {
                throw ReleaseRecord.die("실행 jar에 SBOM이 없습니다: " + entry.getValue()
                        + " (KASL 사이트 플러그인과 Vite 플러그인이 만듭니다. ./gradlew bootJar가 건너뛰지 않았는지 확인하세요)");
            }
            sboms.put(entry.getKey(), sbom);
        }
        Path imageSbom = root.resolve(outDir)
                .resolve(Sboms.fileName(site, version, "IMAGE"));
        AppImage.deleteIfExists(imageSbom);
        boolean imageSbomMade = Sboms.createImageSbom(context, containers, archive, imageSbom);
        if (imageSbomMade) {
            sboms.put("IMAGE", imageSbom);
        }

        List<String> lines = new ArrayList<>();
        lines.add("# ./kasl release build가 작성한 기록. 이미지 파일과 함께 이동하고 배포 기록과 함께 보관한다.");
        lines.add("SITE=" + site);
        lines.add("TAG=" + tag);
        lines.add("COMMIT=" + commit);
        lines.add("IMAGE=" + image);
        lines.add("IMAGE_ID=" + builtId);
        lines.add("PLATFORM=" + platform);
        lines.add("BUILT_AT=" + BUILT_AT.format(Instant.now()));
        // 검사용 건너뛰기를 쓴 빌드인지. 1이 하나라도 있으면 load가 거부한다(태그한 커밋을 처음부터 빌드한 것이 아니다)
        lines.add("DIRTY=" + (allowDirty ? "1" : "0"));
        lines.add("SKIP_BUILD=" + (skipBuild ? "1" : "0"));
        // 프론트 의존성을 이 빌드가 잠금 파일대로 새로 설치했는지(남은 node_modules를 쓰지 않았는지). 1이 아니면 load가 거부한다
        lines.add("FRONTEND_CLEAN=" + frontendClean);
        // 사이트의 CI. none이면 검사 통과를 사람이 확인했다는 표시(자기 확인)를 함께 남긴다
        lines.add("CI=" + ci);
        if (noCi) {
            lines.add("CHECKS_CONFIRMED=1");
        }
        lines.add("ARCHIVE_SHA256=" + FileOps.sha256(archive));
        // 실행 jar. 파일은 같은 폴더에 둔다
        lines.add("JAR=" + jarName);
        lines.add("JAR_SHA256=" + FileOps.sha256(jarCopy));
        // 앱 이미지의 Containerfile: KASL 기본값(kasl)인가, 사이트 루트의 것(site)인가
        lines.add("CONTAINERFILE=" + containerfile.origin());
        // SBOM: 곁 파일 이름과 체크섬. 이미지 SBOM을 건너뛴 빌드(검사용)는 SKIP_IMAGE_SBOM=1이고 load가 거부한다
        lines.add("SKIP_IMAGE_SBOM=" + (imageSbomMade ? "0" : "1"));
        for (String kind : List.of("BACKEND", "FRONTEND", "IMAGE")) {
            Path sbom = sboms.get(kind);
            lines.add(Sboms.KEY_PREFIX + kind + "=" + (sbom == null ? "" : sbom.getFileName()));
            lines.add(Sboms.KEY_PREFIX + kind + "_SHA256=" + (sbom == null ? "" : FileOps.sha256(sbom)));
        }
        // 확장이 더한 이미지(권장 인프라의 pgaudit DB 이미지 등)
        ReleaseBuild build = new ReleaseBuild(context, root, site, version, root.resolve(outDir), outDir, platform,
                temp, containers, context.err());
        for (ReleaseExtension extension : extensions) {
            lines.addAll(extension.build(build));
        }
        // 줄 끝은 OS와 관계없이 LF(Windows에서 만든 기록을 다른 PC로 옮겨도 같은 파일이다)
        Files.writeString(record, EnvFile.text(lines), StandardCharsets.UTF_8);

        out.println(new GuideText().blank()
                .line("릴리스 이미지 파일을 만들었습니다 (" + Files.size(archive) + " 바이트)")
                .blank()
                .item("이미지 파일", archiveName)
                .item("jar", outDir + "/" + jarName)
                .item("기록", archiveName + ".release")
                .blank()
                .line("이어서 할 일")
                .text("1. 이미지와 화면 패키지의 취약점을 검사합니다.")
                .command(" ./kasl release scan " + archiveName)
                .text("2. 이미지 파일들과 기록을 운영자 PC로 복사합니다. 컨테이너 없이 배포하면 jar도 복사합니다.")
                .text("3. 운영자 PC에서 이미지를 불러옵니다.")
                .command(" ./kasl release load " + archive.getFileName()));
        out.flush();
        return Exit.OK;
    }

    /** git으로 상태를 묻는다. git의 오류 문구(저장소가 아님, 없는 태그)는 버린다: 실패는 종료 코드로 보고 이 명령의 문구로 알린다. */
    private static ProcResult git(Path root, String... args) {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        return Proc.of(command)
                .dir(root)
                .capture()
                .stderr(Sink.discard())
                .run();
    }

    // ---- scan ----

    private void verify(ReleaseRecord release, PrintStream out) {
        release.verify(out);
        for (ReleaseExtension extension : extensions) {
            extension.verify(release, out);
        }
    }

    private int scan(Context context, ReleaseRecord release) {
        verify(release, context.out());
        ReleaseRecord frontendSbom = release.sboms()
                .get("frontend");
        if (frontendSbom == null) {
            throw ReleaseRecord.die("기록 파일에 화면 패키지의 목록(SBOM_FRONTEND)이 없어 취약점을 검사할 수 없습니다: "
                    + release.recordDisplay());
        }
        Map<String, Path> archives = new LinkedHashMap<>();
        archives.put("앱 이미지", release.archive());
        for (ReleaseExtension extension : extensions) {
            List<Path> added = extension.scanArchives(release);
            for (Path archive : added) {
                archives.put(added.size() == 1 ? extension.name() : extension.name() + " " + archive.getFileName(),
                        archive);
            }
        }
        return VulnerabilityScan.run(context, containers, archives, frontendSbom.archive());
    }

    // ---- load ----

    private int load(Context context, ReleaseRecord release) {
        if (!containers.available()) {
            throw ReleaseRecord.die("도구가 없습니다: podman");
        }
        verify(release, context.out());
        String image = release.value("IMAGE");
        String expectedId = release.value("IMAGE_ID");
        if (!ReleaseRecord.IMAGE.matcher(image)
                .matches()
                || !ReleaseRecord.SHA256.matcher(expectedId)
                        .matches()) {
            throw ReleaseRecord.die("기록 파일의 이미지 이름이나 id를 읽을 수 없습니다: " + release.recordDisplay());
        }
        // 태그·작업 트리 확인이나 빌드를 건너뛴 릴리스(검사용)는 배포에 쓰지 않는다. 기록에 그 줄이 없어도 거부한다
        List<String> reasons = new ArrayList<>();
        if (release.testBuild()) {
            reasons.add("DIRTY·SKIP_BUILD·SKIP_IMAGE_SBOM이 0이 아니거나, FRONTEND_CLEAN이 1이 아니거나, SBOM이 누락되었습니다");
        }
        for (ReleaseExtension extension : extensions) {
            String reason = extension.testBuildReason(release);
            if (reason != null) {
                reasons.add(reason);
            }
        }
        if (!reasons.isEmpty() && !context.flag("KASL_RELEASE_ALLOW_TEST_BUILD")) {
            throw ReleaseRecord.die("검사용으로 만든 릴리스입니다(" + String.join(", ", reasons)
                    + "). 태그한 커밋에서 건너뛰기 없이 다시 빌드하세요: " + release.recordDisplay());
        }
        for (ReleaseExtension extension : extensions) {
            extension.checkBeforeLoad(release);
        }
        containers.load(release.archive());
        String actualId = containers.imageId(image);
        if (!actualId.equals(expectedId)) {
            throw ReleaseRecord.die(
                    "불러온 이미지의 id가 릴리스 빌드의 기록과 다릅니다: " + image + " (" + actualId + ", 기록 " + expectedId + ")");
        }
        PrintStream out = context.out();
        out.println(new GuideText().line("이미지를 불러왔습니다.")
                .item("이미지", image)
                .item("id", expectedId)
                .item("태그", release.value("TAG"))
                .item("커밋", release.value("COMMIT")));
        for (ReleaseExtension extension : extensions) {
            extension.load(release, containers, out);
        }
        // 기록과 SBOM을 이 PC의 보관소에 둔다. 배포(ops deploy)가 서버로 함께 보내고, sbom find가 찾는다
        Path kept = ReleaseStore.of(context)
                .keep(release);
        out.println(new GuideText().line("기록과 SBOM을 보관했습니다.")
                .item("SBOM", String.join(", ", release.sboms()
                        .keySet()))
                .item("폴더", kept.toString()));
        for (ReleaseExtension extension : extensions) {
            extension.nextSteps(release)
                    .forEach(out::println);
        }
        out.flush();
        return Exit.OK;
    }
}
