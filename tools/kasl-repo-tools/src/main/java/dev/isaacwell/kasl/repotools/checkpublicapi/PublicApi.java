package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeNotes;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 지금 목록과 직전 릴리스의 목록({@value #RELEASED})을 비교하고, 릴리스할 때 고정한다.
 *
 * <p>
 * 깨지는 변경({@link Breaks})이 있으면 그 이름이 이 버전의 업그레이드 안내에 나와야 통과한다. 1.0.0부터는 같은 메이저 버전 안에서 없어지거나 바뀐 것이 직전 릴리스에서
 * {@code @Deprecated}였어야 한다. 0.x.x에서는 이 조건을 보지 않는다.
 */
public final class PublicApi {

    /** 직전 릴리스의 목록. */
    public static final String RELEASED = "scripts/public-api-released.txt";

    /** 업그레이드 안내의 폴더. */
    static final String NOTES = "tools/kasl-devtools/src/main/resources/kasl/upgrade";

    /** 고정할 때 목록을 다시 만드는 폴더. */
    static final String WORK = "build/public-api";

    /**
     * 릴리스한 버전의 목록.
     *
     * @param version
     *            버전
     * @param lists
     *            그 버전의 세 목록
     */
    record Released(String version, Lists lists) {
    }

    /**
     * 비교한 결과.
     *
     * @param lines
     *            찍을 줄
     * @param ok
     *            통과했는가
     * @param skipped
     *            릴리스한 버전이 없어 비교하지 못했는가
     */
    record Result(List<String> lines, boolean ok, boolean skipped) {
    }

    private PublicApi() {
    }

    /** 직전 릴리스의 목록. 파일이 없거나 {@code release} 줄이 없으면 null(첫 릴리스 전). */
    static @Nullable Released released(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        String version = null;
        List<String> java = new ArrayList<>();
        List<String> frontend = new ArrayList<>();
        List<String> settings = new ArrayList<>();
        List<String> section = null;
        for (String line : PublicApiFiles.read(file)) {
            if (version == null && line.startsWith("release ")) {
                version = line.substring("release ".length())
                        .strip();
            } else if (line.startsWith("== ")) {
                section = switch (line) {
                    case "== java" -> java;
                    case "== frontend" -> frontend;
                    case "== settings" -> settings;
                    default -> throw new IllegalStateException(file + ": 모르는 묶음입니다: " + line);
                };
            } else if (version == null || section == null) {
                throw new IllegalStateException(file + ": 'release <버전>'과 묶음(== …)보다 앞에 있는 줄입니다: " + line);
            } else {
                section.add(line);
            }
        }
        return version == null ? null : new Released(version, new Lists(java, frontend, settings));
    }

    /**
     * 지금 목록을 직전 릴리스와 비교한다.
     *
     * @param released
     *            직전 릴리스. 첫 릴리스 전이면 null
     * @param version
     *            지금 KASL 버전
     * @param notesDir
     *            업그레이드 안내 폴더
     */
    static Result compare(@Nullable Released released, Lists current, String version, Path notesDir)
            throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("사이트용 API 목록: " + current.counts());
        if (released == null) {
            lines.add("릴리스한 버전이 없습니다: 첫 릴리스 때 ./kasl-repo release freeze가 이 목록을 고정합니다");
            return new Result(lines, true, true);
        }
        lines.add("직전 릴리스: " + released.version() + " (" + released.lists()
                .counts() + ")");
        if (released.lists()
                .equals(current)) {
            lines.add("직전 릴리스와 같습니다");
            return new Result(lines, true, false);
        }
        if (released.version()
                .equals(version)) {
            lines.add("사이트용 API가 릴리스한 버전 " + version + "에서 바뀌었는데 버전 번호가 그대로입니다: 버전 번호를 높이세요");
            return new Result(lines, false, false);
        }
        List<Breaks.Break> breaks = Breaks.find(released.lists(), current);
        if (breaks.isEmpty()) {
            lines.add(released.version() + "의 사이트를 깨뜨리는 변경은 없습니다(더해지거나 느슨해진 것만 있습니다)");
            return new Result(lines, true, false);
        }
        lines.add(released.version() + "의 사이트를 깨뜨리는 변경 " + breaks.size() + "건:");
        for (Breaks.Break found : breaks) {
            lines.add("  - " + found.what() + ": " + found.line());
        }
        boolean ok = notes(breaks, version, notesDir, lines);
        if (major(released.version()) >= 1 && major(released.version()) == major(version)) {
            ok &= deprecations(breaks, released.version(), lines);
        }
        return new Result(lines, ok, false);
    }

    private static boolean notes(List<Breaks.Break> breaks, String version, Path notesDir, List<String> lines)
            throws IOException {
        Path file = notesDir.resolve(version + ".txt");
        List<String> blocks = Files.isRegularFile(file)
                ? blocks(UpgradeNotes.parse(version, Files.readString(file,
                        StandardCharsets.UTF_8)))
                : List.of();
        TreeSet<String> missing = new TreeSet<>();
        for (Breaks.Break found : breaks) {
            if (blocks.stream()
                    .noneMatch(found.noted())) {
                missing.add(found.name());
            }
        }
        if (missing.isEmpty()) {
            lines.add("모두 이 버전의 업그레이드 안내에 적혀 있습니다: " + file.getFileName());
            return true;
        }
        lines.add("이 버전의 업그레이드 안내" + (Files.isRegularFile(file) ? "에 다음 이름이 없습니다" : "가 없습니다. 만들어 다음 이름을 적으세요") + ": "
                + file);
        for (String name : missing) {
            lines.add("  - " + name);
        }
        lines.add("이름마다 무엇이 바뀌었고 사이트가 어떻게 고치는지 적으세요(형식은 kasl-devtools의 core.upgrade.UpgradeNotes)");
        return false;
    }

    private static boolean deprecations(List<Breaks.Break> breaks, String released, List<String> lines) {
        TreeSet<String> names = new TreeSet<>();
        for (Breaks.Break found : breaks) {
            if (found.needsDeprecation()) {
                names.add(found.name());
            }
        }
        if (names.isEmpty()) {
            return true;
        }
        lines.add(released + "에서 @Deprecated가 아니었던 API입니다. 옛 API를 되살려 @Deprecated를 붙이고 다음 메이저 버전까지 남기세요:");
        for (String name : names) {
            lines.add("  - " + name);
        }
        return false;
    }

    /** 사이트 개발자가 읽는 글: 머리글과 항목 하나하나(제목과 본문). 주석과 검사 줄은 뺀다. */
    private static List<String> blocks(UpgradeNotes notes) {
        return Stream.concat(Stream.of(String.join("\n", notes.intro())), notes.items()
                .stream()
                .map(item -> item.title() + "\n" + String.join("\n", item.body())))
                .toList();
    }

    private static int major(String version) {
        return Integer.parseInt(version.substring(0, version.indexOf('.')));
    }

    /** {@code release freeze <버전>}의 한 단계. */
    public static int freeze(Context context, String version) throws IOException {
        return freeze(context, version, PublicApiFiles::system);
    }

    /**
     * 목록을 {@value #WORK}에 다시 만들어 지금 목록 파일과 같은지 보고, 직전 릴리스와 비교해 통과하면 그 버전으로 고정한다. 지금 목록 파일은 고치지 않는다.
     */
    static int freeze(Context context, String version, PublicApiFiles.Steps steps) throws IOException {
        Path root = context.root();
        List<String> missing = new ArrayList<>();
        Lists current = PublicApiFiles.read(root.resolve(PublicApiFiles.DIR), missing);
        if (current == null) {
            context.err()
                    .println(GuideText
                            .fold("사이트용 API 목록이 없습니다(" + PublicApiFiles.DIR + "의 " + String.join(", ", missing) + "): "
                                    + PublicApiFiles.UPDATE + "로 만들어 커밋하세요"));
            return Exit.FAIL;
        }
        Path work = root.resolve(WORK);
        FileOps.deleteRecursively(work);
        int code = PublicApiFiles.generate(context, steps, work);
        if (code != Exit.OK) {
            context.err()
                    .println("사이트용 API 목록을 다시 만들지 못했습니다");
            return code;
        }
        List<String> different = new ArrayList<>();
        for (String name : PublicApiFiles.NAMES) {
            if (!Arrays.equals(Files.readAllBytes(root.resolve(PublicApiFiles.DIR)
                    .resolve(name)), Files.readAllBytes(work.resolve(name)))) {
                different.add(PublicApiFiles.DIR + "/" + name);
            }
        }
        if (!different.isEmpty()) {
            context.err()
                    .println(GuideText.fold(
                            "사이트용 API 목록이 지금 코드와 다릅니다(" + String.join(", ", different) + "): " + PublicApiFiles.UPDATE
                                    + "로 다시 만들어 커밋한 뒤 고정하세요"));
            return Exit.FAIL;
        }
        Path file = root.resolve(RELEASED);
        Result result = compare(released(file), current, version, root.resolve(NOTES));
        result.lines()
                .forEach(result.ok() ? context.out()::println : context.err()::println);
        if (!result.ok()) {
            return Exit.FAIL;
        }
        record(file, version, current);
        context.out()
                .println("사이트용 API 목록을 고정했습니다: " + version + " (" + file + ")");
        return Exit.OK;
    }

    /** 고정한 목록을 바꿔 쓴다. 파일 머리의 주석은 남긴다. */
    static void record(Path file, String version, Lists lists) throws IOException {
        List<String> lines = new ArrayList<>();
        if (Files.isRegularFile(file)) {
            Files.readAllLines(file, StandardCharsets.UTF_8)
                    .stream()
                    .filter(line -> line.startsWith("#"))
                    .forEach(lines::add);
        }
        lines.add("release " + version);
        lines.add("== java");
        lines.addAll(lists.java());
        lines.add("== frontend");
        lines.addAll(lists.frontend());
        lines.add("== settings");
        lines.addAll(lists.settings());
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }
}
