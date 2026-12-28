package dev.isaacwell.kasl.repotools.overlaydemo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * 새 사이트 생성기로 만든 사이트에 데모 사이트의 견본 기능을 더한다. {@code test new-site --with-demo}(⑬)가 부르고, 따로 부르는 명령은 없다. 견본 기능을 더한 사이트도
 * 빌드·테스트가 통과하는지 보려는 것이라 레시피(docs/recipes/)와 new-feature 스킬이 안내하는 방식 그대로 한다. 파일만 고치고 빌드는 하지 않는다.
 *
 * <ul>
 * <li>백엔드: 견본 패키지(examplepost, exampleordered, examplepage, home, contact)와 그 테스트를 사이트 패키지로 복사하고 패키지 이름과 시작 클래스 이름을
 * 바꾼다. 견본마다의 스키마 변경 파일({@code V1})은 {@code ./kasl new feature}처럼 사이트의 순서(db/site의 V1~V3)로 옮긴다. 견본 등록
 * ({@code SampleMigrations})은 데모만 쓰므로 옮기지 않는다. 견본 기능의 문구 파일(messages/site/의 example-*, contact와 언어 변형)도 복사한다
 * <li>설정: 데모와 같게 언어 [ko, en], 공개 다크 모드 system-with-toggle (견본의 테스트와 화면이 두 언어를 쓴다. 진입 HTML의 color-scheme과 다크 토큰은 KASL 기본
 * 셸이 설정을 보고 정한다)
 * <li>선택 모듈(docs/recipes/modules.md): 기본 게시판과 댓글(견본 게시물에 댓글이 붙는다, {@code ExamplePostComments}). build.gradle.kts의 의존성
 * 주석을 풀고, site.ts의 {@code modules}에 {@code board()}·{@code moderation()}·{@code comment()}를 넣고(댓글이 데려오는 신고 모듈도 적어야
 * {@code checkKaslModules}가 통과한다), 데모의 게시판 테스트를 복사한다. 회원 모듈은 더하지 않으므로 견본 게시물의 댓글 기본값을 비회원만({@code GUESTS})으로 바꾼다: 데모의
 * {@code BOTH}는 회원 모듈이 없으면 앱이 시작하지 않는다
 * <li>권장 인프라를 쓰는 사이트({@code kaslInfra=recommended})는 deploy/site.conf의 MODULES에도 데려온 {@code moderation}까지
 * 적는다({@code ops check site-conf}가 비교하는 목록과 같다). site.conf가 없으면 아무것도 고치지 않고 멈춘다: MODULES에 없는 모듈은 운영에서 비밀 값이 연결되지 않는다.
 * {@code kaslInfra=none} 사이트에는 site.conf가 없다
 * <li>프론트: src/features/example-*, src/pages/contact, 첫 화면, 기능의 화면 테스트를 복사하고, 사이트 선언(src/site.ts)의 {@code features}·
 * {@code routes}·{@code menu}에 더한다. 기능의 관리자 쪽(admin/index.ts)과 문구 사전(messages.ts)은 폴더를 복사하면 함께 온다. 사이트
 * 사전(src/i18n.ts)에는 견본 기능의 사전을 가져와 {@code mergeMessages}에 더하고, 데모의 공통 사전에서 견본이 쓰는 공통 키(주 메뉴, 첫 화면, 문의하기)만 옮긴다(한국어와 영어).
 * KASL 기본 테스트(test/kasl.test.ts)의 {@code sitePatterns}에 견본의 주소를 적는다
 * </ul>
 *
 * 더하지 않는 것: 회원·AI 모듈과 그 견본(memberpost, 방문자 AI 화면), 데모의 사이트 배치(src/ui/SiteLayout.tsx), 가짜 백엔드(KASL 저장소 안에서만 통한다), E2E.
 * 등록 파일은 템플릿의 문구를 찾아 고친다. 템플릿이 바뀌어 그 문구가 없으면 멈추고 무엇을 찾지 못했는지 알린다(템플릿과 이 도구를 함께 고친다).
 */
public final class OverlayDemo {

    /** 생성기에서 기관 요청 서류를 지금 정하지 않은(later) 사이트의 설정 파일 두 줄. */
    static final String DOCUMENTS_LATER = """
                # request-documents-retention-months: <1~120>
                # request-documents-retention-reason: "<이유>"
            """;

