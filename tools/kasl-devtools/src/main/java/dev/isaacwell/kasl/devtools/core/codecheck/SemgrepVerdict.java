package dev.isaacwell.kasl.devtools.core.codecheck;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import dev.isaacwell.kasl.devtools.core.ProcResult;

/**
 * semgrep 결과의 판정. semgrep은 예외 주석을 보지 않게({@code --disable-nosem}) 돌리고 예외는 여기서 따진다:
 *
 * <ul>
 * <li>semgrep이 0이 아닌 종료 코드로 끝났거나 시간 제한을 넘겼거나 출력이 {@code results}·{@code errors} 배열을 가진 JSON 객체가 아니면 결과를 읽지 못한
 * 것이다({@link #read}, 빈 출력을 결과 0건으로 보지 않는다).
 * <li>semgrep의 {@code errors}가 하나라도 있으면 실패다(읽지 못한 파일이나 규칙 오류를 통과로 보지 않는다).
 * <li>예외 주석은 {@code nosemgrep: <규칙 id> -- <까닭>} 형식이어야 한다(규칙 id는 규칙 파일에 있는 것, 까닭은 비어 있지 않다). 그 주석이 있는 줄과 바로 다음 줄에서 시작하는
 * 그 규칙의 결과를 덮는다. 형식이 틀렸거나 덮는 결과가 없는(낡은) 주석은 실패다.
 * <li>경로 예외(KASL 저장소만 쓴다)는 규칙 하나와 경로의 앞부분과 까닭이다. 덮는 결과가 없는 경로 예외도 실패다.
 * </ul>
 */
public final class SemgrepVerdict {

    /** 주석 표시 바로 뒤의 예외 표시. */
    private static final Pattern MARK = Pattern.compile("(?://|/\\*|#)\\s*nosemgrep\\b(.*)");
    private static final Pattern WELL_FORMED = Pattern.compile("^:\\s*(\\S+)\\s+--\\s+(\\S.*)$");
    private static final Pattern RULE_ID = Pattern.compile("(?m)^  - id: (\\S+)\\s*$");

    /** 예외 주석을 찾는 파일의 확장자(semgrep 규칙의 언어). */
    private static final List<String> SOURCE_SUFFIXES = List.of(".java", ".ts", ".tsx", ".js", ".jsx", ".mjs",
            ".cjs");

    /**
     * 경로 예외.
     *
     * @param ruleId
     *            규칙 id
     * @param pathPrefix
     *            덮는 경로의 앞부분({@code /}로 나눈 상대 경로, 폴더면 {@code /}로 끝난다)
     * @param reason
     *            까닭
     */
    public record PathException(String ruleId, String pathPrefix, String reason) {
    }

    /**
     * semgrep 결과 하나.
     *
     * @param path
     *            {@code /}로 나눈 상대 경로
     */
    public record Finding(String ruleId, String path, int line, String message) {

        /** 사람이 읽는 한 줄. */
        public String describe() {
            return path + ":" + line + ": " + ruleId + ": " + message;
        }
    }

    /**
     * 판정.
     *
     * @param findings
     *            예외로 덮이지 않은 결과(실패)
     * @param problems
     *            semgrep 오류, 형식이 틀린 주석, 낡은 예외(실패)
     * @param excused
     *            예외로 덮인 결과의 수
     */
    public record Verdict(List<Finding> findings, List<String> problems, int excused) {

        public Verdict {
            findings = List.copyOf(findings);
            problems = List.copyOf(problems);
        }

        /** 통과인가. */
        public boolean ok() {
            return findings.isEmpty() && problems.isEmpty();
        }
    }

    private record Annotation(String path, int line, String ruleId) {
    }

    /** semgrep의 결과를 읽지 못했다. 메시지는 까닭이다. */
    public static final class UnreadableOutput extends RuntimeException {

        private static final long serialVersionUID = 1L;

        UnreadableOutput(String reason) {
            super(reason);
        }
    }

    private SemgrepVerdict() {
    }

