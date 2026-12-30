package dev.isaacwell.kasl.newsite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 사이트의 Java 패키지: 본 사이트 도메인에서 만들고 검증한다.
 *
 * <p>
 * 패키지는 묻지 않는다. Java 언어 명세 6.1의 "도메인 이름에서 패키지 이름 만들기"를 따라 도메인을 뒤집는다({@link #fromDomain}). 사람이
 * {@code --set package_name=…}으로 준 값은 바꾸지 않고 검증만 한다({@link #packageError}). 만든 값도 같은 검증을 거친다.
 */
public final class SitePackages {

    /** 패키지 이름의 최대 길이. */
    public static final int MAX_LENGTH = 100;

    /**
     * 패키지의 낱말로 쓸 수 없는 Java 낱말: 키워드({@code const}·{@code goto}·{@code _} 포함), 리터럴, 형 이름으로 못 쓰는 제한된 이름. YAML이 참·거짓으로 읽는
     * 낱말({@code yes}·{@code no}·{@code on}·{@code off})은 넣지 않는다: 패키지는 YAML에 들어가지 않는다.
     */
    public static final Set<String> JAVA_RESERVED_WORDS = Set.of("_", "abstract", "assert", "boolean", "break", "byte",
            "case", "catch", "char", "class", "const", "continue", "default", "do", "double", "else", "enum", "extends",
            "false", "final", "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "null", "package", "permits", "private", "protected", "public",
            "record", "return", "sealed", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "true", "try", "var", "void", "volatile", "while", "yield");

    /** Windows가 장치 이름으로 쓰는 낱말. 패키지의 낱말은 폴더 이름이 되므로 Windows에서 폴더를 만들 수 없다. */
    public static final Set<String> WINDOWS_DEVICE_NAMES = windowsDeviceNames();

    /**
     * 사이트가 쓸 수 없는 패키지(이것이거나 이것으로 시작). KASL 자신의 패키지를 쓰면 사이트 코드가 KASL 코드로 보여, 공개 주소 등록 같은 보안 장치의 패키지 검사(앱의
     * {@code PublicEndpointRegistry.ALLOWED_PACKAGE})를 통과하게 된다. {@code java}는 JVM이 클래스를 두지 못하게 막고, {@code javax}는 Java
     * 표준 확장 API다.
     */
    public static final List<String> FORBIDDEN_PREFIXES = List.of("dev.isaacwell.kasl", "java", "javax");

    /** 등록할 수 없는 개발용 도메인의 끝 세그먼트(RFC 2606·6761이 예약한 이름과 사설망에서 흔히 쓰는 이름). */
    static final Set<String> DEVELOPMENT_TLDS = Set.of("test", "example", "invalid", "localhost", "local", "internal",
            "lan", "localdomain");

    private static final Pattern PACKAGE_PATTERN = Pattern.compile("[a-z_][a-z0-9_]*(\\.[a-z_][a-z0-9_]*)*");

    private SitePackages() {
    }

    /**
     * 도메인에서 만든 패키지.
     *
     * @param notices
     *            사람에게 보일 안내. 첫 줄이 만든 패키지이고, 확인할 것이 있으면 다음 줄에 있다
     */
    public record Derived(String packageName, List<String> notices) {

        public Derived {
            notices = List.copyOf(notices);
        }

        /** 명령줄에 보일 안내: 확인할 것이 있으면 패키지를 직접 주는 방법을 더한다. */
        List<String> commandNotices() {
            if (notices.size() < 2) {
                return notices;
            }
            List<String> lines = new ArrayList<>(notices);
            lines.add(lines.removeLast() + ". 다른 패키지를 사용하려면 --set " + SiteQuestions.PACKAGE_NAME
                    + "=…(예: kr.or.example)으로 주세요");
            return lines;
        }
    }

    /**
     * 패키지 이름을 검증한다.
     *
     * @param singleSegment
     *            낱말 하나({@code church})도 받는가. 생성기는 받지 않고, 이미 있는 사이트의 {@code group}을 읽을 때는 받는다
     * @return 오류 문구. 맞으면 null
     */
    public static @Nullable String packageError(String name, boolean singleSegment) {
        if (name.length() > MAX_LENGTH || !PACKAGE_PATTERN.matcher(name)
                .matches() || (!singleSegment && name.indexOf('.') < 0)) {
            return "패키지 이름 형식이 아닙니다: 소문자·숫자·_로 된 단어(숫자로 시작하지 않음)를 점으로 연결합니다"
                    + (singleSegment ? "" : "(단어 둘 이상)") + " (예: kr.or.example. " + MAX_LENGTH + "자까지)";
        }
        for (String part : name.split("\\.", -1)) {
            if (JAVA_RESERVED_WORDS.contains(part)) {
                return "패키지 이름에는 Java에서 특별한 뜻으로 사용하는 단어(class, true, null 등)를 사용할 수 없습니다. 다른 이름을 입력하세요: " + part;
            }
            if (WINDOWS_DEVICE_NAMES.contains(part)) {
                return "패키지 이름에는 Windows의 장치 이름(con, prn, aux, nul, com1~9, lpt1~9)을 사용할 수 없습니다(그 이름의 폴더를 만들 수 없습니다): "
                        + part;
            }
        }
        for (String prefix : FORBIDDEN_PREFIXES) {
            if (name.equals(prefix) || name.startsWith(prefix + ".")) {
                return prefix + "(으)로 시작하는 패키지는 사용할 수 없습니다 (" + String.join(", ", FORBIDDEN_PREFIXES)
                        + ": 프레임워크와 Java 표준의 패키지)";
            }
        }
        return null;
    }

    /**
     * 개발용 도메인인가: 세그먼트 가운데 {@code example}이 있거나(질문의 예 {@code example.or.kr},
     * {@code example.com}·{@code .net}·{@code .org}), 끝 세그먼트가 {@link #DEVELOPMENT_TLDS}이거나, {@code home.arpa}로 끝난다.
     */
    public static boolean isDevelopmentDomain(String domain) {
        List<String> parts = Arrays.asList(domain.toLowerCase(Locale.ROOT)
                .split("\\.", -1));
        return parts.contains("example") || DEVELOPMENT_TLDS.contains(parts.getLast()) || (parts.size() >= 2
                && parts.get(parts.size() - 2)
                        .equals("home")
                && parts.getLast()
                        .equals("arpa"));
    }

    /**
     * 본 사이트 도메인에서 패키지를 만든다.
     *
     * <ul>
     * <li>맨 앞 {@code www} 하나를 빼고(남는 세그먼트가 둘 이상일 때) 세그먼트를 뒤집는다.
     * <li>세그먼트의 {@code -}는 {@code _}로 바꾼다. 숫자로 시작하면 앞에, 자바 예약어나 Windows 장치 이름이면 뒤에 {@code _}를 붙인다.
     * <li>개발용 도메인이면({@link #isDevelopmentDomain}) 끝에 사이트 코드를 덧붙인다. 끝 세그먼트가 이미 사이트 코드면 덧붙이지 않는다.
     * </ul>
     *
     * @param domain
     *            검증한 본 사이트 도메인
     * @param siteCode
     *            검증한 사이트 코드
     * @throws NewSiteException
     *             만들 수 없을 때({@link NewSiteException#INVALID}): IP 주소 모양, 결과가 검증({@link #packageError})에 걸림
     */
    public static Derived fromDomain(String domain, String siteCode) {
        String error = domainError(domain, siteCode);
        if (error != null) {
            throw NewSiteException.invalid(SiteQuestions.SITE_DOMAIN + ": " + error + ". --set "
                    + SiteQuestions.PACKAGE_NAME + "=…(예: kr.or.example)으로 패키지를 주세요");
        }
        String packageName = derive(domain, siteCode);
        List<String> notices = new ArrayList<>();
        notices.add("Java 패키지: " + packageName + " (도메인에서 만들었습니다)");
        if (isDevelopmentDomain(domain)) {
            notices.add("주의: 개발용 도메인에서 패키지를 만들었습니다. 패키지는 나중에 변경하기 어렵습니다(모든 Java 파일의 패키지와 폴더)."
                    + " 실제 도메인이 정해졌으면 그 도메인으로 다시 만드세요");
        } else if (Arrays.stream(domain.split("\\.", -1))
                .anyMatch(part -> part.startsWith("xn--"))) {
            notices.add("국제화 도메인(xn--…)은 그대로 옮겨 읽기 어려운 패키지가 됩니다");
        }
        return new Derived(packageName, notices);
    }

    /**
     * 도메인에서 패키지를 만들 수 없으면 그 까닭, 만들 수 있으면 null.
     *
     * @param domain
     *            검증한 본 사이트 도메인
     * @param siteCode
     *            검증한 사이트 코드
     */
    public static @Nullable String domainError(String domain, String siteCode) {
        if (domain.substring(domain.lastIndexOf('.') + 1)
                .matches("[0-9]+")) {
            return "IP 주소 모양의 도메인(" + domain + ")에서는 Java 패키지를 만들지 않습니다";
        }
        String packageName = derive(domain, siteCode);
        String error = packageError(packageName, false);
        return error == null
                ? null
                : "도메인(" + domain + ")에서 만든 Java 패키지(" + packageName + ")를 사용할 수 없습니다: " + error;
    }

    private static String derive(String domain, String siteCode) {
        List<String> parts = new ArrayList<>(Arrays.asList(domain.toLowerCase(Locale.ROOT)
                .split("\\.", -1)));
        if (parts.size() > 2 && parts.getFirst()
                .equals("www")) {
            parts.removeFirst();
        }
        boolean development = isDevelopmentDomain(String.join(".", parts));
        Collections.reverse(parts);
        List<String> segments = new ArrayList<>();
        for (String part : parts) {
            segments.add(segment(part));
        }
        String code = segment(siteCode);
        if (development && !segments.getLast()
                .equals(code)) {
            segments.add(code);
        }
        return String.join(".", segments);
    }

    /** 도메인 세그먼트 하나를 패키지 낱말로 바꾼다. */
    private static String segment(String part) {
        String word = part.toLowerCase(Locale.ROOT)
                .replace('-', '_');
        if (!word.isEmpty() && Character.isDigit(word.charAt(0))) {
            word = "_" + word;
        }
        if (JAVA_RESERVED_WORDS.contains(word) || WINDOWS_DEVICE_NAMES.contains(word)) {
            word = word + "_";
        }
        return word;
    }

    private static Set<String> windowsDeviceNames() {
        List<String> names = new ArrayList<>(List.of("con", "prn", "aux", "nul"));
        for (int number = 1; number <= 9; number++) {
            names.add("com" + number);
            names.add("lpt" + number);
        }
        return Set.copyOf(names);
    }
}
