package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import dev.isaacwell.kasl.repotools.checklaws.LawList;

/**
 * 한국어 화면 문구가 조문을 인용할 때 무슨 법인지 적었는지 본다. 문구 하나는 화면·이메일·감사 로그·내려받는 파일에서 혼자 보일 수 있어, 앞의 다른 문구에 법 이름이 있어도 그 문구만으로는 알 수 없다.
 *
 * <ul>
 * <li><b>"법 제N조"</b>는 쓰지 않는다. 법 이름을 적거나, 같은 문구의 앞에 이름이 나왔으면 "같은 법 제N조"로 쓴다.</li>
 * <li><b>"시행령 제N조", "고시 제N조"</b>(시행규칙·기준, 별표·별지·항도)는 바로 앞에 어느 법의 것인지 적는다. "「개인정보 보호법」 제34조, 시행령 제40조"처럼 법 이름 뒤에 조문만
 * 이어지면 넘긴다.</li>
 * <li><b>처음 나오는 "제N조"·"별지 제N호"와 "같은 법"·"같은 조"</b>의 앞에 법 이름이 있어야 한다.</li>
 * </ul>
 *
 * <p>
 * 법 이름으로 보는 것은 낫표로 묶은 이름, 기준 자료({@link LawList})의 이름, {@link #OTHER_NAMES}다. 코드가 법 이름을 붙여 보이거나 칸의 도움말이 법 이름을 알리는 키는
 * {@link #EXEMPT}에 이유와 함께 둔다. 쓰이지 않는 예외도 실패로 본다.
 *
 * <p>
 * 이 검사가 놓치는 것: 한 문구에 다른 법의 이름이 먼저 나온 뒤에 이름 없이 적은 조문(어느 법인지는 사람이 본다), 조 없이 호만 적은 글("제2호"), 예외로 둔 키의 화면에서 법 이름이 빠진 것, 영어
 * 문구, 사전 밖의 글.
 */
class LawNameTest {

    /**
     * 법 이름 없이 조문을 적어도 되는 키.
     *
     * @param key
     *            키의 형태
     * @param quote
     *            법령 원문을 그대로 옮긴 글인가. 원문이면 "법 제N조"도 넘기고, 아니면 "법 제N조"와 이름 없는 "시행령 제N조"는 여기서도 막는다
     * @param reason
     *            이유
     */
    record Exempt(Pattern key, boolean quote, String reason) {

        static Exempt shown(String key, String reason) {
            return new Exempt(Pattern.compile(key), false, reason);
        }

        static Exempt quoted(String key, String reason) {
            return new Exempt(Pattern.compile(key), true, reason);
        }
    }

