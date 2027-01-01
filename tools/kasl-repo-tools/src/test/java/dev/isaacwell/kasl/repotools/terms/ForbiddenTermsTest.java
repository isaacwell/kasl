package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 화면 문구 용어 기준에서 쓰지 않기로 한 말이 한국어 화면 문구와 사용 설명서에 들어오지 않는지 본다.
 *
 * <ul>
 * <li>프론트 사전({@code frontend/packages/kasl/src/**}{@code /messages/}의 {@code ko*.ts}·{@code *-ko.ts})</li>
 * <li>백엔드 모듈의 한국어 기본 사전({@code backend/*}{@code /src/main/resources/messages/**}{@code .properties}. {@code _en} 같은 언어별
 * 파일은 뺀다)</li>
 * <li>데모 사이트와 새 사이트 템플릿의 한국어 문구</li>
 * <li>사용 설명서({@code docs/manual/**}{@code .md})와 개발 환경 안내({@code docs/dev-setup/**}{@code .md})</li>
 * <li>화면에 그대로 보일 값을 정하는 자바 상수({@link #SCREEN_CONSTANT_FILES}, 예: 첫 관리자와 함께 만드는 기본 역할의 이름). {@code static final String}
 * 줄의 문자열만 본다.</li>
 * </ul>
 *
 * <p>
 * 사전 파일의 주석 줄은 보지 않는다. 금지 목록에는 오탐이 없는 말만 둔다. 다른 뜻으로도 쓰는 말(예: 방향 뜻의 "쪽")은 정규식으로 확실히 가를 수 있는 형태만 잡는다.
 *
 * <p>
 * 허용 목록({@link #ALLOWED})은 파일과 그 줄의 글자 그대로를 적고 이유를 함께 둔다. 쓰이지 않는 허용 항목도 실패로 본다. 보지 않는 키의 범위는 {@link #KEY_SCOPES}에, 개발
 * 환경 안내에서만 허용하는 기술 용어는 {@link #DEV_DOC_TERMS}에 둔다.
 */
class ForbiddenTermsTest {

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
    record Term(String name, Pattern pattern, String instead) {

        static Term word(String word, String instead) {
            return new Term(word, Pattern.compile(Pattern.quote(word)), instead);
        }
    }

    /** 개발 환경 안내의 폴더(저장소 루트에 대한 경로). */
    static final String DEV_DOCS = "docs/dev-setup/";

    static final List<Term> TERMS = List.of(Term.word("누리집", "홈페이지"),
            Term.word("앞단", "CDN·웹 방화벽(운영자 설명서의 Caddy는 리버스 프록시)"), Term.word("저절로", "자동으로"),
            Term.word("까닭", "사유(입력 항목)·이유(설명)"), Term.word("공급자", "AI 서비스 업체(처리방침은 AI 서비스 제공 업체)"),
            Term.word("콘솔", "관리 화면"), Term.word("낱말", "검색어·단어"), Term.word("글쓴이", "작성자"), Term.word("화소", "픽셀"),
            Term.word("붙임표", "하이픈"), Term.word("리다이렉트", "옛 주소 연결"),
            Term.word("그사이", "다른 곳에서 먼저 …했습니다(누가 바꿨는지 말함)"),
            // "이메일", "전자메일", "메일함"은 그대로 둔다
            new Term("메일", Pattern.compile("(?<!이)(?<!전자)메일(?!함)"), "이메일"),
            // 페이지 뜻만: 숫자·자리표시 뒤의 "쪽", 다음·이전·첫·마지막·현재 쪽, 쪽 번호·이동·넘김. "왼쪽", "어느 쪽", "한쪽"은 잡지 않는다
            new Term("쪽", Pattern.compile("[0-9}]\\s?쪽|(?<![가-힣])(?:다음|이전|첫|마지막|현재) 쪽|(?<![가-힣])쪽 ?(?:번호|이동|넘김)"),
                    "페이지"),
            // "세션 쿠키"는 쿠키 종류의 일반 명칭이라 처리방침에 쓴다
            new Term("세션", Pattern.compile("세션(?! 쿠키)"), "로그인 상태, 로그인한 기기, 로그아웃"),
            // 어절의 첫머리에서 "고르다"의 활용형만 잡는다. "신고를"의 "고를", 형용사 "고르게(고르다: 가지런하다)"는 잡지 않는다
            new Term("고르다", Pattern.compile(
                    "(?<![가-힣])(?:골라|골랐|고르세요|고르십시오|고르셨|고르고|고르지|고르면|고르기|고르는|고를|고른|고름)"),
                    "선택하다(선택해 주세요, 선택한, 선택할 수 있습니다)"),
            Term.word("더하기", "추가"),
            // 휴지통·권한·감사 로그가 모두 "영구 삭제"다. 한 화면에 둘이 섞이지 않게 한다
            new Term("완전 삭제", Pattern.compile("완전(?:히)? 삭제"), "영구 삭제"),
            // 화면과 이메일 모두 "되었습니다" 하나로 쓴다
            Term.word("됐습니다", "되었습니다"),
            // 법 용어 "유통 위치"는 쉬운 말 뒤의 괄호 안에서만 쓴다
            new Term("유통 위치", Pattern.compile("(?<!\\()유통 위치"), "글 주소(유통 위치)"),
            // 관리자 화면은 "서버 작업"이다. 운영자 설명서와 서버 명령의 출력은 TERM_SKIPPED_PATHS
            Term.word("서버 명령", "서버 작업"),
            // 관리자가 만나는 사람은 사이트를 만든 쪽 하나다. "개발 담당자"는 운영 주체의 직원으로도 읽힌다
            Term.word("개발 담당자", "사이트 개발자"),
            // 관리자는 설정 파일을 보지 않는다. 처리방침·관리계획 본문의 "소스 코드와 설정 파일"은 그대로 둔다
            Term.word("구성 파일", "시스템 설정"), Term.word("내려받", "다운로드"),
            // 서버의 파일·명령을 설명하는 운영자 설명서는 파일 형식의 이름이라 TERM_SKIPPED_PATHS
            Term.word("봉인", "감사 로그 위·변조 검증, 일일 기록"), Term.word("탐지 이름", "악성코드 이름"),
            Term.word("서명 업데이트", "백신 엔진 업데이트"),
            Term.word("바깥", "외부"), Term.word("주소 이름", "글 주소"), Term.word("로그인 이름", "아이디"),
            Term.word("단어 쌍", "용어"), Term.word("원문의 말", "원문 용어"), Term.word("가로줄", "구분선"),
            Term.word("글머리 목록", "글머리 기호"), Term.word("임시 상태", "임시 저장"),
            Term.word("대상 구역", "대상 정보주체"), Term.word("맞는 선택지", "검색 결과"),
            Term.word("처리방침 연락처", "개인정보 처리방침에 적는 정보"),
            new Term("거두다", Pattern.compile("거둬들|거두(?:어|기|고|면|었|지|세)"), "취하(요구)·철회(요청, 동의)·취소(예약, 링크)"),
            new Term("화면을 떠나다", Pattern.compile("떠나(?:면|기|시|려|지)"), "나가다"));

    /** 봉인·백신·서버 연결의 원래 이름을 쓰는 운영자·개발자 문서. */
    private static final List<String> SERVER_DOCS = List.of("docs/manual/", DEV_DOCS);

    /**
     * 말마다 보지 않는 경로(저장소 루트에 대한 경로의 앞부분)와 그 이유. "서버 명령"은 운영자가 서버에서 실행하는 명령({@code kasl-cmd})을 가리키는 운영자 설명서·개발 환경 안내와 그
     * 명령의 출력 사전에서는 정확한 말이다. {@link #SERVER_DOCS}는 서버의 파일 형식({@code audit-<봉인 순번>…})과 방화벽을 설명하거나, 이 기준 자체를 예로 든다.
     */
    static final Map<String, List<String>> TERM_SKIPPED_PATHS = Map.of("서버 명령",
            List.of("docs/manual/operator/", DEV_DOCS,
                    "backend/kasl-core/src/main/resources/messages/kasl/ops.properties"),
            "봉인", SERVER_DOCS, "바깥", SERVER_DOCS, "내려받", SERVER_DOCS, "구성 파일", SERVER_DOCS, "거두다", SERVER_DOCS,
            "화면을 떠나다", SERVER_DOCS);

    /**
     * 버튼·제목 형식의 값(짧고 마침표가 없다)의 끝에 오면 안 되는 동사(수정·삭제·변경·추가·제거·기록·차단·해제를 쓴다). 문장 속 "새로 고친 뒤"는 마침표가 있어 넘어간다.
     */
    static final Pattern BUTTON_VERB = Pattern.compile("(?:고치기|지우기|빼기|바꾸기|적기|막기|풀기)$");

    /** 버튼·제목 형식으로 보는 값의 최대 길이. */
    static final int BUTTON_MAX_LENGTH = 25;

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
            new Allowed("backend/kasl-core/src/main/resources/messages/kasl/policy.properties",
                    "\"로그인 유지\"를 고르면", "아동용 안내는 만 14세 미만 아동이 읽는 글이라 쉬운 말 \"고르다\"를 쓴다"),
            new Allowed("backend/kasl-core/src/main/resources/messages/kasl/policy.properties", "고른 이유",
                    "아동용 안내는 만 14세 미만 아동이 읽는 글이라 쉬운 말 \"고르다\"를 쓴다"),
            new Allowed("frontend/packages/kasl/src/admin/messages/ko.intrusion-incidents.ts", "메일폭탄",
                    "침해사고의 정의(정보통신망법 제2조 제1항 제7호)에 있는 말이다"));

    /**
     * 화면에 그대로 보일 값을 정하는 자바 파일. 사전에 없고 DB에 데이터로 들어가 화면에 보이는 값(역할 이름 등)이라 따로 적는다.
     */
    static final List<String> SCREEN_CONSTANT_FILES = List
            .of("backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminBootstrap.java");

    /** 자바 상수 줄의 문자열 글자. */
    private static final Pattern STRING_LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");

    /**
     * 키 단위로 보지 않는 범위: 사람이 아니라 AI가 읽는 글처럼 이 기준을 따르지 않는 키.
     *
     * @param keyPrefix
     *            키의 앞부분
     * @param reason
     *            이유
     */
    record KeyScope(String keyPrefix, String reason) {
    }

    static final List<KeyScope> KEY_SCOPES = List.of(new KeyScope("kasl.ai.chat.tool.",
            "AI 도우미에게 주는 도구 설명이다. 사람이 아니라 AI가 읽으므로 화면 문구 기준이 아니라 AI가 잘 알아듣는 말을 쓴다"));

    /**
     * 개발 환경 안내에서는 쓰는 말과 그 이유. 독자가 KASL을 고치는 개발자라 정확한 기술 용어가 더 알아듣기 쉽다(용어집의 개발 문서 예외). 나머지 쓰지 않는 말(메일, 까닭, 낱말 등)은 개발
     * 문서에서도 막는다.
     */
    static final Map<String, String> DEV_DOC_TERMS = Map.of("세션", "프로세스 세션(setsid), 로그인 세션 같은 개발 용어다",
            "공급자", "AI 공급자 모듈(kasl-ai-anthropic 등)과 SDKMAN!의 버전-공급자(vendor) 식별자처럼 코드와 도구의 이름이다",
            "콘솔", "Windows 콘솔 코드 페이지처럼 OS의 용어다");

    /** 사전 파일의 키(properties의 {@code 키=}, ts의 {@code 'kasl.…':}). */
    private static final Pattern PROPERTIES_KEY = Pattern.compile("^\\s*([\\w.\\-]+)\\s*=");
    private static final Pattern TS_KEY = Pattern.compile("^\\s*'([\\w.\\-]+)'\\s*:");
    /** 언어별 백엔드 사전({@code _en.properties} 등). */
    private static final Pattern LOCALE_PROPERTIES = Pattern.compile("_[a-z]{2}(_[A-Z]{2})?\\.properties$");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    private static List<Path> walk(Path dir, String suffix) throws IOException {
        return RepoTree.files(dir)
                .stream()
                .filter(file -> file.getFileName()
                        .toString()
                        .endsWith(suffix))
                .toList();
    }

    /** 검사할 파일(저장소 루트에 대한 경로). */
    static List<String> targets(Path root) throws IOException {
        Set<String> found = new LinkedHashSet<>();
        for (Path file : walk(root.resolve("frontend/packages/kasl/src"), ".ts")) {
            String name = file.getFileName()
                    .toString();
            // 신고 모듈의 법적 요청 사전(legal-ko.ts)처럼 이름이 ko로 끝나는 사전도 본다
            if (file.getParent()
                    .getFileName()
                    .toString()
                    .equals("messages") && (name.startsWith("ko") || name.endsWith("-ko.ts"))) {
                found.add(relative(root, file));
            }
        }
        List<Path> propertiesRoots = new ArrayList<>();
        try (Stream<Path> modules = Files.list(root.resolve("backend"))) {
            modules.sorted()
                    .forEach(module -> propertiesRoots.add(module.resolve("src/main/resources/messages")));
        }
        propertiesRoots.add(root.resolve("examples/demo-site/backend/src/main/resources/messages"));
        propertiesRoots
                .add(root.resolve("tools/kasl-new-site/src/main/site-template/backend/src/main/resources/messages"));
        for (Path dir : propertiesRoots) {
            for (Path file : walk(dir, ".properties")) {
                if (!LOCALE_PROPERTIES.matcher(file.getFileName()
                        .toString())
                        .find()) {
                    found.add(relative(root, file));
                }
            }
        }
        for (Path file : walk(root.resolve("examples/demo-site/frontend/src"), ".ts")) {
            String name = file.getFileName()
                    .toString();
            if (name.equals("messages.ts") || name.equals("i18n.ts")) {
                found.add(relative(root, file));
            }
        }
        found.add("tools/kasl-new-site/src/main/site-template/frontend/src/i18n.ts.tmpl");
        for (Path file : walk(root.resolve("docs/manual"), ".md")) {
            found.add(relative(root, file));
        }
        for (Path file : walk(root.resolve(DEV_DOCS), ".md")) {
            found.add(relative(root, file));
        }
        found.addAll(SCREEN_CONSTANT_FILES);
        return List.copyOf(found);
    }

    private static String relative(Path root, Path file) {
        return root.relativize(file)
                .toString()
                .replace('\\', '/');
    }

    /**
     * 줄에서 볼 글자. 자바 파일은 {@code static final String} 줄의 문자열 글자만 보고 나머지 줄은 null이다(주석과 개발자용 예외 문구는 이 기준이 아니다).
     */
    static @Nullable String screenText(String path, String line) {
        if (!path.endsWith(".java")) {
            return line;
        }
        String trimmed = line.strip();
        if (trimmed.startsWith("*") || trimmed.startsWith("/") || !line.contains("static final String")) {
            return null;
        }
        Matcher matcher = STRING_LITERAL.matcher(line);
        List<String> literals = new ArrayList<>();
        while (matcher.find()) {
            literals.add(matcher.group(1));
        }
        return literals.isEmpty() ? null : String.join(" ", literals);
    }

    /** 사전의 주석 줄인가(설명서는 모든 줄을 본다). */
    static boolean isComment(String path, String line) {
        String trimmed = line.strip();
        if (path.endsWith(".properties")) {
            return trimmed.startsWith("#") || trimmed.startsWith("!");
        }
        if (path.endsWith(".ts") || path.endsWith(".tmpl")) {
            return trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*");
        }
        return false;
    }

    /** 이 줄이 속한 사전 키. 값이 다음 줄로 넘어간 ts 항목은 앞 줄의 키를 잇는다. */
    static @Nullable String keyOf(String path, String line, @Nullable String previous) {
        Pattern pattern = path.endsWith(".properties")
                ? PROPERTIES_KEY
                : path.endsWith(".md") ? null : TS_KEY;
        if (pattern == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(line);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return path.endsWith(".properties") ? null : previous;
    }

    /** 한 줄에서 찾은 것. 허용된 것은 {@code used}에 더하고 나머지를 실패로 돌려준다. */
    static List<String> violations(String path, int lineNumber, String line, Set<Allowed> used) {
        List<String> found = new ArrayList<>();
        for (Term term : TERMS) {
            if (path.startsWith(DEV_DOCS) && DEV_DOC_TERMS.containsKey(term.name())) {
                continue;
            }
            if (TERM_SKIPPED_PATHS.getOrDefault(term.name(), List.of())
                    .stream()
                    .anyMatch(path::startsWith)) {
                continue;
            }
            Matcher matcher = term.pattern()
                    .matcher(line);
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

    /** 버튼·제목 형식의 값에 쓴 용어집 밖 동사. 값이 없거나 문장(마침표)이거나 길면 넘긴다. */
    static List<String> buttonViolations(String where, String value) {
        String trimmed = value.strip();
        if (trimmed.isEmpty() || trimmed.length() > BUTTON_MAX_LENGTH || trimmed.contains(".")) {
            return List.of();
        }
        Matcher matcher = BUTTON_VERB.matcher(trimmed);
        if (!matcher.find()) {
            return List.of();
        }
        return List.of(where + ": 버튼·제목에 \"" + matcher.group() + "\"를 쓰지 않는다(수정·삭제·제거·변경·기록·차단·해제) | " + trimmed);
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

    private static boolean outOfScope(@Nullable String key) {
        return key != null && KEY_SCOPES.stream()
                .anyMatch(scope -> key.startsWith(scope.keyPrefix()));
    }

    @Nested
    @DisplayName("targets 테스트")
    class TargetsTest {

        @Test
        @DisplayName("프론트·백엔드의 한국어 사전, 데모·템플릿의 문구, 사용 설명서, 개발 환경 안내를 모두 찾고 영어 사전은 넣지 않는다")
        void targets_repository_findsKoreanMessagesAndManual() throws IOException {
            // Given
            Path root = repoRoot();

            // When
            List<String> found = targets(root);

            // Then
            assertThat(found).contains("frontend/packages/kasl/src/i18n/messages/ko.ts",
                    "backend/kasl-core/src/main/resources/messages/kasl/policy.properties",
                    "backend/kasl-member/src/main/resources/messages/kasl-member.properties",
                    "examples/demo-site/frontend/src/i18n.ts",
                    "tools/kasl-new-site/src/main/site-template/backend/src/main/resources/messages/site.properties",
                    "docs/manual/operator/01-overview.md", "docs/dev-setup/linux.md",
                    "backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminBootstrap.java")
                    .noneMatch(path -> path.endsWith("_en.properties"));
        }
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("한국어 화면 문구와 설명서에 쓰지 않기로 한 말이 없다(허용 목록의 것만 남는다)")
        void violations_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            for (String path : targets(root)) {
                List<String> lines = Files.readAllLines(root.resolve(path), StandardCharsets.UTF_8);
                String key = null;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String text = screenText(path, line);
                    if (text == null || isComment(path, line)) {
                        continue;
                    }
                    key = keyOf(path, line, key);
                    if (outOfScope(key)) {
                        continue;
                    }
                    found.addAll(violations(path, i + 1, text, used));
                }
            }

            // Then
            assertThat(found).as("쓰지 않기로 한 말(파일:줄: 찾은 말 → 바꿀 말 | 줄). 바꿀 수 없으면 ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(ALLOWED).as("쓰이지 않는 허용 항목")
                    .allMatch(used::contains);
        }

        @Test
        @DisplayName("사전의 버튼·제목 꼴 값(짧고 마침표 없음)이 고치기·지우기·빼기·바꾸기·적기·막기·풀기로 끝나지 않는다")
        void buttonViolations_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();

            // When
            for (String path : targets(root)) {
                if (!path.endsWith(".ts") && !path.endsWith(".tmpl") && !path.endsWith(".properties")) {
                    continue;
                }
                List<String> lines = Files.readAllLines(root.resolve(path), StandardCharsets.UTF_8);
                String key = null;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (isComment(path, line)) {
                        continue;
                    }
                    key = keyOf(path, line, key);
                    if (outOfScope(key)) {
                        continue;
                    }
                    found.addAll(buttonViolations(path + ":" + (i + 1), MessageToneTest.valueOf(path, line)));
                }
            }

            // Then
            assertThat(found).as("버튼·제목의 용어집 밖 동사(파일:줄: 규칙 | 값)")
                    .isEmpty();
        }

        @Test
        @DisplayName("짧은 버튼 꼴 값의 끝 동사만 잡고, 문장과 다른 동사는 넘긴다")
        void buttonViolations_values_findsOnlyButtonForms() {
            // Given
            List<String> buttons = List.of("고치기", "{name} 빼기", "답 지우기", "전체 바꾸기", "받은 거부 적기", "새 댓글만 막기", "풀기");
            List<String> others = List.of("수정", "{name} 제거", "전체 변경", "이 칸을 고치기 전에 확인합니다.", "새 댓글만 차단", "보류 해제");

            // When
            List<String> buttonHits = buttons.stream()
                    .filter(text -> !buttonViolations("a.ts:1", text).isEmpty())
                    .toList();
            List<String> otherHits = others.stream()
                    .filter(text -> !buttonViolations("a.ts:1", text).isEmpty())
                    .toList();

            // Then
            assertThat(buttonHits).containsExactlyElementsOf(buttons);
            assertThat(otherHits).isEmpty();
        }

        @Test
        @DisplayName("\"완전 삭제\"·\"완전히 삭제\"와 \"됐습니다\"는 잡고 \"영구 삭제\"·\"되었습니다\"는 넘긴다")
        void violations_purgeAndDone_findsOldForms() {
            // Given
            List<String> banned = List.of("완전 삭제 예정일", "자동으로 완전히 삭제됩니다", "등록됐습니다.");
            List<String> allowed = List.of("영구 삭제 예정일", "자동으로 영구 삭제됩니다", "등록되었습니다.");

            // When
            List<String> bannedHits = banned.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();
            List<String> allowedHits = allowed.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();

            // Then
            assertThat(bannedHits).containsExactlyElementsOf(banned);
            assertThat(allowedHits).isEmpty();
        }

        @Test
        @DisplayName("직역한 말과 한 글자 말(봉인, 구성 파일, 거둬들이다)은 잡고, 같은 글자가 든 다른 말은 넘긴다")
        void violations_literalWords_findsOnlyBannedForms() {
            // Given
            List<String> banned = List.of("봉인 확인하기", "구성 파일에서 줄일 수 있습니다.", "개발 담당자에게 요청해 주세요.",
                    "요구를 거둬들였습니다.", "이 화면을 떠나면 사라집니다.", "바깥 링크",
                    "감사 로그를 내려받습니다.");
            List<String> allowed = List.of("감사 로그 위·변조 검증", "시스템 설정에서 줄일 수 있습니다.", "사이트 개발자에게 요청해 주세요.",
                    "요구를 취하했습니다.", "이 화면에서 나가면 사라집니다.", "외부 링크",
                    "감사 로그를 다운로드합니다.");

            // When
            List<String> bannedHits = banned.stream()
                    .filter(text -> !violations("a.properties", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();
            List<String> allowedHits = allowed.stream()
                    .filter(text -> !violations("a.properties", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();

            // Then
            assertThat(bannedHits).containsExactlyElementsOf(banned);
            assertThat(allowedHits).isEmpty();
        }

        @Test
        @DisplayName("서버의 파일 형식과 방화벽을 설명하는 운영자 설명서에서는 봉인·바깥을 넘긴다")
        void violations_serverDocs_allowsServerTerms() {
            // Given
            String line = "봉인 순번이 이어지는지, 바깥 포트가 닫혔는지 봅니다.";

            // When
            List<String> found = violations("docs/manual/operator/07-audit-export.md", 1, line, new LinkedHashSet<>());

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("어절 첫머리의 \"고르다\" 활용형과 \"더하기\"는 잡고, 다른 낱말 안의 같은 글자와 형용사 \"고르게\"는 넘긴다")
        void violations_chooseAndAdd_findsOnlyVerbForms() {
            // Given
            List<String> verbs = List.of("하나를 골라 주세요.", "근거를 고르세요", "고른 사람 2명", "고를 수 있습니다", "아직 고르지 않음",
                    "\"팩스 없음\"을 골랐다면", "서류 더하기");
            List<String> others = List.of("신고를 받습니다", "신고를 하면", "고르게 나눕니다", "선택해 주세요", "추가");

            // When
            List<String> verbHits = verbs.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();
            List<String> otherHits = others.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();

            // Then
            assertThat(verbHits).containsExactlyElementsOf(verbs);
            assertThat(otherHits).isEmpty();
        }

        @Test
        @DisplayName("페이지 뜻의 쪽만 잡고 방향 뜻의 쪽은 넘긴다")
        void violations_pageSide_findsOnlyPage() {
            // Given
            List<String> pages = List.of("현재 쪽, 3쪽", "{page}쪽입니다", "다음 쪽", "쪽 번호를 누릅니다", "쪽 이동");
            List<String> sides = List.of("왼쪽 위", "오른쪽 끝", "어느 쪽이든", "화면 아래쪽 번호", "한쪽에 둡니다", "안전한 쪽으로");

            // When
            List<String> pageHits = pages.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();
            List<String> sideHits = sides.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();

            // Then
            assertThat(pageHits).containsExactlyElementsOf(pages);
            assertThat(sideHits).isEmpty();
        }

        @Test
        @DisplayName("이메일·전자메일·메일함과 세션 쿠키는 넘기고 메일·세션은 잡는다")
        void violations_mailAndSession_allowsExceptions() {
            // Given
            List<String> allowed = List.of("이메일을 보냅니다", "전자메일 주소", "메일함을 확인해 주세요", "세션 쿠키: 로그인 상태 유지");
            List<String> banned = List.of("메일이 갑니다", "다른 세션 모두 로그아웃");

            // When
            List<String> allowedHits = allowed.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();
            List<String> bannedHits = banned.stream()
                    .filter(text -> !violations("a.md", 1, text, new LinkedHashSet<>()).isEmpty())
                    .toList();

            // Then
            assertThat(allowedHits).isEmpty();
            assertThat(bannedHits).containsExactlyElementsOf(banned);
        }

        @Test
        @DisplayName("개발 환경 안내에서는 기술 용어(세션, 공급자, 콘솔)를 넘기고 다른 쓰지 않는 말(메일, 까닭)은 잡는다")
        void violations_devDocs_allowsTechnicalTermsOnly() {
            // Given
            String technical = "AI 공급자 모듈, Windows 콘솔 코드 페이지, 자기 세션에서 돈다";
            String plain = "메일 수신의 까닭";

            // When
            List<String> devTechnical = violations("docs/dev-setup/linux.md", 1, technical, new LinkedHashSet<>());
            List<String> manualTechnical = violations("docs/manual/x.md", 1, technical, new LinkedHashSet<>());
            List<String> devPlain = violations("docs/dev-setup/linux.md", 1, plain, new LinkedHashSet<>());

            // Then
            assertThat(devTechnical).isEmpty();
            assertThat(manualTechnical).hasSize(3);
            assertThat(devPlain).hasSize(2);
        }

        @Test
        @DisplayName("실패 메시지는 파일, 줄, 찾은 말, 바꿀 말을 알린다")
        void violations_found_reportsFileLineAndReplacement() {
            // Given
            String line = "홈 누리집에서 봅니다";

            // When
            List<String> found = violations("docs/manual/x.md", 7, line, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("docs/manual/x.md:7: \"누리집\" → 홈페이지  | 홈 누리집에서 봅니다");
        }
    }

    @Nested
    @DisplayName("screenText 테스트")
    class ScreenTextTest {

        @Test
        @DisplayName("자바 파일은 static final String 상수의 문자열만 보고 주석과 다른 줄은 넘긴다")
        void screenText_java_readsOnlyStringConstants() {
            // Given
            String path = "backend/x/Bootstrap.java";

            // When
            String constant = screenText(path, "    public static final String ROLE = \"글쓴이\";");
            String comment = screenText(path, "    /** 기본 역할 \"글쓴이\" */");
            String message = screenText(path, "        throw new IllegalStateException(\"붙임표로 3~32자\");");
            String markdown = screenText("docs/manual/a.md", "글쓴이");

            // Then
            assertThat(constant).isEqualTo("글쓴이");
            assertThat(violations(path, 1, constant, new LinkedHashSet<>())).hasSize(1);
            assertThat(comment).isNull();
            assertThat(message).isNull();
            assertThat(markdown).isEqualTo("글쓴이");
        }
    }

    @Nested
    @DisplayName("keyOf 테스트")
    class KeyOfTest {

        @Test
        @DisplayName("값이 다음 줄로 넘어간 ts 항목은 앞 줄의 키를 잇고, properties는 줄마다 키를 읽는다")
        void keyOf_continuedTsValue_keepsPreviousKey() {
            // Given
            String path = "frontend/packages/kasl/src/ai/admin/messages/ko.ts";

            // When
            String first = keyOf(path, "  'kasl.ai.chat.tool.x':", null);
            String next = keyOf(path, "    '세션을 봅니다',", first);
            String properties = keyOf("b/messages/a.properties", "kasl.a.b=값", null);

            // Then
            assertThat(next).isEqualTo("kasl.ai.chat.tool.x");
            assertThat(properties).isEqualTo("kasl.a.b");
            assertThat(outOfScope(next)).isTrue();
        }
    }
}
