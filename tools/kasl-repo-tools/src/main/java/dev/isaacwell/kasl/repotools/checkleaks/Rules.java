package dev.isaacwell.kasl.repotools.checkleaks;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.repotools.text.PyText;

/** 공개 준비 검사의 규칙. {@code \w \d \b}와 대소문자 무시는 유니코드 기준이다({@link PyText#UNICODE}). */
final class Rules {

    static final String KEY_BLOCK = "private-key";
    static final String TOKEN = "token";
    static final String ASSIGNMENT = "secret-assign";
    static final String PRIVATE_IP = "private-ip";
    static final String INTERNAL_HOST = "internal-host";
    static final String EMAIL = "email";
    static final String RESIDENT_NUMBER = "resident-number";
    static final String PHONE = "phone";
    static final String PRIVATE_DOC = "private-doc";
    static final String FORBIDDEN_WORD = "forbidden-word";
    static final String INTERNAL_REF = "internal-ref";
    static final String BINARY = "binary";
    /** 공개 저장소에 들어오면 안 되는 경로(내부 문서, 사전 검증 코드). 파일 단위 규칙이라 줄 번호는 0이다. */
    static final String PRIVATE_PATH = "private-path";

    /** 규칙의 이름. 출력 순서이기도 하다. */
    static final List<String> NAMES = List.of(KEY_BLOCK, TOKEN, ASSIGNMENT, PRIVATE_IP, INTERNAL_HOST, EMAIL,
            RESIDENT_NUMBER, PHONE, PRIVATE_DOC, FORBIDDEN_WORD, INTERNAL_REF, BINARY, PRIVATE_PATH);

    static final Set<String> LOCK_NAMES = Set.of("package-lock.json");
    static final List<String> LOCK_SUFFIXES = List.of(".lockfile");
    /** 잠금 파일에 거는 규칙(해시·버전과 우연히 겹치는 개인정보 형식 규칙은 뺀다). */
    static final Set<String> LOCK_RULES = Set.of(KEY_BLOCK, TOKEN, PRIVATE_IP, INTERNAL_HOST, FORBIDDEN_WORD);

    /** 설정 파일(yaml, properties, env, conf, toml)에서는 따옴표 없는 값도 본다. */
    static final List<String> CONFIG_SUFFIXES = List.of(".yaml", ".yml", ".properties", ".env", ".conf", ".toml",
            ".example", ".in", ".tmpl");

    private static final int I = Pattern.CASE_INSENSITIVE | PyText.UNICODE;

    static final Pattern DOC_EMAIL_DOMAINS = Pattern.compile(
            "(^|\\.)(example\\.(com|org|net|co\\.kr)|example|test|invalid|localhost)$", I);
    static final Pattern DOC_IPV4 = Pattern.compile("^(192\\.0\\.2|198\\.51\\.100|203\\.0\\.113)\\.", PyText.UNICODE);

    private static final String SECRET_NAME = "(?:password|passwd|secret|token|api[_-]?key|access[_-]?key|private[_-]?key|pepper)";

    /** 비밀 값이 아닌 값의 형식: 경로·주소, 점으로 이은 설정 키·메시지 키, 자리 표시가 든 글, 파일 이름. */
    static final Pattern NOT_A_SECRET = Pattern.compile(
            "^(?:/|https?://|[a-z][a-z0-9_-]*(?:\\.[a-z0-9_-]+)+$|.*%[sd]|.*\\{|.*\\.(?:css|ts|js|json|sql|txt)$)", I);

    /** 설정 파일에서 따옴표 없는 값을 넣은 줄. */
    static final Pattern PLAIN_ASSIGN = Pattern.compile("(?i)^\\s*(?:export\\s+)?[\\w.-]*" + SECRET_NAME
            + "[\\w.-]*\\s*[:=]\\s*((?![$<{@\\[(\"'])[^\\s#]{8,})\\s*(?:#.*)?$", PyText.UNICODE);

    /**
     * 공개하지 않는 설계 문서(계획, 결정 기록, 미결 목록, 사람 할 일, 화면 안내 감사, 법령 대조)를 가리키는 곳. 파일 이름만 쓴 것과 설계 폴더({@code …design/}) 아래를 가리키는 것을
     * 잡는다. 앞의 경로는 그룹 1이고, 다른 폴더의 같은 이름 파일({@code foo/plan.md})은 {@link #builtinOk}가 통과시킨다. 설계 폴더의 다른 문서를 가리키는 참조는 잡지
     * 않는다.
     */
    static final Pattern PRIVATE_DOC_PATTERN = Pattern.compile("(?<![\\w./-])((?:[\\w.-]*/)*)"
            + "(?:plan|decisions|open-items|user-todo|guidance-audit|legal-check)\\.md(?![\\w-])", PyText.UNICODE);

