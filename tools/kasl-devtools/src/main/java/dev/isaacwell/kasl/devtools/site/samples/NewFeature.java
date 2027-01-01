package dev.isaacwell.kasl.devtools.site.samples;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.SiteQuestions;

/**
 * 유형의 견본을 새 기능으로 옮기는 계산(파일을 쓰지 않는다). 견본의 이름이 나타나는 형태를 모두 새 이름의 같은 형태로 바꾼다:
 * <ol>
 * <li>클래스·타입 {@code ExamplePost} → {@code StaffMember}
 * <li>변수·함수 {@code examplePost} → {@code staffMember}
 * <li>기능 이름·문구 키·주소·폴더 {@code example-post} → {@code staff-member}({@code site.example-post.title},
 * {@code /example-posts})
 * <li>테이블·제약 {@code example_post} → {@code staff_member}
 * <li>상수 {@code EXAMPLE_POST} → {@code STAFF_MEMBER}({@code EXAMPLE_POSTS_PATH})
 * <li>자바 패키지 {@code org.example.demo.examplepost} → {@code <사이트 패키지>.staffmember}(경로도), 시작 클래스 {@code DemoApplication}
 * → 사이트의 시작 클래스
 * <li>스키마 변경 파일 {@code db/example-post/V1__example_post.sql} → {@code db/site/V<사이트의 다음 번호>__staff_member.sql}
 * </ol>
 * 주석의 "견본 게시물"은 "게시물"로 바꾼다. 견본의 문구({@link FeatureType#sampleTexts()})는 바꾸지 않고 남은 파일을 알린다. 복수형은 견본의 형태 뒤에 붙은 {@code s}가
 * 그대로 남는다({@code example-posts} → {@code staff-members}).
 */
public final class NewFeature {

    /** 데모 사이트의 패키지와 시작 클래스. */
    static final String DEMO_PACKAGE = "org.example.demo";
    static final String DEMO_APPLICATION = "DemoApplication";
    /** 화면 테스트가 함께 쓰는 도우미. 사이트에 없을 때만 복사한다(기능의 이름이 없다). */
    static final String FIXTURES = "frontend/test/fixtures.tsx";

