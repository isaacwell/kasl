package dev.isaacwell.kasl.devtools.site.samples;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.newsite.SitePackages;

/**
 * 새 기능을 만들 때 읽는 사이트의 사실.
 *
 * @param packageName
 *            사이트 패키지({@code gradle.properties}의 {@code group})
 * @param application
 *            시작 클래스의 이름(사이트 패키지에서 {@code KaslApplication.run(}을 부르는 클래스)
 * @param locales
 *            켠 언어({@code application.yaml}의 {@code locales}). 읽지 못하면 빈 목록
 * @param comment
 *            댓글 모듈({@code kasl-comment})을 켰는가
 * @param member
 *            회원 모듈({@code kasl-member})을 켰는가
 * @param nextMigration
 *            다음 스키마 변경 파일의 번호(사이트의 가장 큰 번호 + 1, 없으면 {@link #FIRST_MIGRATION})
 */
public record SiteInfo(String packageName, String application, List<String> locales, boolean comment, boolean member,
        int nextMigration) {

    /** 사이트의 첫 스키마 변경 파일 번호(템플릿의 {@code db/site/README.md}). */
    static final int FIRST_MIGRATION = 1;

    static final String MIGRATIONS = "backend/src/main/resources/db/site";

    private static final Pattern GROUP = Pattern.compile("^group=(\\S+)\\s*$", Pattern.MULTILINE);
    private static final Pattern LOCALES = Pattern.compile("^\\s+locales:\\s*\\[([^\\]]*)\\]", Pattern.MULTILINE);
    private static final Pattern LOCALES_BLOCK = Pattern.compile("^(\\s+)locales:\\s*(?:#.*)?$", Pattern.MULTILINE);
    private static final Pattern BLOCK_ITEM = Pattern.compile("^(\\s*)-\\s*([^\\s#]+)");
    /** Flyway 버전: {@code V5__}, {@code V5_1__}, {@code V5.1__}. 다음 번호는 정수부로 센다. */
    private static final Pattern MIGRATION = Pattern.compile("^V(\\d+)(?:[._]\\d+)*__.*\\.sql$");

    public SiteInfo {
        locales = List.copyOf(locales);
    }

    /** 사이트 저장소에서 읽는다. 사이트 패키지나 시작 클래스를 찾지 못하면 멈춘다. */
    public static SiteInfo read(Path root) throws IOException {
        Path properties = root.resolve("gradle.properties");
        if (!Files.isRegularFile(properties)) {
            throw DevToolException.fail("gradle.properties가 없습니다: 사이트 프로젝트 폴더에서 실행하세요");
        }
        Matcher group = GROUP.matcher(Files.readString(properties, StandardCharsets.UTF_8));
        if (!group.find()) {
            throw DevToolException.fail("gradle.properties에 group(사이트 패키지)이 없습니다");
        }
        String packageName = group.group(1);
        String packageError = SitePackages.packageError(packageName, true);
        if (packageError != null) {
            throw DevToolException.fail("gradle.properties의 group(" + packageName + ")을 사이트 패키지로 사용할 수 없습니다: "
                    + packageError);
        }
        String application = application(root, packageName);
        Path yaml = root.resolve("backend/src/main/resources/application.yaml");
        List<String> locales = Files.isRegularFile(yaml)
                ? locales(Files.readString(yaml, StandardCharsets.UTF_8))
                : List.of();
        Path build = root.resolve("backend/build.gradle.kts");
        String buildText = Files.isRegularFile(build) ? Files.readString(build, StandardCharsets.UTF_8) : "";
        return new SiteInfo(packageName, application, locales, hasModule(buildText, "kasl-comment"),
                hasModule(buildText, "kasl-member"), nextMigration(migrationNames(root)));
    }

    /** 사이트 패키지로 쓸 수 있는 이름인가: 생성기와 같은 검증({@link SitePackages#packageError})이고, 낱말 하나도 받는다. */
    static boolean validPackage(String name) {
        return SitePackages.packageError(name, true) == null;
    }

    /** {@code application.yaml}의 첫 {@code locales}: {@code [ko, en]} 형태와 {@code - ko} 줄 목록 형태. 없으면 빈 목록. */
    static List<String> locales(String yaml) {
        Matcher flow = LOCALES.matcher(yaml);
        Matcher block = LOCALES_BLOCK.matcher(yaml);
        boolean hasFlow = flow.find();
        boolean hasBlock = block.find();
        List<String> locales = new ArrayList<>();
        if (hasFlow && (!hasBlock || flow.start() < block.start())) {
            for (String part : flow.group(1)
                    .split(",", -1)) {
                addLocale(locales, part);
            }
        } else if (hasBlock) {
            int keyIndent = block.group(1)
                    .length();
            String[] lines = yaml.substring(block.end())
                    .split("\n", -1);
            for (String line : lines) {
                if (line.isBlank()) {
                    continue;
                }
                Matcher item = BLOCK_ITEM.matcher(line);
                if (!item.find() || item.group(1)
                        .length() < keyIndent) {
                    break;
                }
                addLocale(locales, item.group(2));
            }
        }
        return locales;
    }

    private static void addLocale(List<String> locales, String raw) {
        String locale = raw.strip()
                .replace("\"", "")
                .replace("'", "");
        if (!locale.isEmpty()) {
            locales.add(locale);
        }
    }

    /**
     * 백엔드 빌드 파일에 그 선택 모듈의 의존성이 주석이 아닌 줄로 있는가. {@code implementation("dev.isaacwell.kasl:kasl-comment")}, 버전을 붙인
     * {@code "dev.isaacwell.kasl:kasl-comment:0.1.0"}, {@code api}·{@code runtimeOnly}, 괄호 없는 Groovy 표기, 버전 카탈로그의
     * {@code libs.kasl.comment}를 안다.
     */
    static boolean hasModule(String buildText, String module) {
        String configuration = "^\\s*(?:implementation|api|runtimeOnly)\\s*\\(?\\s*";
        String coordinates = "[\"']dev\\.isaacwell\\.kasl:" + Pattern.quote(module) + "(?::[^\"']*)?[\"']";
        String catalog = "libs\\." + Pattern.quote(module.replace('-', '.')) + "\\b";
        return Pattern.compile(configuration + "(?:" + coordinates + "|" + catalog + ")", Pattern.MULTILINE)
                .matcher(buildText)
                .find();
    }

    /** 다음 번호: 가장 큰 번호 + 1. 없으면 {@link #FIRST_MIGRATION}. */
    static int nextMigration(List<String> names) {
        int max = FIRST_MIGRATION - 1;
        for (String name : names) {
            Matcher found = MIGRATION.matcher(name.substring(name.lastIndexOf('/') + 1));
            if (found.matches()) {
                max = Math.max(max, Integer.parseInt(found.group(1)));
            }
        }
        return max + 1;
    }

    /** 사이트의 스키마 변경 파일들({@link #MIGRATIONS}에 대한 경로, 하위 폴더 포함. Flyway가 하위 폴더도 읽는다). */
    static List<String> migrationNames(Path root) throws IOException {
        Path dir = root.resolve(MIGRATIONS);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile)
                    .map(path -> dir.relativize(path)
                            .toString()
                            .replace('\\', '/'))
                    .sorted()
                    .toList();
        }
    }

    private static String application(Path root, String packageName) throws IOException {
        Path dir = root.resolve("backend/src/main/java/" + packageName.replace('.', '/'));
        String found = null;
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.sorted()
                        .toList()) {
                    String name = file.getFileName()
                            .toString();
                    if (name.endsWith(".java") && Files.readString(file, StandardCharsets.UTF_8)
                            .contains("KaslApplication.run(")) {
                        found = name.substring(0, name.length() - ".java".length());
                        break;
                    }
                }
            }
        }
        return requireApplication(found, dir);
    }

    private static String requireApplication(@Nullable String found, Path dir) {
        if (found == null) {
            throw DevToolException.fail("시작 클래스(KaslApplication.run을 부르는 클래스)를 찾지 못했습니다: " + dir);
        }
        return found;
    }
}
