package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 지금 없는 실행 스크립트 이름과 명령 경로가 문서와 코드에 들어오지 않는지 본다. 찾는 이름은 {@link #LEGACY}에 있다. 명령은 {@code ./kasl-repo <동사> …}(사이트는
 * {@code ./kasl <동사> …})로 적는다.
 *
 * <p>
 * 없는 경로에는 별칭이나 안내가 없다. 문서에 적혀 있으면 따라 한 사람이 다른 명령을 실행하거나 "모르는 명령" 오류를 받는다.
 */
class LegacyCommandNamesTest {

    /** 지금 없는 실행 스크립트와 명령의 이름. 이름이 비슷한 데이터 파일({@code scripts/check-expected.txt} 등)은 잡지 않는다. */
    static final Pattern LEGACY = Pattern.compile("dev[/\\\\]kasl-dev|scripts[/\\\\]kasl-dev"
            + "|scripts/check-(?:all|deploy|expected(?!\\.txt)|migrations|public|template|upgrade|verification-metadata"
            + "|schema-squash)|scripts/e2e-(?:container|real)|scripts/dev-services|scripts/manual-pdf"
            + "|scripts/overlay-demo|scripts/package-server-tools|scripts/pc/|dev/services|dev/e2e-real"
            // 명령 경로. 내부 이름(e2e-real 폴더·패키지)은 넣지 않는다. test e2e demo는 실제 서버 E2E의 명령이라 넣지 않는다
            + "|\\btest real\\b|\\btest e2e (?:core|image|again|webkit|maintenance)\\b|\\btest ui image\\b|\\bcheck public\\b(?!-api)|\\bcheck verification\\b"
            + "|\\bbuild backend --write-locks|\\b(?:check|build) manual\\b(?! operator)"
            // check all에 없는 단계 이름(화면 E2E의 단계는 ui-<묶음>-<엔진>이다). e2e-real은 내부 이름(build/e2e-real, 패키지)과 겹쳐 넣지 않는다
            + "|\\be2e-(?:core|demo|webkit)\\b"
            // npm의 run dev·run preview와 서버의 kasl-deploy run demo는 다른 명령이라 넣지 않는다.
            // 상태 폴더(build/check-upgrade 등)는 내부 이름이라 넣지 않는다
            + "|(?<!npm )(?<!kasl-deploy )\\brun (?:demo|preview|services|dev)\\b"
            + "|\\bcheck (?:template|upgrade|migrations|schema-squash)\\b"
            + "|(?<![/\\w\"-])check-(?:template|upgrade|migrations|schema-squash)(?![\\w/\"-])"
            + "|\\bbuild password-list\\b|\\brelease sbom\\b|\\bops (?:secrets-push|server-tools|infra)\\b"
            + "|\\bsite swizzle\\b|\\bupgrade (?:sync|check)\\b|--eject\\b|\\bnew overlay-demo\\b"
            + "|--freeze-skeleton\\b|\\bupgrade make-baseline\\b|\\bschema-sql --freeze\\b|\\btest upgrade (?:down|selftest)\\b|\\bcheck ci\\b"
            + "|--(?:only|skip)[ =][\\w,-]*\\b(?:template|migrations)\\b|\\bsecrets-push\\b|\\bserver-tools install\\b"
            + "|\\binfra (?:init|check)\\b|\\bci-scan\\b|\\bupgrade-check\\b|\\bfind find\\b"
            // site.conf는 새 사이트 생성기가 만들므로 ops init site-conf가 없고, KASL 저장소의 ./kasl-repo에는 ops 명령이 없다
            + "|\\bops init site-conf\\b|\\bkasl-repo(?:\\.cmd)? ops\\b");

    /**
     * 저장소 전용 파일: 여기서 저장소의 명령은 {@code ./kasl-repo}다. 사이트와 저장소에 같은 경로({@code build}, {@code test unit} 등)가 있어
     * {@code ./kasl build}가 위의 목록을 지나가므로, 이 파일들에서는 {@code ./kasl}·{@code kasl.cmd}를 따로 막는다. 사이트의 명령을 적는 줄은 "사이트"를 함께
     * 적는다.
     */
    static final Pattern REPO_ONLY_FILE = Pattern.compile("CLAUDE\\.md|README\\.md|docs/dev-setup/.*");

    /** 저장소 전용 파일에서 막는 사이트 실행 스크립트 이름. */
    static final Pattern SITE_LAUNCHER = Pattern.compile("\\./kasl\\b(?!-)|(?<![\\w-])kasl\\.cmd\\b");