    static final List<Exempt> EXEMPT = List.of(
            Exempt.shown("\\.basis\\.(?:article|summary)$",
                    "\"관련 법령\" 버튼이 여는 상자의 조문과 요약이다. 코드(lawBasis, 설정의 .basis.law)가 법 이름을 바로 앞에 보인다"),
            Exempt.shown("^kasl\\.policy\\.questions\\.basis\\w+\\.(?:article|summary)$",
                    "질문의 \"관련 법령\" 상자다. 코드(lawBasis)가 법 이름을 붙인다"),
            Exempt.shown("^kasl\\.policy\\.checklist\\.item\\..+\\.(?:article|summary)$",
                    "점검 항목의 조문과 요약이다. 코드(itemLaw)가 법 이름을 붙인다"),
            Exempt.shown("^kasl\\.policyContacts\\.transfer\\.(?:article|summary)$",
                    "\"관련 법령\" 상자다. 코드(lawBasis)가 법 이름을 붙인다"),
            Exempt.shown("^kasl\\.privacyProvisions\\.ledgerBasis\\.article$",
                    "\"관련 법령\" 상자다. 코드(lawBasis)가 법 이름을 붙인다"),
            Exempt.shown("^kasl\\.privacyRequests\\.kind\\.\\w+\\.option$",
                    "입력 화면의 선택지다. 칸의 도움말이 법 이름을 알린다. 표와 상세는 조문이 없는 이름을 쓴다"),
            Exempt.shown("^kasl\\.privacyRequests\\.basis\\.A\\w+$",
                    "입력 화면의 선택지다. 칸의 도움말이 법 이름을 알리고, 상세는 코드가 법 이름을 붙인다"),
            Exempt.shown("^kasl\\.provisionRecipients\\.article\\.\\w+$",
                    "입력 화면의 선택지다. 칸의 도움말이 법 이름을 알리고, 등록한 뒤에는 코드가 법 이름을 붙인다"),
            Exempt.shown("^kasl\\.privacyProvisions\\.basisItem\\.A17_1_2\\.\\d+$", "입력 화면의 선택지다. 칸의 도움말이 법 이름을 알린다"),
            Exempt.shown("^kasl\\.terms\\.template\\.", "이용약관 초안이다. 약관이 자기 조항의 번호를 가리킨다"),
            Exempt.shown("^kasl\\.policy\\.sections\\.numbers$", "이용약관 초안의 조항 번호를 예로 든다"),
            Exempt.shown("^kasl\\.policy\\.template\\.privacy\\.processing\\.sales\\.record\\.",
                    "처리방침의 목록이다. 바로 위 문장이 법 이름을 적는다"),
            Exempt.shown("^kasl\\.policy\\.template\\.privacy\\.overseas\\.",
                    "처리방침의 표에서 앞의 근거에 이어 붙이는 글이다. 앞의 글이 법 이름을 적는다"),
            Exempt.shown("^kasl\\.policy\\.template\\.plan\\.intro\\.2$",
                    "내부 관리계획의 머리글이다. 바로 앞 문장(intro.1)이 고시 이름과 조를 적는다"),
            Exempt.shown("^kasl\\.incident-notice\\.rights\\.(?:statutory|mediation)$",
                    "통지문의 목록이다. 늘 바로 위에 오는 손해배상 항목이 법 이름을 적는다"),
            Exempt.quoted("^kasl\\.legal\\.q6\\.policy\\.(?:act30\\.para1|decree\\.item2)$",
                    "법령 원문을 옮긴 글이다. 바로 위의 제목이 어느 법의 조문인지 적는다"));

    /** 기준 자료에 없지만 이 이름만으로 무엇의 조문인지 알 수 있는 것. */
    static final List<String> OTHER_NAMES = List.of("정보통신망법", "전자상거래법", "안전성 확보조치 기준", "이용약관");

    private static final String ARTICLE = "제\\d+조";
    private static final Pattern FIRST = Pattern
            .compile(ARTICLE + "|별지 제\\d+호|같은 (?:법|법률|시행령|시행규칙|고시|기준|규칙|조|항)(?![가-힣])");
    private static final Pattern BARE_ACT = Pattern.compile("(?<![가-힣])(?<!같은 )법 ?(?=" + ARTICLE + ")");
    private static final Pattern BARE_RULE = Pattern
            .compile("(?:시행령|시행규칙|(?<![가-힣])(?:고시|기준)) ?(?=" + ARTICLE + "|별표|별지|[①-⑳])");
    /** 앞의 법 이름을 가리키는 말. */
    private static final Pattern POINTER = Pattern.compile("(?<![가-힣])(?:같은 (?:법 |법률 )?|그 )$");
    /** 법 이름과 "시행령" 사이에 있어도 되는 것(조문의 나열). */
    private static final Pattern ARTICLES_ONLY = Pattern
            .compile("(?:[\\s,·~①-⑳]|제\\d+(?:조|항|호)(?:의\\d+)?|\\d+호|[가-하]목|각 호|및|와|과|본문|단서|전단|후단|후문)*");
    private static final Pattern NAME = names(LawList.read(root()));

    private static Path root() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    private static Pattern names(List<LawList.Row> rows) {
        String known = Stream.concat(OTHER_NAMES.stream(), rows.stream()
                .filter(row -> row.kind()
                        .official())
                .map(row -> row.name()
                        .replace('ㆍ', '·')
                        .replaceFirst(" 시행(?:령|규칙)$", "")))
                .distinct()
                .sorted(Comparator.comparingInt(String::length)
                        .reversed())
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        return Pattern.compile("「[^」]+」|(?<![가-힣])(?:" + known + ")");
    }

    /**
     * 사전의 항목 하나.
     *
     * @param line
     *            키가 있는 줄 번호
     * @param key
     *            메시지 키
     * @param value
     *            값. 여러 줄이면 이어 붙인다
     */
    record Entry(int line, String key, String value) {
    }

