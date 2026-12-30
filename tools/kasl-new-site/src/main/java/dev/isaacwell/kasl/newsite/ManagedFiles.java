package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * KASL이 관리하는 파일: KASL 버전의 원본 그대로 두는 사이트 파일. 사이트를 만들 때 넣는다. 버전을 올린 뒤에는 kasl-devtools의 {@code upgrade}가 같은 원본으로 덮어쓴다. 원본과
 * 다르면 {@code upgrade --check}(Gradle 작업 {@code checkKaslManagedFiles})가 실패한다.
 *
 * <p>
 * 원본은 템플릿 원본({@link SiteTemplate})의 같은 경로 파일이다. 사이트마다 다른 값이 들어가지 않으므로 {@code .tmpl} 파일일 수 없다. 주석을 쓸 수 있는 형식이면 첫 줄에
 * {@code kasl-managed <버전>} 표시를 넣는다: YAML·properties는 {@code #}, 타입스크립트는 {@code //}, 머리말(front matter)이 없는 마크다운은
 * {@code <!-- -->}. JSON, 머리말이 있는 스킬 파일, Gradle wrapper의 스크립트와 jar, 개발용 명령의 실행 스크립트({@code kasl}, {@code kasl.cmd})에는
 * 넣지 않는다.
 *
 * <p>
 * CI 워크플로는 사이트가 고른 곳({@link SiteCi})의 파일만 KASL이 관리하는 파일이다. 그래서 목록을 묻는 메소드는 그 값을 받는다.
 */
public final class ManagedFiles {

    /** 첫 줄 표시에서 버전 앞에 오는 낱말. */
    public static final String MARKER = "kasl-managed";

    /** KASL이 관리하는 폴더(이 아래 파일 전부. 사이트가 더한 같은 폴더의 다른 파일은 건드리지 않는다). */
    private static final List<String> DIRECTORIES = List.of(".claude/kasl/", ".claude/skills/",
            "gradle/wrapper/");

    /**
     * KASL이 통째로 가진 폴더: 이 아래에서 이 버전의 원본에 없는 파일은 {@code upgrade}가 지우고 {@code upgrade --check}가 다름으로 본다(사이트가 파일을 더하는 자리가
     * 아니다). KASL 문서의 사본({@link ManagedDocs})이다.
     */
    public static final List<String> OWNED_DIRECTORIES = List.of(ManagedDocs.PREFIX);

    /**
     * KASL이 관리하는 파일.
     *
     * <p>
     * 개발용 명령의 실행 스크립트({@code kasl}, {@code kasl.cmd})는 {@code upgrade}를 실행하는 동안 자기 자신이 덮어써진다. 그래도 안전하게 두 스크립트의 마지막 명령을
     * 한 줄({@code exec …}, {@code call … & call exit /b %%ERRORLEVEL%%})로 둔다. Gradle 데몬 JVM 설정
     * ({@code gradle/gradle-daemon-jvm.properties})은 데몬 JVM을 KASL의 컴파일 툴체인과 같은 버전으로 고른다.
     */
    private static final List<String> FILES = List.of("gradlew", "gradlew.bat", "kasl", "kasl.cmd", "renovate.json",
            "frontend/src/kasl-env.d.ts", "gradle/gradle-daemon-jvm.properties");

    private ManagedFiles() {
    }

    /** 이 CI를 고른 사이트에서 경로가 KASL이 관리하는 파일인가. */
    public static boolean isManaged(String path, SiteCi ci) {
        if (FILES.contains(path) || ci.managedPaths()
                .contains(path)) {
            return true;
        }
        for (String directory : DIRECTORIES) {
            if (path.startsWith(directory)) {
                return true;
            }
        }
        return false;
    }

    /** 첫 줄 표시. 표시를 넣지 않는 형식이면 null. */
    public static @Nullable String markerLine(String path, byte[] content, String version) {
        String lower = path.toLowerCase(Locale.ROOT);
        String body = MARKER + " " + version;
        if (lower.endsWith(".yml") || lower.endsWith(".yaml") || lower.endsWith(".properties")) {
            return "# " + body;
        }
        if (lower.endsWith(".ts")) {
            return "// " + body;
        }
        if (lower.endsWith(".md") && !new String(content, StandardCharsets.UTF_8).startsWith("---")) {
            return "<!-- " + body + " -->";
        }
        return null;
    }

    /**
     * 내용의 첫 줄이 KASL이 관리하는 파일의 표시인가(줄 끝 CRLF도 받는다). 표시를 넣지 않는 형식이면 false. 표시가 없는 파일은 사이트가 직접 쓴 것으로 본다.
     */
    public static boolean hasMarker(String path, byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        int end = text.indexOf('\n');
        String first = (end < 0 ? text : text.substring(0, end)).stripTrailing();
        String marker = markerLine(path, content, "");
        if (marker == null) {
            return false;
        }
        // 버전 자리를 비운 표시의 앞부분(예: "# kasl-managed ")으로 시작하고 뒤에 버전이 있다
        String head = marker.substring(0, marker.indexOf(MARKER) + MARKER.length() + 1);
        return first.startsWith(head) && first.length() > head.length();
    }

    /** 원본의 줄 끝을 규칙({@link TextFiles})에 맞추고 첫 줄에 표시를 넣은 내용. */
    public static byte[] render(String path, byte[] original, String version) {
        byte[] normalized = TextFiles.normalize(path, original);
        String marker = markerLine(path, normalized, version);
        if (marker == null) {
            return normalized;
        }
        return (marker + "\n" + new String(normalized, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
    }

    /** 이 CI를 고른 사이트에서 KASL이 관리하는 이 버전의 파일 전부(경로 순). */
    public static List<SiteFile> expected(SiteTemplate template, String version, SiteCi ci) {
        List<SiteFile> files = new ArrayList<>();
        for (String path : template.paths()) {
            if (!isManaged(path, ci)) {
                continue;
            }
            if (TemplateRenderer.isTemplate(path) || path.contains(TemplateRenderer.PACKAGE_SEGMENT)) {
                throw new TemplateException(path + ": KASL이 관리하는 파일은 템플릿 파일일 수 없습니다");
            }
            byte[] original = template.read(path);
            if (original == null) {
                continue;
            }
            files.add(new SiteFile(path, render(path, original, version), TextFiles.isScript(original)));
        }
        return files;
    }
}