    /** 지금 없는 이름을 적어도 되는 파일과 그 이유. */
    static final Map<String, String> EXCEPTIONS = Map.of("internal-docs/design/decisions.md",
            "결정 기록이다. 지난 결정은 그때의 이름으로 남기고, 옛 이름 → 새 경로 표가 있다",
            "internal-docs/design/code-refs.tsv", "지우기 전 코드의 줄을 그대로 옮긴 색인이다(이 검사의 견본 줄도 들어 있다)",
            "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/LegacyCommandNamesTest.java",
            "이 검사 자신이다");

    /**
     * {@code ./kasl}·{@code ./kasl-repo} 명령이 있는데 Gradle·npm을 직접 부르는 명령. 사이트 개발자가 읽는 문서·템플릿·업그레이드 안내와 개발용 명령의 코드에 들어오지
     * 않는지 본다. 개발용 명령이 안에서 돌리는 Gradle 작업·npm 스크립트의 이름은 {@link #RAW_ALLOWED}에 이유와 함께 둔다.
     */
    static final Pattern RAW = Pattern.compile("\\bexportOpenApi\\b|npm run gen:api(?![:\\w-])|\\bgenerateSiteConfig\\b"
            + "|\\./gradlew generateBuildSettings\\b|gen:api:check|\\bcheckSiteConfig\\b|--write-generated\\b"
            // 코어의 설정 형식 모듈(src/config/site-config.ts)은 다른 파일이다
            + "|(?<!config/)site-config\\.ts|\\bpublishAllPublicationsToLocalRepository\\b|npm run dev(?![:\\w-])"
            + "|npm run dev:styleguide"
            // 프론트 의존성을 손으로 설치하라는 안내: 프론트를 쓰는 명령이 스스로 설치하고, 오래된 것은 폴더를 지운 뒤 다시 실행하게 하며, 잠금
            // 파일은 ./kasl update dependency-locks frontend로 고친다. 명령이 무엇을 돌리는지 설명하는 글("npm ci를 먼저 실행합니다")은 넘어간다
            + "|npm --prefix \\S+ (?:ci|install)(?![\\w:-])|npm (?:ci|install)(?![a-zA-Z:-])(?:[^.\"\\n]|\\.(?=\\w)){0,40}?세요");

    /** {@link #RAW}를 보는 파일. */
    static final Pattern RAW_SCOPE = Pattern
            .compile("docs/(?:site-guide|recipes|manual|dev-setup)/.*|docs/a11y-checklist\\.md"
                    + "|CLAUDE\\.md|README\\.md|tools/kasl-new-site/src/main/site-template/(?:.*\\.md|.*\\.tmpl|\\.claude/.*)"
                    + "|examples/demo-site/\\.claude/.*|tools/kasl-devtools/src/main/resources/kasl/upgrade/.*\\.txt"
                    + "|tools/[^/]+/src/main/java/.*\\.java|backend/gradle-plugin/src/main/.*\\.kt");

    /** Gradle·npm을 직접 부르는 명령을 적어도 되는 곳({@code 경로|찾은 것})과 이유. 쓰이지 않는 항목은 실패한다. */
    static final Map<String, String> RAW_ALLOWED = Map.of(
            "docs/dev-setup/daily-work.md|publishAllPublicationsToLocalRepository",
            "./kasl-repo update dependency-locks를 쓸 수 없을 때 손으로 하는 길이다",
            "docs/recipes/overrides.md|npm run dev", "KASL_DEBUG를 프론트 개발 서버에 직접 주는 예다",
            "tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/dependencylocks/VerificationMetadata.java"
                    + "|publishAllPublicationsToLocalRepository",
            "검증 파일을 만들 때 실제로 돌리는 Gradle 작업이다",
            "tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/newsite/LocalPackages.java"
                    + "|publishAllPublicationsToLocalRepository",
            "./kasl-repo build packages가 실제로 돌리는 Gradle 작업이다");