    /**
     * 내부 설계 기록의 참조. 다음을 잡는다.
     * <ul>
     * <li>결정 번호 형식: 영문 대문자 하나와 숫자 1~3자리. 뒤에 붙은 항목 표시와 범위·나열까지 한 덩어리다. 첫 글자는 결정 기록에 쓰는 것만 둔다({@code V}는 스키마 변경 파일의 이름과
     * 겹쳐 뺐다).
     * <li>설계 문서 이름({@code NN-이름.md}, 결정·계획·검증 기록 등): 앞에 경로가 붙은 것은 공개 문서의 파일 이름일 수 있어 보지 않는다.
     * <li>내부 문서 폴더의 경로
     * <li>결정의 경위: 누가 정했나, 작업 이름, 내부 검토의 회차
     * </ul>
     * 형식으로 구분할 수 있는 거짓 양성(ISO 시각, SVG 경로, 단축키, 퍼센트 인코딩, 따옴표로 싼 제목 태그 이름, npm 오류 코드, WCAG 기법 번호)은 여기서 빼고, 남는 것은 허용 목록에
     * 근거와 함께 적는다. 단어의 경계는 ASCII로 본다: 유니코드의 {@code \w}로 보면 조사가 바로 붙은 번호를 놓친다.
     */
    static final Pattern INTERNAL_REF_PATTERN = Pattern.compile(
            // 결정 번호: 범위(~)·나열(가운뎃점)·항목 표시(원 숫자)·바뀜까지 한 덩어리. 앞의 부정 조건은 ISO 시각, SVG 경로, 따옴표·태그로 싼 제목 태그와 기능 키,
            // npm 오류 코드(E404 등), WCAG 기법 번호(G203 등. 결정 기록의 E·G는 두 자리다)
            "(?<![A-Za-z0-9_.$/%+-])(?!T\\d{2}:\\d{2})"
                    + "(?!M\\d{1,3}[ ,]-?\\d*\\.?\\d+(?:[A-Za-z]|[ ,]-?[\\d.]))"
                    + "(?!(?<=['\"\\x60<>])(?:H[1-6]|F(?:[1-9]|1[0-2]))['\"\\x60<>])"
                    + "(?!E[45]\\d{2}|G[12]\\d{2})"
                    + "[ABDEFGHIKLMNOQRSTUW]\\d{1,3}(?![A-Za-z0-9_]|\\.[A-Za-z0-9_])"
                    + "(?:[~·][ABDEFGHIKLMNOQRSTUW]\\d{1,3}(?![A-Za-z0-9_]))*"
                    + "(?: ?[①-⑳]+(?:[·,~][①-⑳]+)*)?(?: 바뀜)?"
                    // 작업 묶음과 내부 검토의 항목
                    + "|(?<![A-Za-z0-9_-])(?:[A-Z]-\\d{1,2} ?[①-⑳]|(?:WP|OPS-)\\d{1,2}[a-z]?(?![A-Za-z0-9_]))"
                    // 설계 문서 이름, 두 자리 번호와 따옴표로 줄여 적은 설계 문서의 절
                    + "|(?<![A-Za-z0-9_./-])(?:\\d{2}-[a-z][a-z0-9-]*|decisions|plan|verification|open-items"
                    + "|user-todo|guidance-audit|legal-check|policy-draft-basis)\\.md(?![A-Za-z0-9_-])"
                    + "|(?<![A-Za-z0-9_./-])\\d{2}-[a-z][a-z0-9-]* \"(?=[가-힣])"
                    + "|(?<=\\(|, )(?:0\\d|1\\d|2[01]) \"(?=[가-힣])"
                    + "|(?<![A-Za-z0-9_])internal-docs/"
                    + "|(?<![A-Za-z0-9_])docs/design/"
                    // 결정의 경위: 누가 언제 정했나, 결정 기록 안의 차례, 내부 검토
                    + "|(?:사용자|에이전트) (?:결정|지시|지적)(?: \\d{1,2}(?:\\.\\d+)?)?(?![0-9가-힣])"
                    + "|(?:사용자|에이전트) 확인 20\\d{2}-\\d{2}"
                    + "|20\\d{2}-\\d{2}-\\d{2} (?:(?:사용자|에이전트) 확인|결정)(?![가-힣])"
                    + "|(?<![가-힣] )(?<![가-힣])결정 \\d+(?:\\.\\d+)?(?:[·,]\\d+)*(?![0-9가-힣])"
                    + "|20\\d{2}-\\d{2}-\\d{2} (?:보안|사용성|접근성) 검토"
                    // 작업 묶음, 보완 표시, 설계의 절, 내부 검토의 회차
                    + "|묶음 [A-Z]\\d?(?![A-Za-z0-9_])"
                    + "|보완 (?:\\d )?[ⓐ-ⓩ]"
                    + "|설계 \\d+\\.\\d+(?: 안 [A-Z])?(?![0-9])"
                    + "|사용성 ?검토(?: \\d+회차)?"
                    + "|\\d+회차 검토",
            PyText.UNICODE);

