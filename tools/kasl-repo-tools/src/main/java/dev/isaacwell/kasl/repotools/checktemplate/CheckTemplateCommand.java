package dev.isaacwell.kasl.repotools.checktemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.CycloneDx;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.GeneratedFiles;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.repotools.CheckoutId;
import dev.isaacwell.kasl.repotools.overlaydemo.OverlayDemo;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.init.InitCommand;
import dev.isaacwell.kasl.newsite.ManagedDocs;
import dev.isaacwell.kasl.newsite.ManagedFiles;
import dev.isaacwell.kasl.newsite.SiteCi;
import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.newsite.SiteInit;
import dev.isaacwell.kasl.newsite.SiteRequest;
import dev.isaacwell.kasl.repotools.newsite.LocalPackages;
import dev.isaacwell.kasl.repotools.newsite.RepoSiteTemplate;

/**
 * {@code test new-site}: 새 사이트를 만들어 빌드하고 띄워 본다(KASL 저장소에서 실행).
 *
 * <pre>
 *   ./kasl-repo test new-site [--keep] [--image] [--with-demo] [--check-generated] [작업 폴더(기본 build/template-check)]
 * </pre>
 *
 * 단계. 번호는 이름이고 실행 순서는 {@code Run.steps()}에 있다.
 * <ol>
 * <li>① KASL이 관리하는 파일의 원본(템플릿 원본의 Gradle wrapper, new-feature 스킬), Gradle 데몬 설정이 저장소와 같은지, 데모 사이트와 템플릿이 함께 쓰는 프론트 파일이
 * 같은지
 * <li>①-2 KASL 버전 번호가 저장소의 모든 곳에서 같은지({@link KaslVersions})
 * <li>①-3 템플릿 지문을 직전 릴리스와 비교한다. 바뀌었는데 이 버전의 업그레이드 안내가 없으면 실패한다({@link Skeleton}). 릴리스한 버전이 없으면 지금 지문을 적고 건너뛴다
 * <li>② 코어 프론트 패키지를 npm pack으로 패키지 파일로 만든다(build/npm)
 * <li>③ 새 사이트 생성기를 jar로 빌드하고 사용자처럼 {@code java -jar kasl-new-site-<버전>.jar <폴더> --yes --set …}로 견본 사이트를 만든다(git 색인의 실행
 * 비트 포함)
 * <li>③-2 나쁜 값의 거부({@link BadValues}): 값마다 깨끗한 폴더에서 종료 코드(4: 검증에 걸림)와 오류 문구를 함께 본다. 모르는 이름(kasl_version 포함)은 사용법
 * 오류(2)다. 기본값으로 만든 두 사이트의 관리자 주소가 /mgr- + 16진수 24자리(96비트)이고 서로 다른지도 본다
 * <li>③-3 따옴표·#·:이 든 사이트 이름을 채운 결과가 JSON·YAML·타입스크립트·마크다운으로 그대로 읽히는지
 * <li>③-4 관리자 주소와 첫 관리자 아이디 없이 만든 사이트: 자리 표시를 {@code site init}이 이 PC에서 채우고, 다시 부르면 할 일이 없다고 알리는지
 * <li>④ 만든 결과: 채우지 못한 자리, 있어야 할 파일과 없어야 할 파일({@link #ABSENT}), 실행 권한, KASL이 관리하는 파일이 이 버전의 원본과 같은지. 견본 사이트는 infra의
 * 기본값(recommended)과 {@code ci=github}로 만든다. 다른 CI 값의 파일 구성과 바꾸기는 생성기·{@code upgrade}의 단위 테스트가 본다
 * <li>④-2 권장 인프라를 쓰지 않는 구성(infra=none): 견본 사이트와 다른 파일이 gradle.properties(kaslInfra=none), README.md(처음 한 번의 안내),
 * deploy/의 파일뿐인지, deploy/가 없는지, 생성기가 운영 환경 조건 문서를 안내하는지. 나머지 파일이 같으므로 ⑦ 같은 무거운 단계는 견본 사이트에서 한 번만 돌리고 ⑧-4에서
 * gradle.properties만 바꿔 본다
 * <li>④-3 한국어와 영어로 운영하는 구성(site_locales=ko,en): 견본 사이트와 다른 파일이 언어 설정과 사전({@link #ENGLISH_FILES})뿐인지. 빌드는 ⑧-5에서 이 파일들을
 * 견본 사이트에 잠시 넣어 본다
 * <li>⑤ KASL 모듈과 Gradle 플러그인을 폴더 저장소(build/repo)에 배포한다
 * <li>⑤-2 만든 사이트의 {@code ./kasl upgrade --check}(KASL이 관리하는 파일)와 {@code site init}(채울 자리 없음), 생성기가 만든
 * {@code deploy/site.conf}와 서버 파일을 보는 {@code ops check site-conf}(MODULES가 백엔드 의존성과 다르면 실패)
 * <li>⑥ 만든 사이트의 잠금 파일을 README "처음 한 번"의 명령 {@code ./kasl update dependency-locks}로 만든다
 * <li>⑦ 만든 사이트에서 ./gradlew build: 백엔드(포맷 검사, 컴파일, 플러그인이 더한 계약 테스트 5개), 프론트(npm ci, 타입·린트·KASL 기본 테스트·빌드), 프론트 산출물을 넣은
 * 실행 jar
 * <li>⑦-2 ⑦이 다시 만든 생성 파일({@code frontend/src/generated/})을 템플릿 원본과 비교한다. 다르면 템플릿 원본에 다시 쓰고 알린 뒤 계속한다.
 * {@code --check-generated}면 쓰지 않고 실패한다: {@code check all}에서는 대기열의 다른 작업이 템플릿을 읽는 중이다
 * <li>⑧ 산출물: 실행 jar(kasl-test 없음, 프론트 산출물 있음), OpenAPI 명세, 부트스트랩 SQL
 * <li>⑧-2, ⑧-3, ⑧-7 생성기와 앱이 따로 가진 같은 값이 어긋나지 않는지: 관리자 주소의 예약 목록, 첫 관리자 아이디의 규칙, 보관 기간의 법정 하한과 범위
 * <li>⑧-4 kaslInfra=none 구성: 견본 사이트의 gradle.properties를 ④-2의 것으로 잠시 바꿔 빌드가 통과하고, ./kasl이 권장 인프라의 도구(kasl-infra-tools)와
 * 서버 도구 번들을 설치하지 않고, --list에 권장 인프라의 명령이 없고, {@code ops deploy}를 치면 kaslInfra를 안내하는지
 * <li>⑧-5 한국어와 영어 구성의 빌드(언어 목록 검사, 영어 사전의 타입, 언어마다 미리 만드는 페이지)
 * <li>⑧-6 사이트 CI와 같은 ./kasl check leaks·check code가 통과하는지. 도구를 받지 못하면 건너뛴 검사로 적는다
 * <li>⑨ 엄격 모드: 만든 타입 파일을 일부러 고친 뒤 ./kasl build backend --check-generated가 1로 끝나고 빌드가 원래 내용으로 다시 만드는지
 * <li>⑩ 빈 사이트 기동: ./kasl start로 띄워 첫 HTML(/, 고정 페이지, 관리자 주소, 없는 주소 404, 정적 파일, API)을 보고, stop·start(데이터가 남는다)·reset(떠
 * 있으면 거부한다)을 차례로 본다. 이어서 실행 jar를 사이트 설정 그대로 띄워 사이트 고유의 관리자 주소에서만 관리자 화면이 열리는지 본다
 * <li>⑩-2 사이트의 실제 서버 E2E(./kasl test e2e)를 Chromium·Firefox로 돌린다. 저장소에만 두는
 * {@code src/main/site-e2e/visitor-launch.spec.ts}도 함께 넣어 "사이트 공개 준비"를 끝까지 마치고 첫 공지·처리방침이 방문자와 검색엔진(색인을 켠 설정)에 열리는지 본다
 * <li>⑩-3 업그레이드 안내: 지어낸 앞 버전(kaslUpgradedVersion=0.0.1)에서 {@code upgrade}가 이 버전의 안내를 보이고 통과해 kaslUpgradedVersion을 올리는지.
 * 필수 항목이 남았을 때의 거부는 kasl-devtools의 단위 테스트가 본다
 * <li>⑪ (--image) 앱 이미지: {@code ./kasl build image}로 만든 이미지로 migrate와 앱을 띄워 읽기 전용 루트·사용자 10001·8080·bash 상태 확인을 본다.
 * 컨테이너의 제한은 손으로 적지 않고 운영 유닛의 템플릿(infra/server/deploy/quadlet/app.container.in)에서 뽑는다
 * <li>⑫ (--image) 릴리스 빌드: {@code ./kasl release build}로 처음부터 다시 빌드해 운영용(linux/amd64) 앱 이미지와 pgaudit DB 이미지를 파일로 저장하고,
 * 지웠다가 불러온 뒤에도 이미지 id가 같은지, 깨진 파일은 거부하는지, DB 이미지에서 CREATE EXTENSION pgaudit이 되는지 본다. 이 PC가 amd64가 아니면
 * 에뮬레이션(qemu-user)으로 빌드한다. 에뮬레이션이 없으면 두 이미지를 이 PC의 CPU로 빌드하고 건너뛴 검사로 적는다
 * <li>⑬ (--with-demo) 만든 사이트에 데모 사이트의 견본 기능과 선택 모듈(게시판, 댓글)을 레시피(docs/recipes/)의 순서대로 더하고({@code OverlayDemo}) 사이트 명령으로
 * 잠금 파일, 포맷, 빌드까지 마친 뒤 같은 DB에 migrate하고 띄워 첫 HTML을 본다
 * <li>⑬-2 (--with-demo) {@code ./kasl extract samples}와 {@code ./kasl new feature}로 새 기능 셋({@link #NEW_FEATURES})을 만들어
 * 등록한다. ⑬의 빌드·기동에 함께 들어가고, 복사된 화면 테스트는 한국어만 켠 설정으로도 돌린다
 * </ol>
 * 끝나면(중단 신호 포함) 앱과 컨테이너를 내리고 만든 사이트, 폴더 저장소, 패키지 파일을 지운다. --keep이면 사이트와 저장소는 남긴다.
 *
 * <p>
 * 동시 실행: 견본 사이트의 코드는 실행마다 다르다({@code tplchk<실행 id>}, {@code RunId}). 개발용 컨테이너, 앱 컨테이너, 이미지, 비밀 값의 이름이 모두 이 코드로 시작하므로 함께
 * 도는 다른 작업이나 다른 작업 트리의 test new-site와 겹치지 않는다. 정리는 이 실행의 것과, 시작할 때 이미 끝난 실행이 남긴 것만 지운다. 작업 폴더(build/template-check,
 * build/repo, build/npm)는 작업 트리마다 따로다. 포트는 고정하지 않는다({@code Ports}).
 *
 * <p>
 * 환경 변수: {@code KASL_CHECK_SKIP_CORE_BUILD=1}이면 ②에서 코어 프론트 패키지를 다시 빌드하지 않고 지금의 dist를 묶는다.
 */
public final class CheckTemplateCommand implements Command {

    /** 견본 사이트 코드의 접두어. 뒤에 실행 id를 붙인다. {@code check all}이 남은 컨테이너를 이 접두어로 찾는다. */
    public static final String CODE_PREFIX = "tplchk";
    /**
     * 견본 사이트의 코드: {@code tplchk<실행 id>}(12글자. 사이트 코드는 16글자까지, 사이트의 test e2e는 앞 13글자에 e2e를 붙인다). 컨테이너와 볼륨 이름이 이 코드로
     * 시작한다({@code <코드>-<작업 트리 id>-dev-db} 등).
     */
    static final String CODE = CODE_PREFIX + RunId.current();
    static final String SITE_NAME = "데모상사";
    /** 만든 사이트에서만 돌리는 실제 서버 E2E의 원본 폴더 (⑩-2). */
    static final String REPO_SPECS = "tools/kasl-repo-tools/src/main/site-e2e";
    static final String LAUNCH_SPEC = "visitor-launch.spec.ts";
    /** 만든 사이트의 실행 스크립트가 새로 띄운 Gradle 데몬이 쉬다가 끝나기까지(밀리초). */
    static final int SITE_DAEMON_IDLE_MS = 60_000;
    static final String ADMIN_PATH = "/mgr-tplcheck";
    static final String ADMIN_USERNAME = "owner-tplcheck";
    /** 견본 사이트의 운영 주체의 종류. 기본값이 없어 늘 준다. */
    static final String ORGANIZATION = "legal_organization_type=commercial";
    /** 견본 사이트의 개인정보처리자 이름. 기본값이 없어 늘 준다. */
    static final String PROCESSOR = "legal_processor_name=주식회사 " + SITE_NAME;
    /**
     * 견본 사이트가 늘 주는 답({@code 이름=값}): 운영 주체의 법적 성격 질문 2~6, 보관 기간과 이유, CI. 묻지 않는 실행에서는 꼭 준다.
     */
    static final String[] RETENTION = SiteRequest.SAMPLE_CHOICES.entrySet()
            .stream()
            .map(entry -> entry.getKey() + "=" + entry.getValue())
            .sorted()
            .toArray(String[]::new);
    /** 견본 사이트의 Java 패키지. 주지 않고 도메인 {@code CODE.example.org}에서 만든 값이다(끝 세그먼트가 사이트 코드라 덧붙이지 않는다). */
    static final String PACKAGE_NAME = "org.example." + CODE;
    static final String PACKAGE_PATH = PACKAGE_NAME.replace('.', '/');
    static final String IMAGE_TAG = "localhost/" + CODE + "-check:latest";
    static final String RELEASE_IMAGE = "localhost/" + CODE + ":0.0.1";
    /** 릴리스 빌드가 앱 이미지와 함께 만드는 pgaudit DB 이미지와, 그것을 띄워 보는 컨테이너. */
    static final String RELEASE_DB_IMAGE = "localhost/" + CODE + "-db:0.0.1";
    static final String RELEASE_DB_CONTAINER = CODE + "-release-db-check";
    static final String APP_CONTAINER = CODE + "-check-app";
    /** ⑪에서 운영 유닛처럼 연결해 보는 비밀 값(지어낸 값)의 이름. 끝나면 지운다. */
    static final String PROBE_SECRET = CODE + "-check-probe";
    /** 릴리스한 버전의 템플릿 지문(①-3). 한 줄에 {@code <버전> <지문>}. */
    public static final String SKELETON_RELEASED = "scripts/skeleton-released.txt";
    /** ⑬-2에서 만드는 새 기능(이름, 유형). */
    static final List<List<String>> NEW_FEATURES = List.of(List.of("announcement", "post"),
            List.of("business-area", "ordered"), List.of("greeting", "page"));
    /** ⑬-2에서 {@code ./kasl extract samples}가 꺼냈는지 보는 파일. */
    static final String NEW_FEATURE_SAMPLE = "build/kasl-samples/frontend/src/features/example-post/index.ts";
    /** 언어 질문(site_locales)의 두 구성이 다른 파일. 이름 순({@link TemplateChecks#differingFiles}와 같다). */
    static final List<String> ENGLISH_FILES = List.of("backend/src/main/resources/application.yaml",
            "backend/src/main/resources/messages/site_en.properties", "frontend/src/generated/build-settings.ts",
            "frontend/src/i18n.ts");
    /** 커밋하는 생성 파일의 폴더(만든 사이트 기준). */
    static final String GENERATED_DIR = "frontend/src/generated";
    /**
     * 새 사이트 생성기가 만들지 않아야 하는 파일. KASL 기본값(의존성)이나 권장 인프라의 서버 도구 번들(배포 템플릿)이 대신한다. 프론트의 파일은 사이트에 있으면 KASL 기본값 대신 쓰인다.
     */
    static final List<String> ABSENT = List.of("ci", "Containerfile", ".containerignore",
            ".squawk.toml", "deploy/quadlet", "deploy/caddy", "deploy/images.env", "deploy/sizes", "backend/src/test",
            "frontend/index.html", "frontend/admin.html",
            "frontend/public", "frontend/scripts", "frontend/src/app", "frontend/src/admin", "frontend/src/ui",
            "frontend/test/build-output.test.ts", "frontend/e2e/real/helpers.ts", "dev");

    @Override
    public String name() {
        return "test new-site";
    }

    @Override
    public String summary() {
        return "새 사이트를 만들어 빌드하고 시작해 봅니다";
    }

    @Override
    public String usage() {
        return "사용법: ./kasl-repo test new-site [--keep] [--image] [--with-demo] [--check-generated] [작업 폴더]";
    }

    @Override
    public Section section() {
        return Section.BUILD_TEST;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    /** 해석한 인자. */
    record Options(boolean keep, boolean image, boolean withDemo, boolean checkGenerated, @Nullable String work) {
    }

    /** 앞의 {@code --} 옵션만 읽고, 그 뒤의 첫 인자를 작업 폴더로 쓴다. 모르는 옵션은 종료 코드 2. */
    static Options parse(List<String> args) {
        boolean keep = false;
        boolean image = false;
        boolean withDemo = false;
        boolean checkGenerated = false;
        int i = 0;
        while (i < args.size() && args.get(i)
                .startsWith("--")) {
            switch (args.get(i)) {
                case "--keep" -> keep = true;
                case "--image" -> image = true;
                case "--with-demo" -> withDemo = true;
                case "--check-generated" -> checkGenerated = true;
                default -> throw DevToolException.usage("모르는 옵션: " + args.get(i));
            }
            i++;
        }
        return new Options(keep, image, withDemo, checkGenerated, i < args.size() ? args.get(i) : null);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        return new Run(context, parse(args)).execute();
    }

    /** 남은 단계를 건너뛰고 정리한 뒤 끝내라는 신호. */
    private static final class Finish extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Finish() {
            super(null, null, false, false);
        }
    }

    /** 한 번의 검사. */
    private static final class Run {

        private final Context context;
        private final Options options;
        private final PrintStream out;
        private final Path root;
        private final Path work;
        private final Path site;
        /** ④-2에서 infra=none으로 만든 사이트. */
        private final Path noneSite;
        /** ④-3에서 site_locales=ko,en으로 만든 사이트. */
        private final Path englishSite;
        private final Path repo;
        private final Path npmDir;
        private final Path state;
        private boolean failed;
        /** 이 실행에서 실패한 검사(나온 순서). 끝에 다시 모아 적는다: 실패해도 다음 단계로 이어 가므로 원인 줄이 기록 앞쪽에 묻힌다. */
        private final List<String> failures = new ArrayList<>();
        private @Nullable RunningProc app;
        private @Nullable Path jar;
        private Cleanups.@Nullable Registration teardownRegistration;
        private @Nullable Path generatorJar;
        private String version = "";
        private final HttpProbe http;
        private String npmVersion = "";

        Run(Context context, Options options) {
            this.context = context;
            this.options = options;
            this.out = context.out();
            this.root = context.root();
            this.work = options.work() == null
                    ? root.resolve("build/template-check")
                    : context.cwd()
                            .resolve(options.work())
                            .toAbsolutePath()
                            .normalize();
            this.site = work.resolve("site");
            this.noneSite = work.resolve("site-none");
            this.englishSite = work.resolve("site-en");
            this.repo = root.resolve("build/repo");
            this.npmDir = root.resolve("build/npm");
            this.state = site.resolve("build/dev-services/" + CODE + ".env");
            this.http = new HttpProbe(work.resolve("response.html"));
        }