    /** 한 파일의 글에서 {@link #RAW}의 명령을 찾아 {@code 경로|찾은 것}으로 돌려준다. */
    static List<String> rawCommands(String path, String text) {
        List<String> found = new ArrayList<>();
        if (!RAW_SCOPE.matcher(path)
                .matches()) {
            return found;
        }
        for (String line : text.split("\n", -1)) {
            Matcher matcher = RAW.matcher(line);
            while (matcher.find()) {
                found.add(path + "|" + matcher.group());
            }
        }
        return found;
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 한 파일의 글에서 {@link #LEGACY}의 이름을 찾아 {@code 경로:줄: 찾은 것}으로 돌려준다. */
    static List<String> violations(String path, String text) {
        List<String> found = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (int index = 0; index < lines.length; index++) {
            Matcher matcher = LEGACY.matcher(lines[index]);
            while (matcher.find()) {
                found.add(path + ":" + (index + 1) + ": " + matcher.group());
            }
            if (REPO_ONLY_FILE.matcher(path)
                    .matches() && !lines[index].contains("사이트")) {
                Matcher launcher = SITE_LAUNCHER.matcher(lines[index]);
                while (launcher.find()) {
                    found.add(path + ":" + (index + 1) + ": " + launcher.group());
                }
            }
        }
        return found;
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("지금 없는 실행 스크립트 이름과 명령 경로는 찾고, 데이터 파일·지금 있는 경로·내부 이름은 찾지 않는다")
        void violations_mixedLines_findsOnlyLegacyNames() {
            // Given
            String text = """
                    scripts/kasl-dev check-all
                    dev\\kasl-dev.cmd deploy
                    scripts/check-all --strict
                    scripts/check-expected.txt를 고친다
                    ./kasl check expected
                    dev/services up
                    scripts/pc/deploy
                    scripts/migrations-released.txt
                    ./kasl run services
                    ./kasl test real again
                    ./kasl test e2e core --project=chromium
                    ./kasl test e2e again
                    ./kasl test e2e webkit
                    ./kasl test e2e again --project=webkit
                    ./kasl test ui core
                    ./kasl test e2e demo --project=webkit
                    ./kasl check public --with-untracked
                    ./kasl check leaks
                    ./kasl check verification --write
                    ./kasl build backend --write-locks
                    ./gradlew backend:dependencies --write-locks
                    ./kasl check manual
                    ./kasl build manual operator
                    build/e2e-real/stack.env
                    ./kasl check all --only e2e-core,e2e-webkit
                    ./kasl check all --only ui-core,e2e
                    podman pull $(./kasl test ui image)
                    ./kasl pull images browsers
                    npm run dev, npm run preview, kasl-deploy run demo
                    ./kasl check template --with-demo
                    check-migrations와 build/check-upgrade/
                    ./kasl upgrade sync
                    ./kasl site swizzle SiteLayout --eject
                    ./kasl-repo test new-site --with-demo
                    ./kasl-repo new overlay-demo build/site
                    ./kasl-repo test new-site --freeze-skeleton 0.1, test upgrade make-baseline 0.1
                    ./kasl-repo check schema-sql --freeze 0.1, ./kasl-repo test upgrade down
                    ./kasl check ci
                    ./kasl-repo check all --only ui,template --skip=migrations
                    kasl secrets-push, server-tools install, infra init
                    ci-scan, upgrade-check, ./kasl sbom find find openssl
                    ./kasl ops init site-conf, ./kasl-repo ops deploy, ./kasl ops check site-conf
                    ./kasl-repo check public-api""";

            // When
            List<String> found = violations("a.md", text);

            // Then
            assertThat(found).containsExactly("a.md:1: scripts/kasl-dev", "a.md:2: dev\\kasl-dev",
                    "a.md:3: scripts/check-all", "a.md:6: dev/services", "a.md:7: scripts/pc/", "a.md:9: run services",
                    "a.md:10: test real", "a.md:11: test e2e core", "a.md:12: test e2e again",
                    "a.md:13: test e2e webkit",
                    "a.md:14: test e2e again", "a.md:17: check public", "a.md:19: check verification",
                    "a.md:20: build backend --write-locks", "a.md:22: check manual", "a.md:25: e2e-core",
                    "a.md:25: e2e-webkit", "a.md:27: test ui image", "a.md:30: check template",
                    "a.md:31: check-migrations", "a.md:32: upgrade sync", "a.md:33: site swizzle", "a.md:33: --eject",
                    "a.md:35: new overlay-demo", "a.md:36: --freeze-skeleton", "a.md:36: upgrade make-baseline",
                    "a.md:37: schema-sql --freeze", "a.md:37: test upgrade down", "a.md:38: check ci",
                    "a.md:39: --only ui,template", "a.md:39: --skip=migrations", "a.md:40: secrets-push",
                    "a.md:40: server-tools install", "a.md:40: infra init", "a.md:41: ci-scan",
                    "a.md:41: upgrade-check",
                    "a.md:41: find find", "a.md:42: ops init site-conf", "a.md:42: kasl-repo ops");
        }

        @Test
        @DisplayName("저장소 전용 파일에서는 사이트의 실행 스크립트 이름을 찾되, 사이트를 가리키는 줄과 다른 파일은 넘어간다")
        void violations_repoOnlyFile_findsSiteLauncher() {
            // Given
            String text = """
                    ./kasl build
                    ./kasl-repo build
                    사이트의 ./kasl build
                    .\\kasl.cmd build
                    .\\kasl-repo.cmd build""";

            // When
            List<String> inRepoOnly = violations("docs/dev-setup/a.md", text);
            List<String> elsewhere = violations("docs/site-guide/a.md", text);

            // Then
            assertThat(inRepoOnly).containsExactly("docs/dev-setup/a.md:1: ./kasl", "docs/dev-setup/a.md:4: kasl.cmd");
            assertThat(elsewhere).isEmpty();
        }
    }

    @Nested
    @DisplayName("rawCommands 테스트")
    class RawCommandsTest {

        @Test
        @DisplayName("사이트 개발자가 읽는 파일에서 명령으로 바꾼 날 명령을 찾고, 새 이름·다른 스크립트·범위 밖 파일은 넘어간다")
        void rawCommands_mixedLines_findsRawOnly() {
            // Given
            String text = """
                    ./gradlew exportOpenApi
                    npm run gen:api, npm run gen:api:check
                    npm run gen:api-x
                    ./gradlew generateSiteConfig, ./gradlew generateBuildSettings, checkSiteConfig
                    ./kasl-repo test new-site --write-generated
                    frontend/src/generated/site-config.ts, src/config/site-config.ts
                    ./gradlew publishAllPublicationsToLocalRepository
                    npm run dev, npm run dev:styleguide, npm run dev:demo
                    ./kasl build, ./kasl dev --no-app, ./kasl-repo styleguide dev
                    npm --prefix frontend ci, npm --prefix frontend run check
                    frontend/에서 npm ci를 먼저 실행하세요
                    npm install로 잠금 파일(package-lock.json)을 갱신하세요
                    node_modules가 없어 npm ci를 먼저 실행합니다. npm ci는 잠금 파일대로 설치합니다""";

            // When
            List<String> found = rawCommands("docs/recipes/a.md", text);
            List<String> outside = rawCommands("internal-docs/design/a.md", text);

            // Then
            assertThat(found).containsExactly("docs/recipes/a.md|exportOpenApi", "docs/recipes/a.md|npm run gen:api",
                    "docs/recipes/a.md|gen:api:check", "docs/recipes/a.md|generateSiteConfig",
                    "docs/recipes/a.md|./gradlew generateBuildSettings", "docs/recipes/a.md|checkSiteConfig",
                    "docs/recipes/a.md|--write-generated", "docs/recipes/a.md|site-config.ts",
                    "docs/recipes/a.md|publishAllPublicationsToLocalRepository", "docs/recipes/a.md|npm run dev",
                    "docs/recipes/a.md|npm run dev:styleguide", "docs/recipes/a.md|npm --prefix frontend ci",
                    "docs/recipes/a.md|npm ci를 먼저 실행하세요",
                    "docs/recipes/a.md|npm install로 잠금 파일(package-lock.json)을 갱신하세요");
            assertThat(outside).isEmpty();
        }
    }

    @Nested
    @DisplayName("repository 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("추적하는 글 파일에 지금 없는 실행 스크립트·명령 이름이 없다(예외 파일은 이유와 함께 둔다)")
        void repository_trackedTextFiles_haveNoLegacyNames() throws IOException, InterruptedException {
            // Given
            Path root = repoRoot();
            List<String> files = TrackedFiles.list(root);

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (EXCEPTIONS.containsKey(file) || !Files.isRegularFile(path)) {
                    continue;
                }
                byte[] bytes = Files.readAllBytes(path);
                boolean binary = false;
                for (byte value : bytes) {
                    if (value == 0) {
                        binary = true;
                        break;
                    }
                }
                if (!binary) {
                    found.addAll(violations(file, new String(bytes, StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(found).as("옛 이름은 ./kasl-repo <동사> …(사이트는 ./kasl)로 바꾸세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("사이트 개발자가 읽는 파일과 개발용 명령의 코드에 날 명령이 없고, 허용 목록은 모두 쓰인다")
        void repository_trackedFiles_haveNoRawCommands() throws IOException, InterruptedException {
            // Given
            Path root = repoRoot();
            List<String> files = TrackedFiles.list(root);

            // When
            List<String> found = new ArrayList<>();
            Set<String> used = new TreeSet<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (!RAW_SCOPE.matcher(file)
                        .matches() || !Files.isRegularFile(path)) {
                    continue;
                }
                for (String hit : rawCommands(file, Files.readString(path, StandardCharsets.UTF_8))) {
                    if (RAW_ALLOWED.containsKey(hit)) {
                        used.add(hit);
                    } else {
                        found.add(hit);
                    }
                }
            }
            Set<String> unused = new TreeSet<>(RAW_ALLOWED.keySet());
            unused.removeAll(used);

            // Then
            assertThat(found)
                    .as("날 명령은 ./kasl build·./kasl dev·./kasl-repo build packages·./kasl-repo styleguide dev로 바꾸세요"
                            + ". 프론트 의존성은 명령이 스스로 설치하고, 잠금 파일은 update dependency-locks frontend로 고치세요."
                            + " 그대로 둬야 하면 RAW_ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(unused).as("쓰이지 않는 RAW_ALLOWED 항목은 지우세요")
                    .isEmpty();
        }
    }
}
