package dev.isaacwell.kasl.repotools.npmplan;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.ReleaseVersions;
import dev.isaacwell.kasl.repotools.checkpins.Http;

/**
 * {@code release npm-plan <버전>}: 이번 릴리스의 npm 배포 방식을 레지스트리의 상태로 정한다. 읽기만 한다. 릴리스 워크플로가 비밀 값이 없는 작업에서 부른다.
 *
 * <ul>
 * <li>신뢰된 배포는 패키지가 이미 있어야 설정할 수 있다. 그래서 첫 버전만 단계 배포(유지보수자의 2단계 인증 승인 뒤 공개)로 올린다.
 * <li>단계 배포로 새 패키지를 올리면 npm이 자리 표시 버전 {@value #PLACEHOLDER}를 바로 공개한다. 패키지가 있다는 것만으로는 첫 버전이 공개됐는지 알 수 없으므로 그 버전은 세지 않는다.
 * <li>이번 버전도 세지 않는다. 그래서 같은 릴리스를 다시 돌리면(하나만 승인된 때, 모두 공개된 뒤) 처음과 같은 방식이 나온다.
 * <li>404만 "없음"이다. 다른 상태 코드, 닿지 못함, 읽을 수 없는 본문은 정하지 않고 멈춘다.
 * </ul>
 */
public final class NpmPlanCommand implements Command {

    /** 배포하는 패키지(올리는 순서). */
    static final List<String> PACKAGES = List.of("@isaacwell/kasl-config", "@isaacwell/kasl");

    /** npm이 새 패키지의 단계 배포 때 스스로 공개하는 자리 표시 버전. */
    static final String PLACEHOLDER = "0.0.0-stage";

    static final String REGISTRY = "https://registry.npmjs.org/";

    static final String USAGE = """
            사용법: ./kasl-repo release npm-plan <버전(세 자리, 예: 0.1.0)> [--output <파일>]
              npm 레지스트리를 보고 그 버전의 배포 방식을 정합니다. 배포하지는 않습니다. 릴리스 워크플로가 부릅니다.
                stage    앞서 공개된 버전이 없습니다: 단계 배포(npm stage publish, 유지보수자가 npm에서 승인하면 공개)
                trusted  앞서 공개된 버전이 있습니다: 신뢰된 배포(OIDC, 토큰 없음)
              두 패키지의 상태가 서로 다르거나 레지스트리의 답을 읽지 못하면 정하지 않고 멈춥니다.
              --output <파일>   mode=<방식> 줄을 그 파일 끝에 덧붙입니다(GitHub Actions의 작업 출력)""";

    /** 배포 방식. */
    enum Mode {
        STAGE("stage", "단계 배포"), TRUSTED("trusted", "신뢰된 배포");

        final String value;

        final String label;

        Mode(String value, String label) {
            this.value = value;
            this.label = label;
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private final @Nullable Http http;

    /** 실제 레지스트리를 쓴다. */
    public NpmPlanCommand() {
        this(null);
    }

    NpmPlanCommand(@Nullable Http http) {
        this.http = http;
    }

    @Override
    public String name() {
        return "release npm-plan";
    }

    @Override
    public String summary() {
        return "npm 레지스트리를 보고 이번 버전을 단계 배포로 할지 신뢰된 배포로 할지 정합니다(릴리스 워크플로가 부릅니다)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.RELEASE;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        String version = null;
        Path output = null;
        for (int index = 0; index < args.size(); index++) {
            String arg = args.get(index);
            if (arg.equals("--output") && index + 1 < args.size()) {
                output = context.cwd()
                        .resolve(args.get(++index));
            } else if (version == null && ReleaseVersions.valid(arg)) {
                version = arg;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        if (version == null) {
            throw DevToolException.usage(USAGE);
        }
        Http source = http != null ? http : Http.system();
        Map<String, Set<String>> published = new LinkedHashMap<>();
        for (String name : PACKAGES) {
            Set<String> versions = published(source, name);
            published.put(name, versions);
            context.out()
                    .println(name + ": " + (versions.isEmpty() ? "공개된 버전 없음" : String.join(", ", versions)));
        }
        Mode mode = decide(version, published);
        context.out()
                .println("npm 배포 방식: " + mode.value + " (" + mode.label + ")");
        if (output != null) {
            try {
                Files.writeString(output, "mode=" + mode.value + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return Exit.OK;
    }

    /** 이번 버전 말고 공개된 버전이 두 패키지 모두에 있으면 신뢰된 배포, 모두에 없으면 단계 배포. 하나에만 있으면 멈춘다. */
    static Mode decide(String version, Map<String, Set<String>> published) {
        List<String> earlier = new ArrayList<>();
        List<String> first = new ArrayList<>();
        published.forEach((name, versions) -> {
            boolean hasOther = versions.stream()
                    .anyMatch(other -> !other.equals(version));
            (hasOther ? earlier : first).add(name);
        });
        if (first.isEmpty()) {
            return Mode.TRUSTED;
        }
        if (earlier.isEmpty()) {
            return Mode.STAGE;
        }
        throw DevToolException
                .fail("npm 패키지의 상태가 서로 다릅니다. 앞서 공개된 버전이 있는 패키지: " + String.join(", ", earlier) + " / 없는 패키지: "
                        + String.join(", ", first) + ". 앞 릴리스의 단계 배포가 npm의 Staged Packages에 남아 있으면 먼저 승인하세요. "
                        + "두 패키지에 앞 버전이 모두 공개된 뒤에 다시 돌리세요");
    }

    /** 레지스트리에 공개된 버전(자리 표시는 뺀다). 패키지가 없으면(404) 빈 집합. */
    static Set<String> published(Http http, String name) {
        Http.Response response;
        try {
            response = http.get(REGISTRY + name.replace("/", "%2f"), Map.of("Accept", "application/json"));
        } catch (Http.Unreachable e) {
            throw unknown(name, String.valueOf(e.getMessage()));
        }
        if (response.status() == 404) {
            return Set.of();
        }
        if (response.status() != 200) {
            throw unknown(name, "상태 코드 " + response.status());
        }
        JsonNode body;
        try {
            body = JSON.readTree(response.body());
        } catch (JacksonException e) {
            throw unknown(name, "본문이 JSON이 아닙니다");
        }
        JsonNode versions = body.path("versions");
        if (!name.equals(body.path("name")
                .asString("")) || !versions.isObject() || versions.isEmpty()) {
            throw unknown(name, "본문에 이 패키지의 버전 목록이 없습니다");
        }
        Set<String> found = new TreeSet<>(versions.propertyNames());
        found.remove(PLACEHOLDER);
        return found;
    }

    private static DevToolException unknown(String name, String reason) {
        return DevToolException.fail("npm 레지스트리에서 " + name + "의 상태를 읽지 못했습니다(" + reason
                + "). 패키지가 없는 것으로 보지 않고 멈춥니다. 잠시 뒤 다시 돌리세요");
    }
}