    /** 금지 단어와 바이너리를 뺀 규칙(이름 순서대로). */
    static final Map<String, Pattern> PATTERNS = patterns();

    private Rules() {
    }

    private static Map<String, Pattern> patterns() {
        Map<String, Pattern> rules = new LinkedHashMap<>();
        rules.put(KEY_BLOCK, Pattern.compile("-----BEGIN (?:[A-Z ]+ )?PRIVATE KEY-----", PyText.UNICODE));
        rules.put(TOKEN, Pattern.compile(
                "\\bAKIA[0-9A-Z]{16}\\b|\\bgh[pousr]_[A-Za-z0-9]{36,}\\b|\\bxox[abprs]-[A-Za-z0-9-]{10,}"
                        + "|\\bsk-(?:ant-)?[A-Za-z0-9_-]{24,}\\b|\\beyJ[A-Za-z0-9_-]{10,}\\.eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}",
                PyText.UNICODE));
        // 이름 = "값" 형식: 값이 따옴표 안의 글자 그대로일 때만. 값이 변수·자리 표시로 시작하면 뺀다
        rules.put(ASSIGNMENT, Pattern.compile("(?i)\\b[\\w.-]*" + SECRET_NAME
                + "[\\w.-]*[\"']?\\s*[:=]\\s*[\"']((?![$<{@\\[(])[^\\s\"'`]{8,})[\"']", PyText.UNICODE));
        rules.put(PRIVATE_IP, Pattern.compile(
                "(?<![\\d.])(?:10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|172\\.(?:1[6-9]|2\\d|3[01])\\.\\d{1,3}\\.\\d{1,3}"
                        + "|192\\.168\\.\\d{1,3}\\.\\d{1,3}|100\\.(?:6[4-9]|[7-9]\\d|1[01]\\d|12[0-7])\\.\\d{1,3}\\.\\d{1,3})(?![\\d.])",
                PyText.UNICODE));
        // 내부 호스트 이름과 개발 PC의 홈 폴더. `.internal`은 Java 패키지 이름에 흔하므로 주소(://) 안에서만 본다
        rules.put(INTERNAL_HOST, Pattern.compile(
                "(?i)(?<![\\w.-])(?:[a-z0-9][a-z0-9-]*\\.)+(?:local|lan|corp|home\\.arpa)\\b(?![\\w.(-])"
                        + "|://[a-z0-9.-]+\\.internal\\b|/home/[a-z][a-z0-9_-]+/|/Users/[A-Za-z][\\w.-]+/",
                PyText.UNICODE));
        // 끝이 systemd 유닛 종류(x@y.service)이거나 npm 패키지(@scope/name) 형식인 것은 주소가 아니다
        rules.put(EMAIL, Pattern.compile("(?<![\\w@%/-])[A-Za-z0-9._%+-]+@((?:[A-Za-z0-9-]+\\.)+"
                + "(?!service\\b|timer\\b|container\\b|path\\b|socket\\b|network\\b|in\\b)[A-Za-z]{2,})\\b(?!/)",
                PyText.UNICODE));
        rules.put(RESIDENT_NUMBER, Pattern.compile(
                "(?<!\\d)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])-[1-8]\\d{6}(?!\\d)", PyText.UNICODE));
        rules.put(PHONE, Pattern.compile(
                "(?<![\\d-])(?:01[016789]-\\d{3,4}-\\d{4}|0(?:2|[3-6]\\d)-\\d{3,4}-\\d{4})(?![\\d-])", PyText.UNICODE));
        return rules;
    }

    /** 금지 단어의 정규식(대소문자 무시). 빈 목록으로는 부르지 않는다. */
    static Pattern forbiddenWords(List<String> words) {
        StringBuilder regex = new StringBuilder();
        for (String word : words) {
            if (!regex.isEmpty()) {
                regex.append('|');
            }
            regex.append(Pattern.quote(word));
        }
        return Pattern.compile(regex.toString(), I);
    }

    /** 문서용으로 정해진 값은 허용 목록 없이 통과한다. */
    static boolean builtinOk(String rule, MatchResult match) {
        return switch (rule) {
            case ASSIGNMENT -> NOT_A_SECRET.matcher(group1(match))
                    .lookingAt();
            case EMAIL -> DOC_EMAIL_DOMAINS.matcher(group1(match))
                    .find();
            case PRIVATE_IP -> DOC_IPV4.matcher(match.group())
                    .lookingAt();
            case PRIVATE_DOC -> {
                String folder = group1(match);
                yield !folder.isEmpty() && !folder.endsWith("design/");
            }
            default -> false;
        };
    }

    static String group1(MatchResult match) {
        String group = match.group(1);
        return group == null ? "" : group;
    }
}
