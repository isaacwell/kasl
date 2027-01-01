package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 사이트에 넣는 KASL 문서의 사본: KASL 저장소의 레시피({@code docs/recipes/})와 사이트 안내({@code docs/site-guide/})를 사이트의
 * {@code .claude/kasl/docs/}에 같은 폴더 모양으로 둔다. 사본은 KASL이 관리하는 파일이라 {@code ./kasl upgrade}가 그 버전의 원본으로 덮어쓰고, 다르면 빌드가 실패한다.
 *
 * <p>
 * 원본은 템플릿 원본에 함께 들어 있다: 빌드의 {@code packSiteTemplate}이 jar의 {@code template.zip}에 묶고, KASL 저장소의 검사는 작업 폴더에서 바로 읽는다. 사본을
 * 만들 때 글을 두 가지만 바꾼다({@link #rewrite}):
 * <ul>
 * <li>사본 밖(KASL 저장소의 운영 환경 조건, 루트 README 등)을 가리키는 상대 링크는 링크를 풀고 글 뒤에 KASL 저장소의 경로를 적는다:
 * {@code [운영 환경 조건](../environment/README.md)} → {@code 운영 환경 조건(KASL 저장소 `docs/environment/README.md`)}. 사본 안을 가리키는
 * 링크는 그대로 둔다(폴더 모양이 같다)
 * <li>데모 사이트의 경로 {@code examples/demo-site/}는 사이트에서 견본을 꺼내 두는 자리
 * {@code build/kasl-samples/}({@code ./kasl extract samples})로 바꾼다. 단 "KASL 저장소"({@link #REPO_ONLY})가 든 줄과 그런 제목 아래의 절은
 * KASL 저장소의 데모를 말하므로 그대로 둔다
 * </ul>
 * 링크가 공개하지 않는 내부 문서({@link #INTERNAL_DOCS})를 가리키면 사본을 만들지 않고 실패한다: 사이트 개발자가 따라갈 수 없는 글이다.
 */
public final class ManagedDocs {

    /** 사이트 안의 자리. 이 폴더는 통째로 KASL의 것이다(원본에 없는 파일은 {@code ./kasl upgrade}가 지운다). */
    public static final String PREFIX = ".claude/kasl/docs/";

    /** 사본으로 만드는 KASL 저장소의 문서 폴더({@code docs/<이름>/}). 빌드 스크립트({@code tools/kasl-new-site/build.gradle.kts})의 목록과 같다. */
    public static final List<String> SECTIONS = List.of("recipes", "site-guide");

    /** KASL 저장소에서 데모 사이트가 있는 자리. 사본에서는 {@link #SAMPLES_PATH}로 바꾼다. */
    public static final String DEMO_PATH = "examples/demo-site/";

    /** 사이트에서 견본을 꺼내 두는 자리({@code ./kasl extract samples}). git이 무시하는 {@code build/} 아래다. */
    public static final String SAMPLES_PATH = "build/kasl-samples/";

    /**
     * KASL 저장소에서만 하는 일을 적은 줄과 절의 표시. 이 말이 든 줄과, 이 말이 든 제목 아래의 절(같거나 높은 단계의 다음 제목까지)은 데모 사이트의 경로를 바꾸지 않는다: 그 글은 KASL
     * 저장소의 데모를 말한다.
     */
    public static final String REPO_ONLY = "KASL 저장소";

    /** 공개하지 않는 내부 문서의 폴더(KASL 저장소 루트 기준). 사본의 링크가 이 아래를 가리키면 안 된다. */
    public static final String INTERNAL_DOCS = "internal-docs/";

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s");

    private static final Pattern FENCE = Pattern.compile("^\\s*```");

    private static final Pattern LINK = Pattern.compile("\\[([^\\]]*)\\]\\(([^)\\s]+)\\)");

    private static final Pattern SCHEME = Pattern.compile("^[a-z][a-z0-9+.-]*:");

    private ManagedDocs() {
    }

    /** 사본의 경로인가. */
    public static boolean isCopy(String path) {
        return path.startsWith(PREFIX);
    }

    /** 사본의 경로({@code .claude/kasl/docs/recipes/post.md})에 해당하는 KASL 저장소의 경로({@code docs/recipes/post.md}). */
    public static String repoPath(String copyPath) {
        if (!isCopy(copyPath)) {
            throw new IllegalArgumentException("문서 사본의 경로가 아닙니다: " + copyPath);
        }
        return "docs/" + copyPath.substring(PREFIX.length());
    }

    /**
     * 템플릿 원본의 파일들에서 문서 사본({@link #PREFIX} 아래의 마크다운)의 글을 사본에 맞게 바꾼다. 다른 파일은 그대로다.
     *
     * @return 새 맵(경로 순)
     */
    public static Map<String, byte[]> rewriteAll(Map<String, byte[]> files) {
        Set<String> paths = files.keySet();
        Map<String, byte[]> result = new TreeMap<>();
        files.forEach((path, content) -> {
            if (isCopy(path) && path.endsWith(".md") && !TextFiles.isBinary(content)) {
                String text = new String(content, StandardCharsets.UTF_8);
                result.put(path, rewrite(path, text, paths).getBytes(StandardCharsets.UTF_8));
            } else {
                result.put(path, content);
            }
        });
        return result;
    }

    /**
     * 문서 사본 하나의 글을 바꾼다(클래스 설명의 두 가지).
     *
     * @param copyPath
     *            사본의 경로({@code .claude/kasl/docs/…})
     * @param paths
     *            템플릿 원본의 모든 경로(사본 안인지 볼 때 쓴다)
     */
    static String rewrite(String copyPath, String text, Set<String> paths) {
        StringBuilder out = new StringBuilder();
        boolean fenced = false;
        String[] lines = text.split("\n", -1);
        boolean[] repoOnly = repoOnlyLines(lines);
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index];
            if (FENCE.matcher(line)
                    .find()) {
                fenced = !fenced;
            } else if (!fenced) {
                line = rewriteLinks(copyPath, line, paths);
            }
            out.append(repoOnly[index] ? line : line.replace(DEMO_PATH, SAMPLES_PATH));
            if (index < lines.length - 1) {
                out.append('\n');
            }
        }
        return out.toString();
    }

    /**
     * 원본 줄마다 KASL 저장소 전용인가({@link #REPO_ONLY}): 그 말이 든 줄과, 그 말이 든 제목 아래의 절(같거나 높은 단계의 다음 제목 앞까지). 코드 블록 안의 {@code #}은
     * 제목으로 보지 않는다.
     */
    public static boolean[] repoOnlyLines(String[] lines) {
        boolean[] result = new boolean[lines.length];
        boolean fenced = false;
        int repoSection = 0;
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index];
            Matcher heading = HEADING.matcher(line);
            if (!fenced && heading.find()) {
                int level = heading.group(1)
                        .length();
                if (repoSection > 0 && level <= repoSection) {
                    repoSection = 0;
                }
                if (repoSection == 0 && line.contains(REPO_ONLY)) {
                    repoSection = level;
                }
            }
            if (FENCE.matcher(line)
                    .find()) {
                fenced = !fenced;
            }
            result[index] = repoSection > 0 || line.contains(REPO_ONLY);
        }
        return result;
    }

    private static String rewriteLinks(String copyPath, String line, Set<String> paths) {
        List<int[]> code = codeSpans(line);
        Matcher link = LINK.matcher(line);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (link.find()) {
            if (inside(code, link.start())) {
                continue;
            }
            String target = link.group(2);
            if (SCHEME.matcher(target)
                    .find() || target.startsWith("#")) {
                continue;
            }
            int hash = target.indexOf('#');
            String pathPart = hash < 0 ? target : target.substring(0, hash);
            if (pathPart.isEmpty() || insideCopy(resolve(copyPath, pathPart), paths)) {
                continue;
            }
            String repo = resolve(repoPath(copyPath), pathPart);
            if (repo.startsWith(INTERNAL_DOCS)) {
                throw new IllegalArgumentException(repoPath(copyPath) + ": 공개하지 않는 내부 문서를 가리키는 링크가 있습니다: " + target
                        + " (사이트로 가는 문서에서는 그 내용을 글로 작성하거나 링크를 삭제하세요)");
            }
            out.append(line, last, link.start())
                    .append(link.group(1))
                    .append("(KASL 저장소 `")
                    .append(repo)
                    .append("`)");
            last = link.end();
        }
        out.append(line.substring(last));
        return out.toString();
    }

    /** 사본 안에 있는 파일이거나, 사본 안의 파일을 담은 폴더인가. */
    private static boolean insideCopy(String resolved, Set<String> paths) {
        if (!isCopy(resolved) && !(resolved + "/").equals(PREFIX)) {
            return false;
        }
        if (paths.contains(resolved)) {
            return true;
        }
        String folder = resolved.endsWith("/") ? resolved : resolved + "/";
        for (String path : paths) {
            if (path.startsWith(folder)) {
                return true;
            }
        }
        return false;
    }

    /** {@code from} 파일이 있는 폴더에서 상대 경로를 풀어 정리한 경로({@code /} 구분, 끝의 {@code /}는 남긴다). */
    static String resolve(String from, String relative) {
        Deque<String> parts = new ArrayDeque<>();
        int slash = from.lastIndexOf('/');
        if (slash >= 0) {
            for (String part : from.substring(0, slash)
                    .split("/", -1)) {
                if (!part.isEmpty()) {
                    parts.addLast(part);
                }
            }
        }
        for (String part : relative.split("/", -1)) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }
            if (part.equals("..")) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else {
                parts.addLast(part);
            }
        }
        String joined = String.join("/", parts);
        return relative.endsWith("/") && !joined.isEmpty() ? joined + "/" : joined;
    }

    /** 줄 안의 글 안 코드({@code `…`})의 구간들. */
    private static List<int[]> codeSpans(String line) {
        List<int[]> spans = new ArrayList<>();
        int from = 0;
        while (true) {
            int open = line.indexOf('`', from);
            if (open < 0) {
                return spans;
            }
            int close = line.indexOf('`', open + 1);
            if (close < 0) {
                return spans;
            }
            spans.add(new int[]{open, close});
            from = close + 1;
        }
    }

    private static boolean inside(List<int[]> spans, int at) {
        for (int[] span : spans) {
            if (at > span[0] && at < span[1]) {
                return true;
            }
        }
        return false;
    }
}
