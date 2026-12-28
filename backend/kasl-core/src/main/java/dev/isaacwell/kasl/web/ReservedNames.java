package dev.isaacwell.kasl.web;

import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * 방문자가 이름(회원·비회원 댓글의 닉네임)으로 쓸 수 없는 낱말. 관리자나 사이트가 쓴 글로 보이는 이름을 막는다. 닉네임을 받는 사이트 기능도 이 빈을 주입받아 같은 검사를 쓴다.
 *
 * <ul>
 * <li>"관리자"·"운영자" 같은 기본 낱말과 {@link ReservedNameSource}가 준 낱말: <b>담고 있으면</b> 쓸 수 없다("우리관리자"). 한글에는 낱말의 경계가 없다.
 * <li>"admin"·"system"과 사이트 주소의 호스트처럼 영문자로만 된 낱말: <b>낱말 단위로</b> 있으면 쓸 수 없다("admin2", "Admin_Kim", "SiteAdmin",
 * "ADMINkim"). "badminton"과 "ecosystem"은 쓸 수 있다. 모두 소문자로 붙여 쓴 "siteadmin"도 지나가므로, 막으려면 그 낱말을 더한다.
 * <li>관리자가 저장한 사이트 이름(켠 언어마다): <b>같으면</b> 쓸 수 없다. 이름이 "사랑"인 사이트에서 "사랑해"까지 막지 않는다. 이름은 관리자가 바꿀 수 있어 물을 때마다 읽는다.
 * </ul>
 *
 * <p>
 * 전각 글자, 띄어 쓴 글자, 폭 없는 글자로 꾸민 것도 같은 말로 본다({@link TextInputs#matchKey}). 새로 정하거나 바꾸는 이름만 본다: 이미 쓰고 있는 이름은 낱말이나 사이트 이름이
 * 나중에 바뀌어도 그대로 둔다.
 */
public class ReservedNames {

    private static final List<String> DEFAULTS = List.of("관리자", "운영자", "운영진", "admin", "administrator", "moderator",
            "탈퇴한 회원", "비회원", "system");

    private static final int SITE_NAME_MIN = 2;

    private static final Pattern LATIN = Pattern.compile("[a-z]+");

    /** 보이지 않는 글자. 토막을 나누기 전에 지운다: 낱말 사이에 넣어도 경계가 되지 않는다. */
    private static final Pattern INVISIBLE = Pattern.compile("\\p{Cf}");

    /** 영문자가 아니고, 비교할 때 지우는 글자(공백·구두점·기호)도 아닌 것. */
    private static final Pattern NOT_LATIN = Pattern.compile("[^a-zA-Z\\p{Z}\\s\\p{P}\\p{S}]+");

    /** 영문자가 아닌 곳, 소문자 다음의 대문자("SiteAdmin"), 이어 쓴 대문자의 끝("ADMINKim", "ADMINkim")에서 나눈다. */
    private static final Pattern TOKEN_BOUNDARY = Pattern
            .compile("[^a-zA-Z]+|(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|(?<=[A-Z]{2})(?=[a-z])");

    private final Settings settings;

    private final KaslLocales locales;

    /** 영문자로만 된 낱말: 비교하는 글 → 보여 줄 글. 낱말 단위로 본다. */
    private final Map<String, String> latinWords = new LinkedHashMap<>();

    /** 그 밖의 낱말(한글, 숫자가 섞인 것): 비교하는 글 → 보여 줄 글. 담고 있는지 본다. */
    private final Map<String, String> containedWords = new LinkedHashMap<>();

    /**
     * @param settings
     *            설정(사이트 이름)
     * @param locales
     *            켠 언어
     * @param host
     *            사이트 주소의 호스트. 빈 글이면 보지 않는다
     * @param sources
     *            모듈과 사이트가 더한 낱말
     */
    public ReservedNames(Settings settings, KaslLocales locales, String host, List<ReservedNameSource> sources) {
        this.settings = settings;
        this.locales = locales;
        Stream.of(DEFAULTS.stream(), Stream.of(host), sources.stream()
                .flatMap(source -> source.names()
                        .stream()))
                .flatMap(words -> words)
                .forEach(this::add);
    }

    private void add(String word) {
        String key = TextInputs.matchKey(word);
        if (key.isEmpty()) {
            return;
        }
        Map<String, String> words = LATIN.matcher(key)
                .matches() ? latinWords : containedWords;
        words.putIfAbsent(key, word.strip());
    }

    /**
     * 이 이름을 쓸 수 없는지.
     */
    public boolean isReserved(String name) {
        return reservedWord(name) != null;
    }

    /**
     * 이 이름을 쓸 수 없게 하는 낱말. 오류 문구에 넣어 무엇을 고칠지 알린다.
     *
     * @return 걸린 낱말(사이트 이름과 같으면 그 사이트 이름). 쓸 수 있는 이름이면 null
     */
    public @Nullable String reservedWord(String name) {
        String key = TextInputs.matchKey(name);
        for (Map.Entry<String, String> word : containedWords.entrySet()) {
            if (key.contains(word.getKey())) {
                return word.getValue();
            }
        }
        List<List<String>> runs = latinRuns(name);
        for (Map.Entry<String, String> word : latinWords.entrySet()) {
            if (runs.stream()
                    .anyMatch(tokens -> hasWord(tokens, word.getKey()))) {
                return word.getValue();
            }
        }
        for (Locale locale : locales.locales()) {
            String siteName = settings.get(SiteSettings.SITE_NAME, locale.toLanguageTag());
            String siteKey = TextInputs.matchKey(siteName);
            if (siteKey.length() >= SITE_NAME_MIN && siteKey.equals(key)) {
                return siteName.strip();
            }
        }
        return null;
    }

    /**
     * 이름의 영문 토막. 숫자·한글처럼 비교할 때 남는 글자에서 묶음을 나누고, 묶음 안은 공백·기호와 대소문자가 바뀌는 곳에서 토막을 나눈다: "Admin_Kim 2호" → [[admin, kim]].
     */
    private static List<List<String>> latinRuns(String name) {
        String text = INVISIBLE.matcher(Normalizer.normalize(name, Normalizer.Form.NFKC))
                .replaceAll("");
        return NOT_LATIN.splitAsStream(text)
                .map(run -> TOKEN_BOUNDARY.splitAsStream(run)
                        .filter(token -> !token.isEmpty())
                        .map(token -> token.toLowerCase(Locale.ROOT))
                        .toList())
                .toList();
    }

    /** 토막 하나나 이웃한 토막을 이은 것이 그 낱말인지. "a.d.m.i.n"과 "ad min"은 admin이고 "bad minton"은 아니다. */
    private static boolean hasWord(List<String> tokens, String word) {
        for (int start = 0; start < tokens.size(); start++) {
            StringBuilder joined = new StringBuilder();
            for (int end = start; end < tokens.size() && joined.length() < word.length(); end++) {
                joined.append(tokens.get(end));
                if (word.contentEquals(joined)) {
                    return true;
                }
            }
        }
        return false;
    }
}
