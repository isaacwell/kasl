package dev.isaacwell.kasl.exposure;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.PersonalDataKind;
import dev.isaacwell.kasl.html.PersonalDataPatterns;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 글에서 개인정보 노출 후보를 찾아 형식 검증·문맥·명단으로 거르고 등급을 매긴다 (개인정보 보호법 제34조의2 ①). 바깥을 부르지 않는다.
 *
 * <p>
 * 후보는 {@link PersonalDataPatterns}(꾸밈을 걷어 낸 글, 태그 사이에 쪼개진 번호, 전각 숫자)가 찾고, 계좌번호 후보만 여기서 찾는다. 후보는 다음을 거쳐야 남는다.
 * <ul>
 * <li>주민등록번호·외국인등록번호: 앞 6자리가 있는 날짜이고(7번째 자리 1·2·5·6은 1900년대, 3·4·7·8은 2000년대) 오늘보다 뒤가 아니다. <b>검증숫자로 거르지 않는다</b>: 2020년
 * 10월부터 주는 번호는 검증숫자가 없다. 하이픈 표기이거나 앞뒤 {@value #CONTEXT_CHARS}자 안에 문맥어가 있거나 검증숫자가 맞으면 확실, 그 밖은 의심이다.
 * <li>카드번호: 검증 숫자(Luhn)가 맞아야 한다. 발급사 앞자리 표에 있으면 확실, 없으면 의심이다.
 * <li>여권번호·운전면허번호: 앞뒤 {@value #CONTEXT_CHARS}자 안에 문맥어가 있을 때만 확실로 남는다. 운전면허는 앞 2자리가 지역 번호(11~28)여야 한다.
 * <li>계좌번호: 숫자 10~14자리이고 앞뒤 {@value #CONTEXT_CHARS}자 안에 문맥어가 있을 때만 남는다. 문맥어가 은행 이름이고 그 은행의 자리 수와 맞으면 확실, 그 밖은 의심이다.
 * <li>전화번호·이메일: 하나씩은 올리지 않고 명단일 때만 의심으로 올린다.
 * </ul>
 * 같은 종류가 서로 다른 줄에서 {@value #LIST_MIN_ROWS}번 이상 되풀이되면 명단으로 보고 의심을 확실로 올린다. 전화번호·이메일은 명단이어도 의심이다. 일부를 가린 값(숫자가 모자라 후보가 되지
 * 않는다), 견본 값(한 숫자의 되풀이, 연속 숫자, 카드사 테스트 번호), 관리자가 등록한 허용 값은 뺀다.
 *
 * <p>
 * 발급사 앞자리 표, 은행별 자리 수, 문맥어, 명단의 줄 수는 법이 정한 값이 아니라 KASL 값이다. 바꾸면 {@link #RULES_VERSION}을 올린다: 밤마다의 점검이 처음부터 다시 본다.
 */
@ModuleApi
public class ExposureDetector {

    /** 명단으로 보는 줄 수(KASL 값). */
    public static final int LIST_MIN_ROWS = 5;

    /** 문맥어를 찾는 앞뒤 글자 수(KASL 값). */
    public static final int CONTEXT_CHARS = 20;

    /** 검사 규칙의 버전. 규칙을 바꾸면 올린다. */
    public static final int RULES_VERSION = 1;

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private static final Pattern ACCOUNT = Pattern.compile("(?<![0-9-])[0-9]{2,14}(?:-[0-9]{1,14}){0,4}(?![0-9-])");

    private static final Pattern GROUP_SEPARATOR = Pattern.compile("[-\\s]+");

    private static final List<String> RESIDENT_WORDS = List.of("주민", "등록번호", "외국인");

    private static final List<String> PASSPORT_WORDS = List.of("여권", "passport");

    private static final List<String> LICENSE_WORDS = List.of("면허", "운전");

    private static final List<String> ACCOUNT_WORDS = List.of("계좌", "입금", "예금주", "송금", "이체", "통장", "은행", "account");

    /** 은행 이름(소문자)과 그 은행 계좌번호의 숫자 자리 수(KASL 값, 은행이 공시한 값이 아니다). */
    private static final Map<String, Set<Integer>> BANK_DIGITS = bankDigits();

    /** 카드 발급사 앞자리(국제 브랜드와 국내 전용 카드, KASL 값). 범위의 양 끝을 포함한다. */
    private static final List<long[]> CARD_PREFIXES = List.of(new long[]{4, 4}, new long[]{51, 55},
            new long[]{2221, 2720}, new long[]{34, 34}, new long[]{37, 37}, new long[]{3528, 3589},
            new long[]{300, 305}, new long[]{36, 36}, new long[]{38, 39}, new long[]{6011, 6011},
            new long[]{644, 649}, new long[]{65, 65}, new long[]{62, 62}, new long[]{94, 95});

    /** 카드사·결제 대행사가 공개한 테스트용 카드 번호. */
    private static final Set<String> TEST_CARDS = Set.of("4111111111111111", "4242424242424242", "4012888888881881",
            "4000056655665556", "5555555555554444", "5105105105105100", "5200828282828210", "378282246310005",
            "371449635398431", "6011111111111117", "3530111333300000", "3566002020360505", "6200000000000005");

    private static final int[] RESIDENT_WEIGHTS = {2, 3, 4, 5, 6, 7, 8, 9, 2, 3, 4, 5};

    /** 허용 값으로 받지 않는 종류: 운영 주체가 공개할 값이 아니다. */
    private static final Set<PersonalDataKind> NEVER_ALLOWED = EnumSet.of(PersonalDataKind.RESIDENT_NUMBER,
            PersonalDataKind.FOREIGNER_NUMBER, PersonalDataKind.PASSPORT_NUMBER, PersonalDataKind.DRIVER_LICENSE,
            PersonalDataKind.CARD_NUMBER);

    private final PersonalDataPatterns patterns = new PersonalDataPatterns();

    private final Clock clock;

    /**
     * @param clock
     *            오늘 날짜의 출처(뒤의 날짜인 등록번호를 거른다)
     */
    public ExposureDetector(Clock clock) {
        this.clock = clock;
    }

    /**
     * 허용 값으로 받지 않는 값인지: 주민·외국인등록번호, 여권·운전면허·카드번호의 형식이 들어 있다.
     */
    public boolean neverAllowed(String value) {
        String plain = PersonalDataPatterns.normalize(value)
                .toUpperCase(Locale.ROOT);
        for (PersonalDataPatterns.Match match : patterns.locate(plain)) {
            if (NEVER_ALLOWED.contains(match.kind())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 확인한 방법처럼 신분증의 번호를 적으면 안 되는 칸을 검사한다. 오류에는 입력한 값을 싣지 않는다.
     *
     * @param field
     *            요청 본문의 칸 이름
     * @param value
     *            입력한 값. 비었으면 검사하지 않는다
     * @throws InvalidInputException
     *             {@link #neverAllowed} 형식의 번호가 들어 있을 때(400)
     */
    public void refuseIdNumber(String field, @Nullable String value) {
        if (value != null && neverAllowed(value)) {
            throw InvalidInputException.of(field, "kasl.validation.id-number");
        }
    }

    /**
     * 글에서 검사기가 후보로 보는 자리를 모두 가린 형태(목록의 제목 등, 등급·문맥과 관계없이): 후보 자리의 글자와 숫자를 {@code *}로 바꾼다. 하이픈·공백·{@code @}·점은 남긴다. 꾸밈은
     * 걷어 낸다.
     */
    public String mask(String text) {
        String plain = PersonalDataPatterns.normalize(text);
        char[] masked = plain.toCharArray();
        List<PersonalDataPatterns.Match> matches = patterns.locate(plain);
        for (PersonalDataPatterns.Match match : matches) {
            maskRange(masked, match.start(), match.end());
        }
        int[] starts = starts(matches);
        Matcher account = ACCOUNT.matcher(plain);
        while (account.find()) {
            int length = digits(account.group()).length();
            if (length >= 10 && length <= 14 && !overlaps(matches, starts, account.start(), account.end())) {
                maskRange(masked, account.start(), account.end());
            }
        }
        return new String(masked);
    }

    private static void maskRange(char[] text, int start, int end) {
        for (int index = start; index < end; index++) {
            char character = text[index];
            if (character != '-' && character != '@' && character != '.' && !Character.isWhitespace(character)) {
                text[index] = '*';
            }
        }
    }

    /**
     * 허용 값을 비교하는 형식: 이메일(@가 든 값)은 소문자로, 그 밖은 숫자만 남긴다. 숫자도 @도 없으면 빈 글이다.
     */
    public static String allowKey(String value) {
        if (value.indexOf('@') >= 0) {
            return value.strip()
                    .toLowerCase(Locale.ROOT);
        }
        return digits(value);
    }

    /**
     * 여러 자리를 본다. 자리마다 따로 명단을 센다.
     *
     * @param fields
     *            자리 이름 → 글(HTML이어도 된다). 순서대로 결과에 나온다
     * @param allowed
     *            허용 값({@link #allowKey}로 만든 값)
     */
    public List<ExposureFinding> detect(Map<String, String> fields, Set<String> allowed) {
        List<ExposureFinding> findings = new ArrayList<>();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            findings.addAll(detect(field.getKey(), field.getValue(), allowed));
        }
        return findings;
    }

    /**
     * 확실한 등급으로 찾은 개인의 번호(식별번호, 카드번호, 계좌번호)만. 전화번호와 이메일은 넣지 않는다.
     *
     * @param fields
     *            자리 이름 → 글
     * @param allowed
     *            허용 값({@link #allowKey}로 만든 값)
     */
    public List<ExposureFinding> certainNumbers(Map<String, String> fields, Set<String> allowed) {
        return detect(fields, allowed).stream()
                .filter(finding -> finding.grade() == ExposureGrade.CERTAIN && finding.kind() != ExposureKind.PHONE
                        && finding.kind() != ExposureKind.EMAIL)
                .toList();
    }

    /**
     * 한 자리를 본다.
     *
     * @param field
     *            자리 이름(결과에 그대로 싣는다)
     * @param text
     *            글(HTML이어도 된다)
     * @param allowed
     *            허용 값({@link #allowKey}로 만든 값)
     */
    public List<ExposureFinding> detect(String field, String text, Set<String> allowed) {
        if (text.isBlank()) {
            return List.of();
        }
        String plain = PersonalDataPatterns.normalizeLines(text);
        List<Hit> hits = new ArrayList<>();
        List<PersonalDataPatterns.Match> matches = patterns.locate(plain);
        int[] starts = starts(matches);
        for (PersonalDataPatterns.Match match : matches) {
            String value = plain.substring(match.start(), match.end());
            if (excluded(value, match.kind() == PersonalDataKind.CARD_NUMBER, allowed)) {
                continue;
            }
            Hit hit = judge(match.kind(), plain, match.start(), match.end(), value);
            if (hit != null) {
                hits.add(hit);
            }
        }
        Matcher account = ACCOUNT.matcher(plain);
        while (account.find()) {
            if (overlaps(matches, starts, account.start(), account.end())) {
                continue;
            }
            String value = account.group();
            int length = digits(value).length();
            if (length < 10 || length > 14 || excluded(value, false, allowed)) {
                continue;
            }
            Hit hit = judgeAccount(plain, account.start(), account.end(), length);
            if (hit != null) {
                hits.add(hit);
            }
        }
        return summarize(field, plain, hits);
    }

    private @Nullable Hit judge(PersonalDataKind kind, String plain, int start, int end, String value) {
        String window = window(plain, start, end);
        return switch (kind) {
            case RESIDENT_NUMBER, FOREIGNER_NUMBER -> judgeRegistration(kind, start, value, window);
            case CARD_NUMBER -> new Hit(ExposureKind.CARD_NUMBER, cardIssuerKnown(digits(value))
                    ? ExposureGrade.CERTAIN
                    : ExposureGrade.SUSPECT, start);
            case PASSPORT_NUMBER -> containsAny(window, PASSPORT_WORDS)
                    ? new Hit(ExposureKind.PASSPORT_NUMBER, ExposureGrade.CERTAIN, start)
                    : null;
            case DRIVER_LICENSE -> {
                int region = Integer.parseInt(value.substring(0, 2));
                yield region >= 11 && region <= 28 && containsAny(window, LICENSE_WORDS)
                        ? new Hit(ExposureKind.DRIVER_LICENSE, ExposureGrade.CERTAIN, start)
                        : null;
            }
            case PHONE -> new Hit(ExposureKind.PHONE, ExposureGrade.SUSPECT, start);
            case EMAIL -> new Hit(ExposureKind.EMAIL, ExposureGrade.SUSPECT, start);
        };
    }

    private @Nullable Hit judgeRegistration(PersonalDataKind kind, int start, String value, String window) {
        String number = digits(value);
        if (number.length() != 13 || !validBirthDate(number)) {
            return null;
        }
        ExposureKind exposureKind = kind == PersonalDataKind.RESIDENT_NUMBER
                ? ExposureKind.RESIDENT_NUMBER
                : ExposureKind.FOREIGNER_NUMBER;
        // 붙임표 옆에 공백이 있으면 날짜와 금액을 줄표로 이은 글일 수 있어, 붙임표만으로 확실하다고 보지 않는다
        boolean hyphenated = value.length() == 14 && value.charAt(6) == '-';
        boolean certain = hyphenated || containsAny(window, RESIDENT_WORDS) || checkDigitValid(number,
                exposureKind);
        return new Hit(exposureKind, certain ? ExposureGrade.CERTAIN : ExposureGrade.SUSPECT, start);
    }

    private @Nullable Hit judgeAccount(String plain, int start, int end, int length) {
        String window = window(plain, start, end);
        boolean bankMatches = false;
        boolean bankNamed = false;
        for (Map.Entry<String, Set<Integer>> bank : BANK_DIGITS.entrySet()) {
            if (window.contains(bank.getKey())) {
                bankNamed = true;
                if (bank.getValue()
                        .contains(length)) {
                    bankMatches = true;
                }
            }
        }
        if (!bankNamed && !containsAny(window, ACCOUNT_WORDS)) {
            return null;
        }
        return new Hit(ExposureKind.ACCOUNT_NUMBER, bankMatches ? ExposureGrade.CERTAIN : ExposureGrade.SUSPECT,
                start);
    }

    private static List<ExposureFinding> summarize(String field, String plain, List<Hit> hits) {
        int[] lineStarts = lineStarts(plain);
        Map<ExposureKind, List<Hit>> byKind = new EnumMap<>(ExposureKind.class);
        for (Hit hit : hits) {
            byKind.computeIfAbsent(hit.kind(), key -> new ArrayList<>())
                    .add(hit);
        }
        List<ExposureFinding> findings = new ArrayList<>();
        for (Map.Entry<ExposureKind, List<Hit>> entry : byKind.entrySet()) {
            ExposureKind kind = entry.getKey();
            Set<Integer> lines = new HashSet<>();
            for (Hit hit : entry.getValue()) {
                lines.add(lineOf(lineStarts, hit.start()));
            }
            boolean list = lines.size() >= LIST_MIN_ROWS;
            boolean contact = kind == ExposureKind.PHONE || kind == ExposureKind.EMAIL;
            if (contact && !list) {
                continue;
            }
            Map<ExposureGrade, Integer> counts = new LinkedHashMap<>();
            for (Hit hit : entry.getValue()) {
                ExposureGrade grade = contact
                        ? ExposureGrade.SUSPECT
                        : list ? ExposureGrade.CERTAIN : hit.grade();
                counts.merge(grade, 1, Integer::sum);
            }
            for (Map.Entry<ExposureGrade, Integer> count : counts.entrySet()) {
                findings.add(new ExposureFinding(field, kind, count.getKey(), count.getValue(), list));
            }
        }
        findings.sort(Comparator.comparing(ExposureFinding::kind)
                .thenComparing(ExposureFinding::grade));
        return findings;
    }

    /** 줄마다의 시작 위치(첫 줄은 0). */
    private static int[] lineStarts(String plain) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int index = plain.indexOf('\n'); index >= 0; index = plain.indexOf('\n', index + 1)) {
            starts.add(index + 1);
        }
        return starts.stream()
                .mapToInt(Integer::intValue)
                .toArray();
    }

    /** 위치가 든 줄의 번호(이진 탐색). */
    private static int lineOf(int[] lineStarts, int position) {
        int found = Arrays.binarySearch(lineStarts, position);
        return found >= 0 ? found : -found - 2;
    }

    private boolean validBirthDate(String number) {
        int gender = number.charAt(6) - '0';
        if (gender < 1 || gender > 8) {
            return false;
        }
        int century = gender == 1 || gender == 2 || gender == 5 || gender == 6 ? 1900 : 2000;
        try {
            LocalDate birth = LocalDate.of(century + Integer.parseInt(number.substring(0, 2)),
                    Integer.parseInt(number.substring(2, 4)), Integer.parseInt(number.substring(4, 6)));
            return !birth.isAfter(LocalDate.now(clock.withZone(KOREA)));
        } catch (DateTimeException e) {
            return false;
        }
    }

    /**
     * 2020년 10월 전에 준 번호의 검증숫자. 주민등록번호는 (11 − 합 mod 11) mod 10, 외국인등록번호는 (13 − 합 mod 11) mod 10이다. 맞으면 등급만 올린다.
     */
    private static boolean checkDigitValid(String number, ExposureKind kind) {
        int sum = 0;
        for (int index = 0; index < RESIDENT_WEIGHTS.length; index++) {
            sum += (number.charAt(index) - '0') * RESIDENT_WEIGHTS[index];
        }
        int base = kind == ExposureKind.RESIDENT_NUMBER ? 11 : 13;
        int expected = (base - sum % 11) % 10;
        return expected == number.charAt(12) - '0';
    }

    private static boolean cardIssuerKnown(String number) {
        for (long[] range : CARD_PREFIXES) {
            int length = Long.toString(range[0])
                    .length();
            if (number.length() < length) {
                continue;
            }
            long prefix = Long.parseLong(number.substring(0, length));
            if (prefix >= range[0] && prefix <= range[1]) {
                return true;
            }
        }
        return false;
    }

    private boolean excluded(String value, boolean card, Set<String> allowed) {
        if (!allowed.isEmpty() && allowed.contains(allowKey(value))) {
            return true;
        }
        if (value.indexOf('@') >= 0) {
            return false;
        }
        String number = digits(value);
        if (number.isEmpty()) {
            return false;
        }
        if (card && TEST_CARDS.contains(number)) {
            return true;
        }
        if (number.chars()
                .distinct()
                .count() == 1 || sequential(number)) {
            return true;
        }
        boolean allGroupsSequential = true;
        int groups = 0;
        for (String group : GROUP_SEPARATOR.splitAsStream(value.strip())
                .toList()) {
            String groupDigits = digits(group);
            if (groupDigits.length() < 2) {
                continue;
            }
            groups++;
            if (!sequential(groupDigits) && groupDigits.chars()
                    .distinct()
                    .count() != 1) {
                allGroupsSequential = false;
            }
        }
        return groups > 1 && allGroupsSequential;
    }

    /** 1씩 오르거나 내리는 숫자(9 다음 0을 이어 본다). */
    private static boolean sequential(String number) {
        if (number.length() < 3) {
            return false;
        }
        int step = Math.floorMod(number.charAt(1) - number.charAt(0), 10);
        if (step != 1 && step != 9) {
            return false;
        }
        for (int index = 2; index < number.length(); index++) {
            if (Math.floorMod(number.charAt(index) - number.charAt(index - 1), 10) != step) {
                return false;
            }
        }
        return true;
    }

    private static int[] starts(List<PersonalDataPatterns.Match> matches) {
        int[] starts = new int[matches.size()];
        for (int index = 0; index < starts.length; index++) {
            starts[index] = matches.get(index)
                    .start();
        }
        return starts;
    }

    /** 자리들(시작 위치로 정렬되고 서로 겹치지 않는다)과 겹치는지: 시작이 {@code end} 앞인 마지막 자리 하나만 보면 된다. */
    private static boolean overlaps(List<PersonalDataPatterns.Match> matches, int[] starts, int start, int end) {
        int found = Arrays.binarySearch(starts, end);
        int last = (found >= 0 ? found : -found - 1) - 1;
        return last >= 0 && matches.get(last)
                .end() > start;
    }

    private static String window(String plain, int start, int end) {
        return plain.substring(Math.max(0, start - CONTEXT_CHARS), Math.min(plain.length(), end + CONTEXT_CHARS))
                .toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String window, List<String> words) {
        for (String word : words) {
            if (window.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static String digits(String value) {
        StringBuilder digits = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character >= '0' && character <= '9') {
                digits.append(character);
            }
        }
        return digits.toString();
    }

    private static Map<String, Set<Integer>> bankDigits() {
        Map<String, Set<Integer>> banks = new LinkedHashMap<>();
        banks.put("국민은행", Set.of(12, 14));
        banks.put("kb국민", Set.of(12, 14));
        banks.put("신한", Set.of(11, 12));
        banks.put("우리은행", Set.of(13));
        banks.put("하나은행", Set.of(14));
        banks.put("농협", Set.of(11, 12, 13, 14));
        banks.put("기업은행", Set.of(12, 14));
        banks.put("ibk", Set.of(12, 14));
        banks.put("카카오뱅크", Set.of(13));
        banks.put("토스뱅크", Set.of(12));
        banks.put("케이뱅크", Set.of(12));
        banks.put("새마을금고", Set.of(13));
        banks.put("우체국", Set.of(14));
        banks.put("수협", Set.of(11, 12));
        banks.put("신협", Set.of(13));
        banks.put("sc제일", Set.of(11));
        banks.put("부산은행", Set.of(12, 13));
        banks.put("경남은행", Set.of(12, 13));
        banks.put("광주은행", Set.of(12, 13));
        banks.put("대구은행", Set.of(11, 12));
        banks.put("im뱅크", Set.of(11, 12));
        banks.put("전북은행", Set.of(12, 13));
        return Map.copyOf(banks);
    }

    private record Hit(ExposureKind kind, ExposureGrade grade, int start) {
    }
}
