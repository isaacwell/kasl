package dev.isaacwell.kasl.devtools.site.samples;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code new feature <이름> --type post|ordered|page} — 유형의 견본 기능을 복사하고 이름을 바꿔 새 기능을 만든다. 견본의 이름이 나타나는 형태는
 * {@link NewFeature}가 모두 바꾸고, 새 스키마 변경 파일 번호는 사이트의 다음 번호다. 이미 있는 이름이면(파일, 폴더, 스키마 변경 파일, 테이블) 아무것도 쓰지 않고 멈춘다.
 *
 * <p>
 * 등록 파일(사이트 선언 {@code src/site.ts}, 사전 {@code src/i18n.ts}, KASL 기본 테스트 {@code test/kasl.test.ts})은 고치지 않는다: 사이트마다 모양이
 * 달라 넣을 줄을 알린다. 견본은 이 도구의 jar에서 읽는다({@code ./kasl extract samples}를 먼저 하지 않아도 된다).
 */
public final class NewFeatureCommand implements Command {

    static final String USAGE = """
            사용법: ./kasl new feature <이름> --type post|ordered|page
              이름: 소문자로 시작하고 소문자·숫자를 붙임표로 이은 이름입니다(예: notice, staff-member)
              post: 게시물형(목록 + 상세, 공개 상태), ordered: 정렬 목록형(순서를 관리자가 정함), page: 단일 페이지형(언어마다 하나)""";

    @Override
    public String name() {
        return "new feature";
    }

