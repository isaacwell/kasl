package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 개발 도구·문서 용어 기준에서 바꾸기로 한 억지 번역 IT 용어(판, 시험, 뼈대, 껍데기, 꼴 등)가 개발 도구와 문서에 다시 들어오지 않는지 본다.
 *
 * <p>
 * 대상은 {@code tools/**}, {@code infra/**}, {@code scripts/**}, {@code backend/**}, {@code frontend/**},
 * {@code examples/**}의 소스·테스트·스크립트·문서({@link #EXTENSIONS}와 셸 스크립트), 개발·운영 문서({@link #DOC_DIRS}), 루트의
 * {@code CLAUDE.md}·{@code README.md}다. 주석·테스트 이름·출력을 가리지 않고 파일 전체를 본다. 화면 사전의 값은 {@link ForbiddenTermsTest}가 맡으므로 여기서는
 * 사전의 주석 줄만 본다({@link #isDictionary(String)}). 견본·fixture 데이터와 API 명세에서 만든 파일은 보지 않는다.
 *
 * <p>
 * 뜻이 여럿인 말(틀, 묶음, 실행기, 문)은 낱말로 막지 않고 고정 어구만 막는다. 허용 목록({@link #ALLOWED})은 파일과 그 줄의 글자 그대로를 적고 이유를 함께 둔다. 쓰이지 않는 허용 항목도
 * 실패로 본다.
 */
class DevTermsTest {

    /**
     * 쓰지 않는 말.
     *
     * @param name
     *            실패 메시지에 보일 이름
     * @param pattern
     *            찾는 형태
     * @param instead
     *            바꿀 말
     */
    record Term(String name, Pattern pattern, String instead, List<String> skippedPaths, boolean skipsTestData) {

        static Term word(String word, String instead) {
            return new Term(word, Pattern.compile(Pattern.quote(word)), instead, List.of(), false);
        }

        static Term regex(String name, String regex, String instead) {
            return new Term(name, Pattern.compile(regex), instead, List.of(), false);
        }

        /** 이 경로(저장소 루트에 대한 경로의 앞부분)에서는 이 말을 보지 않는다. */
        Term skipping(String... paths) {
            return new Term(name, pattern, instead, List.of(paths), skipsTestData);
        }

        /** 테스트 데이터({@link #testCode(String, List)}가 지운 테스트 코드의 문자열 값과 테스트 리소스)에서는 이 말을 보지 않는다. */
        Term skippingTestData() {
            return new Term(name, pattern, instead, skippedPaths, true);
        }

        boolean appliesTo(String path) {
            return skippedPaths.stream()
                    .noneMatch(path::startsWith);
        }
    }

    /** 템플릿 뜻의 "틀" 뒤에 오지 않는 글자(틀리다·틀린·틀렸다·틀림·틀려·틀어진다). */
    private static final String NOT_WRONG = "(?![리린렸림려어])";

    static final List<Term> TERMS = List.of(
            // 게시판, 배포판, 판단·판정·판례·판독기·판매·판결·판별·판명·판촉, 제N판·2026.11판·{revision}판 같은 판차, 화면의 바탕 판(마우스 판·둘레 판·흰 판·둥근 판·옅은 판·
            // 본문 판·목록 판)은 잡지 않는다
            Term.regex("판",
                    "(?<![가-힣0-9.}])(?<!제[0-9Nn])(?<!마우스 )(?<!둘레 )(?<!흰 )(?<!둥근 )(?<!옅은 )(?<!반투명 )(?<!본문 )(?<!목록 )(?<!목록의 )(?<!놓인 )(?<!3px )"
                            + "판(?!단|정|례|독|매|결|별|명|촉)",
                    "버전(구현 뜻이면 구현)"),
            Term.regex("bash 버전", "(?<![A-Za-z])(bash|sh|Java|자바|셸) 버전", "bash 구현·Java 구현(진짜 Java 버전은 JDK 버전)"),
            // 견본 데이터의 지어낸 이름(시험시·시험구·시험경찰서·시험기관·시험권리자·시험심의위원회·홍길동시험·시험성명영일구구)은 값이라 잡지 않는다
            // 테스트 데이터의 지어낸 사람·기관·사유(시험 요청인, 시험 문화재단, 시험 체육회, 시험 협력기관, 시험신고인, "E2E: 시험 계정 정리", 시험 이름, 시험-2026-0301)도 값이다
            Term.regex("시험",
                    "(?<!홍길동)시험(?!시|구|경찰서|기관|권리자|심의|성명| 요청인| 문화재단| 체육회| 협력기관|신고인| 계정 정리| 이름|-[0-9])",
                    "테스트")
                    // 테스트가 보내는 사유·제목 같은 값("시험", "시험 처리", "시험 사이트")은 데이터다. 테스트 이름(@DisplayName)과 주석은 본다
                    .skippingTestData(),
            Term.regex("견주다", "견[주준줘줄]", "비교하다"),
            // 테스트 데이터의 글 제목("감사 거르개 시험 글")은 값이다
            Term.word("거르개", "필터").skippingTestData(),
            Term.regex("쓰는 법", "(?<![가-힣])쓰는 법(?!정|령|률)", "사용법"), Term.word("앞말", "접두어"),
            Term.word("벽시계", "실제 소요된 시간"), Term.word("뼈대", "템플릿(코드 골격 뜻이면 기본 구조)"),
            Term.word("껍데기", "래퍼 스크립트(자바는 래퍼 클래스, 설정은 래퍼 파일)"),
            Term.word("꼬리표", "속성(Gradle attribute)·프리릴리스(SemVer)·레이블(컨테이너·SELinux)·태그(axe)"),
            Term.word("갈래", "구성(코드 경로 뜻이면 분기)"), Term.word("손잡이", "핸들")
                    // 슬라이더·끌기 부품의 손잡이는 화면의 접근 가능한 이름과 같은 부품 용어다
                    .skipping("frontend/", "examples/demo-site/frontend/"),
            Term.word("열쇠", "키"),
            Term.regex("마디", "(?<![가-힣])마디", "식별자(SemVer)·세그먼트(경로·패키지 이름)"),
            // 글꼴(font)은 잡지 않는다
            Term.regex("꼴", "(?<!글)꼴", "형식(모양 뜻이면 형태)"),
            Term.regex("배포 틀", "배포 틀" + NOT_WRONG, "배포 템플릿"),
            Term.regex("○○ 틀", "(Caddy|Quadlet|유닛|site\\.conf|systemd|자바|옛) 틀" + NOT_WRONG, "○○ 템플릿(자바는 템플릿 파일)"),
            Term.regex("화면 틀", "(화면|앱|관리자|최소|404) 틀" + NOT_WRONG, "화면 레이아웃(배치) 또는 HTML 템플릿(서버가 채우는 HTML)"),
            Term.word("서버 도구 묶음", "서버 도구 번들"), Term.word("명령 묶음", "명령 제공자"), Term.word("소스 묶음", "소스 세트"),
            Term.regex("○○ 묶음", "(npm|JS|tar|스크립트) 묶음", "npm 패키지(.tgz)·JS 번들·tar 파일·서버 도구 번들"),
            Term.word("바깥 연결의 문", "아웃바운드 프록시"), Term.word("문 컨테이너", "게이트 컨테이너"),
            Term.regex("테스트 실행기", "(Playwright|테스트) 실행기", "(Playwright) 테스트 러너"),
            // 화면 세로 길이의 상한을 재는 E2E의 용어. 돈의 예산과 헷갈리지 않게 높이 한도로 쓴다
            Term.word("길이 예산", "높이 한도"));

    /**
     * 허용 항목.
     *
     * @param path
     *            저장소 루트에 대한 파일 경로
     * @param text
     *            허용하는 글자 그대로(이 글자 안에서 찾은 것만 허용한다)
     * @param reason
     *            이유
     */
    record Allowed(String path, String text, String reason) {
    }

    static final List<Allowed> ALLOWED = List.of(
            new Allowed("backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy/PrivacyRequest.java",
                    "조세·성적·시험·보상금",
                    "법령(개인정보 보호법 제35조 ④ 3호) 인용이다"),
            // 화면 부품의 판(바탕 면)과 슬라이더의 손잡이는 버전·핸들 뜻이 아니다(부품 용어는 그대로, 마우스 판·둘레 판과 같다)
            new Allowed("frontend/packages/kasl/test/messages-text.test.ts", "\\s?판/u",
                    "관리자 사전에서 \"제N판\"을 찾는 정규식이다(그 말을 막는 검사)"),
            new Allowed("docs/recipes/components.md", "알약 손잡이", "슬라이더의 손잡이(부품 용어)다"),
            // 화면 부품의 바탕 판(카드·대화상자·체크박스 둘레)
            new Allowed("frontend/packages/kasl/e2e/components/active-marker.spec.ts", "바탕이 판과 다르고",
                    "목록의 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/e2e/components/active-marker.spec.ts", "'판과 다른 바탕'",
                    "목록의 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/e2e/components/active-marker.spec.ts", "안에 판 없이",
                    "목록의 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/e2e/components/hover-feedback.spec.ts", "그려진 판",
                    "체크박스 둘레의 마우스 판(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/e2e/components/hover-feedback.spec.ts", "다른 판",
                    "체크박스 둘레의 마우스 판(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/e2e/components/hover-feedback.spec.ts", "둘레에 판이",
                    "체크박스 둘레의 마우스 판(부품 용어)이다"),
            new Allowed("examples/demo-site/frontend/e2e/public/check-shape.spec.ts", "판이 없으면",
                    "체크박스 둘레의 마우스 판(부품 용어)이다"),
            new Allowed("examples/demo-site/frontend/e2e/public/check-shape.spec.ts", "다른 판",
                    "체크박스 둘레의 마우스 판(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/src/admin/SidePanel.tsx", "판의 테두리", "곁 패널의 둥근 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/src/admin/auth/pages.tsx", "가운데 판(카드)", "카드 모양의 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/src/site-ui/classes.ts", "바탕 막·판·제목", "대화상자의 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/src/ui/Button.tsx", "판·카드·떠 있는 목록", "바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/src/ui/Dialog.tsx", "바탕 막과 판", "대화상자의 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/styles/controls.css", "판 클래스가 변수만 바꾸므로 부품은 어느 판에",
                    "입력란이 놓인 바탕 면(부품 용어)이다"),
            new Allowed("frontend/packages/kasl/styles/controls.css", "글자 뒤 판(backplate)",
                    "Windows 대비 테마의 글자 뒤 바탕 면(backplate)이다"),
            // 테스트가 입력하거나 화면에서 찾는 값(지어낸 사유·파일 이름, 데모의 개발 전용 본인인증 업체 이름 "시험용")
            new Allowed("frontend/packages/kasl/e2e/access-rules.spec.ts", "'시험'", "입력하는 사유 값이다"),
            new Allowed("frontend/packages/kasl/e2e/review.spec.ts", "'시험'", "입력하는 사유 값이다"),
            new Allowed("frontend/packages/kasl/e2e/site.spec.ts", "'시험'", "보내는 사유 값이다"),
            new Allowed("frontend/packages/kasl/test/admin-access.test.tsx", "'시험'", "입력하는 사유 값이다"),
            new Allowed("frontend/packages/kasl/test/admin-review.test.tsx", "'시험'", "입력하는 사유 값이다"),
            new Allowed("frontend/packages/kasl/test/admin-site.test.tsx", "'시험용 목록'", "지어낸 오픈소스 목록 이름이다"),
            new Allowed("frontend/packages/kasl/test/vite-plugin.test.ts", "이 패키지는 시험용이다",
                    "가짜 패키지의 NOTICE 원문(fixture)을 찾는다"),
            new Allowed("frontend/packages/kasl/test/member.test.tsx", "'시험용'", "테스트가 주는 본인인증 업체의 화면 이름이다"),
            new Allowed("frontend/packages/kasl/test/member.test.tsx", "'시험용 휴대폰 본인인증으로 동의하기'",
                    "화면의 버튼 이름을 찾는다"),
            new Allowed("examples/demo-site/frontend/e2e/real/example-post.spec.ts", "'시험.txt'", "올리는 파일의 이름 값이다"),
            new Allowed("examples/demo-site/frontend/e2e/real/member-guardian.spec.ts", "'시험용 휴대폰 본인인증",
                    "데모 화면의 이름을 찾는다"),
            new Allowed("examples/demo-site/frontend/src/i18n.ts", "\"시험용 휴대폰 본인인증으로 동의하기\"",
                    "데모 화면의 이름을 옮겨 적는다"),
            new Allowed("examples/demo-site/frontend/src/member/dev-identity.tsx", "(\"시험용\")",
                    "데모 화면의 업체 이름을 옮겨 적는다"),
            new Allowed(
                    "backend/kasl-moderation/src/test/java/dev/isaacwell/kasl/moderation/ModerationGuestReportTest.java",
                    "\"시험 글 〈번호〉\"", "테스트 데이터의 글 이름을 옮겨 적는다"),
            new Allowed("examples/demo-site/frontend/e2e/real/alt/ai-admin.spec.ts", "'글 쓰는 법을 알려 줘'",
                    "챗봇에 입력하는 질문 값이다"));

    /** 파일 전체를 보는 폴더(저장소 루트에 대한 경로). */
    static final List<String> SOURCE_DIRS = List.of("tools", "infra", "scripts", "backend", "frontend", "examples");

    /**
     * 릴리스한 스키마 변경 파일의 목록. 이미 적용된 파일의 글자를 바꾸면(주석이라도) 체크섬이 달라져 적용된 DB에서 검증이 실패하므로, 여기 적힌 파일은 보지 않는다.
     */
    private static final String RELEASED_MIGRATIONS = "scripts/migrations-released.txt";

    /** 문서 폴더. */
    static final List<String> DOC_DIRS = List.of("docs/dev-setup", "docs/site-guide", "docs/environment",
            "docs/recipes",
            "docs/manual/operator");

    /** 루트의 문서와 개발용 명령 실행 스크립트(리눅스·macOS {@code kasl-repo}, Windows {@code kasl-repo.cmd}). */
    static final List<String> ROOT_FILES = List.of("CLAUDE.md", "README.md", "kasl-repo", "kasl-repo.cmd");

    /** 보는 파일의 끝 글자. 셸 스크립트는 끝 글자가 없어도 첫 줄로 안다({@link OutputWordingTest#isShell(Path)}). */
    static final List<String> EXTENSIONS = List.of(".java", ".kt", ".kts", ".sh", ".md", ".txt", ".in", ".tmpl",
            ".conf",
            ".env", ".ts", ".tsx", ".js", ".mjs", ".cjs", ".css", ".html", ".sql", ".yml", ".yaml", ".properties");

    /** 보지 않는 파일: 금지어를 데이터로 가진 검사 파일 자신. */
    static final List<String> EXCLUDED = List.of(
            "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/terms/DevTermsTest.java",
            "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/terms/ForbiddenTermsTest.java");

    /**
     * 내려가지 않는 폴더: 빌드 결과, 내려받은 의존성, 견본·fixture 데이터(지어낸 값과 붙여 넣은 원문), API 명세에서 만든 파일(백엔드의 설명을 옮긴다).
     */
    private static final Set<String> SKIPPED_DIRS = Set.of("build", "node_modules", ".gradle", "test-results", "dist",
            "playwright-report", "blob-report", "fixtures", "generated");

    /**
     * 사전 파일의 이름: 프론트 {@code messages/ko*.ts}·{@code en*.ts}, 백엔드 {@code messages/**.properties}, 데모의 사전. 서버 사전의 초안 문장으로
     * 만든 문서를 그대로 고정한 골든 파일({@code src/test/resources/}…{@code /golden/*.html})도 사전의 값과 같이 본다.
     */
    private static final Pattern DICTIONARY = Pattern
            .compile(
                    "/messages/(ko|en)[^/]*\\.ts$|/resources/messages/.+\\.properties$|^examples/.+/(i18n|messages)\\.ts$"
                            + "|/src/test/resources/.+/golden/[^/]+\\.html$");

    /** 운영자가 보는 서버 명령 출력의 사전이라 값까지 본다. */
    private static final String OPS_MESSAGES = "/messages/kasl/ops.properties";

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 검사할 파일(저장소 루트에 대한 경로). */
    static List<String> targets(Path root) throws IOException {
        List<String> found = new ArrayList<>();
        for (String dir : SOURCE_DIRS) {
            collect(root, root.resolve(dir), true, found);
        }
        for (String dir : DOC_DIRS) {
            collect(root, root.resolve(dir), false, found);
        }
        for (String file : ROOT_FILES) {
            if (Files.isRegularFile(root.resolve(file))) {
                found.add(file);
            }
        }
        found.removeAll(EXCLUDED);
        found.removeAll(releasedMigrations(Files.readAllLines(root.resolve(RELEASED_MIGRATIONS))));
        return found;
    }

    /** 릴리스 목록의 줄({@code <sha256>  <경로>}, {@code #}은 주석)에서 경로를 읽는다. */
    static List<String> releasedMigrations(List<String> lines) {
        return lines.stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .map(line -> line.strip()
                        .split("\\s+", 2)[1])
                .toList();
    }

    private static void collect(Path root, Path base, boolean withShell, List<String> found) throws IOException {
        for (Path file : RepoTree.files(base, SKIPPED_DIRS)) {
            String name = file.getFileName()
                    .toString();
            boolean wanted = withShell
                    ? EXTENSIONS.stream()
                            .anyMatch(name::endsWith) || OutputWordingTest.isShell(file)
                    : name.endsWith(".md");
            if (wanted) {
                found.add(root.relativize(file)
                        .toString()
                        .replace('\\', '/'));
            }
        }
    }

    /**
     * 화면 사전인가. 사전의 값은 화면 문구라 이 기준이 아니고({@link ForbiddenTermsTest}), 주석 줄만 본다. 서버 명령의 출력({@link #OPS_MESSAGES})은 운영자가
     * 보므로 값까지 본다.
     */
    static boolean isDictionary(String path) {
        return !path.endsWith(OPS_MESSAGES) && DICTIONARY.matcher(path)
                .find();
    }

    /**
     * 테스트 데이터를 지운 줄. 테스트 코드({@code src/test/}와 테스트 지원 모듈 {@code kasl-test}의 자바·코틀린)는 문자열과 텍스트 블록의 글자를 공백으로 바꾸고(테스트 이름인
     * {@code @DisplayName} 줄과 주석 줄은 그대로), 테스트 리소스({@code src/test/resources/})는 모든 줄을 공백으로 바꾼다. 줄의 길이는 그대로라 찾은 자리가 원래
     * 줄과 같다. 그 밖의 파일은 그대로다.
     */
    static List<String> testCode(String path, List<String> lines) {
        if (path.contains("/src/test/resources/")) {
            return lines.stream()
                    .map(line -> " ".repeat(line.length()))
                    .toList();
        }
        boolean testSource = (path.contains("/src/test/") || path.startsWith("backend/kasl-test/src/main/"))
                && (path.endsWith(".java") || path.endsWith(".kt"));
        if (!testSource) {
            return lines;
        }
        List<String> masked = new ArrayList<>();
        boolean inTextBlock = false;
        for (String line : lines) {
            String trimmed = line.strip();
            if (!inTextBlock && (trimmed.startsWith("*") || trimmed.startsWith("/*") || trimmed.startsWith("//"))) {
                masked.add(line);
                continue;
            }
            StringBuilder out = new StringBuilder(line);
            int i = 0;
            while (i < line.length()) {
                if (inTextBlock) {
                    if (line.startsWith("\"\"\"", i)) {
                        inTextBlock = false;
                        i += 3;
                    } else {
                        out.setCharAt(i, ' ');
                        i++;
                    }
                } else if (line.startsWith("//", i)) {
                    break;
                } else if (line.startsWith("\"\"\"", i)) {
                    inTextBlock = true;
                    i += 3;
                } else if (line.charAt(i) == '"' || line.charAt(i) == '\'') {
                    char quote = line.charAt(i);
                    i++;
                    while (i < line.length() && line.charAt(i) != quote) {
                        if (line.charAt(i) == '\\' && i + 1 < line.length()) {
                            out.setCharAt(i, ' ');
                            i++;
                        }
                        out.setCharAt(i, ' ');
                        i++;
                    }
                    i++;
                } else {
                    i++;
                }
            }
            masked.add(line.contains("@DisplayName") ? line : out.toString());
        }
        return masked;
    }

    /** 한 줄에서 찾은 것. 허용된 것은 {@code used}에 더하고 나머지를 실패로 돌려준다. */
    static List<String> violations(String path, int lineNumber, String line, Set<Allowed> used) {
        return violations(path, lineNumber, line, line, used);
    }

    /**
     * 한 줄에서 찾은 것. {@code code}는 {@link #testCode(String, List)}가 테스트 데이터를 지운 같은 줄이고, 테스트 데이터를 보지 않는 말은 이 줄에서 찾는다.
     */
    static List<String> violations(String path, int lineNumber, String line, String code, Set<Allowed> used) {
        List<String> found = new ArrayList<>();
        if (isDictionary(path) && !ForbiddenTermsTest.isComment(path, line)) {
            return found;
        }
        for (Term term : TERMS) {
            if (!term.appliesTo(path)) {
                continue;
            }
            Matcher matcher = term.pattern()
                    .matcher(term.skipsTestData() ? code : line);
            while (matcher.find()) {
                Allowed allowed = allowedFor(path, line, matcher.start(), matcher.end());
                if (allowed != null) {
                    used.add(allowed);
                    continue;
                }
                found.add(path + ":" + lineNumber + ": \"" + matcher.group() + "\" → " + term.instead() + "  | "
                        + line.strip());
            }
        }
        return found;
    }

    private static @Nullable Allowed allowedFor(String path, String line, int start, int end) {
        for (Allowed allowed : ALLOWED) {
            if (!allowed.path()
                    .equals(path)) {
                continue;
            }
            int at = line.indexOf(allowed.text());
            while (at >= 0) {
                if (at <= start && end <= at + allowed.text()
                        .length()) {
                    return allowed;
                }
                at = line.indexOf(allowed.text(), at + 1);
            }
        }
        return null;
    }

    /** 파일의 줄. UTF-8이 아니면(바이너리) null. */
    private static @Nullable List<String> readLines(Path file) throws IOException {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    @Nested
    @DisplayName("targets 테스트")
    class TargetsTest {

        @Test
        @DisplayName("개발 도구·프론트·데모의 소스·테스트·스크립트와 개발·운영 문서를 찾고, 검사 파일 자신과 빌드 결과, fixture, 만든 파일은 넣지 않는다")
        void targets_repository_findsSourcesAndDocs() throws IOException {
            // Given
            Path root = repoRoot();

            // When
            List<String> found = targets(root);

            // Then
            assertThat(found).contains("kasl-repo", "kasl-repo.cmd", "scripts/check-expected.txt",
                    "backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.gradle.kts",
                    "tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/KaslDev.java",
                    "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/terms/OutputWordingTest.java",
                    "frontend/packages/kasl/src/site/PrivacyPolicy.tsx", "frontend/packages/kasl/styles/controls.css",
                    "frontend/packages/kasl-config/rules/no-core-internals.js", "frontend/scripts/manual/manual-pdf.js",
                    "frontend/packages/kasl/src/i18n/messages/ko.ts", "examples/demo-site/frontend/src/i18n.ts",
                    "examples/demo-site/frontend/e2e/public/privacy.spec.ts",
                    "docs/dev-setup/linux.md", "CLAUDE.md", "README.md")
                    .doesNotContainAnyElementsOf(EXCLUDED)
                    .noneMatch(path -> path.contains("/build/") || path.contains("/node_modules/"))
                    .noneMatch(path -> path.contains("/fixtures/") || path.contains("/generated/"))
                    .noneMatch(path -> path.startsWith("docs/manual/admin/"));
        }

        @Test
        @DisplayName("백엔드 모듈과 데모 백엔드를 넣고, 스키마 변경 파일(V*.sql)은 체크섬 때문에 고칠 수 없는 릴리스한 것만 뺀다")
        void targets_repository_includesBackendWithoutReleasedMigrations() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> released = releasedMigrations(Files.readAllLines(root.resolve(RELEASED_MIGRATIONS)));

            // When
            List<String> found = targets(root);

            // Then
            assertThat(found).contains(
                    "backend/kasl-core/src/main/java/dev/isaacwell/kasl/retention/RetentionTableCheck.java",
                    "backend/kasl-core/src/main/resources/messages/kasl/ops.properties")
                    .anyMatch(path -> path.startsWith("examples/demo-site/backend/"))
                    .contains("backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql")
                    .noneMatch(released::contains);
        }

        @Test
        @DisplayName("릴리스 목록에서 주석과 빈 줄을 빼고 경로만 읽는다")
        void releasedMigrations_listWithComments_returnsPaths() {
            // Given
            List<String> lines = List.of("# 형식: <sha256>  <경로>", "", "0a1b  backend/a/db/kasl/V1__core.sql");

            // When
            List<String> paths = releasedMigrations(lines);

            // Then
            assertThat(paths).containsExactly("backend/a/db/kasl/V1__core.sql");
        }
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("개발 도구와 문서에 바꾸기로 한 용어가 없다(허용 목록의 것만 남는다)")
        void violations_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            for (String path : targets(root)) {
                List<String> lines = readLines(root.resolve(path));
                if (lines == null) {
                    continue;
                }
                List<String> code = testCode(path, lines);
                for (int i = 0; i < lines.size(); i++) {
                    found.addAll(violations(path, i + 1, lines.get(i), code.get(i), used));
                }
            }

            // Then
            assertThat(found).as("바꾸기로 한 용어(파일:줄: 찾은 말 → 바꿀 말 | 줄). 바꿀 수 없으면 ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(ALLOWED).as("쓰이지 않는 허용 항목")
                    .allMatch(used::contains);
        }

        @Test
        @DisplayName("버전 뜻의 판을 잡고 게시판·배포판·판단·제2판·마우스 판은 넘긴다")
        void violations_version_findsOnlyVersion() {
            // Given
            List<String> versions = List.of("같은 판의 kasl-devtools", "판 번호를 올린다", "bash 판과 같다", "KASL 판(BOM)");
            List<String> others = List.of("게시판을 만든다", "배포판의 패키지", "판단하지 않는다", "판정 결과", "제2판", "마우스 판을 끈다",
                    "판례가 없다");

            // When
            List<String> versionHits = hits(versions);
            List<String> otherHits = hits(others);

            // Then
            assertThat(versionHits).containsExactlyElementsOf(versions);
            assertThat(otherHits).isEmpty();
        }

        @Test
        @DisplayName("형식 뜻의 꼴을 잡고 글꼴은 넘긴다")
        void violations_form_findsOnlyForm() {
            // Given
            List<String> forms = List.of("주민등록번호 꼴은", "같은 꼴로 적는다", "꼴이 틀리면", "가린 꼴(끝 4자)");
            List<String> others = List.of("글꼴을 바꾼다", "본문 글꼴", "글꼴 파일(woff2)");

            // When
            List<String> formHits = hits(forms);
            List<String> otherHits = hits(others);

            // Then
            assertThat(formHits).containsExactlyElementsOf(forms);
            assertThat(otherHits).isEmpty();
        }

        @Test
        @DisplayName("틀은 템플릿 뜻의 고정 어구만 잡고 틀리다·이틀은 넘긴다")
        void violations_frame_findsOnlyTemplatePhrases() {
            // Given
            List<String> templates = List.of("옛 배포 틀이 있습니다", "Caddy 틀의 CSP", "관리자 틀에 채운다", "자바 틀만 모은다");
            List<String> others = List.of("틀린 값과 옛 값", "값이 틀렸습니다", "이틀 뒤", "앱 틀린 설정", "설정 틀어짐");

            // When
            List<String> templateHits = hits(templates);
            List<String> otherHits = hits(others);

            // Then
            assertThat(templateHits).containsExactlyElementsOf(templates);
            assertThat(otherHits).isEmpty();
        }

        @Test
        @DisplayName("묶음·실행기는 고정 어구만 잡고 check-all 묶음, 쓰는 법정 값, 실험은 넘긴다")
        void violations_bundle_findsOnlyFixedPhrases() {
            // Given
            List<String> banned = List.of("서버 도구 묶음을 받는다", "npm 묶음(.tgz)", "Playwright 실행기가 붙는다", "테스트 실행기는", "단위 시험",
                    "값을 견준다",
                    "쓰는 법: ./kasl-repo check all", "sh 껍데기", "바깥 연결의 문으로", "문 컨테이너");
            List<String> allowed = List.of("뒤 단계는 묶음으로 나눠 동시에 돈다", "업무 묶음", "입력 확인에 쓰는 법정 값", "Caddy 소켓 활성화 실험",
                    "가짜 실행기", "JDK 버전", "덮어쓰는 법");

            // When
            List<String> bannedHits = hits(banned);
            List<String> allowedHits = hits(allowed);

            // Then
            assertThat(bannedHits).containsExactlyElementsOf(banned);
            assertThat(allowedHits).isEmpty();
        }

        @Test
        @DisplayName("시험은 견본 데이터의 지어낸 이름(시험시·시험기관·홍길동시험·시험성명영일구구)을 넘기고 테스트 뜻만 잡는다")
        void violations_test_skipsMadeUpNames() {
            // Given
            List<String> tests = List.of("단위 시험", "시험용 키", "시험 문자열", "백엔드의 시험이 본다");
            List<String> names = List.of("시험시 시험구", "시험경찰서", "시험기관", "홍길동시험", "시험성명영일구구", "시험권리자", "시험심의위원회");

            // When
            List<String> testHits = hits(tests);
            List<String> nameHits = hits(names);

            // Then
            assertThat(testHits).containsExactlyElementsOf(tests);
            assertThat(nameHits).isEmpty();
        }

        @Test
        @DisplayName("판은 판차(2026.11판, {revision}판)와 화면의 바탕 판(흰 판·둥근 판·옅은 판)을 넘긴다")
        void violations_version_skipsEditionsAndSurfaces() {
            // Given
            List<String> others = List.of("안내서(2026.11판)", "목록의 '{revision}판'", "(1판)", "제n판", "흰 판 위", "둥근 판의 한 변",
                    "옅은 판이 보인다",
                    "판촉물 제작");

            // When
            List<String> otherHits = hits(others);

            // Then
            assertThat(otherHits).isEmpty();
        }

        @Test
        @DisplayName("화면 사전은 주석 줄만 보고, 서버 명령 출력의 사전(ops.properties)은 값까지 본다")
        void violations_dictionary_checksOnlyComments() {
            // Given
            String tsDictionary = "frontend/packages/kasl/src/i18n/messages/ko.site.ts";
            String properties = "backend/kasl-core/src/main/resources/messages/kasl/policy.properties";
            String ops = "backend/kasl-core/src/main/resources/messages/kasl/ops.properties";

            // When
            List<String> values = new ArrayList<>();
            values.addAll(violations(tsDictionary, 1, "  'kasl.privacy.archived': '현재는 적용하지 않는 이전 판입니다.',",
                    new LinkedHashSet<>()));
            values.addAll(violations(properties, 1, "kasl.policy.x=이전 판입니다.", new LinkedHashSet<>()));
            List<String> comments = new ArrayList<>();
            comments.addAll(violations(tsDictionary, 1, "  // 시험용 문구", new LinkedHashSet<>()));
            comments.addAll(violations(properties, 1, "# 시험용 문구", new LinkedHashSet<>()));
            List<String> opsValues = violations(ops, 1, "kasl.ops.usage=쓰는 법: kasl-cmd", new LinkedHashSet<>());

            // Then
            assertThat(values).isEmpty();
            assertThat(comments).hasSize(2);
            assertThat(opsValues).hasSize(1);
        }

        @Test
        @DisplayName("손잡이는 프론트의 슬라이더·끌기 부품이라 frontend와 데모 프론트에서는 넘기고 다른 곳에서는 잡는다")
        void violations_handle_skipsFrontendParts() {
            // Given
            String line = "// 슬라이더의 손잡이";

            // When
            List<String> frontend = violations("frontend/packages/kasl/src/ui/Slider.tsx", 1, line,
                    new LinkedHashSet<>());
            List<String> demo = violations("examples/demo-site/frontend/src/a.ts", 1, line, new LinkedHashSet<>());
            List<String> tools = violations("tools/a/A.java", 1, line, new LinkedHashSet<>());

            // Then
            assertThat(frontend).isEmpty();
            assertThat(demo).isEmpty();
            assertThat(tools).hasSize(1);
        }

        @Test
        @DisplayName("시험은 테스트 코드의 문자열 값과 텍스트 블록, 테스트 리소스에서는 넘기고 테스트 이름과 주석, 본 코드의 문자열에서는 잡는다")
        void violations_testData_skipsValuesOnly() {
            // Given
            String test = "backend/kasl-core/src/test/java/dev/isaacwell/kasl/AppTest.java";
            List<String> lines = List.of("settings.set(KEY, \"시험\"); // 시험용 값", "String body = \"\"\"", "    사유: 시험",
                    "    \"\"\";", "@DisplayName(\"시험 자료에서 찾는다\")");
            String main = "backend/kasl-core/src/main/java/dev/isaacwell/kasl/App.java";

            // When
            List<String> code = testCode(test, lines);
            List<String> found = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                found.addAll(violations(test, i + 1, lines.get(i), code.get(i), new LinkedHashSet<>()));
            }
            List<String> resource = violations("backend/a/src/test/resources/application.yaml", 1, "name: 시험 사이트",
                    testCode("backend/a/src/test/resources/application.yaml", List.of("name: 시험 사이트")).get(0),
                    new LinkedHashSet<>());
            List<String> mainFound = violations(main, 1, "throw new IllegalStateException(\"시험 실패\");",
                    new LinkedHashSet<>());

            // Then
            assertThat(found).hasSize(2)
                    .anyMatch(hit -> hit.contains(":1:"))
                    .anyMatch(hit -> hit.contains(":5:"));
            assertThat(resource).isEmpty();
            assertThat(mainFound).hasSize(1);
        }

        @Test
        @DisplayName("허용 목록의 글자 안에서 찾은 것은 넘기고 쓰인 항목으로 센다")
        void violations_allowed_skipsAndMarksUsed() {
            // Given
            Allowed entry = ALLOWED.get(0);
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            List<String> found = violations(entry.path(), 1, "name=" + entry.text() + ", 다른 시험", used);

            // Then
            assertThat(found).hasSize(1);
            assertThat(used).containsExactly(entry);
        }

        @Test
        @DisplayName("실패 메시지는 파일, 줄, 찾은 말, 바꿀 말을 알린다")
        void violations_found_reportsFileLineAndReplacement() {
            // Given
            String line = "# 뼈대 원본";

            // When
            List<String> found = violations("scripts/x", 3, line, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("scripts/x:3: \"뼈대\" → 템플릿(코드 골격 뜻이면 기본 구조)  | # 뼈대 원본");
        }

        private List<String> hits(List<String> texts) {
            return texts.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();
        }
    }
}