    /** 견본 기능이 신고 모듈을 데려오므로 채우는 값(데모 설정과 같다). */
    static final String DOCUMENTS_CHOSEN = """
                request-documents-retention-months: 6
                request-documents-retention-reason: "요청에 따른 조치에 대한 이의와 분쟁에 답하기 위해"
            """;

    static final String DEMO_PACKAGE = "org.example.demo";
    static final List<String> BACKEND_FEATURES = List.of("examplepost", "exampleordered", "examplepage", "home",
            "contact");
    /** 사이트 공통 테스트 가운데 견본과 함께 가는 것: 첫 HTML 도우미, 문구 사전 검사. */
    static final List<String> BACKEND_TEST_FILES = List.of("DemoFirstHtml.java", "DemoMessagesTest.java");
    static final List<String> FRONTEND_FEATURES = List.of("example-post", "example-ordered", "example-page");
    /** 복사할 견본 기능의 문구 파일(messages/site/&lt;기능&gt;.properties와 언어 변형). */
    static final List<String> MESSAGE_FEATURES = List.of("example-post", "example-ordered", "example-page", "contact");
    static final List<String> FRONTEND_FILES = List.of("src/pages/contact/ContactPage.tsx",
            "src/pages/home/HomePage.tsx", "test/example-post.test.tsx", "test/example-ordered.test.tsx",
            "test/example-page.test.tsx", "test/fixtures.tsx");
    /** 데모의 공통 사전에서 옮기는 키(접두어). 그 밖의 키(회원 글 메뉴, 방문자 AI)는 옮기지 않는다. 기능의 키는 기능 폴더의 messages.ts에 있다. */
    static final List<String> I18N_PREFIXES = List.of("site.nav.examplePosts", "site.nav.exampleOrdered",
            "site.nav.examplePage", "site.nav.contact", "site.home.", "site.contact.");
    /** 견본 기능의 백엔드 {@code PublicPageProvider}가 맡는 패턴 (KASL 기본 테스트의 sitePatterns). */
    static final List<String> SITE_PATTERNS = List.of("/example-posts", "/example-posts/:id",
            "/example-posts/tags", "/example-posts/tags/:tag", "/example-ordered", "/example-page");
    /** 더하는 선택 모듈(site.ts의 {@code modules} 순서). 신고 모듈은 댓글 모듈이 백엔드에서 데려온다(빌드 파일에 적지 않는다). */
    static final List<String> MODULES = List.of("board", "moderation", "comment");
    /** 의존성 주석을 푸는 선택 모듈(템플릿의 build.gradle.kts에 주석으로 있다). */
    public static final List<String> BACKEND_MODULES = List.of("kasl-board", "kasl-comment");

    /** 사이트의 패키지: 생성기가 gradle.properties의 group에 적는다. */
    private static final Pattern PACKAGE_LINE = Pattern.compile("^group=(\\S+)\\s*$", Pattern.MULTILINE);
    /** 권장 인프라를 쓰는가: 생성기가 gradle.properties에 적는다. */
    private static final Pattern INFRA_LINE = Pattern.compile("^kaslInfra=(\\S+)\\s*$", Pattern.MULTILINE);
    /** 권장 인프라의 사이트 설정(새 사이트 생성기가 만든다). */
    static final String SITE_CONF = "deploy/site.conf";
    private static final Pattern ENTRY_START = Pattern.compile("^  '([^']+)':");

    private OverlayDemo() {
    }

    /** 견본 기능을 더하고 요약 한 줄을 돌려준다. */
    public static String overlay(Path site, Path demo) throws IOException {
        if (!Files.isRegularFile(site.resolve("frontend/src/site.ts")) || !Files.isRegularFile(site.resolve(
                "gradle.properties"))) {
            throw fail("새 사이트 생성기로 만든 사이트가 아닙니다(frontend/src/site.ts, gradle.properties가 없습니다): " + site);
        }
        String pkg = sitePackage(site);
        boolean recommendedInfra = recommendedInfra(site);
        Path siteConf = site.resolve(SITE_CONF);
        if (recommendedInfra && !Files.isRegularFile(siteConf)) {
            throw fail("권장 인프라 사이트(kaslInfra=recommended)인데 " + SITE_CONF
                    + "가 없습니다: 생성기가 만든 파일을 되살리세요(git restore " + SITE_CONF + "). 선택 모듈을 MODULES에 적어야 합니다");
        }
        int javaFiles = overlayBackend(demo, site, pkg);
        int keys = overlayFrontend(demo, site);
        if (recommendedInfra) {
            // 권장 인프라의 사이트 설정에 선택 모듈을 적는다 (modules.md "공통 순서" 6)
            replaceOnce(siteConf, "\nMODULES=\n", "\nMODULES=" + String.join(" ", MODULES) + "\n");
        }
        return "견본 기능을 얹었습니다: 백엔드 패키지 " + String.join(", ", BACKEND_FEATURES) + " (자바 파일 " + javaFiles + "개, " + pkg
                + "), 프론트 기능 " + String.join(", ", FRONTEND_FEATURES) + ", 사전 키 " + keys + "개, 선택 모듈 "
                + String.join(" ", MODULES)
                + (recommendedInfra ? " (" + SITE_CONF + "의 MODULES 포함)" : " (kaslInfra=none: " + SITE_CONF + " 없음)");
    }