    /** 규칙 파일의 규칙 id. */
    public static Set<String> ruleIds(String rules) {
        Set<String> ids = new LinkedHashSet<>();
        Matcher matcher = RULE_ID.matcher(rules);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    /**
     * semgrep 실행 결과를 읽는다({@code --json}, {@code --error}를 주지 않으므로 결과가 있어도 종료 코드는 0이다).
     *
     * @throws UnreadableOutput
     *             시간 제한을 넘겼거나, 종료 코드가 0이 아니거나, 출력이 결과 JSON이 아닐 때
     */
    public static JsonNode read(ProcResult result) {
        if (result.timedOut()) {
            throw new UnreadableOutput("시간 제한을 넘겼습니다");
        }
        if (!result.ok()) {
            throw new UnreadableOutput("종료 코드 " + result.exitCode());
        }
        return read(result.stdout());
    }

    /**
     * semgrep의 JSON 출력을 읽는다.
     *
     * @throws UnreadableOutput
     *             JSON이 아니거나, 객체가 아니거나, {@code results}·{@code errors} 배열이 없을 때(빈 출력 포함)
     */
    public static JsonNode read(String json) {
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(json);
        } catch (JacksonException e) {
            throw new UnreadableOutput("JSON이 아닙니다");
        }
        if (root == null || !root.isObject() || !root.path("results")
                .isArray()
                || !root.path("errors")
                        .isArray()) {
            throw new UnreadableOutput("results·errors 배열을 가진 JSON 객체가 아닙니다");
        }
        return root;
    }

    /** semgrep JSON의 결과(규칙 id는 semgrep이 앞에 붙인 폴더 이름을 뗀 것). */
    public static List<Finding> findings(JsonNode json) {
        List<Finding> found = new ArrayList<>();
        for (JsonNode item : json.path("results")) {
            String id = item.path("check_id")
                    .asString();
            String message = item.path("extra")
                    .path("message")
                    .asString()
                    .strip();
            int newline = message.indexOf('\n');
            found.add(new Finding(id.substring(id.lastIndexOf('.') + 1), item.path("path")
                    .asString()
                    .replace('\\', '/'),
                    item.path("start")
                            .path("line")
                            .asInt(),
                    newline < 0 ? message : message.substring(0, newline)));
        }
        return found;
    }

    /** semgrep JSON의 오류(사람이 읽는 줄). */
    public static List<String> errors(JsonNode json) {
        List<String> errors = new ArrayList<>();
        for (JsonNode error : json.path("errors")) {
            String path = error.path("path")
                    .asString("");
            errors.add("semgrep 오류: " + error.path("type")
                    .toString() + (path.isEmpty() ? "" : " " + path) + ": "
                    + error.path("message")
                            .asString("")
                            .strip());
        }
        return errors;
    }

    /**
     * 판정한다.
     *
     * @param json
     *            semgrep의 JSON 출력({@code --json --disable-nosem})
     * @param tree
     *            semgrep이 훑은 폴더(예외 주석을 여기서 찾는다)
     * @param files
     *            그 폴더의 파일({@code /}로 나눈 상대 경로)
     * @param ruleIds
     *            규칙 파일의 규칙 id
     * @throws UnreadableOutput
     *             결과 JSON이 아닐 때
     */
    public static Verdict judge(String json, Path tree, List<String> files, Set<String> ruleIds,
            List<PathException> exceptions) {
        return judge(read(json), tree, files, ruleIds, exceptions);
    }

