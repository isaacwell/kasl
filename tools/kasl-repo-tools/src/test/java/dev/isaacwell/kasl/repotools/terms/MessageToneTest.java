package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 한국어 화면 문구의 말투와 필수·선택 표시가 다시 섞이지 않는지 본다.
 *
 * <ul>
 * <li><b>필수·선택 표시</b>: 문구에 "(필수)"·"(선택)"을 직접 적지 않는다. 입력 칸 부품이 레이블 끝에 같은 자리·같은 띄어쓰기로 그린다({@code required},
 * {@code optional}). 따옴표 안에서 그 표시를 가리키는 말("\"(필수)\"가 붙은 항목")과 {@link #MARK_KEYS}는 넘긴다.</li>
 * <li><b>"…하십시오"</b>는 쓰지 않는다. 오류는 "…해 주세요.", 운영 담당자용 이메일·서버 명령은 "…하세요."다. 개발용·운영용 명령의 출력도 "…하세요"다
 * ({@link CommandOutputTest}).</li>
 * <li><b>오류 문구</b>(키에 {@code .error}가 있거나 키가 {@code required}·{@code invalid}로 끝난다)는 "…하세요"로 쓰지 않고 "…해 주세요"로 쓴다.</li>
 * <li><b>관리자 화면의 요청</b>(사전 파일이 {@code /admin/messages/} 아래)은 "…하세요."가 아니라 "…해 주세요."다. 입력 금지 "…하지 마세요."와 운영
 * 담당자용({@link #OPS_KEYS})은 넘긴다.</li>
 * <li><b>선택 칸의 빈 첫 항목</b>(키가 {@code .choose}로 끝나고 마침표로 끝나지 않는 값)은 문장이 아니라 명사형("선택", "선택 안 함", "전체")이다.</li>
 * </ul>
 *
 * <p>
 * 대상은 {@link ForbiddenTermsTest#targets(Path)}의 사전 파일이다({@code legal-ko.ts}처럼 이름이 {@code -ko}로 끝나는 프론트 사전도 든다). 설명서는 보지
 * 않는다. "…하십시오"는 개발용·운영용 명령의 출력({@link #commandTargets(Path)})에서도 막는다.
 */
class MessageToneTest {

    /**
     * 키 단위로 보지 않는 범위.
     *
     * @param keyPrefix
     *            키의 앞부분
     * @param reason
     *            이유
     */
    record KeyScope(String keyPrefix, String reason) {
    }

    /** 필수·선택 표시 검사에서 넘기는 키. */
    static final List<KeyScope> MARK_KEYS = List.of(
            new KeyScope("kasl.policy.template.", "처리방침·관리계획 같은 문서 본문의 \"성명(필수)\"은 바로 앞 낱말을 설명하는 괄호다(입력 칸의 레이블이 아니다)"),
            new KeyScope("kasl.formReply.required", "폼 접수 답변 보기에서 레이블 옆에 붙이는 표시 글자 자체다"),
            new KeyScope("kasl.ops.required-mark", "서버 명령이 입력 항목 옆에 붙이는 표시 글자 자체다"),
            new KeyScope("kasl.settings.state.emptyRequired", "칸의 레이블이 아니라 빈 필수 설정 값의 상태 배지다"),
            new KeyScope("kasl.settings.state.empty", "칸의 레이블이 아니라 빈 선택 설정 값의 상태 글 줄이다"),
            new KeyScope("kasl.policyContacts.status.recommended",
                    "칸의 레이블이 아니라 저장 버튼 곁의 상태 줄이다. 남은 값을 적지 않아도 된다는 뜻을 문장 끝에 붙인다"),
            new KeyScope("kasl.legal-request.export.column.", "내려받는 파일의 열 이름이다(화면의 입력 칸이 아니다)"));

    /** 말투 검사(모든 규칙)에서 넘기는 키. */
    static final List<KeyScope> TONE_KEYS = List.of(
            new KeyScope("kasl.policy.template.", "처리방침·아동용 안내 같은 문서 본문이다. 문서의 말투를 따른다"),
            new KeyScope("kasl.ai.chat.tool.", "AI 도우미에게 주는 도구 설명이다. 사람이 아니라 AI가 읽는다"));

    /** 오류 문구의 "…해 주세요" 규칙만 넘기는 키. "…하십시오"는 여기서도 막는다. */
    static final List<KeyScope> OPS_KEYS = List.of(
            new KeyScope("kasl.ops.", "운영 담당자가 보는 서버 명령 출력이다. \"…하세요\"로 쓴다"),
            new KeyScope("kasl.mail.ops.", "운영 담당자에게 가는 이메일이다. \"…하세요\"로 쓴다"));

    /** "…하십시오"를 보는 명령 출력의 폴더({@link OutputWordingTest#ROOTS}에 더하는 것). 자바스크립트 개발용 스크립트다. */
    static final List<String> COMMAND_SCRIPT_ROOTS = List.of("frontend/scripts", "frontend/packages/kasl/scripts");

    /** "…하십시오"를 보는 명령 실행 스크립트(저장소의 것과 새 사이트 템플릿의 것). */
    static final List<String> COMMAND_LAUNCHERS = List.of("kasl-repo", "kasl-repo.cmd",
            "tools/kasl-new-site/src/main/site-template/kasl", "tools/kasl-new-site/src/main/site-template/kasl.cmd");

    /** 따옴표로 가리킨 것이 아닌 "(필수)"·"(선택)". */
    static final Pattern MARK = Pattern.compile("(?<![\"“])\\((?:필수|선택)\\)");
    /** 쓰지 않는 끝맺음. */
    static final Pattern SHIPSIO = Pattern.compile("십시오");
    /** 오류 문구에서 쓰지 않는 "…하세요". "…하지 마세요"(금지)는 넘긴다. */
    static final Pattern HASEYO = Pattern.compile("하세요");
    /** 관리자 화면 사전에서 쓰지 않는 "…하세요."(문장 끝). "…해 주세요."와 "…하지 마세요."는 넘긴다. */
    static final Pattern ADMIN_HASEYO = Pattern.compile("(?<!마)(?<!주)세요[.]");
    /** 관리자 화면 사전의 경로. */
    static final String ADMIN_MESSAGES = "/admin/messages/";
    /** 오류 문구로 보는 키. */
    static final Pattern ERROR_KEY = Pattern.compile("\\.error\\.|(?:[Rr]equired|[Ii]nvalid)$");
    /** 사전 값의 글자(ts의 작은따옴표 안, properties의 {@code =} 뒤). */
    private static final Pattern TS_VALUE = Pattern.compile("'((?:[^'\\\\]|\\\\.)*)'");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 검사할 사전 파일(저장소 루트에 대한 경로). */
    static List<String> targets(Path root) throws IOException {
        Set<String> found = new LinkedHashSet<>();
        for (String path : ForbiddenTermsTest.targets(root)) {
            if (path.endsWith(".ts") || path.endsWith(".tmpl") || path.endsWith(".properties")) {
                found.add(path);
            }
        }
        // 신고 모듈의 법적 요청 사전(legal-ko.ts)처럼 이름이 -ko로 끝나는 프론트 사전은 꼭 넣는다(앞의 목록과 겹치면 하나로 합쳐진다)
        for (Path file : RepoTree.files(root.resolve("frontend/packages/kasl/src"))) {
            String name = file.getFileName()
                    .toString();
            if (file.getParent()
                    .getFileName()
                    .toString()
                    .equals("messages") && name.endsWith("-ko.ts")) {
                found.add(root.relativize(file)
                        .toString()
                        .replace('\\', '/'));
            }
        }
        return List.copyOf(found);
    }

    /** 줄에서 사전 값의 글자만 꺼낸다(ts의 키는 빼고). 값이 없는 줄은 빈 글자다. */
    static String valueOf(String path, String line) {
        if (path.endsWith(".properties")) {
            int at = line.indexOf('=');
            return at < 0 ? line : line.substring(at + 1);
        }
        Matcher matcher = TS_VALUE.matcher(line);
        List<String> parts = new ArrayList<>();
        while (matcher.find()) {
            String text = matcher.group(1);
            if (!text.startsWith("kasl.") && !text.startsWith("site.")) {
                parts.add(text);
            }
        }
        return String.join(" ", parts);
    }

    private static boolean inScope(@Nullable String key, List<KeyScope> scopes) {
        return key != null && scopes.stream()
                .anyMatch(scope -> key.startsWith(scope.keyPrefix()));
    }

    /** 한 사전 값에서 찾은 문제. {@code where}는 "경로:줄"이다(관리자 화면 사전인지 경로로 안다). */
    static List<String> violations(String where, @Nullable String key, String value) {
        List<String> found = new ArrayList<>();
        if (!inScope(key, MARK_KEYS) && MARK.matcher(value)
                .find()) {
            found.add(where + ": 레이블에 \"(필수)\"·\"(선택)\"을 적지 마세요(입력란의 required·optional로 표시하세요) | " + value);
        }
        if (inScope(key, TONE_KEYS)) {
            return found;
        }
        if (SHIPSIO.matcher(value)
                .find()) {
            found.add(where + ": \"…하십시오\" → \"…해 주세요\"(운영 담당자용은 \"…하세요\") | " + value);
        }
        if (inScope(key, OPS_KEYS)) {
            return found;
        }
        if (key != null && ERROR_KEY.matcher(key)
                .find()
                && HASEYO.matcher(value)
                        .find()) {
            found.add(where + ": 오류 문구는 \"…해 주세요\" | " + value);
        }
        if (where.contains(ADMIN_MESSAGES) && ADMIN_HASEYO.matcher(value)
                .find()) {
            found.add(where + ": 관리자 화면의 요청은 \"…해 주세요\"(입력 금지만 \"…하지 마세요\") | " + value);
        }
        String trimmed = value.strip();
        if (key != null && key.endsWith(".choose") && !trimmed.endsWith(".") && trimmed.endsWith("세요")) {
            found.add(where + ": 선택 칸의 빈 첫 항목은 명사형(\"선택\" 등) | " + value);
        }
        return found;
    }

    /** "…하십시오"를 볼 명령 출력 파일(저장소 루트에 대한 경로). {@link OutputWordingTest}의 대상에 자바스크립트 개발용 스크립트와 실행 스크립트를 더한다. */
    static List<String> commandTargets(Path root) throws IOException {
        Set<String> found = new LinkedHashSet<>(OutputWordingTest.targets(root));
        for (String dir : COMMAND_SCRIPT_ROOTS) {
            for (Path file : RepoTree.files(root.resolve(dir))) {
                String name = file.getFileName()
                        .toString();
                if (name.endsWith(".js") && !name.endsWith(".test.js")) {
                    found.add(root.relativize(file)
                            .toString()
                            .replace('\\', '/'));
                }
            }
        }
        found.addAll(COMMAND_LAUNCHERS);
        return List.copyOf(found);
    }

    /** 명령 출력 파일에서 사람에게 보일 수 있는 글자(주석 밖). 자바·Kotlin은 문자열 글자, 셸은 주석 밖 줄, 그 밖(js·cmd)은 줄 주석을 뺀 줄이다. */
    static List<OutputWordingTest.Text> commandTexts(String path, String source) {
        if (path.endsWith(".java") || path.endsWith(".kt") || path.endsWith(".kts")) {
            return OutputWordingTest.codeTexts(source);
        }
        if (path.endsWith(".js") || path.endsWith(".cmd")) {
            List<OutputWordingTest.Text> texts = new ArrayList<>();
            String[] lines = source.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String head = lines[i].strip()
                        .toLowerCase(Locale.ROOT);
                if (!head.startsWith("//") && !head.startsWith("*") && !head.startsWith("/*")
                        && !head.startsWith("rem ")) {
                    texts.add(new OutputWordingTest.Text(i + 1, lines[i]));
                }
            }
            return texts;
        }
        return OutputWordingTest.shellTexts(source);
    }

    /** 명령 출력 파일 하나에서 찾은 "…하십시오". */
    static List<String> commandViolations(String path, String source) {
        List<String> found = new ArrayList<>();
        for (OutputWordingTest.Text text : commandTexts(path, source)) {
            if (SHIPSIO.matcher(text.text())
                    .find()) {
                found.add(path + ":" + text.line() + ": \"…하십시오\" → \"…하세요\" | " + text.text()
                        .strip());
            }
        }
        return found;
    }

    @Nested
    @DisplayName("commandViolations 테스트")
    class CommandOutputTest {

        @Test
        @DisplayName("개발용·운영용 명령, 서버 스크립트, Gradle 플러그인, 실행 스크립트의 출력에 \"…하십시오\"가 없다")
        void commandViolations_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();

            // When
            List<String> paths = commandTargets(root);
            for (String path : paths) {
                found.addAll(commandViolations(path, Files.readString(root.resolve(path), StandardCharsets.UTF_8)));
            }

            // Then
            assertThat(paths).contains("infra/server/lib/common.sh", "frontend/scripts/check.js", "kasl-repo",
                    "tools/kasl-new-site/src/main/site-template/kasl");
            assertThat(found).as("명령 출력의 \"…하십시오\"(파일:줄: 규칙 | 글자). 할 일은 \"…하세요\"로 쓰세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("문자열과 셸 줄의 \"…하십시오\"는 잡고 주석은 넘긴다")
        void commandViolations_texts_findsOutsideComments() {
            // Given
            String java = "// 다시 실행하십시오\nfail(\"다시 실행하십시오\");\nout.println(\"다시 실행하세요\");\n";
            String shell = "#!/bin/sh\n# 확인하십시오\nkasl_die \"확인하십시오\"\n";
            String js = "// 지정하십시오\nthrow new Error('지정하십시오');\n";

            // When
            List<String> javaHits = commandViolations("A.java", java);
            List<String> shellHits = commandViolations("infra/server/x", shell);
            List<String> jsHits = commandViolations("frontend/scripts/a.js", js);

            // Then
            assertThat(javaHits).containsExactly("A.java:2: \"…하십시오\" → \"…하세요\" | 다시 실행하십시오");
            assertThat(shellHits).containsExactly("infra/server/x:3: \"…하십시오\" → \"…하세요\" | kasl_die \"확인하십시오\"");
            assertThat(jsHits)
                    .containsExactly("frontend/scripts/a.js:2: \"…하십시오\" → \"…하세요\" | throw new Error('지정하십시오');");
        }
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("한국어 사전에 손으로 적은 필수·선택 표시, \"…하십시오\", \"…하세요\" 오류 문구, 문장으로 쓴 빈 첫 항목이 없다")
        void violations_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();

            // When
            for (String path : targets(root)) {
                List<String> lines = Files.readAllLines(root.resolve(path), StandardCharsets.UTF_8);
                String key = null;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (ForbiddenTermsTest.isComment(path, line)) {
                        continue;
                    }
                    key = ForbiddenTermsTest.keyOf(path, line, key);
                    found.addAll(violations(path + ":" + (i + 1), key, valueOf(path, line)));
                }
            }

            // Then
            assertThat(found).as("말투·필수 표시 규칙에 어긋난 문구(파일:줄: 규칙 | 값)")
                    .isEmpty();
        }

        @Test
        @DisplayName("레이블 끝의 \"(선택)\"·\"(필수)\"는 잡고, 따옴표로 가리킨 표시와 문서 본문 키는 넘긴다")
        void violations_marks_findsOnlyLabels() {
            // Given
            String label = "사유(선택)";
            String quoted = "\"(필수)\"가 붙은 항목은 법이 정한 항목입니다.";
            String policy = "성명(필수), 생년월일(선택)";

            // When
            List<String> labelHits = violations("a.ts:1", "kasl.comments.reason.label", label);
            List<String> quotedHits = violations("a.ts:1", "kasl.privacyProvisions.help", quoted);
            List<String> policyHits = violations("a.properties:1", "kasl.policy.template.privacy.items", policy);

            // Then
            assertThat(labelHits).hasSize(1);
            assertThat(quotedHits).isEmpty();
            assertThat(policyHits).isEmpty();
        }

        @Test
        @DisplayName("오류 키의 \"…하세요\"와 운영 담당자용을 포함한 모든 \"…하십시오\"는 잡고, \"…하지 마세요\"와 서버 명령의 \"…하세요\"는 넘긴다")
        void violations_tone_findsErrorsAndShipsio() {
            // Given
            String error = "금지어를 입력하세요.";
            String prohibition = "주민등록번호는 입력하지 마세요.";
            String formal = "정보주체를 찾기에서 선택하십시오.";
            String ops = "서버에서 결과를 확인하세요.";
            String opsFormal = "서버에서 결과를 확인하십시오.";

            // When
            List<String> errorHits = violations("a.ts:1", "kasl.commentSettings.words.required", error);
            List<String> prohibitionHits = violations("a.ts:1", "kasl.x.error.y", prohibition);
            List<String> formalHits = violations("a.properties:1", "kasl.privacy.help", formal);
            List<String> opsHits = violations("a.properties:1", "kasl.ops.x.required", ops);
            List<String> opsFormalHits = violations("a.properties:1", "kasl.mail.ops.x.body", opsFormal);

            // Then
            assertThat(errorHits).hasSize(1);
            assertThat(prohibitionHits).isEmpty();
            assertThat(formalHits).hasSize(1);
            assertThat(opsHits).isEmpty();
            assertThat(opsFormalHits).hasSize(1);
        }

        @Test
        @DisplayName("관리자 화면 사전의 \"…하세요.\"는 잡고, \"…해 주세요.\"·\"…하지 마세요.\"·운영 담당자용·공개 화면 사전은 넘긴다")
        void violations_adminHaseyo_findsOnlyAdminRequests() {
            // Given
            String admin = "src/admin/messages/ko.ts:1";
            String publicSide = "src/i18n/messages/ko.ts:1";

            // When
            List<String> request = violations(admin, "kasl.personalData.notice", "업무에 필요할 때만 여세요.");
            List<String> polite = violations(admin, "kasl.personalData.notice", "업무에 필요할 때만 열어 주세요.");
            List<String> prohibition = violations(admin, "kasl.x.help", "주민등록번호는 입력하지 마세요.");
            List<String> ops = violations(admin, "kasl.ops.x", "서버에서 확인하세요.");
            List<String> visitor = violations(publicSide, "kasl.x", "다른 검색어로 검색해 보세요.");

            // Then
            assertThat(request).hasSize(1);
            assertThat(polite).isEmpty();
            assertThat(prohibition).isEmpty();
            assertThat(ops).isEmpty();
            assertThat(visitor).isEmpty();
        }

        @Test
        @DisplayName("빈 첫 항목(.choose)이 문장이면 잡고, 명사형과 마침표로 끝나는 오류 문장은 넘긴다")
        void violations_choose_findsSentences() {
            // When
            List<String> sentence = violations("a.ts:1", "kasl.accounts.field.role.choose", "역할을 선택하세요");
            List<String> noun = violations("a.ts:1", "kasl.accounts.field.role.choose", "선택");
            List<String> error = violations("a.ts:1", "kasl.noticeReview.checks.choose", "통지에 넣었는지 선택해 주세요.");

            // Then
            assertThat(sentence).hasSize(1);
            assertThat(noun).isEmpty();
            assertThat(error).isEmpty();
        }
    }
}
