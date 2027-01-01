package dev.isaacwell.kasl.devtools.site.rundev;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.YamlKeys;
import dev.isaacwell.kasl.devtools.core.WorkTreeId;
import dev.isaacwell.kasl.devtools.site.e2ereal.SiteE2eReal;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

/**
 * 사이트 저장소의 {@code dev}. 하는 일은 {@link RunDev}.
 *
 * <ul>
 * <li>준비:
 * {@code ./gradlew --quiet frontendInstall generateBuildSettings extractBootstrapSql bootDevJar -x frontendBuild}. 화면은
 * Vite가 내주므로 jar에 프론트를 빌드해 넣지 않는다. 빌드 설정 파일({@code frontend/src/generated/build-settings.ts})과 개발용 DB의 부트스트랩 SQL은 함께
 * 만든다.
 * <li>Vite: {@code frontend/}에서 {@code node node_modules/vite/bin/vite.js --strictPort}, 환경 {@code KASL_DEV_PORT}·
 * {@code KASL_DEV_BACKEND}(Vite 플러그인 {@code kasl()}이 읽는다). 화면 포트는 5173부터 빈 포트다.
 * <li>첫 관리자의 아이디는 {@code application.yaml}의 {@code kasl.admin.bootstrap-username}(없으면 {@value #DEFAULT_USERNAME}).
 * <li>media 도메인({@code kasl.media.base-url})은 비운다: 개발 PC에는 그 도메인이 없으므로 올린 파일을 사이트의 {@code /uploads/} 아래로 내준다(Vite가 백엔드로
 * 넘긴다).
 * </ul>
 */
public final class RunDevCommand implements Command {

    static final String DEFAULT_USERNAME = "dev-owner";

    static final String USERNAME_KEY = "kasl.admin.bootstrap-username";

    /** media 주소를 비우는 앱 인자. 이 PC에서 앱을 띄우는 명령({@code dev}·{@code start}·{@code test e2e})이 모두 준다. */
    public static final String NO_MEDIA_DOMAIN = "--kasl.media.base-url=";

    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,31}");

    @Override
    public String name() {
        return "dev";
    }

    @Override
    public String summary() {
        return "개발용 컨테이너, 백엔드, Vite 개발 서버를 함께 실행합니다(Ctrl+C로 끝냅니다)";
    }

    @Override
    public String usage() {
        return RunDevOptions.usage(KaslDevtools.PROGRAM + " dev");
    }

    @Override
    public Section section() {
        return Section.RUN;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) {
        RunDevOptions.parse(args, usage());
        Tools.require("podman");
        Tools.require("node");
        return RunDev.main(context, args, settings(context.root(), Tools.gradlew(context.root())));
    }

    /** 사이트 저장소의 설정. */
    static RunDevSettings settings(Path root, Path gradlew) {
        Path frontend = root.resolve("frontend");
        return new RunDevSettings(root, root.resolve("build/run-dev"), "run-dev-" + WorkTreeId.of(root),
                ServicesSettings::forSite,
                List.of(new RunDevSettings.Step(List.of(gradlew.toString(), "--quiet", "frontendInstall",
                        "generateBuildSettings", "extractBootstrapSql", "bootDevJar", "-x", "frontendBuild"), root)),
                () -> SiteE2eReal.jarIn(root.resolve(SiteE2eReal.DEV_LIBS)), frontend,
                frontend.resolve("node_modules/vite/bin/vite.js"), "KASL_DEV_PORT", "KASL_DEV_BACKEND", 5173,
                bootstrapUsername(root), List.of(NO_MEDIA_DOMAIN), program());
    }

    /** 사이트의 실행 스크립트(안내 문구용). */
    public static String program() {
        return Os.isWindows() ? ".\\kasl.cmd" : "./kasl";
    }

    /**
     * 사이트 저장소의 {@code start}·{@code restart} 설정: {@code dev}와 같은 컨테이너·데이터를 쓰고, 빌드는 화면까지 jar에 넣는다
     * ({@code ./gradlew --quiet frontendInstall generateBuildSettings extractBootstrapSql bootDevJar}). 구성은 기본 하나다.
     */
    public static DevAppSettings startSettings(Path root, Path gradlew, String usage) {
        Map<String, List<String>> configs = new LinkedHashMap<>();
        configs.put(DevApp.DEFAULT_CONFIG, List.of());
        return new DevAppSettings(settings(root, gradlew), List.of(new RunDevSettings.Step(List.of(gradlew.toString(),
                "--quiet", "frontendInstall", "generateBuildSettings", "extractBootstrapSql", "bootDevJar"), root)),
                configs,
                usage);
    }

    /** {@code application.yaml}의 첫 관리자 아이디. 없거나 모양이 틀리면 {@value #DEFAULT_USERNAME}. */
    static String bootstrapUsername(Path root) {
        Path file = root.resolve(SiteCode.APPLICATION_YAML);
        if (!Files.isReadable(file)) {
            return DEFAULT_USERNAME;
        }
        String value;
        try {
            value = YamlKeys.scalars(Files.readString(file, StandardCharsets.UTF_8))
                    .get(USERNAME_KEY);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return value != null && USERNAME.matcher(value)
                .matches() ? value : DEFAULT_USERNAME;
    }
}
