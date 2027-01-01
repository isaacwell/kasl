package dev.isaacwell.kasl.repotools.checkdeploy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.repotools.linuxcheck.LocalBoxFs;

/**
 * {@code check deploy}의 규칙 검사와 글자 다루기. 서버 스크립트를 돌리지 않고 파일만 보는 부분이다.
 */
class CheckDeployRulesTest {

    private static Path write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }

    /** {@code check deploy} ⑨(root 작업의 규칙)에 필요한 최소 저장소: 호스트 작업 하나, 서버 스크립트 하나, 도구 둘, common.sh. */
    private static Path createRootJobRepo(Path root, String hostJob) throws IOException {
        write(root.resolve("infra/server/host/kasl-backup"), hostJob);
        write(root.resolve("infra/server/host/kasl-kr-ip-fetch"), "cp a /srv/x\n");
        write(root.resolve("infra/server/server/server-setup"),
                "install -d -m 0750 -o \"$service_user\" -g \"$service_user\" \"/srv/$site\"\n");
        write(root.resolve("infra/server/tools/kasl-render"), "kasl_refuse_root\n");
        write(root.resolve("infra/server/tools/kasl-status"), "echo status\n");
        write(root.resolve("infra/server/lib/common.sh"),
                "cp a \"$site_dir/b\"\n# --- 작업 결과 파일\nkasl_site_write \"$site_dir/x\"\n");
        return root;
    }

    @Nested
    @DisplayName("RootJobRules.check 테스트")
    class RootJobRulesCheckTest {

        @Test
        @DisplayName("권한을 내리는 함수를 거치거나 허용한 줄만 있으면 문제가 없다")
        void check_onlyHelpersAndAllowedLines_reportsNoProblem(@TempDir Path root) throws IOException {
            // Given
            createRootJobRepo(root, "kasl_site_run cp a \"$site_dir/b\"\n");

            // When
            RootJobRules.Result result = RootJobRules.check(root);

            // Then
            assertThat(result.bad()).isZero();
            assertThat(result.lines()).containsExactly(
                    "root 스크립트 3개(호스트 작업, 서버 스크립트, kasl-status), 서버 도구 2개, common.sh의 결과 파일 함수: 문제 0개");
        }

        @Test
        @DisplayName("root 작업이 사이트 폴더에 직접 쓰면 그 줄을 찍고 문제로 센다")
        void check_directWriteToSiteDir_reportsLine(@TempDir Path root) throws IOException {
            // Given
            createRootJobRepo(root, "#!/bin/bash\nprintf x >\"$site_dir/a\"  # 주석\n");

            // When
            RootJobRules.Result result = RootJobRules.check(root);

            // Then
            assertThat(result.bad()).isEqualTo(1);
            assertThat(result.lines()).first()
                    .isEqualTo("infra/server/host/kasl-backup:2: printf x >\"$site_dir/a\"");
        }

        @Test
        @DisplayName("root 스크립트가 서비스 사용자의 설정 폴더를 직접 읽으면 문제로 세고, as_service로 내려 읽으면 지나간다")
        void check_directReadOfServiceConf_reportsLine(@TempDir Path root) throws IOException {
            // Given
            createRootJobRepo(root, """
                    kasl_read_conf site_conf "$conf_dir/deploy/site.conf"
                    grep -h x "$service_home/.config/containers/systemd/a.container"
                    as_service cat "$conf_dir/app.env" | head -n 1
                    """);

            // When
            RootJobRules.Result result = RootJobRules.check(root);

            // Then
            assertThat(result.lines()).startsWith(
                    "infra/server/host/kasl-backup:1: kasl_read_conf site_conf \"$conf_dir/deploy/site.conf\"",
                    "infra/server/host/kasl-backup:2: grep -h x \"$service_home/.config/containers/systemd/a.container\"");
        }

        @Test
        @DisplayName("서비스 사용자로 바꾸지 않는 도구가 kasl-status 말고 더 있으면 문제로 센다")
        void check_toolWithoutSwitch_reportsTool(@TempDir Path root) throws IOException {
            // Given
            createRootJobRepo(root, "echo ok\n");
            write(root.resolve("infra/server/tools/kasl-new"), "echo new\n");

            // When
            RootJobRules.Result result = RootJobRules.check(root);

            // Then
            assertThat(result.lines()).first()
                    .isEqualTo("서비스 사용자로 바꾸지도 root를 거부하지도 않는 도구: ['kasl-new', 'kasl-status']");
        }
    }

    @Nested
    @DisplayName("ScriptChecks.shellScripts 테스트")
    class ShellScriptsTest {

        @Test
        @DisplayName("어느 줄에든 셸 shebang이 있는 파일과 루트·템플릿의 실행 스크립트 kasl·gradlew를 정렬해 모으고 서버 도구가 읽는 파일을 끝에 추가한다")
        void shellScripts_mixedFiles_returnsShellScriptsSorted(@TempDir Path root) throws IOException {
            // Given
            write(root.resolve("scripts/b-tool"), "#!/usr/bin/env bash\n");
            write(root.resolve("scripts/a-tool"), "#!/bin/sh\n");
            write(root.resolve("scripts/lib/rules.py"), "#!/usr/bin/env python3\n");
            write(root.resolve("infra/server/tools/kasl-x"), "#!/usr/bin/env bash\n");
            write(root.resolve("tools/kasl-new-site/src/main/site-template/kasl"), "# 머리\n#!/bin/sh\n");
            write(root.resolve("tools/kasl-new-site/src/main/site-template/kasl.cmd"), "@echo off\n");
            write(root.resolve("kasl-repo"), "#!/bin/sh\n");
            write(root.resolve("gradlew"), "#!/bin/sh\n");

            // When
            List<String> scripts = ScriptChecks.shellScripts(root);

            // Then
            assertThat(scripts).containsExactly("gradlew", "infra/server/tools/kasl-x", "kasl-repo", "scripts/a-tool",
                    "scripts/b-tool",
                    "tools/kasl-new-site/src/main/site-template/kasl", "infra/server/lib/common.sh",
                    "infra/server/lib/deploy-blue-green.sh");
        }
    }

    @Nested
    @DisplayName("ScriptChecks.pipeIntoQuietGrep 테스트")
    class PipeIntoQuietGrepTest {

        @Test
        @DisplayName("pipefail을 쓰는 스크립트에서 파이프 끝의 grep -q·-m 줄을 찾고 주석·||·프로세스 치환은 넘긴다")
        void pipeIntoQuietGrep_pipefailScript_reportsPipedQuietGrepOnly(@TempDir Path root) throws IOException {
            // Given
            write(root.resolve("infra/server/tools/kasl-x"), """
                    #!/usr/bin/env bash
                    set -euo pipefail
                    printf '%s\\n' "${keys[@]}" | grep -qxF -- "$key" || exit 1
                    # 주석: a | grep -q b
                    id x >/dev/null 2>&1 || grep -q y file
                    grep -q z < <(systemctl list-unit-files)
                    nft list chain | grep -Eqx 'policy drop'
                    find . | grep -m 1 .
                    """);

            // When
            List<String> found = ScriptChecks.pipeIntoQuietGrep(root, List.of("infra/server/tools/kasl-x"));

            // Then
            assertThat(found).containsExactly(
                    "infra/server/tools/kasl-x:3:printf '%s\\n' \"${keys[@]}\" | grep -qxF -- \"$key\" || exit 1",
                    "infra/server/tools/kasl-x:7:nft list chain | grep -Eqx 'policy drop'",
                    "infra/server/tools/kasl-x:8:find . | grep -m 1 .");
        }

        @Test
        @DisplayName("pipefail을 쓰지 않는 스크립트는 보지 않고 common.sh는 늘 본다")
        void pipeIntoQuietGrep_noPipefail_skipsExceptCommonSh(@TempDir Path root) throws IOException {
            // Given
            write(root.resolve("infra/server/container/x.sh"), "#!/bin/sh\nprintf '%s' \"$v\" | grep -Eqx '[0-9]+'\n");
            write(root.resolve("infra/server/lib/common.sh"), "printf '%s\\n' \"$@\" | grep -qxF -- \"$job\"\n");

            // When
            List<String> found = ScriptChecks.pipeIntoQuietGrep(root,
                    List.of("infra/server/container/x.sh", "infra/server/lib/common.sh"));

            // Then
            assertThat(found).containsExactly(
                    "infra/server/lib/common.sh:1:printf '%s\\n' \"$@\" | grep -qxF -- \"$job\"");
        }

        @Test
        @DisplayName("저장소의 서버 스크립트에는 파이프 끝의 grep -q·-m이 없다")
        void pipeIntoQuietGrep_repositoryScripts_findsNothing() {
            // Given
            Path repo = Path.of(System.getProperty("user.dir"))
                    .resolve("../..")
                    .normalize();

            // When
            List<String> found = ScriptChecks.pipeIntoQuietGrep(repo, ScriptChecks.shellScripts(repo));

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("ScriptChecks.undefinedVariables 테스트")
    class UndefinedVariablesTest {

        @Test
        @DisplayName("그 스크립트에도 common.sh에도 정하지 않은 KASL_* 변수를 찾고, 정한 것·대비가 있는 것·주석은 넘긴다")
        void undefinedVariables_mixedUses_reportsUndefinedOnly(@TempDir Path root) throws IOException {
            // Given
            write(root.resolve("infra/server/lib/common.sh"), """
                    KASL_SETUP_CONF="${KASL_SETUP_CONF:-/etc/kasl/setup.conf}"
                    KASL_ROLES=(EDGE PROXY)
                    """);
            write(root.resolve("infra/server/tools/kasl-x"), """
                    #!/usr/bin/env bash
                    source "$home/lib/common.sh"
                    # 주석: $KASL_NOWHERE
                    KASL_OWN[a]=1
                    echo "$KASL_SETUP_CONF ${KASL_ROLES[@]} ${#KASL_ROLES[@]} ${KASL_OWN[a]}"
                    echo "${KASL_FROM_ENV:?} ${KASL_OPTION:-0} ${KASL_LIST[0]:-}"
                    bad "$KASL_EGRESS_CONF 를 읽지 못했습니다"
                    echo "${KASL_MISSING[@]} ${KASL_CUT%/*}"
                    """);
            write(root.resolve("infra/server/container/y.sh"), "#!/bin/sh\necho \"$KASL_SETUP_CONF\"\n");

            // When
            List<String> found = ScriptChecks.undefinedVariables(root,
                    List.of("infra/server/tools/kasl-x", "infra/server/container/y.sh"));

            // Then
            assertThat(found).containsExactly("infra/server/tools/kasl-x:7:KASL_EGRESS_CONF",
                    "infra/server/tools/kasl-x:8:KASL_MISSING", "infra/server/tools/kasl-x:8:KASL_CUT",
                    "infra/server/container/y.sh:2:KASL_SETUP_CONF");
        }

        @Test
        @DisplayName("저장소의 서버 스크립트에는 정하지 않은 KASL_* 변수가 없다")
        void undefinedVariables_repositoryScripts_findsNothing() {
            // Given
            Path repo = Path.of(System.getProperty("user.dir"))
                    .resolve("../..")
                    .normalize();

            // When
            List<String> found = ScriptChecks.undefinedVariables(repo, ScriptChecks.shellScripts(repo));

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("CaddyChecks.fillNftables 테스트")
    class FillNftablesTest {

        @Test
        @DisplayName("알려진 자리를 견본 값으로 채운다")
        void fillNftables_knownNames_fillsValues() {
            // When
            String filled = CaddyChecks.fillNftables("udp dport @WG_PORT@ accept\n@SSH_PUBLIC_RULE@\n");

            // Then
            assertThat(filled).isEqualTo("udp dport 51820 accept\ntcp dport 22 accept\n");
        }

        @Test
        @DisplayName("모르는 자리는 채우지 않고 실패한다")
        void fillNftables_unknownName_throws() {
            // When / Then
            assertThatThrownBy(() -> CaddyChecks.fillNftables("@OPERATOR_PORT@"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("CaddyChecks.caddyImage 테스트")
    class CaddyImageTest {

        @Test
        @DisplayName("태그를 떼고 다이제스트로 고른 이미지 이름을 만든다")
        void caddyImage_taggedDigest_returnsDigestReference(@TempDir Path dir) throws IOException {
            // Given
            Path images = write(dir.resolve("images.env"),
                    "IMAGE_DB=x\nIMAGE_CADDY=docker.io/library/caddy:2.11.9@sha256:4851e5\n");

            // When
            String image = CaddyChecks.caddyImage(images);

            // Then
            assertThat(image).isEqualTo("docker.io/library/caddy@sha256:4851e5");
        }
    }

    @Nested
    @DisplayName("ScriptChecks.shellcheckImage 테스트")
    class ShellcheckImageTest {

        private static Path repoRoot() {
            Path dir = Path.of("")
                    .toAbsolutePath();
            while (dir != null && !Files.isRegularFile(dir.resolve(ScriptChecks.CHECK_IMAGES))) {
                dir = dir.getParent();
            }
            if (dir == null) {
                throw new AssertionError("저장소 루트를 찾지 못했습니다");
            }
            return dir;
        }

        @Test
        @DisplayName("저장소의 검사 도구 이미지 목록은 shellcheck를 버전과 여러 아키텍처 목록의 다이제스트로 고정한다")
        void shellcheckImage_repositoryFile_pinsDigest() {
            // When
            String image = ScriptChecks.shellcheckImage(repoRoot().resolve(ScriptChecks.CHECK_IMAGES));

            // Then
            assertThat(image).matches("docker\\.io/koalaman/shellcheck@sha256:[0-9a-f]{64}");
        }

        @Test
        @DisplayName("떠 있는 태그(stable)만 있으면 멈춘다")
        void shellcheckImage_floatingTag_fails(@TempDir Path dir) throws IOException {
            // Given
            Path images = write(dir.resolve("check-images.env"),
                    "IMAGE_SHELLCHECK=docker.io/koalaman/shellcheck:stable\n");

            // When / Then
            assertThatThrownBy(() -> ScriptChecks.shellcheckImage(images)).hasMessageContaining("고정되지 않았습니다");
        }
    }

    @Nested
    @DisplayName("CaddyChecks.multipartControllers 테스트")
    class MultipartControllersTest {

        @Test
        @DisplayName("멀티파트를 받는 자바 파일과 템플릿 원본의 자바 템플릿 파일만 모으고 kasl-test는 뺀다")
        void multipartControllers_mixedModules_excludesTestSupport(@TempDir Path root) throws IOException {
            // Given
            write(root.resolve("backend/kasl-core/src/main/java/A.java"), "MULTIPART_FORM_DATA_VALUE\n");
            write(root.resolve("backend/kasl-test/src/main/java/T.java"), "multipart/form-data\n");
            write(root.resolve("backend/kasl-core/src/main/java/B.java"), "nothing\n");
            write(root.resolve("tools/kasl-new-site/src/main/site-template/backend/X.java.tmpl"),
                    "multipart/form-data\n");
            write(root.resolve("tools/kasl-new-site/src/main/site-template/README.md"), "multipart/form-data\n");

            // When
            List<String> found = CaddyChecks.multipartControllers(root);

            // Then
            assertThat(found).containsExactly("backend/kasl-core/src/main/java/A.java",
                    "tools/kasl-new-site/src/main/site-template/backend/X.java.tmpl");
        }
    }

    @Nested
    @DisplayName("RootJobChecks.functionSource 테스트")
    class FunctionSourceTest {

        @Test
        @DisplayName("함수 정의의 시작 줄부터 닫는 줄까지만 가져온다")
        void functionSource_scriptWithFunction_returnsDefinitionOnly() {
            // Given
            List<String> lines = List.of("echo before", "printable() {", "    tr -d x", "}", "echo after");

            // When
            String source = RootJobChecks.functionSource(lines, "printable");

            // Then
            assertThat(source).isEqualTo("printable() {\n    tr -d x\n}\n");
        }
    }

    @Nested
    @DisplayName("RootJobChecks.unescape 테스트")
    class UnescapeTest {

        @Test
        @DisplayName("\\xHH와 \\n을 바이트로 풀고 한글은 UTF-8로 둔다")
        void unescape_hexAndNewline_returnsBytes() {
            // When
            byte[] bytes = RootJobChecks.unescape("가\\xc2\\x9b\\n");

            // Then
            assertThat(bytes).containsExactly((byte) 0xea, (byte) 0xb0, (byte) 0x80, (byte) 0xc2, (byte) 0x9b, '\n');
        }

        @Test
        @DisplayName("사례 표의 기대 값은 모두 올바른 UTF-8이다")
        void unescape_expectedValues_areValidUtf8() {
            // When / Then
            for (String entry : RootJobChecks.PRINTABLE_CASES) {
                byte[] expected = RootJobChecks.unescape(entry.substring(entry.lastIndexOf('|') + 1));
                assertThat(new String(expected, StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8))
                        .isEqualTo(expected);
            }
        }
    }

    @Nested
    @DisplayName("JobStatusRules.check 테스트")
    class JobStatusCheckTest {

        private static final Path SCHEMA = Path
                .of("../../backend/kasl-core/src/main/resources/kasl/schema/host-job-status.schema.json");

        @Test
        @DisplayName("형식에 맞는 결과 파일은 오류 없이 결과만 찍는다")
        void check_validStatus_printsResult(@TempDir Path dir) throws IOException {
            // Given
            write(dir.resolve("backup.json"),
                    "{\"schema\": 1, \"job\": \"backup\", \"started_at\": \"2026-11-28T00:00:00Z\", "
                            + "\"finished_at\": \"2026-11-28T00:01:00Z\", \"result\": \"ok\", \"message\": \"백업 완료\"}");

            // When
            JobStatusRules.Result result = JobStatusRules.check(SCHEMA, dir);

            // Then
            assertThat(result.bad()).isZero();
            assertThat(result.lines()).containsExactly("backup.json: ok", "검증 방법: jsonschema + 규칙 검사");
        }

        @Test
        @DisplayName("끝났는데 finished_at이 없고 이름이 파일과 다르며 시각이 틀리면 잘못된 파일로 센다")
        void check_brokenStatus_countsAsBad(@TempDir Path dir) throws IOException {
            // Given
            write(dir.resolve("backup.json"),
                    "{\"schema\": 1, \"job\": \"other\", \"started_at\": \"어제\", \"result\": \"failed\"}");

            // When
            JobStatusRules.Result result = JobStatusRules.check(SCHEMA, dir);

            // Then
            assertThat(result.bad()).isEqualTo(1);
            assertThat(result.lines()).first()
                    .asString()
                    .startsWith("backup.json: failed  오류: [")
                    .contains("'started_at'", "'running이 아니면 finished_at이 있어야 합니다'", "'job이 파일 이름과 다릅니다'");
        }
    }

    @Nested
    @DisplayName("ServerCommandChecks.OBJECT_NAME 테스트")
    class ObjectNameTest {

        @Test
        @DisplayName("판독기가 읽는 객체 이름은 맞고 날짜 폴더가 없는 이름은 맞지 않는다")
        void objectName_readerShape_matchesOnlyDatedNames() {
            // When / Then
            assertThat(ServerCommandChecks.OBJECT_NAME
                    .matcher("./2026-12-02/055623-000001-replay-20261128-demo-app-mh2k9x0a.jsonl")
                    .matches()).isTrue();
            assertThat(ServerCommandChecks.OBJECT_NAME.matcher("./replay-20261128-demo-app.jsonl")
                    .matches()).isFalse();
        }
    }

    @Nested
    @DisplayName("StatusChecks.yamlFiles 테스트")
    class YamlFilesTest {

        @Test
        @DisplayName("경로를 글자 전체가 아니라 폴더·파일 이름마다 비교해 정렬한다")
        void yamlFiles_nestedFolders_sortsByParts(@TempDir Path dir) throws IOException {
            // Given
            write(dir.resolve("a-b/x.yml"), "a: 1\n");
            write(dir.resolve("a/x.yaml"), "a: 1\n");
            write(dir.resolve("a/x.txt"), "a\n");

            // When
            List<Path> files = StatusChecks.yamlFiles(dir);

            // Then
            assertThat(files).containsExactly(dir.resolve("a/x.yaml"), dir.resolve("a-b/x.yml"));
        }
    }

    @Nested
    @DisplayName("Texts 테스트")
    class TextsTest {

        @Test
        @DisplayName("\\r\\n과 U+2028에서도 줄을 나눈다")
        void splitLines_mixedTerminators_splitsAtEach() {
            // When
            List<String> lines = Texts.splitLines("a\r\nb c\n");

            // Then
            assertThat(lines).containsExactly("a", "b", "c");
        }

        @Test
        @DisplayName("작은따옴표로 감싸고, 작은따옴표가 든 값은 큰따옴표로 감싼 목록을 만든다")
        void quotedList_strings_choosesQuotes() {
            // When
            String text = Texts.quotedList(List.of("a", "it's"));

            // Then
            assertThat(text).isEqualTo("['a', \"it's\"]");
        }
    }

    @Nested
    @DisplayName("RoleChecks.accessLogPreserveProblems 테스트")
    class AccessLogPreserveProblemsTest {

        private static final String VOLUME = "Volume=/srv/demo/log-preserve/requests:/data/log-preserve:rw";

        private static final String DEPLOYED = RenderChecks.DEPLOYED_ACCESS_LOG_ENV + "93\n";

        private Path out(Path dir, String appUnit, boolean timer) throws IOException {
            write(dir.resolve("quadlet/demo-app.container"), "[Container]\n" + appUnit);
            if (timer) {
                write(dir.resolve("systemd-user/demo-log-preserve.timer"), "[Timer]\n");
            }
            return dir;
        }

        @Test
        @DisplayName("요청 파일 경로·폴더와 보전 타이머가 함께 있으면 문제가 없다")
        void accessLogPreserveProblems_allPresent_reportsNoProblem(@TempDir Path dir) throws IOException {
            // Given
            Path out = out(dir, VOLUME + "\n" + RoleChecks.ACCESS_LOG_REQUEST_ENV + "\n" + DEPLOYED, true);

            // When
            List<String> problems = RoleChecks.accessLogPreserveProblems(new LocalBoxFs(out), BoxPath.of("/"));

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("자체 프록시처럼 셋 다 없으면 문제가 없다")
        void accessLogPreserveProblems_allAbsent_reportsNoProblem(@TempDir Path dir) throws IOException {
            // Given
            Path out = out(dir, "# PROXY=external\n", false);

            // When
            List<String> problems = RoleChecks.accessLogPreserveProblems(new LocalBoxFs(out), BoxPath.of("/"));

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("타이머 없이 앱에 요청 파일 경로가 있으면 지키지 못하는 보전을 받는다고 알린다")
        void accessLogPreserveProblems_envWithoutTimer_reportsProblem(@TempDir Path dir) throws IOException {
            // Given
            Path out = out(dir, VOLUME + "\n" + RoleChecks.ACCESS_LOG_REQUEST_ENV + "\n" + DEPLOYED, false);

            // When
            List<String> problems = RoleChecks.accessLogPreserveProblems(new LocalBoxFs(out), BoxPath.of("/"));

            // Then
            assertThat(problems).containsExactly(
                    "앱에 접속 로그 보전 요청 파일 경로가 있는데 보전 타이머가 없습니다(보류 화면이 받은 보전을 아무도 지키지 않습니다)");
        }

        @Test
        @DisplayName("타이머가 있는데 앱에 요청 파일 경로와 폴더가 없으면 알린다")
        void accessLogPreserveProblems_timerWithoutEnv_reportsProblem(@TempDir Path dir) throws IOException {
            // Given
            Path out = out(dir, "", true);

            // When
            List<String> problems = RoleChecks.accessLogPreserveProblems(new LocalBoxFs(out), BoxPath.of("/"));

            // Then
            assertThat(problems).containsExactly("접속 로그 보전 타이머가 있는데 앱에 요청 파일 경로가 없습니다(보전 요청이 늘 실패합니다)");
        }

        @Test
        @DisplayName("경로만 있고 폴더가 없거나 경로가 다르면 알린다")
        void accessLogPreserveProblems_wrongPathWithoutVolume_reportsProblems(@TempDir Path dir) throws IOException {
            // Given
            Path out = out(dir, "Environment=KASL_RETENTION_ACCESSLOGREQUESTFILE=/tmp/x.json\n" + DEPLOYED, true);

            // When
            List<String> problems = RoleChecks.accessLogPreserveProblems(new LocalBoxFs(out), BoxPath.of("/"));

            // Then
            assertThat(problems).containsExactly("앱의 접속 로그 보전 요청 파일 경로가 /data/log-preserve/access-log.json이 아닙니다",
                    "앱의 접속 로그 보전 폴더와 요청 파일 경로가 함께 있지 않습니다");
        }

        @Test
        @DisplayName("앞단이 Caddy인데 앱에 서버가 지우는 접속 로그 날수가 없으면 알린다")
        void accessLogPreserveProblems_withoutDeployedDays_reportsProblem(@TempDir Path dir) throws IOException {
            // Given
            Path out = out(dir, VOLUME + "\n" + RoleChecks.ACCESS_LOG_REQUEST_ENV + "\n", true);

            // When
            List<String> problems = RoleChecks.accessLogPreserveProblems(new LocalBoxFs(out), BoxPath.of("/"));

            // Then
            assertThat(problems).containsExactly(
                    "앞단이 Caddy인데 앱에 서버가 지우는 접속 로그 날수(KASL_LEGAL_DEPLOYEDACCESSLOGKEEPDAYS)가 없습니다");
        }
    }

    @Nested
    @DisplayName("ScriptChecks.crlfFiles 테스트")
    class CrlfFilesTest {

        @Test
        @DisplayName("줄 끝에 CR이 든 셸 스크립트만 찾는다(Windows에서 CRLF로 바뀐 사본)")
        void crlfFiles_mixedEndings_findsOnlyCrlf(@TempDir Path root) throws IOException {
            // Given
            write(root.resolve("infra/server/lf.sh"), "#!/bin/bash\necho ok\n");
            write(root.resolve("infra/server/crlf.sh"), "#!/bin/bash\r\necho ok\r\n");

            // When
            List<String> found = ScriptChecks.crlfFiles(root, List.of("infra/server/lf.sh", "infra/server/crlf.sh"));

            // Then
            assertThat(found).containsExactly("infra/server/crlf.sh");
        }
    }

    @Nested
    @DisplayName("requireHostCommand 테스트")
    class RequireHostCommandTest {

        private static final List<String> WINDOWS_HOST = List.of("C:\\Users\\me\\kasl",
                "C:\\Users\\me\\kasl\\build\\deploy-check");

        @Test
        @DisplayName("Windows에서 따옴표가 깨지므로 큰따옴표가 든 Podman 인자는 멈춘다(예: inspect --format의 템플릿)")
        void requireHostCommand_doubleQuote_isRejected() {
            // Given
            List<String> args = List.of("inspect", "--format",
                    "{{(index .NetworkSettings.Networks \"x-proxy\").IPAddress}}");

            // When, Then
            assertThatThrownBy(() -> Checker.requireHostCommand(args, WINDOWS_HOST))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("큰따옴표");
        }

        @Test
        @DisplayName("이 PC의 경로를 붙이는 Podman 인자는 멈추고, 볼륨의 하위 폴더를 붙이는 인자는 지나간다")
        void requireHostCommand_hostPath_isRejected() {
            // Given
            List<String> bind = List.of("run", "--volume",
                    "c:\\users\\me\\kasl\\build\\deploy-check\\caddy:/etc/caddy:ro");
            List<String> volume = List.of("run", "--mount",
                    "type=volume,source=kasl-dev-linuxbox-abc,target=/etc/caddy,subpath=work/caddy,readonly",
                    "--format", "{{(index .NetworkSettings.Networks `x-proxy`).IPAddress}}");

            // When, Then
            assertThatThrownBy(() -> Checker.requireHostCommand(bind, WINDOWS_HOST))
                    .isInstanceOf(IllegalArgumentException.class);
            Checker.requireHostCommand(volume, WINDOWS_HOST);
        }
    }

    @Nested
    @DisplayName("download 테스트")
    class DownloadTest {

        @Test
        @DisplayName("Windows에서 쓸 수 없는 글자(systemd의 \\x2d, :)가 든 이름은 %XX로 바꿔 받고, 나머지 파일도 모두 받는다")
        @DisabledOnOs(OS.WINDOWS)
        void download_windowsReservedNames_encodesAndContinues(@TempDir Path dir) throws IOException {
            // Given
            Path box = dir.resolve("box");
            Path units = box.resolve("w/units");
            Files.createDirectories(units);
            Files.writeString(units.resolve("a.service"), "A");
            Files.writeString(units.resolve("kasl\\x2ddemo.service"), "B");
            Files.writeString(units.resolve("c:d"), "C");
            Files.writeString(units.resolve("z.service"), "Z");
            Path host = dir.resolve("host");

            // When
            List<String> notes = Checker.download(new LocalBoxFs(box), BoxPath.of("/w/units"), host, true);

            // Then
            assertThat(host.resolve("a.service")).hasContent("A");
            assertThat(host.resolve("kasl%5Cx2ddemo.service")).hasContent("B");
            assertThat(host.resolve("c%3Ad")).hasContent("C");
            assertThat(host.resolve("z.service")).hasContent("Z");
            assertThat(notes).hasSize(2)
                    .allMatch(note -> note.contains("이름을 바꿔 받았습니다"));
        }

        @Test
        @DisplayName("읽지 못하는 파일 하나가 있어도 나머지를 받고 알린다")
        @DisabledOnOs(OS.WINDOWS)
        void download_unreadableFile_continues(@TempDir Path dir) throws IOException {
            // Given
            Path box = dir.resolve("box");
            Path out = box.resolve("w");
            Files.createDirectories(out);
            Files.writeString(out.resolve("a"), "A");
            Files.writeString(out.resolve("b"), "B");
            Files.setPosixFilePermissions(out.resolve("a"), Set.of());
            Path host = dir.resolve("host");

            // When
            List<String> notes = Checker.download(new LocalBoxFs(box), BoxPath.of("/w"), host, false);

            // Then
            assertThat(host.resolve("b")).hasContent("B");
            assertThat(notes).anyMatch(note -> note.startsWith("받지 못한 파일: a"));
        }
    }

    @Nested
    @DisplayName("Podman 직접 호출 규칙 테스트")
    class DirectPodmanTest {

        /** 막는 장치를 거치지 않고 podman을 부르는 것이 허용된 곳(파일 → 이유). */
        private static final Map<String, String> ALLOWED = Map.of("Checker.java",
                "막는 장치 자신(Checker.podman)이 podman을 부른다", "ScriptChecks.java",
                "shellcheck는 저장소를 읽기 전용으로 붙여 읽기만 한다(권한을 보지 않는다). 이 PC의 경로를 --volume에 넘겨야 해 Checker.podman의 경로 막기를 지날 수 없다");

        private static final Pattern DIRECT = Pattern.compile(
                "(Proc\\.of|List\\.of|Arrays\\.asList|add)\\(\\s*\"podman\"|Podman\\.(using|require)\\(");

        @Test
        @DisplayName("checkdeploy는 podman을 Checker.podman이나 LinuxBox로만 부른다(큰따옴표·이 PC의 경로 막기를 지나게)")
        void sources_directPodmanCall_onlyAllowed() throws IOException {
            // Given
            Path dir = repoRoot()
                    .resolve("tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/checkdeploy");
            List<String> found = new ArrayList<>();

            // When
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.filter(p -> p.toString()
                        .endsWith(".java"))
                        .sorted()
                        .toList()) {
                    String name = file.getFileName()
                            .toString();
                    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                    for (int i = 0; i < lines.size(); i++) {
                        if (DIRECT.matcher(lines.get(i))
                                .find() && !ALLOWED.containsKey(name)) {
                            found.add(name + ":" + (i + 1) + ": " + lines.get(i)
                                    .strip());
                        }
                    }
                }
            }

            // Then
            assertThat(found).as("Checker.podman이나 c.linuxProc를 쓰거나, 꼭 필요하면 ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(ALLOWED.values()).allSatisfy(reason -> assertThat(reason).isNotBlank());
        }

        @Test
        @DisplayName("규칙이 직접 호출을 실제로 잡는다")
        void pattern_directCalls_match() {
            // When, Then
            assertThat(DIRECT.matcher("Proc.of(\"podman\", \"run\")")
                    .find()).isTrue();
            assertThat(DIRECT.matcher("new ArrayList<>(List.of(\"podman\", \"run\"))")
                    .find()).isTrue();
            assertThat(DIRECT.matcher("Podman.using(\"podman\")")
                    .find()).isTrue();
            assertThat(DIRECT.matcher("c.podman(\"run\")")
                    .find()).isFalse();
            assertThat(DIRECT.matcher("bin.resolve(\"podman\")")
                    .find()).isFalse();
        }

        private static Path repoRoot() {
            Path dir = Path.of("")
                    .toAbsolutePath();
            while (dir != null && !Files.isDirectory(dir.resolve("infra/server"))) {
                dir = dir.getParent();
            }
            if (dir == null) {
                throw new AssertionError("저장소 루트를 찾지 못했습니다");
            }
            return dir;
        }
    }

    @Nested
    @DisplayName("Caddy의 전역 로그")
    class CaddyGlobalLog {

        private static final String WARNING = """
                {"level":"warn","msg":"aborting with incomplete response","upstream":"demo-app:8080",\
                "request":{"method":"GET","host":"example.or.kr","uri":"/a%s"%s}}
                """;

        @Test
        @DisplayName("경로와 upstream만 있으면 통과한다")
        void globalLogProblem_filteredWarning_returnsNull() {
            // When, Then
            assertThat(CaddyChecks.globalLogProblem(WARNING.formatted("", ""))).isNull();
        }

        @Test
        @DisplayName("쿼리, 방문자 IP, 헤더가 있으면 알린다")
        void globalLogProblem_personalData_returnsProblem() {
            // When, Then
            assertThat(CaddyChecks.globalLogProblem(WARNING.formatted("?q=lab-visitor-query", "")))
                    .contains("lab-visitor-query");
            assertThat(CaddyChecks.globalLogProblem(WARNING.formatted("", ",\"remote_ip\":\"192.0.2.7\"")))
                    .contains("remote_ip");
            assertThat(CaddyChecks.globalLogProblem(WARNING.formatted("", ",\"headers\":{}")))
                    .contains("headers");
        }

        @Test
        @DisplayName("연결이 끊긴 경고가 없으면 확인하지 못한 것으로 알린다")
        void globalLogProblem_noWarning_returnsProblem() {
            // When, Then
            assertThat(CaddyChecks.globalLogProblem("")).contains("경고가 없거나");
        }
    }
}