        int execute() throws IOException, InterruptedException {
            for (String tool : List.of("node", "npm", "java", "podman")) {
                Tools.require(tool);
            }
            Files.createDirectories(work);
            // 중단 신호로 끝나도(check all의 중단 포함) 띄운 것을 내린다
            teardownRegistration = context.cleanups()
                    .register("템플릿 검사의 컨테이너 중지", this::teardown);
            teardown();
            removeStaleRuns();
            removeWorkFiles();
            // build/repo·build/npm을 이 실행 내내 쓰므로 잠금을 기다려 잡고 끝까지 쥔다. build packages·new site는 그동안 바로 멈춘다
            String lock = LocalPackages.lockName(root);
            if (HostLocks.heldElsewhere(lock)) {
                print(LocalPackages.WAITING);
            }
            try {
                HostLocks.run(lock, () -> {
                    try {
                        steps();
                    } catch (Finish e) {
                        // 아래의 finish()가 정리하고 끝낸다
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    } catch (InterruptedException e) {
                        Thread.currentThread()
                                .interrupt();
                        throw new IllegalStateException("중단되었습니다", e);
                    }
                });
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
            return finish();
        }

        private void steps() throws IOException, InterruptedException {
            stepCopies();
            stepVersions();
            stepSkeleton();
            stepPack();
            stepGenerate();
            stepBadValues();
            stepQuoted();
            stepInit();
            stepRendered();
            stepNoneGenerate();
            stepEnglishGenerate();
            stepPublish();
            stepSiteTools();
            stepLock();
            stepBuild();
            stepTemplateGenerated();
            stepArtifacts();
            stepSiteScans();
            int emptyTests = TemplateChecks.list(site.resolve("backend/build/test-results/test"), ".xml")
                    .size();
            stepNoneBuild();
            stepApiDrift();
            stepStart();
            stepSiteE2e();
            stepUpgrade();
            if (options.image()) {
                stepImage();
                stepRelease();
            }
            // 견본 사이트의 빌드 결과를 영어 구성으로 바꾸므로 그 결과를 쓰는 ⑨~⑫ 뒤, 사이트를 고치는 ⑬ 앞에 둔다
            stepEnglishBuild();
            if (options.withDemo()) {
                stepDemo(emptyTests);
            }
        }

        // ---- 출력과 흐름 ----

        private void step(String title) {
            out.printf("%n== %s%n", title);
        }

        private void print(String line) {
            out.println(line);
        }

        private void printAll(List<String> lines) {
            lines.forEach(out::println);
        }

        private void fail(String message) {
            out.println("실패: " + message);
            failures.add(message);
            failed = true;
        }

        private Finish finishNow() {
            return new Finish();
        }

        private void tail(Path log, int count) {
            printAll(Logs.tail(log, count));
        }

        private int finish() {
            teardown();
            if (teardownRegistration != null) {
                try {
                    teardownRegistration.close();
                } catch (Exception e) {
                    // 등록 취소는 실패하지 않는다
                }
            }
            if (!options.keep()) {
                removeWorkFiles();
            }
            if (!failed) {
                out.printf("%n템플릿 검사 통과%n");
            } else {
                // check all은 실패한 단계의 끝 몇 줄만 보여 준다: 앞쪽 단계의 실패 줄도 여기서 다시 적는다
                out.printf("%n실패한 검사 %d건:%n", failures.size());
                failures.forEach(message -> out.println("  - " + message));
                out.printf("템플릿 검사 실패 (기록: %s)%n", work);
            }
            out.flush();
            return failed ? Exit.FAIL : Exit.OK;
        }

        private void removeWorkFiles() {
            for (Path path : List.of(site, noneSite, englishSite, work.resolve("locale-files.ko"),
                    work.resolve("rejected"), work.resolve("quoted"),
                    work.resolve("init"),
                    work.resolve("uploads"), work.resolve("image.tar"), work.resolve("release-store"),
                    work.resolve("run-volume"), repo, npmDir)) {
                FileOps.deleteRecursively(path);
            }
        }

        // ---- 띄운 것 내리기 ----

        private void stopApp() {
            RunningProc running = app;
            if (running != null) {
                running.stop(Duration.ofSeconds(30));
            }
            app = null;
        }

        /** 이 검사가 띄운 것만 내린다: 앱 프로세스, 앱 이미지의 컨테이너와 이미지, 이 실행의 사이트 코드의 개발용 컨테이너와 볼륨. */
        private void teardown() {
            stopApp();
            if (!Tools.has("podman")) {
                return;
            }
            Podman podman = Podman.require();
            podman.command("rm", "--force", "--ignore", "--volumes", "--time", "10", APP_CONTAINER,
                    RELEASE_DB_CONTAINER)
                    .quiet()
                    .run();
            podman.command("secret", "rm", PROBE_SECRET)
                    .quiet()
                    .run();
            podman.command("image", "rm", "--force", IMAGE_TAG, RELEASE_IMAGE, RELEASE_DB_IMAGE)
                    .quiet()
                    .run();
            if (hasSiteKasl()) {
                siteKaslDev("stop").quiet()
                        .run();
                siteKaslDev("reset").quiet()
                        .run();
            }
            // 사이트의 명령이 없거나 실패해도(실행 스크립트가 도구를 받지 못하는 등) 이 검사의 개발용 컨테이너와 볼륨은 이름으로 지운다
            List<String> left = new ArrayList<>(podman.containersWithPrefix(devNames() + "-dev-"));
            if (!left.isEmpty()) {
                List<String> rm = new ArrayList<>(List.of("rm", "--force", "--ignore", "--volumes", "--time", "10"));
                rm.addAll(left);
                podman.command(rm)
                        .quiet()
                        .run();
            }
            podman.removeVolumeQuietly(devNames() + "-dev-db-data");
        }

        /**
         * 정리하지 못하고 끝난 이전 실행(신호 KILL, 전원 등)이 남긴 컨테이너·볼륨·이미지·비밀 값을 지운다. 이름이 {@link #CODE_PREFIX}와 실행 id로 시작하고 그 실행 id의
         * 프로세스가 없는 것만 지운다: 지금 도는 다른 test new-site의 것은 건드리지 않는다.
         */
        private void removeStaleRuns() {
            if (!Tools.has("podman")) {
                return;
            }
            Podman podman = Podman.require();
            List<String> containers = TemplateChecks.staleRunNames(podmanList("ps", "-a", "--format", "{{.Names}}"),
                    CODE_PREFIX);
            if (!containers.isEmpty()) {
                List<String> rm = new ArrayList<>(List.of("rm", "--force", "--ignore", "--volumes", "--time", "10"));
                rm.addAll(containers);
                podman.command(rm)
                        .quiet()
                        .run();
            }
            for (String volume : TemplateChecks.staleRunNames(podmanList("volume", "ls", "--format", "{{.Name}}"),
                    CODE_PREFIX)) {
                podman.removeVolumeQuietly(volume);
            }
            for (String secret : TemplateChecks.staleRunNames(podmanList("secret", "ls", "--format", "{{.Name}}"),
                    CODE_PREFIX)) {
                podman.command("secret", "rm", secret)
                        .quiet()
                        .run();
            }
            for (String image : TemplateChecks.staleRunNames(
                    podmanList("image", "ls", "--format", "{{.Repository}}:{{.Tag}}"), "localhost/" + CODE_PREFIX)) {
                podman.command("image", "rm", "--force", image)
                        .quiet()
                        .run();
            }
            if (!containers.isEmpty()) {
                print("앞서 끝난 test new-site가 남긴 컨테이너를 지웠습니다: " + String.join(" ", containers));
            }
        }

        private List<String> podmanList(String... args) {
            return Podman.require()
                    .command(args)
                    .capture()
                    .stderr(Sink.discard())
                    .run()
                    .lines();
        }

        // ---- 만든 사이트의 실행 스크립트 ----

        /** 만든 사이트의 실행 스크립트({@code kasl}, Windows는 {@code kasl.cmd})가 있고 쓸 수 있는가(정리할 때 본다). */
        private boolean hasSiteKasl() {
            Path launcher = siteKaslPath();
            return Files.isRegularFile(launcher) && (Os.isWindows() || Files.isExecutable(launcher));
        }

        private Path siteKaslPath() {
            return site.resolve(Os.isWindows() ? "kasl.cmd" : "kasl");
        }

        /**
         * 만든 사이트의 실행 스크립트가 부르는 Gradle의 {@code GRADLE_OPTS}. 실행 스크립트는 사용자가 부를 때와 똑같이 데몬을 쓴다. Gradle의 기본값대로면 데몬이 이 검사 뒤에
         * 세 시간 남으므로, 새로 띄운 데몬은 쉰 지 {@value #SITE_DAEMON_IDLE_MS}밀리초 뒤에 끝나게 한다. 이미 떠 있던 데몬을 쓰게 되면 그 데몬의 설정은 바뀌지 않는다.
         * 물려받은 값은 앞에 둔다.
         */
        private String siteGradleOpts() {
            String idle = "-Dorg.gradle.daemon.idletimeout=" + SITE_DAEMON_IDLE_MS;
            String inherited = context.env("GRADLE_OPTS");
            return inherited == null || inherited.isBlank() ? idle : inherited + " " + idle;
        }

        // ---- 하위 명령 ----

        private Proc gradle(Path dir, Path gradlew, String... args) {
            List<String> command = new ArrayList<>();
            command.add(gradlew.toString());
            command.addAll(List.of(args));
            return Proc.of(command)
                    .dir(dir);
        }

        private Proc podman(String... args) {
            return Podman.require()
                    .command(args);
        }

        private String podmanOut(String... args) {
            return podman(args).capture()
                    .stderr(Sink.discard())
                    .run()
                    .out();
        }

        private static ProcResult toLog(Proc proc, Path log) {
            return proc.stdout(Sink.file(log))
                    .mergeStderr()
                    .run();
        }

        /**
         * 만든 사이트의 개발 명령({@code ./kasl <경로> …}, Windows는 {@code kasl.cmd}). 실행 스크립트가 Gradle
         * 작업({@code :backend:installKaslDev})으로 kasl-devtools를 받으므로 폴더 저장소(build/repo)를
         * {@code ORG_GRADLE_PROJECT_kaslRepo}로 준다. 주지 않으면 플러그인을 찾지 못한다. 정리할 때의 실패는 알리지 않으므로 컨테이너가 남는다.
         */
        private Proc siteKaslDev(String... args) {
            List<String> command = new ArrayList<>();
            command.add(siteKaslPath().toString());
            command.addAll(List.of(args));
            // release load의 보관소는 이 검사의 작업 폴더에 둔다(홈 폴더에 쓰지 않는다)
            // 표준 출력이 파이프·파일이면 개발 도구의 JVM이 UTF-8로 쓴다(Proc이 KASL_DEV_OPTS에 넣는다)
            return Proc.of(command)
                    .dir(site)
                    .env("ORG_GRADLE_PROJECT_kaslRepo", repo.toString())
                    .env("GRADLE_OPTS", siteGradleOpts())
                    .env("KASL_RELEASES_DIR", work.resolve("release-store")
                            .toString());
        }

        /**
         * 빌드한 새 사이트 생성기를 사용자처럼 {@code java -jar}로 부른다. 표준 출력과 오류를 {@code log}에 남기고 종료 코드를 돌려준다. 출력은 UTF-8로 받는다(오류 문구를
         * 비교한다). 큰따옴표나 ASCII 밖의 글자가 든 {@code --set} 값은 UTF-8 답변 파일로 넘긴다(Windows의 명령줄이 바꾸므로, {@link GeneratorArgs}).
         */
        private int newSite(Path target, Path log, List<String> args) throws IOException {
            Path jarFile = generatorJar;
            if (jarFile == null) {
                throw new IllegalStateException("새 사이트 생성기 jar를 아직 빌드하지 않았습니다");
            }
            GeneratorArgs.Split split = GeneratorArgs.split(args);
            List<String> generatorArgs = new ArrayList<>();
            generatorArgs.add(target.toString());
            generatorArgs.addAll(split.onCommandLine());
            if (!split.answerLines()
                    .isEmpty()) {
                Path answers = work.resolve("new-site-set.answers");
                Files.write(answers, split.answerLines(), StandardCharsets.UTF_8);
                generatorArgs.addAll(List.of("--answers", answers.toString()));
            }
            return Proc.javaJar(jarFile, generatorArgs)
                    .dir(work)
                    .stdout(Sink.file(log))
                    .mergeStderr()
                    .run()
                    .exitCode();
        }

        /** {@code --set 이름=값}을 이어 붙인다. */
        private static List<String> sets(String... pairs) {
            List<String> args = new ArrayList<>();
            for (String pair : pairs) {
                args.add("--set");
                args.add(pair);
            }
            return args;
        }

        // ---- ① ----

        private void stepCopies() {
            step("① KASL이 관리하는 파일의 원본과 데모 사이트가 함께 쓰는 파일이 같은지");
            Path template = RepoSiteTemplate.directory(root);
            String prefix = root.relativize(template)
                    .toString()
                    .replace('\\', '/') + "/";
            for (String[] pair : new String[][]{{"gradlew", "gradlew"}, {"gradlew.bat", "gradlew.bat"},
                    {"gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.jar"},
                    {"gradle/wrapper/gradle-wrapper.properties", "gradle/wrapper/gradle-wrapper.properties"},
                    {"examples/demo-site/.claude/skills/new-feature/SKILL.md",
                            ".claude/skills/new-feature/SKILL.md"}}) {
                if (sameFile(root.resolve(pair[0]), template.resolve(pair[1]))) {
                    print("같음: " + prefix + pair[1]);
                } else {
                    fail(prefix + pair[1] + " 가 " + pair[0] + " 와 다릅니다. 한쪽을 고치면 다른 쪽도 고치세요");
                }
            }
            // Gradle 데몬 설정: 컴파일을 데몬 안에서 하는 인자와 데몬 JVM은 저장소와 사이트가 같다
            TemplateChecks.Report daemon = TemplateChecks.daemonSettingsSame(root, template);
            printAll(daemon.lines());
            if (!daemon.ok()) {
                fail("저장소와 템플릿 원본의 Gradle 데몬 설정이 서로 다릅니다. 한쪽을 고치면 다른 쪽도 고치세요");
            }
            // 프론트: 설정 래퍼 파일과 고정 페이지 견본은 데모 사이트와 템플릿이 같은 것을 쓴다(데모는 템플릿에 견본을 더한 것이다)
            TemplateChecks.Report report = TemplateChecks.frontendSame(root.resolve("examples/demo-site/frontend"),
                    template.resolve("frontend"));
            printAll(report.lines());
            if (!report.ok()) {
                fail("데모 사이트와 템플릿 원본의 프론트 파일이 서로 다릅니다. 한쪽을 고치면 다른 쪽도 고치세요");
            }
        }

        private static boolean sameFile(Path a, Path b) {
            try {
                return Files.isRegularFile(a) && Files.isRegularFile(b) && Files.mismatch(a, b) == -1;
            } catch (IOException e) {
                return false;
            }
        }

        // ---- ①-2 ----

        private void stepVersions() {
            step("①-2 KASL 버전 번호가 모든 곳에서 같은지");
            KaslVersions.Result result = KaslVersions.check(root);
            result.problems()
                    .forEach(problem -> print("문제: " + problem));
            if (result.problems()
                    .isEmpty()) {
                print("KASL 버전 " + result.version() + ": gradle.properties와 " + result.found()
                        .size() + "곳(프론트 패키지와 잠금 파일, 데모 사이트)이 같습니다");
            } else {
                fail("KASL 버전 번호가 서로 다릅니다. gradle.properties의 version을 기준으로 함께 고치세요(프론트 잠금 파일은 ./kasl-repo update dependency-locks frontend로 고치세요)");
            }
        }

        // ---- ①-3 ----

        private void stepSkeleton() throws IOException {
            step("①-3 템플릿 지문: 직전 릴리스와 비교하고, 바뀌었으면 이 버전의 업그레이드 안내가 있는지");
            String current = Skeleton.current(root);
            if (current == null) {
                fail("템플릿 원본이 없습니다: " + RepoSiteTemplate.directory(root));
                throw finishNow();
            }
            String gradleVersion = KaslVersions.gradleVersion(root.resolve("gradle.properties"));
            Skeleton.Result result = Skeleton.compare(Skeleton.released(root.resolve(SKELETON_RELEASED)), current,
                    gradleVersion == null ? "" : gradleVersion, root.resolve(TemplateChecks.UPGRADE_NOTES_DIR));
            printAll(result.lines());
            // 기준이 생길 때까지 지금 지문을 작업 폴더에 남긴다(릴리스 때 release freeze가 같은 값을 적는다)
            Files.writeString(work.resolve("skeleton-fingerprint.txt"), current + "\n", StandardCharsets.UTF_8);
            if (result.skipped()) {
                Skips.report(out, "템플릿 지문의 비교", "릴리스한 버전이 없습니다(" + SKELETON_RELEASED + "가 비어 있습니다)");
            } else if (!result.ok()) {
                fail("템플릿이 바뀌었는데 업그레이드 안내가 없습니다");
            }
        }

        // ---- ② ----

        private void stepPack() throws IOException {
            step("② 코어 프론트 패키지를 패키지 파일로 만듭니다 (build/npm)");
            if (!context.flag("KASL_CHECK_SKIP_CORE_BUILD")) {
                // 다른 프론트 명령처럼 frontend/node_modules가 없으면 잠금 파일대로 먼저 설치한다
                FrontendModules.ensureOrFail(root, root.resolve("frontend"), out);
            }
            packages(LocalPackages.npm(packageSettings(), out, LocalPackages::system));
            npmVersion = LocalPackages.npmVersion(root);
        }

        private LocalPackages.Settings packageSettings() {
            return new LocalPackages.Settings(root, work, false, context.flag("KASL_CHECK_SKIP_CORE_BUILD"));
        }

        /** 패키지 준비의 결과: 실패면 기록의 끝을 보이고 끝낸다. */
        private void packages(LocalPackages.@Nullable Failure failure) {
            if (failure == null) {
                return;
            }
            Path log = failure.log();
            if (log != null) {
                tail(log, 30);
            }
            fail(failure.message());
            throw finishNow();
        }

        /**
         * 사이트 빌드의 기록에서 로그 누출 검사의 결과 줄을 옮겨 찍는다. 표시 값이 없어 검사하지 않은 작업은 건너뛴 검사로 드러낸다. 결과 줄이 하나도 없으면 테스트 작업이 돌지 않은 것이다.
         */
        private void leakScanLines(Path log, String label) {
            List<String> lines = leakScan(Logs.lines(log), label);
            if (lines.isEmpty()) {
                fail(label + ": 빌드 기록에 로그 누출 검사의 결과 줄이 없습니다(테스트 작업이 실행되지 않았습니다)");
                return;
            }
            printAll(lines);
        }

        // ---- ③ ----

        private static long countFiles(Path dir) throws IOException {
            try (Stream<Path> walk = Files.walk(dir)) {
                return walk.filter(Files::isRegularFile)
                        .filter(path -> !dir.relativize(path)
                                .startsWith(".git"))
                        .count();
            }
        }

        private void stepGenerate() throws IOException {
            step("③ 새 사이트 생성기(jar)로 견본 사이트를 만듭니다 (java -jar kasl-new-site-<버전>.jar … --yes)");
            Path rootGradlew = root.resolve(Os.isWindows() ? "gradlew.bat" : "gradlew");
            Path log = work.resolve("new-site-jar.log");
            if (!toLog(gradle(root, rootGradlew, "--no-daemon", "--quiet", ":kasl-new-site:jar"), log).ok()) {
                tail(log, 30);
                fail("새 사이트 생성기 jar 빌드 (기록: " + log + ")");
                throw finishNow();
            }
            String gradleVersion = KaslVersions.gradleVersion(root.resolve("gradle.properties"));
            version = gradleVersion == null ? "" : gradleVersion;
            Path jarFile = root.resolve("tools/kasl-new-site/build/libs/kasl-new-site-" + version + ".jar");
            if (!Files.isRegularFile(jarFile)) {
                fail("새 사이트 생성기 jar가 없습니다: " + jarFile);
                throw finishNow();
            }
            generatorJar = jarFile;
            print("생성기: " + root.relativize(jarFile) + " (" + Files.size(jarFile) + " 바이트)");
            List<String> args = sampleArgs();
            boolean git = Tools.has("git");
            if (!git) {
                args.add("--no-git");
                Skips.report(out, "만든 사이트의 git 저장소", "git이 설치되어 있지 않습니다(생성기를 --no-git으로 실행했습니다)");
            }
            Path newLog = work.resolve("new-site.log");
            int status = newSite(site, newLog, args);
            printAll(Logs.lines(newLog));
            if (status != 0 || !Files.isDirectory(site.resolve("backend")) || !Files.isDirectory(site.resolve(
                    "frontend"))) {
                fail("새 사이트 생성기가 사이트를 만들지 못했습니다(종료 코드 " + status + ", 기록: " + newLog + ")");
                throw finishNow();
            }
            if (git) {
                // 생성기가 git 저장소를 만들고 파일을 올린다. 실행 비트는 git 색인에도 있어야 한다(Windows에서 받은 사람도 실행할 수 있게)
                ProcResult staged = Proc
                        .of("git", "-C", site.toString(), "ls-files", "--stage", "gradlew", "kasl")
                        .capture()
                        .run();
                long executables = staged.lines()
                        .stream()
                        .filter(line -> line.startsWith("100755 "))
                        .count();
                if (!staged.ok() || executables != 2) {
                    fail("만든 사이트의 git 색인에서 실행 파일 2개(gradlew, kasl)가 100755가 아닙니다: " + staged.lines());
                } else {
                    print("git 저장소: 파일을 git 색인에 추가했고 실행 파일 2개(gradlew, kasl)가 100755입니다");
                }
            }
        }

        /** 견본 사이트의 생성기 인자. infra와 package_name은 주지 않는다(기본값 recommended와 도메인에서 만든 패키지를 본다). */
        private List<String> sampleArgs() {
            List<String> args = new ArrayList<>(sets("site_code=" + CODE, "site_name=" + SITE_NAME,
                    "site_domain=" + CODE + ".example.org",
                    "admin_path=" + ADMIN_PATH, "admin_username=" + ADMIN_USERNAME, ORGANIZATION, PROCESSOR));
            args.addAll(sets(RETENTION));
            args.addAll(List.of("--yes", "--npm-dir", npmDir.toString(), "--kasl-repo", repo.toString()));
            return args;
        }

        // ---- ③-2 ----

        private void stepBadValues() throws IOException {
            step("③-2 나쁜 값의 거부 (값마다 깨끗한 폴더, 종료 코드 4와 오류 문구)");
            Path rejected = work.resolve("rejected");
            Path log = work.resolve("rejected.log");
            Path answers = work.resolve("bad-value.answers");
            List<BadValues.BadValue> values = BadValues.all();
            int count = 0;
            for (BadValues.BadValue value : values) {
                List<String> extra = new ArrayList<>();
                if (!value.pair()
                        .startsWith("site_code=")) {
                    extra.addAll(sets("site_code=okcode"));
                }
                if (!value.pair()
                        .startsWith("site_domain=")) {
                    extra.addAll(sets("site_domain=sample.example.org"));
                }
                if (!value.pair()
                        .startsWith("legal_organization_type=")) {
                    extra.addAll(sets(ORGANIZATION));
                }
                if (!value.pair()
                        .startsWith("legal_processor_name=")) {
                    extra.addAll(sets(PROCESSOR));
                }
                for (String retention : RETENTION) {
                    if (!value.pair()
                            .startsWith(retention.substring(0, retention.indexOf('=') + 1))) {
                        extra.addAll(sets(retention));
                    }
                }
                // 검사 대상은 생성기의 값 검증이다. 명령줄은 Windows에서 ANSI 코드 페이지로 바뀌어(그 밖의 글자는 ?) 값이 달라지므로
                // 답변 파일(UTF-8)로 준다. 답변 파일은 한 줄에 하나라 줄바꿈이 든 값만 --set으로 준다
                if (value.pair()
                        .contains("\n")
                        || value.pair()
                                .contains("\r")) {
                    extra.addAll(sets(value.pair()));
                } else {
                    Files.writeString(answers, value.pair() + "\n", StandardCharsets.UTF_8);
                    extra.addAll(List.of("--answers", answers.toString()));
                }
                extra.addAll(List.of("--yes", "--no-git"));
                String shown = BadValues.display(value.pair());
                FileOps.deleteRecursively(rejected);
                int status = newSite(rejected, log, extra);
                if (status != 4) {
                    tail(log, 3);
                    fail("나쁜 값: " + shown + " 를 검증 오류로 거부하지 않았습니다(종료 코드 " + status + ", 기대 4)");
                } else if (!Logs.containsFoldedText(log, value.message())) {
                    tail(log, 3);
                    fail("나쁜 값: " + shown + " 의 오류에 '" + value.message() + "'가 없습니다(다른 이유로 실패했습니다)");
                } else if (Files.exists(rejected)) {
                    fail("나쁜 값: " + shown + " 를 거부했는데 폴더가 만들어졌습니다");
                } else {
                    count++;
                }
            }
            print("나쁜 값 " + values.size() + "가지: 거부 " + count + "번(종료 코드 4와 오류 문구 확인)");
            // 질문에 없는 이름은 사용법 오류(2)다. 버전(생성기의 버전으로 만든다)도 그렇다
            for (String[] usage : new String[][]{{"kasl_version=0.1.0", "모르는 이름입니다: kasl_version"},
                    {"bogus=1", "모르는 이름입니다: bogus"}}) {
                FileOps.deleteRecursively(rejected);
                List<String> args = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                        ORGANIZATION, PROCESSOR, usage[0]));
                args.addAll(sets(RETENTION));
                args.addAll(List.of("--yes", "--no-git"));
                int status = newSite(rejected, log, args);
                if (status != 2 || !Logs.containsText(log, usage[1]) || Files.exists(rejected)) {
                    tail(log, 3);
                    fail("이름 " + usage[0] + " 를 사용법 오류(2, '" + usage[1] + "')로 거부하지 않았습니다(종료 코드 " + status + ")");
                }
            }
            // 기본값이 없는 값(도메인)을 --yes로 빠뜨리면 사용법 오류다
            FileOps.deleteRecursively(rejected);
            List<String> missing = new ArrayList<>(sets("site_code=okcode", ORGANIZATION, PROCESSOR));
            missing.addAll(sets(RETENTION));
            missing.addAll(List.of("--yes", "--no-git"));
            if (newSite(rejected, log, missing) != 2 || !Logs.containsText(log, "site_domain")) {
                tail(log, 3);
                fail("--yes에서 site_domain이 빠졌는데 사용법 오류(2)가 아닙니다");
            }
            // 운영 주체의 종류에는 기본값이 없다: --yes로 빠뜨리면 사용법 오류다
            FileOps.deleteRecursively(rejected);
            List<String> noOrganization = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    PROCESSOR));
            noOrganization.addAll(sets(RETENTION));
            noOrganization.addAll(List.of("--yes", "--no-git"));
            if (newSite(rejected, log, noOrganization) != 2 || !Logs.containsText(log, "legal_organization_type")
                    || Files.exists(rejected)) {
                tail(log, 3);
                fail("--yes에서 legal_organization_type이 빠졌는데 사용법 오류(2)가 아닙니다");
            }
            // 개인정보처리자의 이름에도 기본값이 없다(사이트 이름을 대신 쓰지 않는다): --yes로 빠뜨리면 사용법 오류다
            FileOps.deleteRecursively(rejected);
            List<String> noProcessor = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    ORGANIZATION));
            noProcessor.addAll(sets(RETENTION));
            noProcessor.addAll(List.of("--yes", "--no-git"));
            if (newSite(rejected, log, noProcessor) != 2 || !Logs.containsText(log, "legal_processor_name")
                    || Files.exists(rejected)) {
                tail(log, 3);
                fail("--yes에서 legal_processor_name이 빠졌는데 사용법 오류(2)가 아닙니다");
            }
            // 권장 인프라를 쓰지 않으면 백업 날수에도 기본값이 없다(자체 백업 방식이 정한다)
            FileOps.deleteRecursively(rejected);
            List<String> noBackup = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    ORGANIZATION, PROCESSOR, "infra=none"));
            noBackup.addAll(sets(RETENTION));
            noBackup.addAll(List.of("--yes", "--no-git"));
            if (newSite(rejected, log, noBackup) != 2 || !Logs.containsText(log, "legal_backup_retention_days")
                    || Files.exists(rejected)) {
                tail(log, 3);
                fail("--yes에서 infra=none인데 legal_backup_retention_days가 빠졌는데 사용법 오류(2)가 아닙니다");
            }
            // 운영 주체의 법적 성격의 나머지 질문에도 기본값이 없다: 빠진 질문을 한 번에 모두 알린다
            FileOps.deleteRecursively(rejected);
            List<String> noLegal = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    ORGANIZATION, PROCESSOR));
            for (String choice : RETENTION) {
                if (!choice.startsWith("legal_") || choice.contains("_retention_")) {
                    noLegal.addAll(sets(choice));
                }
            }
            noLegal.addAll(List.of("--yes", "--no-git"));
            boolean legalRejected = newSite(rejected, log, noLegal) == 2 && !Files.exists(rejected);
            for (String name : List.of("legal_child_protection", "legal_sensitive_membership",
                    "legal_telecom_business", "legal_damage_guarantee", "legal_ciso",
                    "legal_preventive_measure_operator")) {
                legalRejected &= Logs.containsText(log, name + ": [운영 주체의 법적 성격");
            }
            if (!legalRejected) {
                tail(log, 3);
                fail("--yes에서 운영 주체의 법적 성격 질문 2~7이 빠졌는데 모두 알리는 사용법 오류(2)가 아닙니다");
            }
            // 보관 기간에도 묻지 않을 때의 기본값이 없다(권장값과 제안 이유를 아무도 보지 않은 채 쓰지 않아야 한다)
            FileOps.deleteRecursively(rejected);
            List<String> noRetention = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    ORGANIZATION, PROCESSOR));
            noRetention.addAll(List.of("--yes", "--no-git"));
            if (newSite(rejected, log, noRetention) != 2
                    || !Logs.containsText(log, "legal_review_records_retention_years")
                    || Files.exists(rejected)) {
                tail(log, 3);
                fail("--yes에서 보관 기간(legal_*_retention_*)이 빠졌는데 사용법 오류(2)가 아닙니다");
            }
            // CI에도 기본값이 없다(저장소를 두는 곳은 만드는 사람만 안다): --yes로 빠뜨리면 사용법 오류다
            FileOps.deleteRecursively(rejected);
            List<String> noCi = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    ORGANIZATION, PROCESSOR));
            for (String choice : RETENTION) {
                if (!choice.startsWith("ci=")) {
                    noCi.addAll(sets(choice));
                }
            }
            noCi.addAll(List.of("--yes", "--no-git"));
            if (newSite(rejected, log, noCi) != 2 || !Logs.containsText(log, "--set ci=<값>")
                    || Files.exists(rejected)) {
                tail(log, 3);
                fail("--yes에서 ci가 빠졌는데 사용법 오류(2)가 아닙니다");
            }
            // 자기 검사: 좋은 값은 통과한다. 생성기가 다른 이유로 늘 실패하면 위의 나쁜 값도 거부된 것처럼 보인다.
            // 관리자 주소의 기본값: 기본값으로 두 번 만들어, 값이 /mgr- + 16진수 24자리(96비트)이고 서로 다른지 본다
            List<String> good = new ArrayList<>(sets("site_code=okcode", "site_domain=sample.example.org",
                    ORGANIZATION, PROCESSOR));
            good.addAll(sets(RETENTION));
            good.addAll(List.of("--yes", "--no-git"));
            List<String> defaultPaths = new ArrayList<>();
            for (int attempt = 1; attempt <= 2; attempt++) {
                FileOps.deleteRecursively(rejected);
                if (newSite(rejected, log, good) != 0) {
                    tail(log, 3);
                    fail("좋은 값(okcode, sample.example.org)으로 사이트를 만들지 못했습니다(" + attempt + "번째)");
                    continue;
                }
                Path yaml = rejected.resolve("backend/src/main/resources/application.yaml");
                String generated = yamlValue(yaml, "    path: ");
                if (!generated.matches("/mgr-[0-9a-f]{24}")) {
                    fail("관리자 주소의 기본값이 /mgr- + 16진수 24자리가 아닙니다(길이 " + generated.length() + "자)");
                }
                // 첫 관리자 아이디의 기본값: owner- + 16진수 8자리가 application.yaml의 kasl.admin.bootstrap-username에 들어간다
                String generatedUser = yamlValue(yaml, "    bootstrap-username: ").replace("\"", "");
                if (!generatedUser.matches("owner-[0-9a-f]{8}")) {
                    fail("첫 관리자 아이디의 기본값이 owner- + 16진수 8자리가 아닙니다: "
                            + generatedUser.substring(0, Math.min(40, generatedUser.length())));
                }
                if (!Logs.containsText(log, "이 PC에서 무작위로 정했습니다")) {
                    fail("생성기가 관리자 주소를 무작위로 정했다는 안내를 출력하지 않았습니다");
                }
                defaultPaths.add(generated);
            }
            FileOps.deleteRecursively(rejected);
            long distinct = defaultPaths.stream()
                    .filter(path -> !path.isEmpty())
                    .distinct()
                    .count();
            if (distinct != 2) {
                fail("기본값으로 만든 사이트의 관리자 주소가 겹칩니다(만든 수 2, 서로 다른 값 " + distinct + "개)");
            }
            if (!failed) {
                print("관리자 주소의 기본값: 사이트 2개를 기본값으로 만들어 모두 /mgr- + 16진수 24자리(96비트)이고 서로 다릅니다");
                print("첫 관리자 아이디의 기본값: 모두 owner- + 16진수 8자리이고 application.yaml의 bootstrap-username에 들어갑니다");
                print("사용법 오류: 모르는 이름(kasl_version 포함), 빠진 도메인·운영 주체의 종류·처리자 이름·(infra=none의) 백업 날수·보관 기간·CI는 종료 코드 2");
            }
            if (!Logs.hasLine(site.resolve("backend/src/main/resources/application.yaml"),
                    "    bootstrap-username: \"" + ADMIN_USERNAME + "\"")) {
                fail("견본 사이트의 application.yaml에 첫 관리자 아이디(kasl.admin.bootstrap-username)가 없습니다: 운영 환경에서 앱이 처음 시작하지 못합니다");
            }
        }

        /** {@code <접두어><값>} 줄의 값. 없으면 빈 문자열. */
        private static String yamlValue(Path file, String prefix) {
            for (String line : Logs.lines(file)) {
                if (line.startsWith(prefix)) {
                    return line.substring(prefix.length())
                            .strip();
                }
            }
            return "";
        }

        // ---- ③-3 ----

        private void stepQuoted() throws IOException {
            step("③-3 따옴표·#·:이 든 사이트 이름 (문맥에 맞게 이스케이프되는지)");
            String quotedName = "데모 \"재단\": #1 O'Brien & 친구들";
            List<String> quoted = new ArrayList<>(sets("site_code=okcode", "site_name=" + quotedName,
                    "site_domain=sample.example.org", "admin_path=/mgr-okcode", "admin_username=owner-okcode",
                    ORGANIZATION, PROCESSOR));
            quoted.addAll(sets(RETENTION));
            quoted.addAll(List.of("--yes", "--no-git"));
            Path dir = work.resolve("quoted");
            Path log = work.resolve("quoted.log");
            FileOps.deleteRecursively(dir);
            if (newSite(dir, log, quoted) != 0) {
                tail(log, 3);
                fail("따옴표가 든 사이트 이름으로 사이트를 만들지 못했습니다");
            } else {
                checkReport(() -> TemplateChecks.quotedName(dir, quotedName), "따옴표·#·:이 든 사이트 이름이 채운 파일을 깨뜨립니다");
            }
            FileOps.deleteRecursively(dir);
        }

        // ---- ③-4 ----

        private void stepInit() throws IOException {
            step("③-4 관리자 주소와 첫 관리자 아이디 없이 만든 사이트를 init이 채웁니다");
            Path dir = work.resolve("init");
            FileOps.deleteRecursively(dir);
            RepoSiteTemplate.generate(root, dir, RepoSiteTemplate.withSampleChoices(Map.of("site_code", "okcode",
                    "site_domain", "sample.example.org", "legal_organization_type", "commercial",
                    "legal_processor_name",
                    "주식회사 " + SITE_NAME)), version, null);
            Path yaml = dir.resolve("backend/src/main/resources/application.yaml");
            if (!Logs.containsText(yaml, SiteInit.placeholder("admin_path")) || !Logs.containsText(yaml,
                    SiteInit.placeholder("admin_username"))) {
                fail("관리자 주소와 첫 관리자 아이디 없이 만든 사이트에 자리 표시가 없습니다");
            }
            ByteArrayOutputStream first = new ByteArrayOutputStream();
            int firstStatus = initIn(dir, first, List.of());
            String path = yamlValue(yaml, "    path: ");
            if (firstStatus != 0 || !path.matches("/mgr-[0-9a-f]{24}") || Logs.containsText(yaml, "KASL-INIT-")) {
                print(first.toString(StandardCharsets.UTF_8));
                fail("init이 자리 표시를 채우지 못했습니다(종료 코드 " + firstStatus + ")");
            }
            ByteArrayOutputStream again = new ByteArrayOutputStream();
            if (initIn(dir, again, List.of()) != 0 || !again.toString(StandardCharsets.UTF_8)
                    .contains("채울 자리가 없습니다")) {
                print(again.toString(StandardCharsets.UTF_8));
                fail("이미 채운 사이트에서 init이 할 일이 없다는 안내를 출력하지 않았습니다");
            }
            FileOps.deleteRecursively(dir);
            RepoSiteTemplate.generate(root, dir, RepoSiteTemplate.withSampleChoices(Map.of("site_code", "okcode",
                    "site_domain", "sample.example.org", "legal_organization_type", "commercial",
                    "legal_processor_name",
                    "주식회사 " + SITE_NAME)), version, null);
            if (initIn(dir, new ByteArrayOutputStream(), List.of("--set", "admin_path=/api")) != 4) {
                fail("init이 나쁜 관리자 주소(/api)를 검증 오류(4)로 거부하지 않았습니다");
            }
            FileOps.deleteRecursively(dir);
            if (!failed) {
                print("init: 자리 표시를 /mgr- + 16진수 24자리와 무작위 이름으로 채우고, 다시 부르면 할 일이 없다고 안내하고, 나쁜 값은 4로 거부합니다");
            }
        }

        /** 사이트 폴더 {@code dir}에서 {@code init}을 이 JVM 안에서 부른다(사이트의 ./kasl site init과 같은 코드). 종료 코드. */
        private int initIn(Path dir, ByteArrayOutputStream output, List<String> args) throws IOException {
            PrintStream stream = new PrintStream(output, true, StandardCharsets.UTF_8);
            Context initContext = new Context(new Workspace(dir, Workspace.Kind.SITE), dir, context.env(), stream,
                    stream, context.cleanups());
            try {
                return new InitCommand().run(initContext, args);
            } catch (DevToolException e) {
                stream.println(e.getMessage());
                return e.exitCode();
            }
        }

        // ---- ④ ----

        private void stepRendered() throws IOException {
            step("④ 만든 결과");
            // CI 워크플로(${{ … }})와 문서 사본(.claude/kasl/docs/, 글 속 예시 코드)은 템플릿 파일이 아니라 그대로 둔 파일이다
            Path docsCopy = site.resolve(ManagedDocs.PREFIX);
            List<String> leftover = leftoverPlaceholders(site, Set.of(".github", ".forgejo", ".git", ".gradle"),
                    Pattern.compile("\\{\\{")).stream()
                    .filter(path -> !Path.of(path)
                            .startsWith(docsCopy))
                    .toList();
            if (!leftover.isEmpty()) {
                fail("채우지 못한 자리가 있습니다: " + String.join("\n", leftover));
            }
            if (anyFile(site, path -> path.getFileName()
                    .toString()
                    .endsWith(".tmpl")
                    || path.toString()
                            .contains("__package__"))) {
                fail("템플릿 파일의 흔적(.tmpl, __package__)이 남아 있습니다");
            }
            for (String expected : List.of("settings.gradle.kts", "gradle.properties", "README.md", "CLAUDE.md",
                    ".claude/kasl/KASL.md", ".gitignore", ".editorconfig", ".gitattributes", "backend/build.gradle.kts",
                    "backend/src/main/resources/application.yaml",
                    "backend/src/main/java/" + PACKAGE_PATH + "/SiteApplication.java",
                    "backend/src/main/java/" + PACKAGE_PATH + "/package-info.java",
                    ".claude/skills/new-feature/SKILL.md", ".claude/skills/a11y-review/SKILL.md",
                    ".github/workflows/ci.yml", ".semgrepignore", "renovate.json", "kasl", "kasl.cmd",
                    "frontend/package.json",
                    "frontend/vite.config.ts", "frontend/src/site.ts", "frontend/src/i18n.ts",
                    "frontend/src/kasl-env.d.ts", "frontend/src/generated/build-settings.ts",
                    "frontend/src/generated/site-api.ts", "frontend/test/kasl.test.ts",
                    "frontend/e2e/real/first-admin.setup.ts", "frontend/e2e/real/site.spec.ts")) {
                if (!Files.isRegularFile(site.resolve(expected))) {
                    fail("파일이 없습니다: " + expected);
                }
            }
            for (String absent : ABSENT) {
                if (Files.exists(site.resolve(absent))) {
                    fail("만들지 않아야 하는 파일이 있습니다(KASL 기본값이 대신합니다): " + absent);
                }
            }
            if (Os.isPosix()) {
                for (String executable : List.of("gradlew", "kasl")) {
                    if (!Files.isExecutable(site.resolve(executable))) {
                        fail("실행 권한이 없습니다: " + executable);
                    }
                }
            }
            // Windows의 실행 스크립트(kasl.cmd)는 CRLF여야 한다(cmd.exe가 LF만 있는 배치 파일의 레이블·괄호를 잘못 읽는다)
            if (!TemplateChecks.crlfOnly(site.resolve("kasl.cmd"))) {
                fail("kasl.cmd가 없거나 줄 끝이 CRLF가 아닙니다");
            }
            if (!Logs.hasLine(site.resolve("backend/src/main/resources/application.yaml"),
                    "    code: \"" + CODE + "\"")) {
                fail("application.yaml의 kasl.site.code");
            }
            if (!Logs.containsText(site.resolve("frontend/src/i18n.ts"), "'site.name': '" + SITE_NAME + "',")) {
                fail("프론트 사전의 사이트 이름");
            }
            if (!Logs.containsText(site.resolve("frontend/package.json"),
                    "\"@isaacwell/kasl\": \"file:" + npmDir.toString()
                            .replace('\\', '/') + "/isaacwell-kasl-" + npmVersion + ".tgz\"")) {
                fail("frontend/package.json의 코어 패키지 경로");
            }
            Path properties = site.resolve("gradle.properties");
            if (!Logs.hasLine(properties, "kaslVersion=" + version) || !Logs.hasLine(properties,
                    "kaslUpgradedVersion=" + version) || !Logs.contains(properties, "^kaslRepo=file:")) {
                fail("gradle.properties의 kaslVersion·kaslUpgradedVersion(" + version + ")이나 kaslRepo");
            }
            // 권장 인프라를 쓰는가. 질문 infra의 기본값은 recommended다
            if (!Logs.hasLine(properties, "kaslInfra=recommended")) {
                fail("gradle.properties의 kaslInfra=recommended (질문 infra의 기본값)");
            }
            if (!Logs.containsText(site.resolve("README.md"), "./kasl ops add server")
                    || !Logs.containsText(work.resolve("new-site.log"), "./kasl ops add server")) {
                fail("권장 인프라 사이트의 README와 생성기의 안내에 ./kasl ops add server가 없습니다");
            }
            // CI는 고른 곳(견본은 github)의 파일만 만든다: 다른 곳의 파일은 있어도 돌지 않는다
            if (!Logs.hasLine(properties, "kaslCi=github")) {
                fail("gradle.properties의 kaslCi=github (견본 사이트의 답 ci=github)");
            }
            if (Files.exists(site.resolve(".forgejo"))) {
                fail("ci=github 사이트에 .forgejo/가 있습니다(고른 곳의 CI 파일만 만들어야 합니다)");
            }
            if (!Logs.containsText(site.resolve("CLAUDE.md"), "kaslCi=github")) {
                fail("ci=github 사이트의 CLAUDE.md에 CI 안내(kaslCi=github)가 없습니다");
            }
            if (!Logs.containsText(site.resolve("CLAUDE.md"), "@.claude/kasl/KASL.md")) {
                fail("CLAUDE.md가 KASL 공통 지침(@.claude/kasl/KASL.md)을 가져오지 않습니다");
            }
            try {
                for (String name : List.of("renovate.json", "frontend/package.json", "frontend/tsconfig.json")) {
                    TemplateChecks.json(site.resolve(name));
                }
            } catch (RuntimeException e) {
                print(String.valueOf(e.getMessage()));
                fail("JSON 파일을 읽지 못했습니다");
            }
            // Renovate는 자동 병합을 어디에도 켜지 않는다(보안 갱신 포함): 맨 위에서 끄고, 규칙 어디에도 켜는 값이 없어야 한다
            TemplateChecks.Report renovate = TemplateChecks.renovateAutomerge(site.resolve("renovate.json"));
            printAll(renovate.lines());
            if (!renovate.ok()) {
                fail("renovate.json이 자동 병합을 켭니다");
            }
            // KASL이 관리하는 파일: 이 버전의 원본(템플릿 원본 + 표시 줄)과 바이트까지 같아야 한다(upgrade --check와 같은 기준)
            List<SiteFile> managed = ManagedFiles.expected(RepoSiteTemplate.load(root), version, SiteCi.GITHUB);
            List<String> differ = new ArrayList<>();
            for (SiteFile file : managed) {
                Path path = site.resolve(file.path());
                if (!Files.isRegularFile(path) || !Arrays.equals(Files.readAllBytes(path), file.content())) {
                    differ.add(file.path());
                }
            }
            if (differ.isEmpty()) {
                print("KASL이 관리하는 파일 " + managed.size() + "개: 이 버전의 원본과 같습니다");
            } else {
                fail("KASL이 관리하는 파일이 이 버전의 원본과 다릅니다: " + String.join(", ", differ));
            }
            print("파일 " + countFiles(site) + "개");
        }

        /** .git 밖의 파일 가운데 {@code test}에 맞는 것이 있는가. */
        private static boolean anyFile(Path dir, Predicate<Path> test) throws IOException {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path path : walk.filter(Files::isRegularFile)
                        .toList()) {
                    if (dir.relativize(path)
                            .startsWith(".git")) {
                        continue;
                    }
                    if (test.test(path)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * 이름이 {@code excludedDirs}인 폴더(어느 깊이든) 밖의 텍스트 파일(NUL 바이트가 없는 것) 가운데 정규식에 맞는 곳이 있는 파일(이름 순).
         */
        static List<String> leftoverPlaceholders(Path dir, Set<String> excludedDirs, Pattern pattern)
                throws IOException {
            List<String> found = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path path : walk.filter(Files::isRegularFile)
                        .sorted()
                        .toList()) {
                    Path relative = dir.relativize(path);
                    boolean excluded = false;
                    for (int i = 0; i < relative.getNameCount() - 1; i++) {
                        if (excludedDirs.contains(relative.getName(i)
                                .toString())) {
                            excluded = true;
                        }
                    }
                    byte[] data = Files.readAllBytes(path);
                    if (excluded || indexOfZero(data)) {
                        continue;
                    }
                    if (pattern.matcher(new String(data, StandardCharsets.UTF_8))
                            .find()) {
                        found.add(path.toString());
                    }
                }
            }
            return found;
        }

        private static boolean indexOfZero(byte[] data) {
            for (byte b : data) {
                if (b == 0) {
                    return true;
                }
            }
            return false;
        }

        // ---- ④-2 ----

        private void stepNoneGenerate() throws IOException {
            step("④-2 권장 인프라를 쓰지 않는 구성 (--set infra=none: 견본 사이트와 다른 파일, deploy/ 없음, 생성기의 안내)");
            FileOps.deleteRecursively(noneSite);
            List<String> args = sampleArgs();
            args.addAll(sets("infra=none", "legal_backup_retention_days=60"));
            args.add("--no-git");
            Path log = work.resolve("new-site-none.log");
            int status = newSite(noneSite, log, args);
            if (status != 0) {
                tail(log, 10);
                fail("infra=none으로 사이트를 만들지 못했습니다(종료 코드 " + status + ", 기록: " + log + ")");
                return;
            }
            // 두 구성은 gradle.properties의 kaslInfra, README의 안내, 권장 인프라의 deploy/만 다르다: 그래서 ⑧-4는 gradle.properties만 바꿔 빌드한다
            List<String> differ = TemplateChecks.differingFiles(site, noneSite);
            if (!differ.equals(List.of("README.md", "deploy/README.md", "deploy/site.conf", "gradle.properties"))) {
                fail("infra=none 사이트와 견본 사이트의 다른 파일이 README.md, gradle.properties, deploy/가 아닙니다: " + differ);
            }
            Path properties = noneSite.resolve("gradle.properties");
            if (!Logs.hasLine(properties, "kaslInfra=none") || Logs.containsText(properties, "kaslInfra=recommended")) {
                fail("infra=none 사이트의 gradle.properties에 kaslInfra=none이 없습니다");
            }
            Path readme = noneSite.resolve("README.md");
            if (!Logs.containsText(readme, "docs/environment/README.md") || Logs.containsText(readme, "site-conf")) {
                fail("infra=none 사이트의 README가 운영 환경 조건 문서를 가리키지 않거나 권장 인프라의 사이트 설정을 안내합니다");
            }
            if (!Logs.containsText(log, "docs/environment/README.md") || Logs.containsText(log, "site-conf")) {
                tail(log, 5);
                fail("infra=none일 때 생성기가 운영 환경 조건 문서를 안내하지 않거나 권장 인프라의 사이트 설정을 안내합니다");
            }
            if (Files.exists(noneSite.resolve("deploy"))) {
                fail("infra=none 사이트에 deploy/가 있습니다");
            }
            if (!failed) {
                print("infra=none: 견본 사이트와 다른 파일은 " + differ + "뿐이고, kaslInfra=none, deploy/ 없음, 운영 환경 조건 문서를 안내합니다");
            }
        }

        // ---- ④-3 ----

        private void stepEnglishGenerate() throws IOException {
            step("④-3 한국어와 영어로 운영하는 구성 (--set site_locales=ko,en: 견본 사이트와 다른 파일, 언어 목록과 사전)");
            FileOps.deleteRecursively(englishSite);
            List<String> args = sampleArgs();
            args.addAll(sets("site_locales=ko,en"));
            args.add("--no-git");
            Path log = work.resolve("new-site-en.log");
            int status = newSite(englishSite, log, args);
            if (status != 0) {
                tail(log, 10);
                fail("site_locales=ko,en으로 사이트를 만들지 못했습니다(종료 코드 " + status + ", 기록: " + log + ")");
                return;
            }
            // 두 구성은 언어 목록과 사전만 다르다: 빌드는 견본 사이트에 이 파일들을 잠시 넣어 한 번 더 돌린다(⑧-5)
            List<String> differ = TemplateChecks.differingFiles(site, englishSite);
            if (!differ.equals(ENGLISH_FILES)) {
                fail("site_locales=ko,en 사이트와 견본 사이트의 다른 파일이 " + ENGLISH_FILES + "가 아닙니다: " + differ);
            }
            // Logs는 줄 단위로 본다: 들여쓰기까지 같은 줄을 찾는다
            if (!Logs.hasLine(englishSite.resolve("backend/src/main/resources/application.yaml"),
                    "    locales: [ko, en]")
                    || !Logs.hasLine(site.resolve("backend/src/main/resources/application.yaml"),
                            "    locales: [ko]")) {
                fail("application.yaml의 kasl.i18n.locales가 답(견본 [ko], 영어 구성 [ko, en])과 다릅니다");
            }
            if (!Logs.containsText(englishSite.resolve("frontend/src/i18n.ts"), "{ en: mergeMessages(en) }")) {
                fail("영어 구성의 src/i18n.ts에 영어 사전이 없습니다");
            }
            if (!failed) {
                print("site_locales=ko,en: 견본 사이트와 다른 파일은 " + differ + "뿐입니다");
            }
        }

        // ---- ⑤ ⑥ ----

        private void stepPublish() throws IOException {
            step("⑤ KASL 모듈과 Gradle 플러그인을 폴더 저장소에 배포 (build/repo)");
            packages(LocalPackages.gradle(packageSettings(), out, LocalPackages::system));
        }

        private void stepSiteTools() throws IOException {
            step("⑤-2 만든 사이트의 개발 도구 (./kasl upgrade --check, init)");
            // 실행 스크립트가 폴더 저장소에서 이 버전의 kasl-devtools를 받아 설치한다(:backend:installKaslDev)
            Path log = work.resolve("site-tools.log");
            if (toLog(siteKaslDev("upgrade", "--check"), log).ok()) {
                printAll(Logs.tail(log, 1));
            } else {
                tail(log, 30);
                fail("./kasl upgrade --check: 만든 사이트의 KASL이 관리하는 파일이 이 버전의 원본과 다릅니다 (기록: " + log + ")");
            }
            Path initLog = work.resolve("site-init.log");
            if (toLog(siteKaslDev("site", "init"), initLog).ok() && Logs.containsText(initLog, "채울 자리가 없습니다")) {
                printAll(Logs.tail(initLog, 1));
            } else {
                tail(initLog, 20);
                fail("./kasl site init: 생성기가 채운 사이트에서 할 일이 없다는 안내를 출력하지 않았습니다 (기록: " + initLog + ")");
            }
            // 권장 인프라(kaslInfra=recommended): 생성기가 답한 값으로 deploy/site.conf를 만들었고, 생성 직후 검사가 통과한다.
            // 서버 규모는 서버마다 서버 파일에 두므로 site.conf에 없다
            Path infraLog = work.resolve("site-infra.log");
            if (Logs.hasLine(site.resolve("deploy/site.conf"), "SITE=" + CODE)
                    && Logs.hasLine(site.resolve("deploy/site.conf"), "SITE_DOMAIN=" + CODE + ".example.org")
                    && !Logs.containsText(site.resolve("deploy/site.conf"), "SERVER_SIZE")
                    && toLog(siteKaslDev("ops", "check", "site-conf"), infraLog).ok()) {
                print("./kasl ops check site-conf: 생성기가 만든 deploy/site.conf가 답과 같고 문제가 없습니다(SERVER_SIZE 없음)");
            } else {
                tail(infraLog, 20);
                fail("생성기가 만든 deploy/site.conf와 ./kasl ops check site-conf (기록: " + infraLog + ")");
            }
            // MODULES는 생성 직후 비어 있고(템플릿에는 선택 모듈이 없다), 백엔드 의존성과 다르면 검사가 실패한다
            Path siteConf = site.resolve("deploy/site.conf");
            Path modulesLog = work.resolve("site-infra-modules.log");
            if (Logs.hasLine(siteConf, "MODULES=") && Logs.hasLine(siteConf, "UPLOAD_MAX_MIB=27")) {
                String original = Files.readString(siteConf);
                Files.writeString(siteConf, original.replace("\nMODULES=\n", "\nMODULES=board\n"));
                ProcResult differ = toLog(siteKaslDev("ops", "check", "site-conf"), modulesLog);
                Files.writeString(siteConf, original);
                if (differ.ok() || !Logs.containsText(modulesLog, "백엔드 의존성의 선택 모듈")) {
                    tail(modulesLog, 20);
                    fail("./kasl ops check site-conf: MODULES가 백엔드 의존성과 달라도 실패하지 않았습니다 (기록: " + modulesLog + ")");
                } else {
                    print("./kasl ops check site-conf: MODULES(board)가 백엔드 의존성(없음)과 다르면 실패합니다");
                }
            } else {
                fail("생성기가 만든 site.conf에 MODULES=(선택 모듈 없음)와 UPLOAD_MAX_MIB=27이 없습니다");
            }
            // 방문자 접속 로그를 지우는 날수는 앱 설정(처리방침에 적히는 날수)과 같은 답이고, 다르면 검사가 실패한다
            Path accessLogLog = work.resolve("site-infra-access-log.log");
            if (Logs.hasLine(siteConf, "ACCESS_LOG_KEEP_DAYS=93")) {
                String original = Files.readString(siteConf);
                Files.writeString(siteConf,
                        original.replace("\nACCESS_LOG_KEEP_DAYS=93\n", "\nACCESS_LOG_KEEP_DAYS=60\n"));
                ProcResult differ = toLog(siteKaslDev("ops", "check", "site-conf"), accessLogLog);
                Files.writeString(siteConf, original);
                if (differ.ok() || !Logs.containsText(accessLogLog, "ACCESS_LOG_KEEP_DAYS(60)")) {
                    tail(accessLogLog, 20);
                    fail("./kasl ops check site-conf: ACCESS_LOG_KEEP_DAYS가 앱의 접속 로그 날수와 달라도 실패하지 않았습니다 (기록: "
                            + accessLogLog
                            + ")");
                } else {
                    print("./kasl ops check site-conf: ACCESS_LOG_KEEP_DAYS(60)가 앱의 접속 로그 날수(93)와 다르면 실패합니다");
                }
            } else {
                fail("생성기가 만든 site.conf에 ACCESS_LOG_KEEP_DAYS=93(앱 설정의 접속 로그 날수)이 없습니다");
            }
            stepServerFile();
        }

        /**
         * 서버 파일: {@code ops add server --set … --yes}로 묻지 않고 만든 파일을 {@code ops check site-conf}가 함께 보고, 없는 별칭으로 배포하면
         * SSH에 닿기 전에 등록된 별칭을 알리며 멈춘다. 만든 파일은 지워 뒤 단계에 남기지 않는다.
         */
        private void stepServerFile() throws IOException {
            Path servers = site.resolve("deploy/servers");
            Path prepareLog = work.resolve("site-prepare-server.log");
            Path script = servers.resolve("dev.user-data.sh");
            // 지어낸 공개 키다(모양만 맞다). 서버 번호와 계정은 뒤의 ops add server가 이어 쓴다
            String sshKey = "sk-ssh-ed25519@openssh.com AAAAGnNrLXNzaC1lZDI1NTE5QG9wZW5zc2guY29tAAAAI" + "A".repeat(47)
                    + "BHNzaDo=";
            String wgKey = "AQ" + "A".repeat(41) + "=";
            ProcResult prepared = toLog(siteKaslDev("ops", "prepare", "server", "dev", "--set", "FIRST_OPERATOR=kim",
                    "--set", "FIRST_OPERATOR_SSH_KEY=" + sshKey, "--set", "FIRST_OPERATOR_WG_KEY=" + wgKey, "--set",
                    "SERVER_NUMBER=7", "--yes"), prepareLog);
            if (prepared.ok() && Logs.hasLine(script, "SERVER_NUMBER=\"7\"")
                    && Logs.hasLine(script, "WG_PORT=\"51820\"")) {
                print("./kasl ops prepare server dev --set …: 받은 서버 도구 번들의 시작 스크립트를 채웁니다");
            } else {
                tail(prepareLog, 20);
                fail("./kasl ops prepare server (기록: " + prepareLog + ")");
            }
            Path addLog = work.resolve("site-add-server.log");
            Path checkLog = work.resolve("site-servers-check.log");
            ProcResult added = toLog(siteKaslDev("ops", "add", "server", "dev", "--set", "PRODUCTION=no", "--set",
                    "SIZE=standard", "--set", "PROVIDER=lightsail", "--yes"), addLog);
            if (added.ok() && Logs.hasLine(servers.resolve("dev.conf"), "WG_ADDRESS=10.88.7.1")
                    && Logs.hasLine(servers.resolve("dev.conf"), "SSH_USER=kim")
                    && toLog(siteKaslDev("ops", "check", "site-conf"), checkLog).ok()
                    && Logs.containsText(checkLog, "deploy/servers/dev.conf: 문제 없음")) {
                print("./kasl ops add server dev --set …: 서버 파일을 만들고 ./kasl ops check site-conf가 함께 봅니다");
            } else {
                tail(addLog, 20);
                tail(checkLog, 20);
                fail("./kasl ops add server와 서버 파일 검사 (기록: " + addLog + ", " + checkLog + ")");
            }
            Path nopeLog = work.resolve("site-deploy-nope.log");
            ProcResult nope = toLog(siteKaslDev("ops", "deploy", "nope", "localhost/" + CODE + ":0.0.1"), nopeLog);
            if (nope.exitCode() == 1 && Logs.containsText(nopeLog, "서버 별칭 \"nope\"가 없습니다")
                    && Logs.containsText(nopeLog, "등록된 별칭: dev")) {
                print("./kasl ops deploy nope …: SSH에 닿기 전에 등록된 별칭(dev)을 알리며 멈춥니다");
            } else {
                tail(nopeLog, 10);
                fail("./kasl ops deploy가 없는 별칭에서 등록된 별칭을 알리며 멈추지 않았습니다(종료 코드 " + nope.exitCode() + ")");
            }
            FileOps.deleteRecursively(servers);
        }

        private void stepLock() {
            step("⑥ 잠금 파일을 만듭니다 (./kasl update dependency-locks: README의 \"처음 한 번\")");
            // 사이트 명령이 백엔드(backend:dependencies --write-locks)와 프론트(npm install)의 잠금 파일을 쓴다
            Path log = work.resolve("site-locks.log");
            if (!toLog(siteKaslDev("update", "dependency-locks"), log).ok()) {
                tail(log, 40);
                fail("./kasl update dependency-locks (기록: " + log + ")");
                throw finishNow();
            }
            if (!nonEmpty(site.resolve("backend/gradle.lockfile"))) {
                fail("./kasl update dependency-locks가 의존성 잠금 파일(backend/gradle.lockfile)을 만들지 않았습니다");
                throw finishNow();
            }
            Path lock = site.resolve("frontend/package-lock.json");
            if (!Files.isRegularFile(lock)) {
                fail("./kasl update dependency-locks가 package-lock.json을 만들지 않았습니다");
                throw finishNow();
            }
            print("잠금 파일: backend/gradle.lockfile, frontend/package-lock.json(패키지 " + (TemplateChecks.json(lock)
                    .path("packages")
                    .size() - 1) + "개)");
            // npm install이 만든 node_modules를 지워 ⑦의 빌드가 npm ci부터 하게 한다
            FileOps.deleteRecursively(site.resolve("frontend/node_modules"));
        }

        private Path siteGradlew() {
            return site.resolve(Os.isWindows() ? "gradlew.bat" : "gradlew");
        }

        // ---- ⑦ ⑧ ----

        private void stepBuild() throws IOException {
            step("⑦ 만든 사이트를 빌드합니다 (./gradlew build: 백엔드, 생성 파일 다시 만들기, 프론트 검사와 빌드, 실행 jar)");
            // --write-locks를 주지 않는다: ⑥이 쓴 잠금 파일에 빠진 것이 있으면 여기서 실패한다
            Path log = work.resolve("site-build.log");
            // ⑩-2가 돌릴 저장소의 spec도 사이트의 타입·린트·포맷 검사를 받는다
            addRepoSpec();
            if (toLog(gradle(site, siteGradlew(), "--no-daemon", "-PkaslRepo=" + repo, "build", "extractBootstrapSql"),
                    log).ok()) {
                printAll(Logs.grep(log, "^BUILD "));
                // 프론트 빌드가 "관리자 주소가 빌드 파일에 없다"를 실제로 검사했는지 본다: 플러그인이 설정의 관리자 주소를 넘겨야 그 검사가 돈다
                if (!Logs.contains(log, "\\[kasl\\] 관리자 주소 검사: 빌드 파일 [0-9]*개를 확인했습니다")) {
                    fail("프론트 빌드가 관리자 주소 검사를 하지 않았습니다(플러그인이 kasl.admin.path를 넘기지 않았습니다. 기록: " + log + ")");
                }
                if (Logs.containsText(log, ADMIN_PATH)) {
                    fail("빌드 기록에 관리자 주소가 출력되었습니다");
                }
                leakScanLines(log, "빈 사이트");
                // 사이트 공통 계약 테스트는 플러그인이 만들어 더한다(generateKaslSiteTests)
                List<String> contracts = Logs.grep(log, "KASL 계약 테스트 [0-9]+개를 더함");
                if (contracts.stream()
                        .noneMatch(line -> line.contains("KASL 계약 테스트 5개를 더함"))) {
                    fail("빌드가 KASL 계약 테스트 5개를 더하지 않았습니다: " + contracts);
                } else {
                    print(contracts.getFirst()
                            .strip());
                }
                for (String task : List.of("frontendInstall", "frontendGenApi", "frontendCheck", "frontendBuild")) {
                    // 실행한 작업은 "> Task :backend:<이름>" 뒤에 상태 표시(SKIPPED, UP-TO-DATE 등)가 붙지 않는다
                    if (!Logs.hasLine(log, "> Task :backend:" + task)) {
                        fail("빌드에서 " + task + " 가 실행되지 않았습니다 (기록: " + log + ")");
                    }
                }
            } else {
                printAll(Logs.grepContext(log, "FAILED|What went wrong|error:|BUILD ", 12, 80));
                fail("사이트 빌드 (기록: " + log + ")");
                throw finishNow();
            }
        }

        /** 사이트 템플릿에 두지 않고 이 검사에서만 돌리는 실제 서버 E2E를 만든 사이트에 넣는다. 이름 순으로 돌므로 빈 사이트를 보는 {@code site.spec.ts} 뒤에 돈다. */
        private void addRepoSpec() throws IOException {
            Files.copy(root.resolve(REPO_SPECS)
                    .resolve(LAUNCH_SPEC), siteSpec(), StandardCopyOption.REPLACE_EXISTING);
        }

        private Path siteSpec() {
            return site.resolve("frontend/e2e/real")
                    .resolve(LAUNCH_SPEC);
        }

        // ---- ⑦-2 ----

        /**
         * ⑦이 다시 만든 생성 파일을 템플릿 원본과 비교한다. 기본 답의 사이트이고 ⑧-5·⑬이 사이트를 바꾸기 전이라 템플릿 원본과 같아야 할 내용이다. 다르면 템플릿 원본에 다시 쓰고 알린다.
         * {@code --check-generated}면 쓰지 않고 실패한다.
         */
        private void stepTemplateGenerated() throws IOException {
            step("⑦-2 템플릿의 생성 파일 (만든 사이트의 frontend/src/generated와 템플릿 원본)");
            Path template = RepoSiteTemplate.directory(root);
            List<String> differ = TemplateChecks.differingGenerated(site, template, GENERATED_DIR);
            if (differ.isEmpty()) {
                print("템플릿의 생성 파일이 빌드가 다시 만든 것과 같습니다");
                return;
            }
            List<String> shown = differ.stream()
                    .map(file -> root.relativize(template.resolve(file))
                            .toString()
                            .replace('\\', '/'))
                    .toList();
            if (options.checkGenerated()) {
                fail("템플릿의 생성 파일이 빌드가 다시 만든 것과 다릅니다: " + String.join(", ", shown)
                        + ". ./kasl-repo test new-site로 다시 쓰고 커밋하세요");
                return;
            }
            for (String file : differ) {
                Path made = site.resolve(file);
                Path target = template.resolve(file);
                if (Files.isRegularFile(made)) {
                    Files.createDirectories(target.getParent());
                    Files.copy(made, target, StandardCopyOption.REPLACE_EXISTING);
                } else {
                    Files.deleteIfExists(target);
                }
            }
            print("템플릿의 생성 파일이 변경되었습니다. 커밋에 추가하세요:");
            for (String file : shown) {
                print("  " + file);
            }
        }

        // ---- ⑧-6 ----

        /**
         * 만든 사이트에서 사이트의 검사 명령을 돌린다. 사이트 CI의 {@code check leaks}·{@code check code}와 같은 명령이므로, 템플릿이 사이트에 주는 파일이 처음부터 이
         * 검사를 통과하는지 본다. 도구를 받지 못해 건너뛴 검사(77)는 건너뛴 검사로 적고 실패로 보지 않는다.
         */
        private void stepSiteScans() {
            step("⑧-6 만든 사이트의 검사 (./kasl check leaks, ./kasl check code)");
            // 생성기는 파일을 git 색인에 올리기만 하고 커밋하지 않으므로 gitleaks가 볼 이력이 없다. 템플릿 파일의 비밀 값은 저장소의 check leaks(지금 트리)가 본다
            for (String check : List.of("leaks", "code")) {
                Path log = work.resolve("site-check-" + check + ".log");
                ProcResult result = toLog(siteKaslDev("check", check), log);
                if (result.ok()) {
                    print("./kasl check " + check + ": 통과");
                } else if (result.exitCode() == Exit.SKIPPED) {
                    Skips.report(out, "만든 사이트의 check " + check, "도구를 준비하지 못했습니다(기록: " + log + ")");
                } else {
                    tail(log, 40);
                    fail("만든 사이트의 ./kasl check " + check + " (기록: " + log + ")");
                }
            }
        }

        // ---- ⑧-4 ----

        private void stepNoneBuild() throws IOException {
            step("⑧-4 kaslInfra=none 구성: 빌드, 개발 도구에 권장 인프라가 없는지 (④-2의 gradle.properties로 잠시 바꿉니다)");
            Path noneProperties = noneSite.resolve("gradle.properties");
            if (!Files.isRegularFile(noneProperties)) {
                fail("④-2의 infra=none 사이트가 없습니다");
                return;
            }
            long started = System.nanoTime();
            Path properties = site.resolve("gradle.properties");
            Path saved = work.resolve("gradle.properties.recommended");
            Files.copy(properties, saved, StandardCopyOption.REPLACE_EXISTING);
            Files.copy(noneProperties, properties, StandardCopyOption.REPLACE_EXISTING);
            try {
                checkNoneSite();
            } finally {
                Files.copy(saved, properties, StandardCopyOption.REPLACE_EXISTING);
                Files.delete(saved);
            }
            print("kaslInfra=none 구성에 쓴 시간: " + Duration.ofNanos(System.nanoTime() - started)
                    .toSeconds() + "초");
        }

        private void checkNoneSite() {
            // kaslInfra는 개발 도구의 설치에만 쓰인다: 바꾼 뒤에도 빌드가 통과해야 한다
            Path log = work.resolve("site-build-none.log");
            GeneratedFiles.Snapshot before = GeneratedFiles.snapshot(site, List.of(GENERATED_DIR));
            if (toLog(gradle(site, siteGradlew(), "--no-daemon", "-PkaslRepo=" + repo, "build"), log).ok()) {
                requireUnchangedGenerated(before, "kaslInfra=none 사이트");
                long executed = Logs.grep(log, "^> Task ")
                        .stream()
                        .filter(line -> !line.contains(" UP-TO-DATE") && !line.contains(" NO-SOURCE")
                                && !line.contains(" SKIPPED") && !line.contains(" FROM-CACHE"))
                        .count();
                print("kaslInfra=none으로 ./gradlew build 통과 (다시 돈 작업 " + executed + "개)");
            } else {
                printAll(Logs.grepContext(log, "FAILED|What went wrong|error:|BUILD ", 12, 60));
                fail("kaslInfra=none 사이트의 빌드 (기록: " + log + ")");
                return;
            }
            Path listLog = work.resolve("site-none-list.log");
            if (!toLog(siteKaslDev("--list"), listLog).ok()) {
                tail(listLog, 20);
                fail("kaslInfra=none 사이트의 ./kasl --list (기록: " + listLog + ")");
                return;
            }
            List<String> leaked = TemplateChecks.listedCommands(Logs.lines(listLog))
                    .stream()
                    .filter(TemplateChecks.INFRA_COMMANDS::contains)
                    .toList();
            if (!leaked.isEmpty()) {
                fail("kaslInfra=none 사이트의 ./kasl --list에 권장 인프라의 명령이 있습니다: " + leaked);
            }
            if (!TemplateChecks.listedCommands(Logs.lines(listLog))
                    .contains("start")) {
                tail(listLog, 20);
                fail("kaslInfra=none 사이트의 ./kasl --list에 프레임워크 명령(start)이 없습니다");
            }
            Path installed = site.resolve("build/kasl-dev");
            boolean infraJar = TemplateChecks.fileNames(installed.resolve("lib"))
                    .stream()
                    .anyMatch(name -> name.startsWith("kasl-infra-"));
            if (infraJar || Files.exists(installed.resolve("share/kasl-infra-server.tar.gz"))
                    || Files.exists(installed.resolve("share/kasl-modules.txt"))) {
                fail("kaslInfra=none 사이트의 개발 도구에 권장 인프라(kasl-infra-tools, 서버 도구 번들, 선택 모듈 목록)가 설치되었습니다");
            }
            Path deployLog = work.resolve("site-none-deploy.log");
            ProcResult deploy = toLog(siteKaslDev("ops", "deploy"), deployLog);
            if (deploy.ok() || !Logs.containsText(deployLog, "kaslInfra=none")
                    || !Logs.containsText(deployLog, "kaslInfra=recommended")) {
                tail(deployLog, 10);
                fail("kaslInfra=none 사이트에서 ./kasl ops deploy가 kaslInfra를 안내하며 멈추지 않았습니다(종료 코드 " + deploy.exitCode()
                        + ")");
            }
            if (!failed) {
                print("./kasl: 권장 인프라의 도구와 서버 도구 번들을 설치하지 않고, --list에 " + TemplateChecks.INFRA_COMMANDS
                        + "가 없으며, ops deploy는 kaslInfra를 안내하며 멈춥니다");
            }
        }

        // ---- ⑧-5 ----

        private void stepEnglishBuild() throws IOException {
            step("⑧-5 한국어와 영어 구성: 빌드 (④-3의 언어 파일을 견본 사이트에 잠시 넣습니다)");
            if (!Files.isRegularFile(englishSite.resolve("frontend/src/i18n.ts"))) {
                fail("④-3의 영어 구성 사이트가 없습니다");
                return;
            }
            long started = System.nanoTime();
            Path saved = work.resolve("locale-files.ko");
            FileOps.deleteRecursively(saved);
            for (String file : ENGLISH_FILES) {
                Path target = site.resolve(file);
                if (Files.isRegularFile(target)) {
                    Path backup = saved.resolve(file);
                    Files.createDirectories(backup.getParent());
                    Files.copy(target, backup);
                }
                Files.copy(englishSite.resolve(file), target, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Path log = work.resolve("site-build-en.log");
                // 영어 구성의 build-settings.ts는 플러그인이 아니라 생성기가 템플릿 원본의 한 줄을 바꿔 만든다(SiteLocales): 빌드가 다시 쓰면 생성기와 플러그인이
                // 어긋난 것이고, 그런 사이트의 첫 CI(check all의 엄격 모드)가 실패한다
                GeneratedFiles.Snapshot before = GeneratedFiles.snapshot(site, List.of(GENERATED_DIR));
                if (toLog(gradle(site, siteGradlew(), "--no-daemon", "-PkaslRepo=" + repo, "build"), log).ok()) {
                    requireUnchangedGenerated(before, "site_locales=ko,en 사이트");
                    print("site_locales=ko,en으로 ./gradlew build 통과 (언어 목록 검사, 영어 사전의 타입, 언어마다 미리 만드는 페이지)");
                } else {
                    printAll(Logs.grepContext(log, "FAILED|What went wrong|error|BUILD ", 12, 60));
                    fail("site_locales=ko,en 사이트의 빌드 (기록: " + log + ")");
                }
            } finally {
                for (String file : ENGLISH_FILES) {
                    Path backup = saved.resolve(file);
                    Path target = site.resolve(file);
                    if (Files.isRegularFile(backup)) {
                        Files.copy(backup, target, StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        Files.deleteIfExists(target);
                    }
                }
                FileOps.deleteRecursively(saved);
            }
            print("한국어와 영어 구성에 쓴 시간: " + Duration.ofNanos(System.nanoTime() - started)
                    .toSeconds() + "초");
        }

        /** 빌드가 생성기가 만든 생성 파일을 다시 썼으면 실패한다(새로 만든 사이트의 첫 check all이 실패할 것이다). */
        private void requireUnchangedGenerated(GeneratedFiles.Snapshot before, String label) {
            List<String> changed = GeneratedFiles.changes(before,
                    GeneratedFiles.snapshot(site, List.of(GENERATED_DIR)));
            if (!changed.isEmpty()) {
                fail(label + ": 빌드가 생성기가 만든 생성 파일을 다시 썼습니다(만든 사이트의 첫 check all이 실패합니다): " + changed);
            }
        }

        private static boolean nonEmpty(Path file) {
            try {
                return Files.isRegularFile(file) && Files.size(file) > 0;
            } catch (IOException e) {
                return false;
            }
        }

        private void stepArtifacts() {
            step("⑧ 산출물");
            try {
                TemplateChecks.Report report = TemplateChecks.artifacts(site);
                printAll(report.lines());
                if (!report.ok()) {
                    fail("산출물");
                }
            } catch (RuntimeException e) {
                print(String.valueOf(e.getMessage()));
                fail("산출물");
            }
            print("사이트 프론트 테스트: " + frontTests(work.resolve("site-build.log")));

            step("⑧-2 관리자 주소의 예약 목록: 생성기와 앱");
            // 생성기의 예약 목록(SiteQuestions.RESERVED_ADMIN_PATHS) = 앱의 AdminPathConflicts.RESERVED(코어가 쓰는 주소)
            // + 만든 사이트의 공개 라우트의 첫 구간(실행 jar의 kasl-manifest.json) + 개발 서버에서만 여는 라우트(스타일 가이드).
            // 한쪽에만 있으면 실패한다: 코어에 주소를 더하거나 기본 화면 레이아웃에 공개 화면을 더하면 생성기도 함께 고친다.
            // 사이트가 나중에 더한 라우트와 켠 언어의 접두어는 앱이 시작할 때 본다(AdminPathConflicts)
            checkReport(() -> TemplateChecks.reservedAdminPaths(root, site), "관리자 주소의 예약 목록이 생성기와 앱에서 다릅니다");

            step("⑧-3 첫 관리자 아이디의 규칙: 생성기와 앱");
            // 생성기의 검증(형식, 흔한 이름) = 앱의 AdminBootstrap.USERNAME·COMMON_USERNAMES. 한쪽만 고치면 생성기가 받은 이름으로
            // 운영 서버의 앱이 시작하지 않거나, 앱이 받는 이름을 생성기가 거부한다
            checkReport(() -> TemplateChecks.adminUsernameRules(root), "첫 관리자 아이디의 규칙이 생성기와 앱에서 다릅니다");

            step("⑧-7 보관 기간의 법정 하한과 범위: 생성기와 앱");
            // 생성기가 답 직후에 알리는 적용 값(불법촬영물등 신고 3년, 정기 권한 점검 3년)과 서류 기간의 상한 = 앱의 ComplianceDefaults·RetentionChoices
            checkReport(() -> TemplateChecks.retentionFloors(root), "보관 기간의 법정 하한이나 범위가 생성기와 앱에서 다릅니다");
        }

        private interface ReportSupplier {
            TemplateChecks.Report get();
        }

        private void checkReport(ReportSupplier supplier, String failure) {
            try {
                TemplateChecks.Report report = supplier.get();
                printAll(report.lines());
                if (!report.ok()) {
                    fail(failure);
                }
            } catch (RuntimeException e) {
                print(String.valueOf(e.getMessage()));
                fail(failure);
            }
        }

        /** 빌드 기록의 마지막 vitest 요약 줄({@code Tests …}). */
        private static String frontTests(Path log) {
            List<String> lines = Logs.grep(log, "^\\s+Tests\\s");
            return lines.isEmpty()
                    ? "기록에서 찾지 못했습니다"
                    : lines.getLast()
                            .replaceFirst("^ *", "");
        }

        // ---- ⑨ ----

        private void stepApiDrift() throws IOException {
            step("⑨ 커밋된 생성 파일이 다시 만든 것과 다르면 엄격 모드가 실패하는지 (./kasl build backend --check-generated)");
            Path apiTypes = site.resolve("frontend/src/generated/site-api.ts");
            byte[] original = Files.readAllBytes(apiTypes);
            Files.writeString(apiTypes, "\nexport type Drift = never;\n", StandardCharsets.UTF_8,
                    StandardOpenOption.APPEND);
            Path log = work.resolve("check-generated.log");
            ProcResult result = toLog(siteKaslDev("build", "backend", "--check-generated", "--no-daemon"), log);
            if (result.exitCode() != Exit.FAIL || !Logs.containsText(log, "커밋된 생성 파일이 다시 만든 것과 다릅니다")
                    || !Logs.containsText(log, "frontend/src/generated/site-api.ts")) {
                tail(log, 20);
                fail("타입 파일을 고쳤는데 ./kasl build backend --check-generated가 생성 파일의 차이로 실패하지 않았습니다(종료 코드 "
                        + result.exitCode() + ", 기록: " + log + ")");
            } else if (!Arrays.equals(Files.readAllBytes(apiTypes), original)) {
                fail("./kasl build backend가 고친 타입 파일을 원래 내용으로 다시 만들지 않았습니다");
                Files.write(apiTypes, original);
            } else {
                print("엄격 모드가 차이를 잡고(종료 코드 1), 빌드가 타입 파일을 원래 내용으로 다시 만들었습니다");
            }
        }

        // ---- ⑩ ----

        /** 컨테이너 상태 파일의 값(DB 접속 정보, imaging 주소)을 환경 변수로 주어 jar를 실행하는 명령. */
        private Proc jarProc(String... args) {
            Path current = jar;
            if (current == null) {
                throw new IllegalStateException("실행 jar를 아직 고르지 않았습니다");
            }
            return Proc.javaJar(current, List.of(args))
                    .env(stateEnv())
                    .env("KASL_FILES_DIR", work.resolve("uploads")
                            .toString());
        }

        private Map<String, String> stateEnv() {
            Map<String, String> env = new LinkedHashMap<>();
            Pattern line = Pattern.compile("^[A-Z0-9_]+=");
            for (String text : Logs.lines(state)) {
                if (line.matcher(text)
                        .find()) {
                    int eq = text.indexOf('=');
                    env.put(text.substring(0, eq), text.substring(eq + 1));
                }
            }
            return env;
        }

        private void pickJar() {
            List<Path> jars = TemplateChecks.bootJars(site.resolve("backend"));
            if (jars.isEmpty()) {
                fail("실행 jar가 없습니다: " + site.resolve("backend/build/libs"));
                throw finishNow();
            }
            jar = jars.getFirst();
        }

        private void expectStatus(String expected, String url) {
            String actual = http.status(url);
            if (actual.equals(expected)) {
                print(actual + " /" + url.replaceFirst("^http://127\\.0\\.0\\.1:[^/]*/", ""));
            } else {
                fail(url + " 가 " + actual + " 로 응답했습니다(기대 " + expected + ")");
            }
        }

        private void expectBody(String text) {
            if (!http.body()
                    .contains(text)) {
                fail("응답에 없습니다: " + text);
            }
        }

        private void checkPages(String base) {
            checkPages(base, ADMIN_PATH);
        }

        private void checkPages(String base, String adminPath) {
            expectStatus("200", base + "/health");
            expectStatus("200", base + "/");
            expectBody("<html lang=\"ko\"");
            expectBody("<meta name=\"kasl-site-name\"");
            expectBody("<title>");
            expectBody("data-kasl-render=\"prerender\"");
            expectBody("<h1");
            Matcher assetMatch = Pattern.compile("(src|href)=\"(/assets/[^\"]+\\.(js|css))\"")
                    .matcher(http.body());
            String asset = assetMatch.find() ? assetMatch.group(2) : "";
            expectStatus("200", base + "/about");
            expectBody("<meta name=\"kasl-site-name\"");
            // 관리자 주소: 관리자 HTML 템플릿에 관리자 주소 메타와 사이트 이름 메타를 채워 준다
            expectStatus("200", base + adminPath);
            expectBody("<meta name=\"kasl-admin-base\" content=\"" + adminPath + "\"");
            expectBody("<meta name=\"kasl-site-name\"");
            expectBody("noindex");
            expectStatus("200", base + adminPath + "/accounts");
            // 없는 주소는 HTML 템플릿의 404다
            expectStatus("404", base + "/no-such-page");
            expectBody("<meta name=\"kasl-site-name\"");
            expectBody("<h1");
            // 시행 중인 처리방침이 없는 /privacy는 404가 아니라 "준비 중"이고 색인하지 않는다
            expectStatus("200", base + "/privacy");
            expectBody("개인정보 처리방침을 준비하고 있습니다");
            expectBody("noindex");
            // 템플릿 파일은 정적 파일로 내주지 않는다. 스타일 가이드는 배포하는 빌드에 없다
            expectStatus("404", base + "/admin.html");
            expectStatus("404", base + "/styleguide");
            if (!asset.isEmpty()) {
                expectStatus("200", base + asset);
            } else {
                fail("첫 HTML에 번들 파일(/assets/…)이 없습니다");
            }
            expectStatus("200", base + "/favicon.svg");
            expectStatus("200", base + "/api/public/popup-zone?placement=CONTENT");
            expectStatus("401", base + "/api/admin/auth/me");
            expectStatus("404", base + "/api/other");
        }

        /** 앱을 실행하고 상태 확인이 될 때까지 기다린다. 포트를 돌려준다. */
        private int startApp(Path log, String failure) throws InterruptedException {
            int port = Ports.freeFrom(18500);
            // 주소는 localhost여야 한다: 개발 환경의 http 예외가 localhost뿐이다
            app = jarProc("--server.port=" + port, "--server.address=127.0.0.1",
                    "--kasl.site.base-url=http://localhost:" + port).stdout(Sink.file(log))
                    .mergeStderr()
                    .start();
            int tries = 0;
            while (!http.ok("http://127.0.0.1:" + port + "/health")) {
                tries++;
                RunningProc running = app;
                if ((tries >= 3 && (running == null || !running.isAlive())) || tries >= 120) {
                    tail(log, 40);
                    fail(failure + " (기록: " + log + ")");
                    throw finishNow();
                }
                Thread.sleep(1000);
            }
            print("앱 기동: http://localhost:" + port + " (" + tries + "초)");
            return port;
        }

        private void checkAppLog(Path log, String failure) {
            List<String> errors = Logs.grep(log, " ERROR ");
            if (!errors.isEmpty()) {
                printAll(errors.subList(0, Math.min(5, errors.size())));
                fail(failure + " (기록: " + log + ")");
            }
        }

        private void stepStart() throws IOException, InterruptedException {
            step("⑩ 빈 사이트 기동 (./kasl start → 첫 HTML → stop → start → stop → reset. 사이트 고유 관리자 주소)");
            // ⑦의 빌드가 화면까지 넣은 jar를 쓴다(--skip-build는 jar에 화면이 있는지도 본다)
            Path startLog = work.resolve("start.log");
            if (!toLog(siteKaslDev("start", "--skip-build"), startLog).ok()) {
                tail(startLog, 30);
                fail("./kasl start (기록: " + startLog + ")");
                throw finishNow();
            }
            Path startState = site.resolve("build/run-dev/start-app.env");
            String url = Logs.lines(startState)
                    .stream()
                    .filter(line -> line.startsWith("URL="))
                    .map(line -> line.substring(4))
                    .findFirst()
                    .orElse("");
            if (url.isEmpty()) {
                fail("./kasl start가 앱 주소를 적지 않았습니다: " + startState);
                throw finishNow();
            }
            print("./kasl start: " + url);
            if (!Files.isRegularFile(site.resolve("build/run-dev/setup-link"))) {
                fail("./kasl start가 새 DB에서 첫 관리자 설정 링크를 발급하지 않았습니다");
            }
            checkPages(url.replace("localhost", "127.0.0.1"), "/admin");
            Path stopLog = work.resolve("stop.log");
            if (!toLog(siteKaslDev("stop"), stopLog).ok()) {
                tail(stopLog, 20);
                fail("./kasl stop (기록: " + stopLog + ")");
            }
            Path againLog = work.resolve("start-again.log");
            ProcResult again = toLog(siteKaslDev("start", "--skip-build"), againLog);
            if (again.ok() && Logs.containsText(againLog, "사이트를 실행했습니다")) {
                print("./kasl start: 데이터가 남은 채로 다시 실행했습니다");
            } else {
                tail(againLog, 30);
                fail("멈춘 뒤 다시 ./kasl start (종료 코드 " + again.exitCode() + ", 기록: " + againLog + ")");
            }
            Path refusedLog = work.resolve("reset-refused.log");
            ProcResult refused = toLog(siteKaslDev("reset"), refusedLog);
            if (refused.ok() || !Logs.containsText(refusedLog, "실행 중이라 데이터를 삭제할 수 없습니다")) {
                tail(refusedLog, 10);
                fail("실행 중인데 ./kasl reset이 거부하지 않았습니다 (종료 코드 " + refused.exitCode() + ", 기록: " + refusedLog
                        + ")");
            }
            checkAppLog(site.resolve("build/run-dev/start-app.log"), "앱 로그에 ERROR가 있습니다");
            Path stopAgainLog = work.resolve("stop-again.log");
            Path resetLog = work.resolve("reset.log");
            if (!toLog(siteKaslDev("stop"), stopAgainLog).ok() || !toLog(siteKaslDev("reset"), resetLog).ok()) {
                fail("./kasl stop 뒤 reset (기록: " + resetLog + ")");
            } else if (!Logs.containsText(resetLog, "운영 서버와는 관계없습니다") || !Logs.containsText(resetLog, "DB 볼륨")) {
                tail(resetLog, 10);
                fail("./kasl reset이 지운 것(DB 볼륨)을 알리지 않았습니다 (기록: " + resetLog + ")");
            } else {
                print("./kasl stop, reset: DB 볼륨과 상태를 지웠습니다");
            }
            // ⑪은 이 DB로 앱을 띄우고 ⑬은 빈 사이트의 스키마가 있는 DB에 스키마 변경을 더한다: 컨테이너만 다시 실행하고 빈 사이트의 migrate를 해 둔다
            pickJar();
            Files.createDirectories(work.resolve("uploads"));
            Path servicesLog = work.resolve("dev-services.log");
            if (!toLog(siteKaslDev("start", "--no-app"), servicesLog).ok()) {
                tail(servicesLog, 20);
                fail("./kasl start --no-app (기록: " + servicesLog + ")");
                throw finishNow();
            }
            Path migrateLog = work.resolve("migrate.log");
            if (toLog(jarProc("--kasl.mode=migrate"), migrateLog).ok()) {
                print("./kasl start --no-app 뒤 migrate: 종료 코드 0");
            } else {
                tail(migrateLog, 30);
                fail("migrate (기록: " + migrateLog + ")");
                throw finishNow();
            }
            checkSiteAdminPath();
        }

        /**
         * 사이트 고유의 관리자 주소(생성기가 사이트마다 다르게 정한 {@code kasl.admin.path}): 개발용 실행({@code ./kasl start})은 관리자 주소를
         * {@code /admin}으로 바꿔 띄우므로, 실행 jar를 사이트 설정 그대로 띄워 그 주소로 관리자 화면이 열리고 개발용 주소와 다른 사이트의 주소는 404인지 본다.
         */
        private void checkSiteAdminPath() throws InterruptedException {
            Path log = work.resolve("site-admin-path-app.log");
            int port = startApp(log, "사이트 설정 그대로 실행한 앱이 시작되지 않았습니다");
            String base = "http://127.0.0.1:" + port;
            checkPages(base);
            for (String other : List.of("/admin", "/admin/accounts", "/mgr-okcode", ADMIN_PATH + "x")) {
                expectStatus("404", base + other);
                if (http.body()
                        .contains("kasl-admin-base")) {
                    fail(other + " 의 응답에 관리자 화면의 틀(관리자 주소 메타)이 있습니다");
                }
            }
            stopApp();
            checkAppLog(log, "사이트 설정 그대로 실행한 앱의 로그에 ERROR가 있습니다");
            if (!failed) {
                print("사이트 고유 관리자 주소: " + ADMIN_PATH + "에서만 관리자 화면이 열리고 /admin과 다른 주소는 404입니다");
            }
        }

        // ---- ⑩-2 ----

        private void stepSiteE2e() throws IOException {
            step("⑩-2 사이트의 실제 서버 E2E 템플릿 (./kasl test e2e: 첫 관리자, 첫 화면, 관리자 로그인, 팝업존, axe)과 공개 준비를 끝까지");
            // 타입 검사와 린트는 ⑦의 npm run check가 이미 했다(tsconfig·eslint에 e2e/가 들어 있다). 여기서는 만든 사이트의 스크립트로
            // 실제로 띄워 Chromium·Firefox로 돌린다(jar는 ⑦이 만든 것을 쓴다). 브라우저는 사이트의 test e2e가 실행하는 브라우저 컨테이너다:
            // 만든 사이트의 Playwright 버전이 그 이미지와 다르면 test e2e가 멈춘다(여기서도 실패로 본다)
            Path playwright = site.resolve("frontend/node_modules/@playwright/test/package.json");
            Path log = work.resolve("site-e2e.log");
            if (!Files.isRegularFile(playwright)) {
                fail("만든 사이트에 @playwright/test가 설치되지 않았습니다(frontend/package.json의 devDependencies)");
            } else if (toLog(siteKaslDev("test", "e2e").env("KASL_E2E_SKIP_BUILD", "1")
                    // 개발 환경은 색인을 받지 않는다. 공개 준비를 마치면 색인이 열리는지 보려고 운영 환경의 기본값으로 켠다
                    .env("KASL_SEO_INDEXING", "true"), log).ok()) {
                for (String line : Logs.grep(log, "^\\s+[0-9]+ passed|skipped|did not run")) {
                    print(line.replaceFirst("^ *", ""));
                }
                if (Logs.contains(log, "[0-9]+ (skipped|did not run)")) {
                    fail("사이트의 실제 서버 E2E에 실행되지 않은 테스트가 있습니다 (기록: " + log + ")");
                }
            } else {
                tail(log, 40);
                fail("사이트의 실제 서버 E2E 템플릿 (기록: " + log + ")");
            }
            // 뒤의 단계(이미지, 릴리스 빌드, 견본 더하기)는 생성기가 만든 그대로의 사이트로 돈다
            Files.deleteIfExists(siteSpec());
        }

        // ---- ⑩-3 ----

        private void stepUpgrade() throws IOException {
            step("⑩-3 업그레이드 안내 왕복 (지어낸 앞 버전 → upgrade가 이 버전의 안내를 보이고 kaslUpgradedVersion을 올림)");
            // 앞 버전(0.0.1)에서 올린 사이트처럼 만든다. 이 버전의 안내에 필수 항목이 없으면(첫 공개 버전) 바로 통과해야 하고,
            // 필수 항목이 남았을 때의 거부(upgrade의 1, release build의 거부)는 kasl-devtools의 단위 테스트가 항목이 있는 안내로 본다
            Path properties = site.resolve("gradle.properties");
            String original = Files.readString(properties, StandardCharsets.UTF_8);
            String marker = "kaslUpgradedVersion=" + version + "\n";
            if (!original.contains(marker)) {
                fail("gradle.properties에 " + marker.strip() + " 줄이 없습니다");
                return;
            }
            Files.writeString(properties, original.replace(marker, "kaslUpgradedVersion=0.0.1\n"),
                    StandardCharsets.UTF_8);
            Path log = work.resolve("upgrade.log");
            ProcResult result = toLog(siteKaslDev("upgrade"), log);
            if (result.ok() && Logs.containsText(log, "== KASL " + version)
                    && Logs.hasLine(properties, marker.strip())) {
                print("upgrade: 0.0.1 → " + version + "의 안내를 보이고 통과해 kaslUpgradedVersion을 " + version + "으로 변경했습니다");
            } else {
                tail(log, 30);
                fail("upgrade가 이 버전의 안내(== KASL " + version + ")를 보이고 통과해 kaslUpgradedVersion을 바꾸지 않았습니다(종료 코드 "
                        + result.exitCode() + ", 기록: " + log + ")");
                Files.writeString(properties, original, StandardCharsets.UTF_8);
            }
        }

        // ---- ⑪ ----

        /** 견본 사이트의 개발용 컨테이너·볼륨 이름의 접두어(사이트의 개발용 명령이 정하는 것과 같다). */
        private String devNames() {
            return CheckoutId.names(CODE, site);
        }

        private List<String> containerRun(List<String> unitFlags, String... args) {
            List<String> command = new ArrayList<>(List.of("run", "--name", APP_CONTAINER, "--network",
                    "container:" + devNames() + "-dev-db"));
            command.addAll(unitFlags);
            command.addAll(List.of("--memory", "1g", "--env-file", state.toString(), "--env",
                    "SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/" + CODE + "?currentSchema=site", "--env",
                    "KASL_FILES_DIR=/tmp/uploads"));
            command.addAll(List.of(args));
            return command;
        }

        /** 컨테이너 안에서 bash만으로 주소 하나를 받는다(운영 유닛의 상태 확인과 같은 방식. 이미지에 curl이 없어도 된다). 응답은 파일로 받는다. */
        private boolean containerGet(String path) {
            return podman("exec", APP_CONTAINER, "/bin/bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET "
                    + path + " HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n' >&3 && cat <&3")
                    .stdout(Sink.file(work.resolve("image-response.txt")))
                    .stderr(Sink.discard())
                    .run()
                    .ok();
        }

        private boolean containerStatus(String path, String code) {
            if (!containerGet(path)) {
                return false;
            }
            List<String> lines = Logs.lines(work.resolve("image-response.txt"));
            return !lines.isEmpty() && lines.getFirst()
                    .contains(" " + code + " ");
        }

        private boolean responseContains(String text) {
            return Logs.containsText(work.resolve("image-response.txt"), text);
        }

        private void stepImage() throws IOException, InterruptedException {
            step("⑪ 앱 이미지 (KASL 기본 Containerfile, ./kasl build image)");
            // 이 PC의 CPU 종류로 만들어 실제로 실행한다. 운영용(linux/amd64)은 build image의 기본값이다
            String hostArch = podmanOut("info", "--format", "{{.Host.Arch}}");
            Path buildLog = work.resolve("image-build.log");
            Path imageTar = work.resolve("image.tar");
            if (toLog(siteKaslDev("build", "image", imageTar.toString()).env("KASL_IMAGE_SKIP_BUILD", "1")
                    .env("KASL_IMAGE_TAG", IMAGE_TAG)
                    .env("KASL_IMAGE_PLATFORM", "linux/" + hostArch), buildLog).ok()) {
                print("이미지: " + podmanOut("image", "inspect", "--format",
                        "{{.Id}} 사용자 {{.Config.User}} 진입 {{.Config.Entrypoint}}", IMAGE_TAG) + ", 파일 "
                        + Files.size(imageTar) + " 바이트");
            } else {
                tail(buildLog, 30);
                fail("이미지 빌드 (기록: " + buildLog + ")");
                throw finishNow();
            }
            if (!podmanOut("image", "inspect", "--format", "{{.Config.User}}", IMAGE_TAG).equals("10001:10001")) {
                fail("이미지의 사용자가 10001:10001이 아닙니다");
            }
            if (!podmanOut("image", "inspect", "--format", "{{json .Config.ExposedPorts}}", IMAGE_TAG).contains(
                    "\"8080/tcp\"")) {
                fail("이미지가 8080 포트를 알리지 않습니다");
            }
            // 운영 유닛과 같은 제한으로 실행한다. 제한은 손으로 적지 않고 운영 유닛의 템플릿에서 뽑는다: 유닛의 값이 바뀌면 여기도 같이 바뀌고,
            // 꼭 있어야 하는 줄이 빠지면 실패한다.
            // 메모리 상한(MemoryMax)은 서버 규모의 값이라 여기서는 1g로 둔다. DB 컨테이너의 네트워크에 함께 넣어
            // 127.0.0.1:5432로 DB에 붙는다(포트를 열지 않는다). 업로드 폴더는 /tmp 아래에 둔다(운영에서는 볼륨이다)
            List<String> unitFlags = new ArrayList<>(
                    TemplateChecks.unitFlags(root.resolve("infra/server/deploy/quadlet/app.container.in")));
            if (unitFlags.isEmpty() || unitFlags.getFirst()
                    .startsWith("MISSING")) {
                fail("운영 유닛(app.container.in)에서 컨테이너의 제한을 읽지 못했습니다: "
                        + (unitFlags.isEmpty() ? "결과 없음" : unitFlags.getFirst()));
                throw finishNow();
            }
            print("운영 유닛에서 뽑은 제한: " + String.join(" ", unitFlags));
            // unitFlags가 자리 표시로 둔 비밀 값의 이름과 /run 아래 볼륨의 폴더를 채운다. 비밀 값은 지어낸 문자열이다
            String probeValue = "tplcheck-probe-not-a-secret";
            Path runVolume = work.resolve("run-volume");
            Files.createDirectories(runVolume);
            podman("secret", "rm", PROBE_SECRET).quiet()
                    .run();
            if (!podman("secret", "create", PROBE_SECRET, "-").stdin(probeValue)
                    .stdout(Sink.discard())
                    .run()
                    .ok()) {
                fail("검사용 비밀 값을 만들지 못했습니다(podman secret create)");
                throw finishNow();
            }
            String runVolumeTarget = "";
            for (int i = 0; i < unitFlags.size(); i++) {
                String flag = unitFlags.get(i)
                        .replace("@PROBE_SECRET@", PROBE_SECRET);
                if (flag.startsWith("@RUN_DIR@:")) {
                    runVolumeTarget = flag.split(":", -1)[1];
                    flag = flag.replace("@RUN_DIR@", runVolume.toString());
                }
                unitFlags.set(i, flag);
            }
            Path migrateLog = work.resolve("image-migrate.log");
            if (toLog(podman(containerRun(unitFlags, "--rm", IMAGE_TAG, "--kasl.mode=migrate").toArray(String[]::new)),
                    migrateLog).ok()) {
                print("컨테이너 migrate: 종료 코드 0 (인자가 앱에 넘어갑니다)");
            } else {
                tail(migrateLog, 30);
                fail("컨테이너 migrate (기록: " + migrateLog + ")");
            }
            Path runLog = work.resolve("image-run.log");
            if (toLog(
                    podman(containerRun(unitFlags, "--detach", IMAGE_TAG, "--kasl.site.base-url=http://localhost:8080")
                            .toArray(String[]::new)),
                    runLog).ok()) {
                int tries = 0;
                while (!containerStatus("/health", "200")) {
                    tries++;
                    if (tries >= 120
                            || !podmanOut("container", "inspect", "--format", "{{.State.Running}}", APP_CONTAINER)
                                    .equals("true")) {
                        printAll(podman("logs", "--tail", "40", APP_CONTAINER).capture()
                                .mergeStderr()
                                .run()
                                .lines());
                        fail("컨테이너의 앱이 시작되지 않았습니다");
                        break;
                    }
                    Thread.sleep(1000);
                }
                if (!failed) {
                    containerChecks(tries, probeValue, runVolumeTarget);
                }
                podman("logs", APP_CONTAINER).stdout(Sink.file(work.resolve("image-app.log")))
                        .mergeStderr()
                        .run();
            } else {
                tail(runLog, 30);
                fail("컨테이너 실행 (기록: " + runLog + ")");
            }
        }

        private void containerChecks(int tries, String probeValue, String runVolumeTarget) throws IOException {
            print("컨테이너 앱 기동: 8080, bash 상태 확인 200 (" + tries + "초)");
            if (!podmanOut("exec", APP_CONTAINER, "id", "-u").equals("10001")) {
                fail("컨테이너의 사용자가 10001이 아닙니다");
            }
            // 읽기 전용 루트: 설정값과 실제 동작을 함께 본다. 실제 동작은 누구나 쓰는 폴더인 /var/tmp에서 본다:
            // root 소유인 /app에 쓰지 못하는 것은 읽기 전용의 증거가 아니다.
            // Podman은 --read-only에 /var/tmp·/dev/shm의 쓰기 가능한 tmpfs를 저절로 붙이고 유닛의 ReadOnlyTmpfs=false가
            // 그것을 끈다. 그 줄이 빠지면 여기서 드러난다
            if (!podmanOut("container", "inspect", "--format", "{{.HostConfig.ReadonlyRootfs}}", APP_CONTAINER).equals(
                    "true")) {
                fail("컨테이너가 읽기 전용 루트가 아닙니다(ReadonlyRootfs)");
            }
            if (!podmanOut("exec", APP_CONTAINER, "stat", "-c", "%a", "/var/tmp").equals("1777")) {
                fail("읽기 전용 루트를 확인할 자리가 없습니다: 이미지의 /var/tmp가 누구나 쓰는 폴더(1777)가 아닙니다");
            }
            ProcResult probe = podman("exec", APP_CONTAINER, "/bin/bash", "-c", "touch /var/tmp/kasl-probe").capture()
                    .mergeStderr()
                    .run();
            if (probe.ok()) {
                fail("루트 파일 시스템에 쓸 수 있습니다(/var/tmp)");
            }
            if (!probe.out()
                    .contains("Read-only file system")) {
                fail("/var/tmp에 쓰지 못한 이유가 읽기 전용 루트가 아닙니다: " + probe.out());
            }
            if (!podman("exec", APP_CONTAINER, "/bin/bash", "-c", "touch /tmp/kasl-probe && rm /tmp/kasl-probe").run()
                    .ok()) {
                fail("/tmp(tmpfs)에 쓸 수 없습니다");
            }
            // 쓸 수 있는 곳이 /tmp뿐인지: 이 사용자가 쓸 수 있는 폴더를 컨테이너의 모든 마운트 지점에서 찾는다.
            // 루트 파일 시스템에서만 찾으면 Podman이 따로 붙인 /dev, /dev/shm, /run/secrets, 볼륨을 보지 못한다.
            // 무엇을 빼고 왜 빼는지는 TemplateChecks.WRITABLE_PROBE_SCRIPT에 있다
            Path writableFile = work.resolve("image-writable.txt");
            if (!toLog(Podman.require()
                    .execScript(APP_CONTAINER, "/bin/bash", TemplateChecks.WRITABLE_PROBE_SCRIPT,
                            "/proc/self/mountinfo"),
                    writableFile).ok()) {
                fail("컨테이너에서 쓸 수 있는 폴더를 찾지 못했습니다(기록: " + writableFile + ")");
            }
            List<String> found = Logs.lines(writableFile);
            long mountPoints = found.stream()
                    .filter(line -> line.startsWith("MOUNT "))
                    .count();
            // 자기 검사: 탐색이 실제로 돌았는지(/tmp를 쓸 수 있는 곳으로 찾아야 하고, 루트 밖의 마운트도 봤어야 한다)
            if (!found.contains("WRITABLE /tmp")) {
                fail("쓸 수 있는 폴더의 탐색이 /tmp를 찾지 못했습니다(탐색이 실행되지 않았습니다)");
            }
            for (String expectedMount : List.of("/", "/tmp", "/dev/shm", "/run/secrets", runVolumeTarget)) {
                if (!found.contains("MOUNT " + expectedMount)) {
                    fail("쓸 수 있는 폴더의 탐색이 마운트 지점 " + expectedMount + " 를 확인하지 않았습니다");
                }
            }
            Set<String> writable = new TreeSet<>();
            for (String line : found) {
                if (line.startsWith("WRITABLE ")) {
                    String dir = line.substring("WRITABLE ".length());
                    if (!dir.matches("/tmp(/.*)?")) {
                        writable.add(dir);
                    }
                }
            }
            if (!writable.isEmpty()) {
                fail("읽기 전용 루트인데 /tmp 밖에 쓸 수 있는 폴더가 있습니다: " + String.join(" ", writable) + " ");
            }
            if (!failed) {
                print("쓸 수 있는 폴더: 마운트 지점 " + mountPoints + "곳을 모두 확인했고 쓸 수 있는 곳은 /tmp 아래뿐입니다");
            }
            // Podman이 저절로 붙이는 /run의 tmpfs를 꺼도 비밀 값과 /run 아래 볼륨의 마운트 지점이 만들어지고 앱 사용자가 읽는지
            if (!podmanOut("exec", APP_CONTAINER, "cat", "/run/kasl/secrets/tplcheck.probe").equals(probeValue)) {
                fail("ReadOnlyTmpfs=false인 컨테이너에서 앱 사용자가 비밀 값 파일(/run/kasl/secrets/…)을 읽지 못합니다(운영에서 앱이 시작하지 못합니다)");
            }
            if (!podmanOut("exec", APP_CONTAINER, "stat", "-c", "%u:%g %a", "/run/kasl/secrets/tplcheck.probe").equals(
                    "10001:10001 400")) {
                fail("비밀 값 파일의 소유자·권한이 유닛에 적은 것(10001:10001, 0400)과 다릅니다");
            }
            if (!podman("exec", APP_CONTAINER, "test", "-d", runVolumeTarget).quiet()
                    .run()
                    .ok()) {
                fail("ReadOnlyTmpfs=false인 컨테이너에 /run 아래 볼륨의 자리(" + runVolumeTarget + ")가 없습니다");
            }
            if (!failed) {
                print("비밀 값(type=mount)과 " + runVolumeTarget
                        + " 볼륨: ReadOnlyTmpfs=false에서도 자리가 만들어지고 앱 사용자가 읽을 수 있습니다");
            }
            if (!containerStatus("/", "200")) {
                fail("컨테이너의 첫 화면이 200이 아닙니다");
            }
            if (!responseContains("<meta name=\"kasl-site-name\"")) {
                fail("컨테이너의 첫 화면에 사이트 이름 메타가 없습니다");
            }
            if (!containerStatus(ADMIN_PATH, "200")) {
                fail("컨테이너의 관리자 화면이 200이 아닙니다");
            }
            if (!responseContains("name=\"kasl-admin-base\" content=\"" + ADMIN_PATH + "\"")) {
                fail("컨테이너의 관리자 화면에 관리자 주소 메타가 없습니다");
            }
            if (!containerStatus("/no-such-page", "404")) {
                fail("컨테이너의 없는 주소가 404가 아닙니다");
            }
            print("컨테이너: 사용자 10001, 읽기 전용 루트, 첫 화면 200, 관리자 화면 200, 없는 주소 404");
        }

        // ---- ⑫ ----

        private static String releaseValue(Path record, String key) {
            for (String line : Logs.lines(record)) {
                if (line.startsWith(key + "=")) {
                    return line.substring(key.length() + 1);
                }
            }
            return "";
        }

        private Proc release(String... args) {
            return siteKaslDev(Stream.concat(Stream.of("release"), Stream.of(args))
                    .toArray(String[]::new));
        }

        private void stepRelease() throws IOException, InterruptedException {
            step("⑫ 릴리스 빌드의 이미지 저장·검증·불러오기 (./kasl release)");
            // 릴리스 빌드 VM에서 만들어 운영자 PC로 옮기는 과정을 이 PC 안에서 해 본다: 운영용 CPU 종류(linux/amd64)로 만들고, 파일로 저장하고, 체크섬을 확인하고, 지웠다가 다시
            // 불러와 이미지 id가 같은지 본다.
            // 태그한 커밋인지의 확인만 건너뛴다(만든 사이트에는 커밋도 태그도 없다). 남아 있는 frontend/node_modules·dist를 지우고 새로
            // 설치하는지 보려고 표시 파일을 넣어 둔다
            Path releaseDir = work.resolve("release");
            Path archive = releaseDir.resolve(CODE + "-0.0.1.tar");
            Path record = releaseDir.resolve(CODE + "-0.0.1.tar.release");
            FileOps.deleteRecursively(releaseDir);
            Path nodeMarker = site.resolve("frontend/node_modules/.kasl-stale-marker");
            Path distMarker = site.resolve("frontend/dist/.kasl-stale-marker");
            Files.createDirectories(nodeMarker.getParent());
            Files.createDirectories(distMarker.getParent());
            Files.writeString(nodeMarker, "");
            Files.writeString(distMarker, "");
            // 앱·DB 이미지에는 실행 단계(apt-get)가 있다: 이 PC가 amd64가 아니면 qemu-user(binfmt)로 amd64를 빌드한다. 없으면 이 PC의
            // CPU로 빌드하고(KASL_IMAGE_PLATFORM. DB 이미지도 따른다) 건너뛴 검사로 알린다
            Map<String, String> platformEnv = new LinkedHashMap<>();
            String hostArch = podmanOut("info", "--format", "{{.Host.Arch}}");
            if (!hostArch.equals("amd64") && !hasAmd64Emulation()) {
                platformEnv.put("KASL_IMAGE_PLATFORM", "linux/" + hostArch);
                Skips.report(out, "릴리스 이미지(앱, DB)의 amd64 빌드",
                        "이 PC(" + hostArch + ")에 x86_64 에뮬레이션(qemu-user)이 없어 이 PC의 CPU로 빌드합니다");
            }
            // 이미지 SBOM은 다이제스트로 고정한 trivy 컨테이너가 네트워크 없이 만든다. 이 PC에 trivy가 없어도 된다
            Path buildLog = work.resolve("release-build.log");
            if (toLog(release("build", "v0.0.1").env(platformEnv)
                    .env("KASL_RELEASE_ALLOW_DIRTY", "1")
                    .env("KASL_RELEASE_DIR", releaseDir.toString()), buildLog).ok()) {
                releaseChecks(releaseDir, archive, record, nodeMarker, distMarker,
                        platformEnv.isEmpty() ? "amd64" : hostArch);
            } else {
                tail(buildLog, 30);
                fail("./kasl release build (기록: " + buildLog + ")");
            }
            podman("image", "rm", "--force", RELEASE_IMAGE, RELEASE_DB_IMAGE).quiet()
                    .run();
            FileOps.deleteRecursively(releaseDir);
        }

        /** 이 PC가 amd64 이미지를 에뮬레이션으로 돌릴 수 있는가. 리눅스의 binfmt 등록만 본다(다른 OS는 없다고 본다). */
        private static boolean hasAmd64Emulation() {
            return Os.isLinux() && Files.exists(Path.of("/proc/sys/fs/binfmt_misc/qemu-x86_64"));
        }

        private void releaseChecks(Path releaseDir, Path archive, Path record, Path nodeMarker, Path distMarker,
                String arch) throws IOException {
            if (Files.exists(nodeMarker) || Files.exists(distMarker)) {
                fail("릴리스 빌드가 남아 있던 frontend/node_modules·dist를 지우지 않고 썼습니다");
            }
            if (!Logs.hasLine(record, "FRONTEND_CLEAN=1")) {
                fail("기록 파일에 FRONTEND_CLEAN=1이 없습니다");
            }
            // SBOM: 실행 jar에서 꺼낸 백엔드·프론트 SBOM과 trivy 컨테이너가 만든 이미지 둘(앱, pgaudit DB)의 SBOM이 이미지 파일 옆에 있고
            // 기록에 체크섬이 있다. 이미지의 SBOM은 건너뛰지 않았고 OS 패키지가 들어 있다
            for (String kind : List.of("backend", "frontend", "image", "db-image")) {
                Path sbom = releaseDir.resolve(CODE + "-0.0.1.sbom-" + kind + ".cdx.json");
                String key = "SBOM_" + kind.toUpperCase(Locale.ROOT)
                        .replace('-', '_');
                if (!Files.isReadable(sbom) || !releaseValue(record, key).equals(sbom.getFileName()
                        .toString()) || !releaseValue(record, key + "_SHA256").equals(FileOps.sha256(sbom))) {
                    fail("릴리스에 " + kind + " SBOM이 없거나 기록의 이름·체크섬이 다릅니다");
                }
            }
            if (!Logs.hasLine(record, "SKIP_IMAGE_SBOM=0")) {
                fail("기록 파일에 SKIP_IMAGE_SBOM=0이 없습니다(이미지 SBOM을 건너뛰었습니다)");
            }
            for (String kind : List.of("image", "db-image")) {
                Path sbom = releaseDir.resolve(CODE + "-0.0.1.sbom-" + kind + ".cdx.json");
                boolean osPackages = CycloneDx.read(sbom)
                        .stream()
                        .anyMatch(entry -> entry.purl()
                                .startsWith("pkg:deb/"));
                if (!osPackages) {
                    fail(kind + " SBOM에 OS 패키지(pkg:deb)가 없습니다");
                }
            }
            if (!Files.isReadable(state)) {
                fail("릴리스 빌드가 개발용 컨테이너의 상태 파일을 지웠습니다: " + state);
            }
            String builtId = podmanOut("image", "inspect", "--format", "{{.Id}}", RELEASE_IMAGE);
            if (!releaseValue(record, "IMAGE_ID").equals(builtId)) {
                fail("기록 파일의 이미지 id가 만든 이미지와 다릅니다");
            }
            if (!podmanOut("image", "inspect", "--format", "{{.Architecture}}", RELEASE_IMAGE).equals(arch)) {
                fail("릴리스 이미지의 CPU 종류가 " + arch + "가 아닙니다");
            }
            if (!release("verify", archive.toString()).quiet()
                    .run()
                    .ok()) {
                fail("./kasl release verify");
            }
            // pgaudit DB 이미지: 기록의 id·파일·체크섬, CPU 종류, 실제로 띄워 pgaudit 확장을 만들 수 있는지
            Path dbArchive = releaseDir.resolve(CODE + "-db-0.0.1.tar");
            String builtDbId = podmanOut("image", "inspect", "--format", "{{.Id}}", RELEASE_DB_IMAGE);
            if (builtDbId.isEmpty() || !releaseValue(record, "DB_IMAGE_ID").equals(builtDbId)) {
                fail("기록 파일의 DB 이미지 id가 만든 DB 이미지와 다릅니다");
            }
            if (!Logs.hasLine(record, "DB_ARCHIVE=" + CODE + "-db-0.0.1.tar") || !Files.isReadable(dbArchive)) {
                fail("DB 이미지 파일이 없거나 기록에 이름이 없습니다");
            }
            if (!podmanOut("image", "inspect", "--format", "{{.Architecture}}", RELEASE_DB_IMAGE).equals(arch)) {
                fail("릴리스 DB 이미지의 CPU 종류가 " + arch + "가 아닙니다");
            }
            releaseDbCheck(dbArchive);
            podman("rm", "--force", "--ignore", "--volumes", "--time", "10", RELEASE_DB_CONTAINER).quiet()
                    .run();
            // 옮기다 깨진 DB 이미지 파일을 불러오기 전에 거부한다(앱 이미지 파일은 그대로)
            Path brokenDb = releaseDir.resolve("brokendb");
            Files.createDirectories(brokenDb);
            List<Path> copied = new ArrayList<>(List.of(archive, record, dbArchive));
            // SBOM도 기록과 함께 옮기는 파일이다
            try (Stream<Path> sboms = Files.list(releaseDir)) {
                copied.addAll(sboms.filter(file -> file.getFileName()
                        .toString()
                        .contains(".sbom-"))
                        .toList());
            }
            for (Path file : copied) {
                Files.copy(file, brokenDb.resolve(file.getFileName()
                        .toString()), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(brokenDb.resolve(CODE + "-db-0.0.1.tar"), "x", StandardOpenOption.APPEND);
            Path refuseLog = work.resolve("release-refuse.log");
            if (toLog(release("verify", brokenDb.resolve(CODE + "-0.0.1.tar")
                    .toString()), refuseLog).ok()) {
                fail("체크섬이 다른 DB 이미지 파일을 verify가 통과시켰습니다");
            }
            if (!Logs.containsText(refuseLog, "-db-0.0.1.tar")) {
                fail("깨진 DB 이미지 파일을 다른 이유로 거부했습니다: " + lastLine(refuseLog));
            }
            FileOps.deleteRecursively(brokenDb);
            // 옮기다 깨진 앱 이미지 파일을 불러오기 전에 거부한다
            Path broken = releaseDir.resolve("broken.tar");
            Files.copy(archive, broken, StandardCopyOption.REPLACE_EXISTING);
            Files.copy(record, releaseDir.resolve("broken.tar.release"), StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(broken, "x", StandardOpenOption.APPEND);
            if (release("load", broken.toString()).env("KASL_RELEASE_ALLOW_TEST_BUILD", "1")
                    .quiet()
                    .run()
                    .ok()) {
                fail("load가 체크섬이 다른 이미지 파일을 불러왔습니다");
            }
            // 이 릴리스는 태그 확인을 건너뛰고 만든 것이다: 그 사실이 기록에 남고, load가 거부한다(아래)
            if (!Logs.hasLine(record, "DIRTY=1") || !Logs.hasLine(record, "SKIP_BUILD=0")) {
                fail("기록 파일에 검사용 건너뛰기(DIRTY=1)와 빌드 여부(SKIP_BUILD=0)가 남지 않았습니다");
            }
            // 프론트를 새로 설치했다는 줄이 없는 기록(손으로 고친 것 등)도 load가 거부한다
            Path noclean = releaseDir.resolve("noclean.tar");
            Files.copy(archive, noclean, StandardCopyOption.REPLACE_EXISTING);
            List<String> nocleanRecord = new ArrayList<>();
            for (String line : Logs.lines(record)) {
                if (!line.startsWith("FRONTEND_CLEAN=")) {
                    nocleanRecord.add(line.equals("DIRTY=1") ? "DIRTY=0" : line);
                }
            }
            Files.writeString(releaseDir.resolve("noclean.tar.release"), EnvFile.text(nocleanRecord),
                    StandardCharsets.UTF_8);
            if (toLog(release("load", noclean.toString()), refuseLog).ok()) {
                fail("FRONTEND_CLEAN이 없는 기록을 load가 거부하지 않았습니다");
            }
            if (!Logs.containsText(refuseLog, "FRONTEND_CLEAN")) {
                fail("FRONTEND_CLEAN이 없는 기록을 다른 이유로 거부했습니다: " + lastLine(refuseLog));
            }
            if (toLog(release("load", archive.toString()), refuseLog).ok()) {
                fail("검사용으로 만든 릴리스를 load가 거부하지 않았습니다");
            } else {
                print("검사용 릴리스 거부: " + lastLine(refuseLog));
            }
            podman("image", "rm", "--force", RELEASE_IMAGE, RELEASE_DB_IMAGE).quiet()
                    .run();
            Path loadLog = work.resolve("release-load.log");
            if (toLog(release("load", archive.toString()).env("KASL_RELEASE_ALLOW_TEST_BUILD", "1"), loadLog).ok()
                    && podmanOut("image", "inspect", "--format", "{{.Id}}", RELEASE_IMAGE).equals(builtId)
                    && podmanOut("image", "inspect", "--format", "{{.Id}}", RELEASE_DB_IMAGE).equals(builtDbId)) {
                print("릴리스 이미지: 저장 → 체크섬 확인 → 불러오기 뒤에도 앱·DB 이미지의 id가 같습니다 (" + prefix(builtId, 12) + ", "
                        + prefix(builtDbId, 12) + ", " + arch + ", " + Files.size(archive) + " 바이트)");
                releaseSbomChecks();
            } else {
                tail(loadLog, 20);
                fail("릴리스 이미지를 다시 불러온 뒤 id가 다릅니다 (기록: " + loadLog + ")");
            }
        }

        /** load가 보관한 기록과 SBOM으로 sbom find가 운영 중 버전(배포 기록이 없으면 불러온 릴리스)에서 찾는다. */
        private void releaseSbomChecks() {
            Path store = work.resolve("release-store/" + CODE + "/releases/0.0.1");
            if (!Files.isReadable(store.resolve("release")) || !Files.isReadable(store.resolve("backend.cdx.json"))
                    || !Files.isReadable(store.resolve("frontend.cdx.json"))) {
                fail("release load가 기록과 SBOM을 보관하지 않았습니다: " + store);
                return;
            }
            Path findLog = work.resolve("sbom-find.log");
            ProcResult found = toLog(siteKaslDev("sbom", "find", "spring-core"), findLog);
            ProcResult react = toLog(siteKaslDev("sbom", "find", "react-dom"),
                    work.resolve("sbom-find-react.log"));
            ProcResult missing = toLog(siteKaslDev("sbom", "find", "no-such-package-kasl"),
                    work.resolve("sbom-find-none.log"));
            if (found.ok() && Logs.containsText(findLog, "backend\torg.springframework:spring-core\t") && react.ok()
                    && missing.exitCode() == 1) {
                print("sbom find: 불러온 릴리스의 백엔드(spring-core)·프론트(react-dom)를 찾고, 없는 패키지는 1");
            } else {
                tail(findLog, 20);
                fail("./kasl sbom find (종료 코드 " + found.exitCode() + ", " + react.exitCode() + ", "
                        + missing.exitCode() + ")");
            }
        }

        private void releaseDbCheck(Path dbArchive) throws IOException {
            // 서버의 DB 유닛처럼 postgres(999)로 띄운다(이미지에 사용자를 바꾸는 도구가 없어 root로는 시작하지 않는다)
            if (!podman("run", "--detach", "--name", RELEASE_DB_CONTAINER, "--network", "none", "--user", "999:999",
                    "--env", "POSTGRES_PASSWORD=check-only", RELEASE_DB_IMAGE, "postgres", "-c",
                    "shared_preload_libraries=pgaudit").quiet()
                    .run()
                    .ok()) {
                fail("릴리스 DB 이미지로 컨테이너를 시작하지 못했습니다");
                return;
            }
            // TCP로 확인한다: 처음 뜰 때 entrypoint가 소켓으로만 듣는 임시 서버를 띄웠다 내리므로 소켓으로 물으면 그 임시 서버가 답한다
            int tries = 0;
            while (!(podman("exec", RELEASE_DB_CONTAINER, "pg_isready", "--quiet", "--host=127.0.0.1",
                    "--username=postgres").quiet()
                    .run()
                    .ok()
                    && podman("exec", RELEASE_DB_CONTAINER, "psql", "--username=postgres", "--no-psqlrc", "--quiet",
                            "--command", "SELECT 1").quiet()
                            .run()
                            .ok())) {
                tries++;
                if (tries >= 180) {
                    break;
                }
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                    break;
                }
            }
            Path dbLog = work.resolve("release-db.log");
            if (toLog(
                    podman("exec", RELEASE_DB_CONTAINER, "psql", "--username=postgres", "--no-psqlrc", "--tuples-only",
                            "--no-align", "--command", "CREATE EXTENSION pgaudit", "--command",
                            "SELECT extversion FROM pg_extension WHERE extname = 'pgaudit'"),
                    dbLog).ok()) {
                print("릴리스 DB 이미지: pgaudit " + lastLine(dbLog) + " (shared_preload_libraries=pgaudit, "
                        + Files.size(dbArchive) + " 바이트)");
            } else {
                printAll(Logs.lines(dbLog));
                fail("릴리스 DB 이미지에서 pgaudit 확장을 만들지 못했습니다");
            }
        }

        private static String lastLine(Path log) {
            List<String> last = Logs.tail(log, 1);
            return last.isEmpty() ? "" : last.getFirst();
        }

        private static String prefix(String text, int length) {
            return text.substring(0, Math.min(length, text.length()));
        }

        // ---- ⑬ ----

        /** 사이트의 개발 명령({@code ./kasl …})을 돌리고 기록을 남긴다. 실패하면 끝을 보여 주고 검사를 끝낸다. */
        private void siteKasl(String name, String... args) {
            Path log = work.resolve("demo-" + name + ".log");
            if (!toLog(siteKaslDev(args), log).ok()) {
                printAll(Logs.grepContext(log, "FAILED|What went wrong|error:|BUILD ", 12, 80));
                tail(log, 20);
                fail("견본을 얹은 사이트에서 ./kasl " + String.join(" ", args) + " (기록: " + log + ")");
                throw finishNow();
            }
        }

        /**
         * ⑬-2 사이트의 견본 명령: {@code ./kasl extract samples}가 견본을 저장소 안의 git 제외 폴더에 꺼내고, {@code ./kasl new feature}가 세 유형을
         * 새 이름으로 만드는지 본다(이름 바꾸기, 다음 스키마 변경 번호, 이미 있는 이름의 거부). 이어서 명령의 안내대로 사이트 선언·사전·KASL 기본 테스트에 등록한다. 빌드·테스트·기동은
         * {@link #stepDemo}가 견본 기능과 함께 한다.
         */
        private void newFeatures() throws IOException {
            step("⑬-2 ./kasl extract samples와 ./kasl new feature (게시물형 announcement, 정렬 목록형 business-area, 단일 페이지형 greeting)");
            siteKasl("extract-samples", "extract", "samples");
            if (!Files.isRegularFile(site.resolve(NEW_FEATURE_SAMPLE))) {
                fail("./kasl extract samples가 견본을 꺼내지 않았습니다: " + NEW_FEATURE_SAMPLE);
            }
            // 꺼낸 견본은 .gitignore의 build/에 걸려 커밋되지 않는다. git이 없는 PC에서는 사이트에 저장소가 없어 보지 않는다
            if (Files.isDirectory(site.resolve(".git")) && !toLog(Proc.of("git", "-C", site.toString(), "check-ignore",
                    "-q", NEW_FEATURE_SAMPLE), work.resolve("demo-samples-ignored.log")).ok()) {
                fail("꺼낸 견본이 git에서 빠지지 않습니다: " + NEW_FEATURE_SAMPLE);
            }
            for (List<String> feature : NEW_FEATURES) {
                siteKasl("new-" + feature.get(0), "new", "feature", feature.get(0), "--type", feature.get(1));
                if (Logs.contains(work.resolve("demo-new-" + feature.get(0) + ".log"), "샘플의 이름이 남았습니다")) {
                    fail("./kasl new feature " + feature.get(0) + "가 견본의 이름을 남겼습니다");
                }
            }
            for (String migration : List.of("V4__announcement.sql", "V5__business_area.sql",
                    "V6__greeting.sql")) {
                if (!Files.isRegularFile(site.resolve("backend/src/main/resources/db/site/" + migration))) {
                    fail("다음 번호의 스키마 변경 파일이 없습니다: " + migration);
                }
            }
            Path again = work.resolve("demo-new-again.log");
            if (toLog(siteKaslDev("new", "feature", "greeting", "--type", "page"), again).ok() || !Logs.contains(again,
                    "이미 있는 이름입니다")) {
                fail("이미 있는 이름(greeting)의 ./kasl new feature가 거부되지 않았습니다 (기록: " + again + ")");
            }
            // 등록: 명령이 알린 줄 그대로(사이트 선언의 features, 사전의 mergeMessages, KASL 기본 테스트의 sitePatterns)
            Path front = site.resolve("frontend");
            OverlayDemo.replaceOnce(front.resolve("src/site.ts"), "import { i18n } from './i18n.ts';\n", """
                    import announcement from './features/announcement/index.ts';
                    import businessArea from './features/business-area/index.ts';
                    import greeting from './features/greeting/index.ts';
                    import { i18n } from './i18n.ts';
                    """);
            OverlayDemo.replaceOnce(front.resolve("src/site.ts"), "examplePage],\n",
                    "examplePage, announcement, businessArea, greeting],\n");
            Path i18n = front.resolve("src/i18n.ts");
            OverlayDemo.replaceOnce(i18n, "\nconst ko = defineMessages(", """

                    import { enAnnouncement, koAnnouncement } from './features/announcement/messages.ts';
                    import { enBusinessArea, koBusinessArea } from './features/business-area/messages.ts';
                    import { enGreeting, koGreeting } from './features/greeting/messages.ts';
                    """ + "\nconst ko = defineMessages(");
            OverlayDemo.replaceOnce(i18n, "koExamplePage)",
                    "koExamplePage, koAnnouncement, koBusinessArea, koGreeting)");
            OverlayDemo.replaceOnce(i18n, "enExamplePage)",
                    "enExamplePage, enAnnouncement, enBusinessArea, enGreeting)");
            OverlayDemo.replaceOnce(front.resolve("test/kasl.test.ts"), "    '/example-page',\n", """
                        '/example-page',
                        '/announcements',
                        '/announcements/:id',
                        '/announcements/tags',
                        '/announcements/tags/:tag',
                        '/business-area',
                        '/greeting',
                    """);
            print("견본을 꺼내고(" + NEW_FEATURE_SAMPLE + ", git 제외) 세 유형의 새 기능을 만들어 등록했습니다(V4~V6, 같은 이름은 거부)");
        }

        /**
         * 새 기능과 함께 복사된 화면 테스트가 한국어만 켠 사이트(생성기의 기본값)에서도 통과하는지. 이 사이트는 영어도 켰으므로 빌드 설정 파일의 언어만 잠시 한국어로 바꿔 돌리고 되돌린다.
         */
        private void koreanOnlyFeatureTests() throws IOException {
            Path front = site.resolve("frontend");
            Path settings = front.resolve("src/generated/build-settings.ts");
            String original = Files.readString(settings, StandardCharsets.UTF_8);
            Path log = work.resolve("demo-korean-only.log");
            List<String> command = new ArrayList<>(List.of("node", "node_modules/vitest/vitest.mjs", "run"));
            for (List<String> feature : NEW_FEATURES) {
                command.add("test/" + feature.get(0) + ".test.tsx");
            }
            try {
                OverlayDemo.replaceOnce(settings, "locales: ['ko', 'en']", "locales: ['ko']");
                if (toLog(Proc.of(command)
                        .dir(front), log).ok()) {
                    print("한국어만 켠 설정의 새 기능 화면 테스트: " + frontTests(log));
                } else {
                    tail(log, 40);
                    fail("한국어만 켠 설정에서 새 기능의 화면 테스트 (기록: " + log + ")");
                }
            } finally {
                Files.writeString(settings, original, StandardCharsets.UTF_8);
            }
        }

        private void stepDemo(int emptyTests) throws IOException, InterruptedException {
            step("⑬ 견본 기능과 게시판·댓글 모듈을 얹습니다 (복사·이름 바꾸기, site.ts에 등록, 레시피의 순서대로)");
            try {
                print(OverlayDemo.overlay(site, root.resolve("examples/demo-site")));
            } catch (DevToolException e) {
                context.err()
                        .println(e.getMessage());
                fail("견본 기능을 얹지 못했습니다");
                throw finishNow();
            }
            // 권장 인프라의 사이트 설정: OverlayDemo가 고친 MODULES(board moderation comment)가 더한 의존성(kasl-board, kasl-comment와
            // 댓글이 데려오는 kasl-moderation)과 같은지
            Path infraLog = work.resolve("demo-infra.log");
            if (toLog(siteKaslDev("ops", "check", "site-conf"), infraLog).ok()) {
                print("./kasl ops check site-conf: MODULES=board moderation comment가 백엔드 의존성과 같습니다");
            } else {
                tail(infraLog, 20);
                fail("견본을 얹은 사이트의 ./kasl ops check site-conf (기록: " + infraLog + ")");
            }
            // 모듈을 더했으므로 잠금 파일부터 갱신한다(modules.md "공통 순서" 4의 사이트 명령). ./gradlew build --write-locks는
            // 여기서 통하지 않는다: 프론트의 API 타입을 아직 만들지 않아 프론트 검사에서 실패하고, 실패한 빌드는 잠금 파일을 쓰지 않는다
            siteKasl("locks", "update", "dependency-locks", "backend");
            for (String module : OverlayDemo.BACKEND_MODULES) {
                if (!Logs.contains(site.resolve("backend/gradle.lockfile"),
                        "^dev\\.isaacwell\\.kasl:" + module + ":.*[=,]runtimeClasspath")) {
                    fail("잠금 파일에 " + module + "가 없습니다");
                }
            }
            try {
                newFeatures();
            } catch (DevToolException e) {
                context.err()
                        .println(e.getMessage());
                fail("새 기능을 등록하지 못했습니다");
                throw finishNow();
            }
            // 포맷(옮긴 자바 파일의 패키지 이름 길이가 달라졌다)과 빌드는 개발자가 치는 사이트 명령 그대로. 설정(언어, 다크 모드)과 API를 바꿨으므로
            // ./kasl build가 build-settings.ts와 API 타입(site-api.ts)을 다시 만들고 알린다(이 사이트의 생성 파일은 템플릿 원본과 비교하지 않는다)
            siteKasl("format", "format");
            siteKasl("build", "build");
            Path buildLog = work.resolve("demo-build.log");
            leakScanLines(buildLog, "견본을 얹은 사이트");
            printAll(Logs.grep(buildLog, "^BUILD "));
            if (!Logs.containsText(buildLog, "생성 파일이 변경되었습니다. 커밋에 추가하세요:")
                    || !Logs.containsText(buildLog, "frontend/src/generated/site-api.ts")) {
                fail("견본을 얹은 사이트의 ./kasl build가 다시 만든 API 타입(site-api.ts)을 알리지 않았습니다 (기록: " + buildLog + ")");
            }
            checkReport(() -> TemplateChecks.demoArtifacts(site, emptyTests), "견본을 얹은 사이트의 산출물");
            print("프론트 테스트: " + frontTests(work.resolve("demo-build.log")));
            koreanOnlyFeatureTests();
            if (failed) {
                throw finishNow();
            }

            // 빈 사이트를 띄웠던 같은 DB에 견본과 게시판의 스키마 변경을 더한다(기능을 더한 사이트의 배포와 같다)
            pickJar();
            Path migrateLog = work.resolve("demo-migrate.log");
            if (toLog(jarProc("--kasl.mode=migrate"), migrateLog).ok()) {
                print("migrate: 종료 코드 0 (견본 V1~V3, kasl-board, kasl-moderation, kasl-comment)");
            } else {
                tail(migrateLog, 30);
                fail("견본을 얹은 사이트의 migrate (기록: " + migrateLog + ")");
                throw finishNow();
            }
            Path appLog = work.resolve("demo-app.log");
            int port = startApp(appLog, "견본을 얹은 앱이 시작되지 않았습니다");
            String base = "http://127.0.0.1:" + port;
            // 빈 사이트에서 본 것(첫 화면, 관리자 주소, 404, 정적 파일)이 그대로인지
            checkPages(base);
            // 견본: 목록의 첫 HTML에 제목과 초기 데이터(화면이 부르는 공개 API와 같은 주소)가 있다
            expectStatus("200", base + "/example-posts");
            expectBody("<h1");
            expectBody("/api/public/example-posts?page=1");
            expectStatus("200", base + "/en/example-posts");
            expectBody("<html lang=\"en\"");
            expectBody("Events");
            expectStatus("404", base + "/example-posts/999999");
            expectStatus("200", base + "/example-ordered");
            expectBody("/api/public/example-ordered");
            // 단일 페이지형은 저장한 적이 없으면 404다
            expectStatus("404", base + "/example-page");
            // 프리렌더한 본문에 폼 정의가 초기 데이터로 들어간다
            expectStatus("200", base + "/contact");
            expectBody("data-kasl-render=\"prerender\"");
            expectBody("/api/public/forms/contact");
            expectStatus("200", base + "/api/public/forms/contact");
            expectStatus("200", base + "/api/public/example-posts?page=1");
            // 게시판 모듈: 설정에 적은 게시판이 글이 없어도 바로 열린다. 관리자 API는 로그인 없이 401
            expectStatus("200", base + "/boards/notice");
            expectBody("공지사항");
            expectBody("<meta name=\"kasl-site-name\"");
            expectStatus("401", base + "/api/admin/boards");
            expectStatus("401", base + "/api/admin/example-posts");
            expectStatus("200", base + "/sitemap.xml");
            expectBody("/example-posts</loc>");
            // ⑬-2의 새 기능(./kasl new feature): 견본처럼 첫 HTML에 공개 API의 초기 데이터가 있다
            expectStatus("200", base + "/announcements");
            expectBody("/api/public/announcements?page=1");
            expectStatus("404", base + "/announcements/999999");
            expectStatus("200", base + "/business-area");
            expectStatus("404", base + "/greeting");
            expectStatus("401", base + "/api/admin/announcements");
            stopApp();
            checkAppLog(appLog, "견본을 얹은 앱의 로그에 ERROR가 있습니다");
        }
    }

    /** 빌드 기록에서 로그 누출 검사의 결과 줄을 뽑는다. 검사하지 않은 것은 건너뛴 검사의 줄로 바꾼다. 결과 줄이 없으면 빈 목록. */
    static List<String> leakScan(List<String> lines, String label) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            int at = line.indexOf("로그 누출 검사(");
            if (at < 0) {
                continue;
            }
            String found = line.substring(at);
            out.add(found.contains("검사하지 않았습니다") ? Skips.PREFIX + label + "의 " + found : label + ": " + found);
        }
        return out;
    }
}