    /** 사전 파일의 항목들. 주석은 뺀다. */
    static List<Entry> entries(String path, List<String> lines) {
        List<Entry> found = new ArrayList<>();
        String key = null;
        boolean continued = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (ForbiddenTermsTest.isComment(path, line) && !continued) {
                continue;
            }
            String current = continued ? key : ForbiddenTermsTest.keyOf(path, line, key);
            String value = continued ? line.strip() : MessageToneTest.valueOf(path, line);
            if (path.endsWith(".properties") && value.endsWith("\\")) {
                value = value.substring(0, value.length() - 1);
            }
            if (current != null) {
                if (current.equals(key) && !found.isEmpty()) {
                    Entry last = found.removeLast();
                    found.add(new Entry(last.line(), current, last.value() + value));
                } else {
                    found.add(new Entry(i + 1, current, value));
                }
            }
            key = current;
            continued = path.endsWith(".properties") && line.endsWith("\\");
        }
        return found;
    }

    private static boolean named(String text) {
        return NAME.matcher(text)
                .find();
    }

    /** 법 이름 없이 적은 "법 제N조"와 "시행령 제N조". */
    private static List<String> bare(String text) {
        List<String> found = new ArrayList<>();
        Matcher act = BARE_ACT.matcher(text);
        while (act.find()) {
            found.add("\"법 제N조\"는 무슨 법인지 알 수 없다");
        }
        Matcher rule = BARE_RULE.matcher(text);
        while (rule.find()) {
            if (!attached(text, rule.start(), rule.end())) {
                found.add("\"" + rule.group()
                        .strip() + "\" 앞에 어느 법의 것인지 없다");
            }
        }
        return found;
    }

    /** "시행령"·"고시" 등이 법 이름에 붙어 있는가: 이름의 일부이거나, 이름이나 "같은 법"의 바로 뒤이거나, 이름 뒤에 조문만 이어진다. */
    private static boolean attached(String text, int start, int end) {
        String before = text.substring(0, start);
        if (POINTER.matcher(before)
                .find()) {
            return true;
        }
        int nameEnd = -1;
        Matcher name = NAME.matcher(text);
        while (name.find() && name.start() < end) {
            nameEnd = name.end();
        }
        return nameEnd > start || (nameEnd >= 0 && ARTICLES_ONLY.matcher(text.substring(nameEnd, start))
                .matches());
    }

    /** 문구 하나에서 찾은 문제. 넘긴 예외는 {@code used}에 더한다. */
    static List<String> violations(String key, String value, Set<Exempt> used) {
        String text = value.replace('ㆍ', '·');
        List<String> bare = bare(text);
        List<String> missing = new ArrayList<>();
        Matcher first = FIRST.matcher(text);
        if (first.find() && !named(text.substring(0, first.start()))) {
            missing.add("\"" + first.group() + "\" 앞에 법 이름이 없다");
        }
        if (bare.isEmpty() && missing.isEmpty()) {
            return List.of();
        }
        for (Exempt exempt : EXEMPT) {
            if (exempt.key()
                    .matcher(key)
                    .find()) {
                if (exempt.quote() || !missing.isEmpty()) {
                    used.add(exempt);
                }
                return exempt.quote() ? List.of() : bare;
            }
        }
        return Stream.concat(bare.stream(), missing.stream())
                .toList();
    }

    private static List<String> violations(String value) {
        return violations("kasl.sample", value, new LinkedHashSet<>());
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("한국어 사전의 문구가 조문을 인용하면 무슨 법인지 적고, 쓰지 않는 예외가 없다")
        void violations_repository_findsNone() throws IOException {
            // Given
            List<String> found = new ArrayList<>();
            Set<Exempt> used = new LinkedHashSet<>();
            int articles = 0;

            // When
            for (String path : MessageToneTest.targets(root())) {
                List<String> lines = Files.readAllLines(root().resolve(path), StandardCharsets.UTF_8);
                for (Entry entry : entries(path, lines)) {
                    if (FIRST.matcher(entry.value())
                            .find()) {
                        articles++;
                    }
                    for (String problem : violations(entry.key(), entry.value(), used)) {
                        found.add(path + ":" + entry.line() + " " + entry.key() + ": " + problem + " | "
                                + entry.value());
                    }
                }
            }

            // Then
            assertThat(articles).as("조문을 인용한 문구 수(대상을 읽지 못하면 0이 됩니다)")
                    .isGreaterThan(300);
            assertThat(found)
                    .as("무슨 법인지 알 수 없는 조문 인용. \"「개인정보 보호법」 제18조 제2항\"처럼 법 이름을 적고, 같은 문구의 앞에 이름이 있으면 \"같은 법\"으로 쓰세요")
                    .isEmpty();
            assertThat(EXEMPT).as("쓰지 않는 예외가 있습니다. 지우세요")
                    .allSatisfy(exempt -> assertThat(used).contains(exempt));
        }

        @ParameterizedTest
        @ValueSource(strings = {"수사기관의 요청이 아닌 제3자 제공입니다. 법 제18조 제2항의 호가 근거입니다.",
                "수사기관이 영장 없이 자료를 요청했습니다. 제18조 제2항의 근거가 있어야 합니다.", "30일 이상 게시해야 합니다(시행령 제39조 제3항).",
                "안전한 방법(제6조)", "위원회에 신청하실 수 있습니다(같은 법 제43조).", "최저가입금액(시행령 별표 1의4)", "재개 요청서(별지 제43호서식)를 받은 날",
                "「전기통신사업법」의 절차도 부가통신사업자에게만 있습니다(시행령 제30조의5 ③).", "「개인정보 보호법」의 조치입니다. 법 제29조를 봅니다.",
                "악성프로그램을 막습니다(고시 제9조).", "이미 통지했으면 통지한 것으로 봅니다(같은 조 ① 후단)."})
        @DisplayName("문구만 읽어서는 무슨 법인지 알 수 없는 인용을 잡는다")
        void violations_withoutLawName_finds(String value) {
            // When
            List<String> found = violations(value);

            // Then
            assertThat(found).isNotEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"「개인정보 보호법」 제18조 제2항의 호가 근거입니다.", "개인정보 보호법 시행령 제45조 제2항",
                "「개인정보 보호법」 제34조 제4항, 시행령 제40조 제1항", "「전기통신사업법」 제22조의5에 따른 의무입니다(같은 법 시행령 제30조의6).",
                "개인정보의 안전성 확보조치 기준 제5조 ③", "아동·청소년의 성보호에 관한 법률 제34조 제2항", "정보통신망법 제2조 ① 3호", "이용약관 제10조에 따라 이용을 정지합니다.",
                "법에 따라 대리권을 가집니다. 방법은 제3자에게 묻지 않습니다."})
        @DisplayName("법 이름을 적은 인용과 조문이 없는 글은 넘긴다")
        void violations_withLawName_findsNone(String value) {
            // When
            List<String> found = violations(value);

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("코드가 법 이름을 붙이는 키는 조문만 적어도 되지만 \"법 제N조\"와 이름 없는 \"시행령 제N조\"는 막는다")
        void violations_exemptKey_allowsArticlesOnly() {
            // Given
            String key = "kasl.sample.help.basis.article";
            Set<Exempt> used = new LinkedHashSet<>();

            // When
            List<String> article = violations(key, "제18조 ②", used);
            List<String> act = violations(key, "법 제18조 ②", used);
            List<String> decree = violations(key, "시행령 제40조", used);

            // Then
            assertThat(article).isEmpty();
            assertThat(act).hasSize(1);
            assertThat(decree).hasSize(1);
            assertThat(used).hasSize(1);
        }
    }

    @Nested
    @DisplayName("entries 테스트")
    class EntriesTest {

        @Test
        @DisplayName("다음 줄로 넘어간 값을 앞의 키에 잇고 주석은 뺀다")
        void entries_continuedValue_joins() {
            // Given
            List<String> ts = List.of("  // 법 제1조", "  'kasl.a':", "    '「민법」 제1조, ' +", "    '제2조',",
                    "  'kasl.b': '나',");
            List<String> properties = List.of("# 법 제1조", "kasl.a=「민법」 \\", "    제1조", "kasl.b=나");

            // When
            List<Entry> fromTs = entries("x.ts", ts);
            List<Entry> fromProperties = entries("x.properties", properties);

            // Then
            assertThat(fromTs).containsExactly(new Entry(2, "kasl.a", "「민법」 제1조, 제2조"), new Entry(5, "kasl.b", "나"));
            assertThat(fromProperties).containsExactly(new Entry(2, "kasl.a", "「민법」 제1조"),
                    new Entry(4, "kasl.b", "나"));
        }
    }
}