    /** gradle.properties의 kaslInfra가 recommended인가. 없거나 모르는 값이면 멈춘다(사이트 빌드와 같다). */
    static boolean recommendedInfra(Path site) throws IOException {
        Matcher found = INFRA_LINE.matcher(read(site.resolve("gradle.properties")));
        String value = found.find() ? found.group(1) : "";
        return switch (value) {
            case "recommended" -> true;
            case "none" -> false;
            default -> throw fail("gradle.properties의 kaslInfra가 recommended도 none도 아닙니다: '" + value + "'");
        };
    }

    static DevToolException fail(String message) {
        return DevToolException.fail("overlay-demo: " + message);
    }

    /** 파일에서 {@code old}가 꼭 한 번 나와야 하고, 그것을 {@code replacement}로 바꾼다. */
    public static void replaceOnce(Path path, String old, String replacement) throws IOException {
        String text = read(path);
        int count = count(text, old);
        if (count != 1) {
            throw fail(path + "에서 고칠 자리를 찾지 못했습니다(한 번 있어야 하는 글자가 " + count + "번 나옵니다):\n" + old);
        }
        write(path, text.replace(old, replacement));
    }

    static int count(String text, String part) {
        int count = 0;
        int from = 0;
        while (true) {
            int found = text.indexOf(part, from);
            if (found < 0) {
                return count;
            }
            count++;
            from = found + part.length();
        }
    }

    static String sitePackage(Path site) throws IOException {
        Matcher found = PACKAGE_LINE.matcher(read(site.resolve("gradle.properties")));
        if (!found.find()) {
            throw fail("gradle.properties에 group(사이트 패키지)이 없습니다");
        }
        return found.group(1);
    }

    /** 자바 파일 하나를 사이트 패키지로 옮긴다: 패키지 이름과 시작 클래스 이름만 바꾼다. */
    private static void copyJava(Path source, Path target, String pkg) throws IOException {
        String text = read(source).replace(DEMO_PACKAGE, pkg)
                .replace("DemoApplication", "SiteApplication");
        Files.createDirectories(target.getParent());
        write(target, text);
    }

    private static Path packagePath(Path base, String pkg) {
        Path path = base;
        for (String part : pkg.split("\\.", -1)) {
            path = path.resolve(part);
        }
        return path;
    }