    /**
     * 판정한다.
     *
     * @param root
     *            {@link #read}로 읽은 semgrep 결과
     * @param tree
     *            semgrep이 훑은 폴더(예외 주석을 여기서 찾는다)
     * @param files
     *            그 폴더의 파일({@code /}로 나눈 상대 경로)
     * @param ruleIds
     *            규칙 파일의 규칙 id
     */
    public static Verdict judge(JsonNode root, Path tree, List<String> files, Set<String> ruleIds,
            List<PathException> exceptions) {
        List<String> problems = new ArrayList<>(errors(root));
        List<Annotation> annotations = annotations(tree, files, ruleIds, problems);
        Set<Annotation> usedAnnotations = new LinkedHashSet<>();
        Set<PathException> usedExceptions = new LinkedHashSet<>();
        List<Finding> left = new ArrayList<>();
        int excused = 0;
        for (Finding finding : findings(root)) {
            boolean covered = false;
            for (Annotation annotation : annotations) {
                if (annotation.path()
                        .equals(finding.path())
                        && annotation.ruleId()
                                .equals(finding.ruleId())
                        && (annotation.line() == finding.line() || annotation.line() == finding.line() - 1)) {
                    usedAnnotations.add(annotation);
                    covered = true;
                }
            }
            for (PathException exception : exceptions) {
                if (exception.ruleId()
                        .equals(finding.ruleId())
                        && finding.path()
                                .startsWith(exception.pathPrefix())) {
                    usedExceptions.add(exception);
                    covered = true;
                }
            }
            if (covered) {
                excused++;
            } else {
                left.add(finding);
            }
        }
        for (Annotation annotation : annotations) {
            if (!usedAnnotations.contains(annotation)) {
                problems.add(annotation.path() + ":" + annotation.line() + ": 낡은 예외 주석입니다(" + annotation.ruleId()
                        + "의 결과가 이 줄과 다음 줄에 없습니다). 주석을 삭제하세요");
            }
        }
        for (PathException exception : exceptions) {
            if (!usedExceptions.contains(exception)) {
                problems.add("낡은 경로 예외입니다(" + exception.ruleId() + ", " + exception.pathPrefix()
                        + "에 결과가 없습니다). 예외 목록에서 삭제하세요");
            }
        }
        return new Verdict(left, problems, excused);
    }

    private static List<Annotation> annotations(Path tree, List<String> files, Set<String> ruleIds,
            List<String> problems) {
        List<Annotation> found = new ArrayList<>();
        for (String file : files) {
            if (!isSource(file)) {
                continue;
            }
            List<String> lines = TreeCopy.lines(tree.resolve(file));
            for (int i = 0; i < lines.size(); i++) {
                Matcher mark = MARK.matcher(lines.get(i));
                if (!mark.find()) {
                    continue;
                }
                String rest = mark.group(1)
                        .strip();
                if (rest.endsWith("}")) {
                    rest = rest.substring(0, rest.length() - 1)
                            .strip();
                }
                if (rest.endsWith("*/")) {
                    rest = rest.substring(0, rest.length() - 2)
                            .strip();
                }
                Matcher form = WELL_FORMED.matcher(rest);
                String where = file + ":" + (i + 1) + ": ";
                if (!form.matches()) {
                    problems.add(where + "예외 주석은 'nosemgrep: <규칙 id> -- <이유>' 형식으로 작성합니다");
                    continue;
                }
                if (!ruleIds.contains(form.group(1))) {
                    problems.add(where + "예외 주석의 규칙 id가 규칙 파일에 없습니다: " + form.group(1));
                    continue;
                }
                found.add(new Annotation(file, i + 1, form.group(1)));
            }
        }
        return found;
    }

    /**
     * 예외 주석을 찾는 파일: 규칙의 언어이고 테스트 코드가 아닌 것(규칙이 테스트 코드를 보지 않으므로 거기의 주석은 뜻이 없다).
     * {@code e2e/}·{@code *.test.*}·{@code *.spec.*} 제외는 규칙처럼 TypeScript·JavaScript 파일에만 쓴다(그 이름의 Java 패키지는 테스트 코드가
     * 아니다).
     */
    static boolean isSource(String file) {
        boolean source = false;
        for (String suffix : SOURCE_SUFFIXES) {
            if (file.endsWith(suffix)) {
                source = true;
            }
        }
        String name = file.substring(file.lastIndexOf('/') + 1);
        String path = "/" + file;
        boolean script = !file.endsWith(".java");
        boolean scriptTest = path.contains("/e2e/") || name.contains(".test.") || name.contains(".spec.");
        return source && !path.contains("/src/test/") && !(script && scriptTest);
    }
}