    @Override
    public String summary() {
        return "샘플 기능을 복사하고 이름을 변경해 새 기능을 만듭니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.SITE;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    /** 인자. */
    record Args(String name, FeatureType type) {
    }

    static Args parse(List<String> args) {
        String name = null;
        FeatureType type = null;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("--type") && i + 1 < args.size() && type == null) {
                type = FeatureType.of(args.get(++i));
                if (type == null) {
                    throw DevToolException.usage(USAGE);
                }
            } else if (arg.startsWith("--type=") && type == null) {
                type = FeatureType.of(arg.substring("--type=".length()));
                if (type == null) {
                    throw DevToolException.usage(USAGE);
                }
            } else if (!arg.startsWith("-") && name == null) {
                name = arg;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        if (name == null || type == null) {
            throw DevToolException.usage(USAGE);
        }
        return new Args(name, type);
    }

    @Override
    public int run(Context context, List<String> args) throws IOException {
        Args parsed = parse(args);
        FeatureNames names = FeatureNames.of(parsed.name());
        SampleBundle bundle = SampleBundle.bundled();
        Path root = context.root();
        SiteInfo site = SiteInfo.read(root);
        String unavailable = NewFeature.unavailable(bundle, parsed.type(), names, site.locales());
        if (unavailable != null) {
            throw DevToolException.usage(unavailable);
        }
        NewFeature.Plan plan = NewFeature.plan(bundle, parsed.type(), names, site,
                Files.exists(root.resolve(NewFeature.FIXTURES)));
        List<String> conflicts = conflicts(root, plan, names, site);
        if (!conflicts.isEmpty()) {
            context.err()
                    .println("이미 있는 이름입니다. 아무것도 만들지 않았습니다:");
            conflicts.forEach(conflict -> context.err()
                    .println("  " + conflict));
            return Exit.FAIL;
        }
        write(root, plan);
        report(context.out(), parsed.type(), names, site, plan);
        return Exit.OK;
    }

    /** 이미 있는 것: 만들 파일, 기능의 폴더, 같은 이름의 스키마 변경 파일, 같은 테이블을 만드는 스키마 변경 파일. */
    static List<String> conflicts(Path root, NewFeature.Plan plan, FeatureNames names, SiteInfo site)
            throws IOException {
        List<String> found = new ArrayList<>();
        List<String> dirs = new ArrayList<>();
        String packagePath = site.packageName()
                .replace('.', '/');
        for (String dir : List.of("backend/src/main/java/" + packagePath + "/" + names.flat(),
                "backend/src/test/java/" + packagePath + "/" + names.flat(),
                "frontend/src/features/" + names.kebab())) {
            if (Files.exists(root.resolve(dir))) {
                dirs.add(dir + "/");
                found.add(dir + "/ (기능의 폴더)");
            }
        }
        for (String path : plan.files()
                .keySet()) {
            if (!path.equals(NewFeature.FIXTURES) && Files.exists(root.resolve(path)) && dirs.stream()
                    .noneMatch(path::startsWith)) {
                found.add(path);
            }
        }
        Pattern table = Pattern.compile("(?i)\\bsite\\." + Pattern.quote(names.snake()) + "\\b");
        for (String name : SiteInfo.migrationNames(root)) {
            Path file = root.resolve(SiteInfo.MIGRATIONS)
                    .resolve(name);
            if (name.endsWith("__" + names.snake() + ".sql")) {
                found.add(SiteInfo.MIGRATIONS + "/" + name + " (같은 이름의 스키마 변경 파일)");
            } else if (Files.isRegularFile(file) && table.matcher(Files.readString(file, StandardCharsets.UTF_8))
                    .find()) {
                found.add(SiteInfo.MIGRATIONS + "/" + name + " (테이블 site." + names.snake() + "을(를) 이미 다룹니다)");
            }
        }
        return found;
    }

    /**
     * 계획의 파일을 쓴다. 쓰다가 실패하면 이번에 만든 파일과 폴더를 지우고(먼저 있던 것은 건드리지 않는다) 그 오류를 다시 던진다: 반쯤 만든 기능이 남지 않는다.
     */
    static void write(Path root, NewFeature.Plan plan) throws IOException {
        List<Path> createdFiles = new ArrayList<>();
        List<Path> createdDirectories = new ArrayList<>();
        try {
            for (Map.Entry<String, String> file : plan.files()
                    .entrySet()) {
                Path path = root.resolve(file.getKey());
                Path parent = path.getParent();
                if (parent != null) {
                    List<Path> missing = new ArrayList<>();
                    for (Path dir = parent; dir != null && !Files.exists(dir); dir = dir.getParent()) {
                        missing.add(dir);
                    }
                    Files.createDirectories(parent);
                    createdDirectories.addAll(missing);
                }
                // CREATE_NEW: 검사 뒤에 누가 같은 파일을 만들었으면 덮어쓰지 않고 실패한다. 만든 즉시 목록에 넣어 쓰다 만 파일도 지운다
                try (OutputStream out = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE)) {
                    createdFiles.add(path);
                    out.write(file.getValue()
                            .getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (IOException e) {
            for (Path created : createdFiles) {
                try {
                    Files.deleteIfExists(created);
                } catch (IOException cleanup) {
                    e.addSuppressed(cleanup);
                }
            }
            // 깊은 폴더부터(경로 깊이로): 빈 폴더만 지운다
            createdDirectories.sort(Comparator.comparingInt(Path::getNameCount)
                    .reversed());
            for (Path directory : createdDirectories) {
                try {
                    if (Files.isDirectory(directory) && isEmpty(directory)) {
                        Files.delete(directory);
                    }
                } catch (IOException cleanup) {
                    e.addSuppressed(cleanup);
                }
            }
            throw e;
        }
    }

    private static boolean isEmpty(Path directory) throws IOException {
        try (Stream<Path> children = Files.list(directory)) {
            return children.findAny()
                    .isEmpty();
        }
    }

    private static void report(PrintStream out, FeatureType type, FeatureNames names, SiteInfo site,
            NewFeature.Plan plan) {
        out.println("샘플(" + type.sample()
                .kebab() + ")을 복사해 새 기능 " + names.kebab() + "을(를) 만들었습니다: 파일 "
                + plan.files()
                        .size()
                + "개");
        for (String path : plan.files()
                .keySet()) {
            out.println("  " + path);
        }
        for (String note : plan.notes()) {
            out.println(GuideText.fold("알림: " + note));
        }
        String feature = "./features/" + names.kebab();
        List<String> dictionaries = new ArrayList<>();
        for (String locale : site.locales()
                .isEmpty() ? List.of("ko") : site.locales()) {
            dictionaries.add(locale + names.pascal());
        }
        out.println();
        String migration = plan.migration()
                .substring(plan.migration()
                        .lastIndexOf('/') + 1);
        String patterns = String.join(", ", plan.sitePatterns()
                .stream()
                .map(pattern -> "'" + pattern + "'")
                .toList());
        out.println(new GuideText().line("남은 일")
                .item("레시피", ".claude/kasl/docs/recipes/" + type.option() + ".md")
                .item("스킬", "new-feature")
                .blank()
                .line("1. 등록")
                .text("frontend/src/site.ts에 아래 줄을 추가하고 features에 " + names.camel() + "을(를) 추가합니다.")
                .command("import " + names.camel() + " from '" + feature + "/index.ts';")
                .text("frontend/src/i18n.ts에 아래 줄을 추가하고 언어마다 mergeMessages(…)에 추가합니다.")
                .command("import { " + String.join(", ", dictionaries.stream()
                        .sorted()
                        .toList()) + " } from '" + feature + "/messages.ts';")
                .text("사용하지 않는 언어의 사전은 messages.ts에서 삭제합니다.")
                .text("frontend/test/kasl.test.ts의 kaslSuites({ sitePatterns })에 아래 값을 추가합니다.")
                .command(patterns)
                .blank()
                .line("2. 글과 필드")
                .text("아래 문구 파일의 샘플 글(메뉴 이름 등)을 수정합니다.")
                .command("backend/src/main/resources/messages/site/" + names.kebab() + "*.properties")
                .command("frontend/src/features/" + names.kebab() + "/messages.ts")
                .text("필드를 채웁니다: 엔티티, " + names.pascal() + "Dtos, 서비스, " + migration)
                .text("주소의 복수형(" + plan.sitePatterns()
                        .getFirst() + ")이 맞지 않으면 함께 수정합니다.")
                .blank()
                .line("3. 메뉴")
                .text("관리자 메뉴의 순서는 " + names.pascal() + "Feature의 .withOrder(n)으로 정합니다.")
                .text("주 메뉴는 목록 라우트의 menu로 정합니다.")
                .blank()
                .line("4. 검증")
                .command("./kasl test unit backend")
                .command("./kasl format")
                .command("./kasl build")
                .text("build가 API 타입을 다시 만듭니다. 변경된 파일은 함께 커밋하세요.")
                .blank()
                .line("샘플 전체 추출")
                .text("E2E까지 포함한 샘플을 build/kasl-samples/에 추출합니다.")
                .command("./kasl extract samples"));
    }
}