    private static int overlayBackend(Path demo, Path site, String pkg) throws IOException {
        int count = 0;
        for (String kind : List.of("main", "test")) {
            Path base = packagePath(demo.resolve("backend/src/" + kind + "/java"), DEMO_PACKAGE);
            Path targetBase = packagePath(site.resolve("backend/src/" + kind + "/java"), pkg);
            List<String> names = new ArrayList<>(BACKEND_FEATURES);
            if (kind.equals("test")) {
                names.add("board");
            }
            for (String feature : names) {
                for (Path source : javaFiles(base.resolve(feature))) {
                    copyJava(source, targetBase.resolve(feature)
                            .resolve(source.getFileName()
                                    .toString()),
                            pkg);
                    count++;
                }
            }
        }
        for (String name : BACKEND_TEST_FILES) {
            copyJava(packagePath(demo.resolve("backend/src/test/java"), DEMO_PACKAGE).resolve(name),
                    packagePath(site.resolve("backend/src/test/java"), pkg).resolve(name), pkg);
            count++;
        }
        // 댓글: 회원 모듈 없이 켜므로 견본 게시물의 기본값을 비회원 댓글만으로 바꾼다(회원 댓글을 받는 기본값은 앱이 거부한다)
        Path comments = packagePath(site.resolve("backend/src/main/java"), pkg).resolve(
                "examplepost/ExamplePostComments.java");
        replaceOnce(comments, "CommentAudience.BOTH,", "CommentAudience.GUESTS,");
        Path resources = site.resolve("backend/src/main/resources");
        // 스키마 변경: 견본마다 따로인 V1에 사이트에서는 이어지는 번호를 붙인다(새 사이트에는 아직 파일이 없어 V1부터)
        for (int i = 0; i < FRONTEND_FEATURES.size(); i++) {
            String feature = FRONTEND_FEATURES.get(i);
            String table = feature.replace('-', '_');
            Files.copy(demo.resolve("backend/src/main/resources/db/" + feature + "/V1__" + table + ".sql"),
                    resources.resolve("db/site/V" + (i + 1) + "__" + table + ".sql"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
        // 문구: 견본 기능의 문구 파일(messages/site/<기능>.properties와 언어 변형)을 그대로 복사한다(앱이 저절로 찾는다)
        Path demoMessages = demo.resolve("backend/src/main/resources/messages/site");
        Path siteMessages = resources.resolve("messages/site");
        Files.createDirectories(siteMessages);
        List<Path> messageFiles;
        try (Stream<Path> files = Files.list(demoMessages)) {
            messageFiles = files.filter(file -> MESSAGE_FEATURES.contains(file.getFileName()
                    .toString()
                    .replaceFirst("(_[^.]*)?\\.properties$", "")))
                    .sorted()
                    .toList();
        }
        for (String feature : MESSAGE_FEATURES) {
            if (!Files.isRegularFile(demoMessages.resolve(feature + ".properties"))) {
                throw fail("데모에 견본 기능의 문구 파일이 없습니다: messages/site/" + feature + ".properties");
            }
        }
        for (Path file : messageFiles) {
            Files.copy(file, siteMessages.resolve(file.getFileName()
                    .toString()), StandardCopyOption.REPLACE_EXISTING);
        }

        // 설정: 견본의 테스트와 화면이 쓰는 언어와 테마 (빌드가 build-settings.ts를 다시 만든다)
        Path yaml = resources.resolve("application.yaml");
        replaceOnce(yaml, "    locales: [ko]\n", "    locales: [ko, en]\n");
        replaceOnce(yaml, "    dark: \"off\"\n", "    dark: system-with-toggle\n");
        // 기본 게시판의 게시판: 메뉴가 가리킨다 (modules.md "기본 게시판")
        replaceOnce(yaml, "\n  theme:\n", """

                  board:
                    boards:
                      - slug: notice
                        name: { ko: 공지사항, en: Notices }
                      - slug: press
                        name: { ko: 보도자료, en: Press releases }
                      - slug: library
                        name: { ko: 자료실, en: Resources }
                  theme:
                """);
        // 신고 모듈(댓글이 데려온다)을 넣으므로 기관 요청 서류의 보관 기간을 채운다: 생성기에서 지금 정하지 않았으면(later) 두 줄이 주석이다
        if (count(read(yaml), DOCUMENTS_LATER) == 1) {
            replaceOnce(yaml, DOCUMENTS_LATER, DOCUMENTS_CHOSEN);
        }
        // 선택 모듈: 기본 게시판, 댓글(신고 모듈을 데려온다) (modules.md "공통 순서" 1, 7)
        for (String module : BACKEND_MODULES) {
            replaceOnce(site.resolve("backend/build.gradle.kts"),
                    "    // implementation(\"dev.isaacwell.kasl:" + module + "\")\n",
                    "    implementation(\"dev.isaacwell.kasl:" + module + "\")\n");
        }
        return count;
    }

    private static List<Path> javaFiles(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(path -> path.getFileName()
                    .toString()
                    .endsWith(".java") && Files.isRegularFile(path))
                    .sorted()
                    .toList();
        }
    }

    /** 사전 하나({@code const <name>… = }의 여는 중괄호부터 닫는 줄까지)를 키 → 그 항목의 원문(줄 그대로)으로 읽는다. */
    static Map<String, String> dictionaryEntries(String text, String name) {
        Pattern dictionary = Pattern.compile("^const " + Pattern.quote(name) + "\\b[^\\n]*\\{\\n(.*?)^\\}\\)?;\\n",
                Pattern.MULTILINE | Pattern.DOTALL);
        Matcher found = dictionary.matcher(text);
        if (!found.find()) {
            throw fail("사전 " + name + "을 찾지 못했습니다");
        }
        Map<String, String> entries = new LinkedHashMap<>();
        String key = null;
        for (String line : linesKeepEnds(found.group(1))) {
            Matcher start = ENTRY_START.matcher(line);
            if (start.find()) {
                key = start.group(1);
                entries.put(key, line);
            } else if (line.startsWith("  //") || line.isBlank()) {
                key = null;
            } else if (key != null) {
                entries.put(key, entries.get(key) + line);
            }
        }
        return entries;
    }

    private static List<String> linesKeepEnds(String text) {
        List<String> lines = new ArrayList<>();
        int from = 0;
        while (from < text.length()) {
            int end = text.indexOf('\n', from);
            int next = end < 0 ? text.length() : end + 1;
            lines.add(text.substring(from, next));
            from = next;
        }
        return lines;
    }

    private static boolean startsWithAny(String key) {
        for (String prefix : I18N_PREFIXES) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static int overlayI18n(Path demo, Path site) throws IOException {
        String demoText = read(demo.resolve("frontend/src/i18n.ts"));
        Map<String, String> demoKo = dictionaryEntries(demoText, "ko");
        Map<String, String> demoEn = dictionaryEntries(demoText, "en");
        Path path = site.resolve("frontend/src/i18n.ts");
        Map<String, String> siteKo = dictionaryEntries(read(path), "ko");
        List<String> added = demoKo.keySet()
                .stream()
                .filter(key -> startsWithAny(key) && !siteKo.containsKey(key))
                .toList();
        if (added.isEmpty()) {
            throw fail("데모 사전에서 옮길 키를 찾지 못했습니다");
        }
        // 영어 사전: 사이트의 키마다 데모의 영어 글을 쓴다(템플릿의 키는 데모에도 있다). 데모에 없는 키는 한국어 글을
        // 그대로 둔다. 사이트 이름은 생성기에 준 값이다. 키가 하나라도 빠지면 타입 오류가 난다
        StringBuilder english = new StringBuilder();
        List<String> keys = new ArrayList<>(siteKo.keySet());
        keys.addAll(added);
        for (String key : keys) {
            if (key.equals("site.name")) {
                continue;
            }
            String fallback = siteKo.get(key);
            if (fallback == null || fallback.isEmpty()) {
                fallback = demoKo.get(key);
            }
            String value = demoEn.get(key);
            english.append(value != null ? value : fallback);
        }
        String nameLine = siteKo.get("site.name");
        if (nameLine == null) {
            throw fail("사이트 사전에 site.name이 없습니다");
        }
        StringBuilder moved = new StringBuilder();
        for (String key : added) {
            moved.append(demoKo.get(key));
        }
        // 견본 기능의 사전: 폴더와 함께 복사한 messages.ts를 가져와 언어마다 합친다
        StringBuilder imports = new StringBuilder();
        List<String> koNames = new ArrayList<>(List.of("ko"));
        List<String> enNames = new ArrayList<>(List.of("en"));
        for (String feature : FRONTEND_FEATURES) {
            String pascal = pascalCase(feature);
            imports.append("import { en")
                    .append(pascal)
                    .append(", ko")
                    .append(pascal)
                    .append(" } from './features/")
                    .append(feature)
                    .append("/messages.ts';\n");
            koNames.add("ko" + pascal);
            enNames.add("en" + pascal);
        }
        replaceOnce(path, "import { createI18n, defineMessages, mergeMessages } from '@isaacwell/kasl/headless';\n",
                "import { type Dictionary, createI18n, defineMessages, mergeMessages } from '@isaacwell/kasl/headless';\n"
                        + imports);
        replaceOnce(path, "});\n\nexport const i18n = createI18n('ko', mergeMessages(ko));\n",
                "\n  // 주 메뉴, 첫 화면, 문의하기 (견본 기능을 얹으며 데모 사전에서 옮겼다)\n" + moved
                        + "});\n\nconst en: Dictionary<typeof ko> = {\n" + nameLine + english
                        + "};\n\nexport const i18n = createI18n('ko', mergeMessages(" + String.join(", ", koNames)
                        + "), {\n  en: mergeMessages(" + String.join(", ", enNames) + "),\n});\n");
        return added.size();
    }

    /** 기능 이름(example-post)을 사전 이름의 뒤쪽(ExamplePost)으로 바꾼다. */
    static String pascalCase(String feature) {
        StringBuilder name = new StringBuilder();
        boolean upper = true;
        for (int i = 0; i < feature.length(); i++) {
            char letter = feature.charAt(i);
            if (letter == '-') {
                upper = true;
            } else {
                name.append(upper ? Character.toUpperCase(letter) : letter);
                upper = false;
            }
        }
        return name.toString();
    }

    private static void copyTree(Path source, Path target) throws IOException {
        if (Files.exists(target)) {
            throw new IOException("이미 있습니다: " + target);
        }
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : walk.sorted()
                    .toList()) {
                Path to = target.resolve(source.relativize(path)
                        .toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(to);
                } else {
                    Files.copy(path, to, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
    }

    private static int overlayFrontend(Path demo, Path site) throws IOException {
        Path front = site.resolve("frontend");
        Path demoFront = demo.resolve("frontend");
        for (String feature : FRONTEND_FEATURES) {
            copyTree(demoFront.resolve("src/features/" + feature), front.resolve("src/features/" + feature));
        }
        for (String name : FRONTEND_FILES) {
            Files.createDirectories(front.resolve(name)
                    .getParent());
            Files.copy(demoFront.resolve(name), front.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }

        // 사이트 선언: 모듈(게시판, 신고, 댓글), 기능, 고정 페이지(첫 화면, 문의하기), 주 메뉴 (public-screen.md, modules.md, new-feature 스킬 3-4)
        Path siteTs = front.resolve("src/site.ts");
        replaceOnce(siteTs, """
                import { defineSite } from '@isaacwell/kasl/site';
                import { i18n } from './i18n.ts';
                import { AboutPage } from './pages/about/AboutPage.tsx';
                """, """
                import { board } from '@isaacwell/kasl/board/site';
                import { comment } from '@isaacwell/kasl/comment/site';
                import { moderation } from '@isaacwell/kasl/moderation/site';
                import { defineSite } from '@isaacwell/kasl/site';
                import examplePage from './features/example-page/index.ts';
                import exampleOrdered from './features/example-ordered/index.ts';
                import examplePost from './features/example-post/index.ts';
                import { i18n } from './i18n.ts';
                import { AboutPage } from './pages/about/AboutPage.tsx';
                import { ContactPage } from './pages/contact/ContactPage.tsx';
                import { HomePage } from './pages/home/HomePage.tsx';
                """);
        replaceOnce(siteTs, "  modules: [],\n", "  modules: [" + String.join(", ", MODULES.stream()
                .map(module -> module + "()")
                .toList()) + "],\n");
        replaceOnce(siteTs, "  features: [],\n", "  features: [examplePost, exampleOrdered, examplePage],\n");
        replaceOnce(siteTs, "  routes: [\n", """
                  routes: [
                    {
                      path: '/',
                      page: HomePage,
                      render: 'prerender',
                      title: i18n.text('site.home.title'),
                      description: i18n.text('site.home.description'),
                    },
                """);
        replaceOnce(siteTs, "  ],\n  footer: {", """
                    {
                      path: '/contact',
                      page: ContactPage,
                      render: 'prerender',
                      title: i18n.text('site.contact.title'),
                      description: i18n.text('site.contact.description'),
                    },
                  ],
                  menu: [
                    { id: 'example-page', path: '/example-page', label: i18n.text('site.nav.examplePage') },
                    {
                      id: 'example-ordered',
                      path: '/example-ordered',
                      label: i18n.text('site.nav.exampleOrdered'),
                    },
                    { id: 'example-posts', path: '/example-posts', label: i18n.text('site.nav.examplePosts') },
                    { id: 'notice', board: 'notice' },
                    { id: 'contact', path: '/contact', label: i18n.text('site.nav.contact') },
                    { id: 'about', path: '/about', label: i18n.text('site.nav.about') },
                  ],
                  footer: {\
                """);
        // KASL 기본 테스트: 백엔드의 PublicPageProvider가 맡는 견본의 패턴 (게시판·댓글 모듈의 패턴은 modules의 board()·comment()로 안다)
        replaceOnce(front.resolve("test/kasl.test.ts"), "\nkaslSuites();\n", "\nkaslSuites({\n  sitePatterns: [\n"
                + String.join("", SITE_PATTERNS.stream()
                        .map(pattern -> "    '" + pattern + "',\n")
                        .toList())
                + "  ],\n});\n");
        return overlayI18n(demo, site);
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static void write(Path path, String text) throws IOException {
        Files.writeString(path, text, StandardCharsets.UTF_8);
    }
}