    private static final Pattern JAVA_IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?[\\w.]+\\.(\\w+)\\s*;",
            Pattern.MULTILINE);
    private static final Pattern TS_NAMED_IMPORT = Pattern
            .compile("\\bimport\\s+(?:type\\s+)?(?:\\w+\\s*,\\s*)?\\{([^}]*)\\}\\s*from\\b");
    private static final Pattern TS_DEFAULT_IMPORT = Pattern
            .compile("\\bimport\\s+(?:type\\s+)?(\\w+)\\s*(?:,|from\\b)");

    private static final Pattern LEFTOVER = Pattern.compile("(?i)example(?![.](org|com|net)\\b)|견본");

    /** 견본의 주석이 자기를 부르는 말의 앞머리("견본 게시물의 조회", "Sample posts"). 새 기능에서는 견본이 아니므로 뗀다. */
    private static final Pattern SAMPLE_PREFIX = Pattern.compile("견본 (?=게시물|정렬|페이지)|(?<=^# )Sample (?=\\w)",
            Pattern.MULTILINE);

    /**
     * 할 일.
     *
     * @param files
     *            만들 파일(사이트 루트에 대한 경로 → 내용, 경로 순서는 견본 순)
     * @param migration
     *            새 스키마 변경 파일의 경로
     * @param sitePatterns
     *            새 기능이 맡는 공개 주소의 패턴
     * @param notes
     *            알릴 것(뺀 파일, 바꾼 기본값, 남은 견본 이름과 글)
     */
    public record Plan(Map<String, String> files, String migration, List<String> sitePatterns, List<String> notes) {

        public Plan {
            files = Collections.unmodifiableMap(new LinkedHashMap<>(files));
            sitePatterns = List.copyOf(sitePatterns);
            notes = List.copyOf(notes);
        }
    }

    private NewFeature() {
    }

    /** 견본 기능의 소스(백엔드 패키지와 테스트, 프론트 기능 폴더와 화면 테스트)인가. 문구 파일과 스키마 변경 파일은 따로 고른다. */
    static boolean isSampleSource(String path, FeatureNames sample) {
        String demoPath = DEMO_PACKAGE.replace('.', '/');
        return path.startsWith("backend/src/main/java/" + demoPath + "/" + sample.flat() + "/")
                || path.startsWith("backend/src/test/java/" + demoPath + "/" + sample.flat() + "/")
                || path.startsWith("frontend/src/features/" + sample.kebab() + "/")
                || path.equals("frontend/test/" + sample.kebab() + ".test.tsx");
    }

    /** 그 유형의 견본이 가져오는(import) 단순 이름들(모든 파일). */
    static Set<String> importedNames(SampleBundle bundle, FeatureType type) {
        Set<String> names = new TreeSet<>();
        for (Map.Entry<String, String> file : sampleSources(bundle, type).entrySet()) {
            names.addAll(importedNames(file.getValue()));
        }
        return names;
    }

    private static Map<String, String> sampleSources(SampleBundle bundle, FeatureType type) {
        Map<String, String> sources = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : bundle.files()
                .entrySet()) {
            String path = entry.getKey();
            if (isSampleSource(path, type.sample()) && (path.endsWith(".java") || path.endsWith(".ts")
                    || path.endsWith(".tsx"))) {
                sources.put(path, new String(entry.getValue(), StandardCharsets.UTF_8));
            }
        }
        return sources;
    }

    /**
     * 한 소스 파일이 가져오는 단순 이름: 자바의 {@code import a.b.Page;}와 타입스크립트의 {@code import { Page, type Tags as T } from …},
     * {@code import Owner from …}.
     */
    static Set<String> importedNames(String text) {
        Set<String> names = new TreeSet<>();
        Matcher java = JAVA_IMPORT.matcher(text);
        while (java.find()) {
            names.add(java.group(1));
        }
        Matcher braces = TS_NAMED_IMPORT.matcher(text);
        while (braces.find()) {
            for (String part : braces.group(1)
                    .split(",", -1)) {
                String name = part.strip()
                        .replaceFirst("^type\\s+", "");
                int alias = name.indexOf(" as ");
                if (alias >= 0) {
                    name = name.substring(alias + " as ".length())
                            .strip();
                }
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
        }
        Matcher defaults = TS_DEFAULT_IMPORT.matcher(text);
        while (defaults.find()) {
            names.add(defaults.group(1));
        }
        return names;
    }

    /**
     * KASL 선택 모듈의 공개 화면이 쓰는 주소의 첫 구간(게시판 {@code /boards}, 저작권 신고 {@code /copyright}, 댓글 메일의 {@code /comment-delete}·
     * {@code /comment-notice-off}, 회원 {@code /member/…}·{@code /terms}). 코어와 템플릿의 공개 주소는
     * {@link SiteQuestions#RESERVED_ADMIN_PATHS}에 있다. KASL 저장소의 {@code NewFeaturePathsTest}가 코어 프론트 패키지의 공개 주소
     * 상수({@code export const …_PATH = '/…'})가 두 목록에 모두 들었는지 본다.
     */
    public static final List<String> MODULE_PUBLIC_PATHS = List.of("boards", "copyright", "comment-delete",
            "comment-email-remove", "comment-notice-off", "comment-post-notice-off", "member",
            "orders", "terms");

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][\\w$]*");

    /**
     * 새 기능 이름을 쓸 수 없는 이유. 쓸 수 있으면 null이다.
     * <ul>
     * <li>견본 파일에서 견본 이름이 든 식별자({@code ExamplePageRequest}, {@code examplePostPath} 등)를 새 이름으로 바꾼 것이, 그 파일이 가져오는(import)
     * 다른 이름과 같아진다(바꾼 코드가 컴파일되지 않는다. 예: {@code body}의 {@code BodyRequest})
     * <li>공개 주소의 첫 구간이 코어·템플릿·선택 모듈의 공개 주소나 사이트 언어의 접두어({@code /en})와 같다
     * </ul>
     *
     * @param locales
     *            사이트가 켠 언어(언어마다 {@code /<언어>} 접두어가 생긴다)
     */
    static @Nullable String unavailable(SampleBundle bundle, FeatureType type, FeatureNames names,
            List<String> locales) {
        FeatureNames sample = type.sample();
        for (Map.Entry<String, String> file : sampleSources(bundle, type).entrySet()) {
            Set<String> fixedImports = new TreeSet<>();
            for (String imported : importedNames(file.getValue())) {
                if (renameForms(imported, sample, names).equals(imported)) {
                    fixedImports.add(imported);
                }
            }
            Matcher identifier = IDENTIFIER.matcher(file.getValue());
            while (identifier.find()) {
                String before = identifier.group();
                String after = renameForms(before, sample, names);
                if (!after.equals(before) && fixedImports.contains(after)) {
                    return "샘플의 " + before + "이(가) " + after + "(으)로 변경되어 그 파일이 가져오는 이름과 겹쳐 컴파일되지 않습니다("
                            + file.getKey() + "). 다른 이름을 사용하세요: " + names.kebab();
                }
            }
        }
        String path = type.sitePatterns()
                .getFirst()
                .substring(1)
                .replace(sample.kebab(), names.kebab());
        if (SiteQuestions.RESERVED_ADMIN_PATHS.contains(path) || MODULE_PUBLIC_PATHS.contains(path)) {
            return "공개 주소 /" + path + "는 사이트나 KASL 모듈이 이미 사용하는 주소입니다. 다른 이름을 사용하세요: " + names.kebab();
        }
        for (String locale : locales) {
            if (locale.equalsIgnoreCase(path)) {
                return "공개 주소 /" + path + "는 언어 접두어와 같습니다. 다른 이름을 사용하세요: " + names.kebab();
            }
        }
        return null;
    }

    /**
     * 견본에서 새 기능의 파일을 만든다.
     *
     * @param hasFixtures
     *            사이트에 {@link #FIXTURES}가 이미 있는가
     */
    public static Plan plan(SampleBundle bundle, FeatureType type, FeatureNames names, SiteInfo site,
            boolean hasFixtures) {
        FeatureNames sample = type.sample();
        String demoPath = DEMO_PACKAGE.replace('.', '/');
        String sitePath = site.packageName()
                .replace('.', '/');
        String migration = "backend/src/main/resources/db/" + sample.kebab() + "/V1__" + sample.snake() + ".sql";
        Pattern messages = Pattern.compile(
                "backend/src/main/resources/messages/site/" + Pattern.quote(sample.kebab())
                        + "(?:_([A-Za-z-]+))?\\.properties");
        Map<String, String> files = new LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        List<String> withSampleTexts = new ArrayList<>();
        String migrationPath = SiteInfo.MIGRATIONS + "/V" + site.nextMigration() + "__" + names.snake() + ".sql";
        for (Map.Entry<String, byte[]> entry : bundle.files()
                .entrySet()) {
            String path = entry.getKey();
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            boolean selected = isSampleSource(path, sample);
            String target = null;
            if (path.equals(migration)) {
                target = migrationPath;
            } else {
                Matcher message = messages.matcher(path);
                if (message.matches()) {
                    String locale = message.group(1);
                    if (locale != null && !site.locales()
                            .contains(locale)) {
                        notes.add("사용하지 않는 언어(" + locale + ")의 문구 파일은 복사하지 않았습니다: " + fileName);
                        continue;
                    }
                    selected = true;
                }
            }
            if (!selected && target == null) {
                continue;
            }
            if (type.commentFiles()
                    .contains(fileName) && !site.comment()) {
                notes.add("댓글 모듈(kasl-comment)을 사용하지 않아 댓글 연결을 복사하지 않았습니다: " + fileName);
                continue;
            }
            if (target == null) {
                target = rename(path.replace(demoPath + "/", sitePath + "/"), sample, names, site);
            }
            String original = new String(entry.getValue(), StandardCharsets.UTF_8);
            // 이름을 바꾸기 전의 글에서 본다: 새 기능의 이름이 견본의 글과 같아도(greeting) 클래스 이름을 견본의 글로 세지 않는다
            if (type.sampleTexts()
                    .stream()
                    .anyMatch(original::contains)) {
                withSampleTexts.add(target);
            }
            String text = SAMPLE_PREFIX.matcher(rename(original, sample, names, site))
                    .replaceAll("");
            if (type.commentFiles()
                    .contains(fileName) && !site.member() && text.contains("CommentAudience.BOTH")) {
                text = text.replace("CommentAudience.BOTH", "CommentAudience.GUESTS");
                notes.add("회원 모듈(kasl-member)을 사용하지 않아 댓글의 기본값을 비회원만(GUESTS)으로 변경했습니다: " + target);
            }
            files.put(target, text);
        }
        if (files.isEmpty()) {
            throw new IllegalStateException("샘플에 " + sample.kebab() + "의 파일이 없습니다");
        }
        if (!hasFixtures) {
            byte[] fixtures = bundle.files()
                    .get(FIXTURES);
            if (fixtures != null) {
                files.put(FIXTURES, new String(fixtures, StandardCharsets.UTF_8));
            }
        }
        for (Map.Entry<String, String> file : files.entrySet()) {
            if (file.getKey()
                    .equals(FIXTURES)) {
                continue;
            }
            String[] lines = file.getValue()
                    .split("\n", -1);
            for (int index = 0; index < lines.length; index++) {
                // 사이트 패키지에 example이 들어 있어도(org.example.…) 견본의 이름으로 보지 않는다
                if (LEFTOVER.matcher(lines[index].replace(site.packageName(), ""))
                        .find()) {
                    notes.add("샘플의 이름이 남았습니다(수정하세요): " + file.getKey() + ":" + (index + 1));
                }
            }
        }
        if (!withSampleTexts.isEmpty()) {
            notes.add("샘플의 글이 남았습니다(" + String.join(", ", type.sampleTexts()) + "). 기능에 맞게 수정하세요: " + String.join(", ",
                    withSampleTexts));
        }
        String sampleFields = type.sampleFieldsNote();
        if (sampleFields != null) {
            notes.add(sampleFields);
        }
        List<String> patterns = new ArrayList<>();
        for (String pattern : type.sitePatterns()) {
            patterns.add(rename(pattern, sample, names, site));
        }
        return new Plan(files, migrationPath, patterns, notes);
    }

    /** 글(파일 내용이나 경로)에서 견본의 이름과 데모의 패키지·시작 클래스를 바꾼다. */
    static String rename(String text, FeatureNames from, FeatureNames to, SiteInfo site) {
        String moved = text.replace(DEMO_PACKAGE + ".", site.packageName() + ".")
                .replace(DEMO_APPLICATION, site.application());
        return renameForms(moved, from, to);
    }

    /** 견본 이름의 여섯 형태만 바꾼다(패키지·시작 클래스는 그대로). */
    static String renameForms(String moved, FeatureNames from, FeatureNames to) {
        Map<String, String> forms = new LinkedHashMap<>();
        forms.put(from.pascal(), to.pascal());
        forms.put(from.camel(), to.camel());
        forms.put(from.flat(), to.flat());
        forms.put(from.kebab(), to.kebab());
        forms.put(from.snake(), to.snake());
        forms.put(from.screaming(), to.screaming());
        StringBuilder alternation = new StringBuilder();
        for (String form : forms.keySet()) {
            if (!alternation.isEmpty()) {
                alternation.append('|');
            }
            alternation.append(Pattern.quote(form));
        }
        Matcher matcher = Pattern.compile(alternation.toString())
                .matcher(moved);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String replacement = forms.get(matcher.group());
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement == null
                    ? matcher.group()
                    : replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
