package dev.isaacwell.kasl.devtools.site.upgradecheck;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.GradleProperties;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeChecks;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeGate;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeNotes;
import dev.isaacwell.kasl.devtools.site.swizzle.SwizzleHeader;
import dev.isaacwell.kasl.devtools.site.sync.UpgradeCommand;
import dev.isaacwell.kasl.devtools.site.swizzle.SwizzleManifest;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code upgrade}의 뒤 단계 — KASL 버전을 올린 뒤 그 버전들의 업그레이드 안내를 보이고 검사한다.
 *
 * <ol>
 * <li>{@code gradle.properties}의 {@code kaslUpgradedVersion} 초과 {@code kaslVersion} 이하인
 * 안내({@code kasl/upgrade/<버전>.txt})를 버전 순으로 보이고 항목마다 검사를 돌린다({@link UpgradeGate}).</li>
 * <li>사이트가 꺼낸 부품(첫 줄이 {@code kasl-swizzled …}인 {@code frontend/}의 파일)을 보인다. {@code --diff}면 꺼낸 버전과 현재 버전의 원본 차이를 보인다
 * (꺼낸 버전의 원본은 {@code npm pack}으로 받는다. 받지 못하면 사이트 파일과 현재 버전의 원본 차이를 보인다).</li>
 * <li>남은 필수 항목이 없으면 {@code kaslUpgradedVersion}을 {@code kaslVersion}으로 올리고 0으로 끝난다. 남았으면 1이다(그동안 {@code release build}가
 * 거부한다).</li>
 * </ol>
 */
public final class UpgradeCheckCommand implements CommandAction {

    static final String USAGE = UpgradeCommand.USAGE;

    private static final Set<String> SKIP_DIRECTORIES = Set.of("node_modules", "build", "dist", ".git");
    private static final Set<String> SOURCE_SUFFIXES = Set.of(".ts", ".tsx", ".js", ".jsx", ".css", ".html");

    private final Supplier<List<UpgradeNotes>> upgradeNotes;

    public UpgradeCheckCommand() {
        this(UpgradeGate::bundled);
    }

    /** 볼 안내를 바꿔 끼운다(테스트: 이 도구에 든 안내에 필수 항목이 없을 때 남은 항목의 처리를 확인한다). */
    UpgradeCheckCommand(Supplier<List<UpgradeNotes>> upgradeNotes) {
        this.upgradeNotes = upgradeNotes;
    }

    @Override
    public int run(Context context, List<String> args) throws IOException {
        boolean diff = false;
        for (String arg : args) {
            if (arg.equals("--diff")) {
                diff = true;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        Path root = context.root();
        PrintStream out = context.out();
        String to = KaslVersion.requireSite(root);
        Path properties = GradleProperties.of(root);
        String from = GradleProperties.get(properties, GradleProperties.KASL_UPGRADED_VERSION);
        out.println("KASL 업그레이드 안내: " + (from == null ? "(버전 기록 없음)" : from) + " → " + to);
        if (from == null) {
            out.println("  gradle.properties에 kaslUpgradedVersion이 없습니다.");
            out.println("  이 값을 기록하기 전에 만든 사이트로 간주합니다.");
        }
        List<UpgradeGate.NotesResult> results = UpgradeGate.evaluate(root,
                UpgradeGate.applicable(upgradeNotes.get(), from, to));
        if (results.isEmpty()) {
            out.println("새로 볼 업그레이드 안내가 없습니다");
        }
        for (UpgradeGate.NotesResult notes : results) {
            print(out, notes);
        }
        swizzled(context, diff);
        List<String> pending = UpgradeGate.pendingRequired(results);
        if (!pending.isEmpty()) {
            out.println();
            out.println("필수 항목 " + pending.size() + "개가 남았습니다(남은 동안 release build가 거부합니다):");
            pending.forEach(line -> out.println("  " + line));
            return Exit.FAIL;
        }
        if (!to.equals(from)) {
            GradleProperties.set(properties, GradleProperties.KASL_UPGRADED_VERSION, to);
            out.println();
            out.println(new GuideText().line("필수 항목을 마쳤습니다. 아래 변경을 커밋하세요.")
                    .item("gradle.properties", "kaslUpgradedVersion=" + to));
        } else {
            out.println();
            out.println("필수 항목을 마쳤습니다");
        }
        return Exit.OK;
    }

    static void print(PrintStream out, UpgradeGate.NotesResult notes) {
        out.println();
        out.println("== KASL " + notes.notes()
                .version());
        notes.notes()
                .intro()
                .forEach(line -> out.println(line.isEmpty() ? "" : "  " + line));
        for (UpgradeGate.ItemResult item : notes.items()) {
            UpgradeNotes.Item note = item.item();
            String level = note.level() == UpgradeNotes.Level.REQUIRED ? "필수" : "권고";
            String state = item.results()
                    .isEmpty() ? "확인할 것" : item.done() ? "마침" : "남음";
            out.println();
            out.println("[" + level + "] " + note.title() + " — " + state);
            if (!item.done()) {
                note.body()
                        .forEach(line -> out.println("    " + line));
            }
            for (UpgradeChecks.Result result : item.results()) {
                out.println("    " + (result.passed() ? "통과: " : "남음: ") + result.check()
                        .describe() + (result.passed() ? "" : " (" + result.detail() + ")"));
            }
        }
    }

    /** 꺼낸 부품을 보이고 {@code --diff}면 차이를 보인다. */
    private static void swizzled(Context context, boolean diff) throws IOException {
        Path root = context.root();
        PrintStream out = context.out();
        List<Path> files = swizzledFiles(root.resolve("frontend"));
        if (files.isEmpty()) {
            return;
        }
        out.println();
        out.println("추출한 부품 (swizzle):");
        SwizzleManifest manifest = null;
        try {
            manifest = SwizzleManifest.read(root);
        } catch (DevToolException e) {
            out.println("  알림: " + e.getMessage());
        }
        OldPackage oldPackage = new OldPackage(root);
        for (Path file : files) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            SwizzleHeader header = SwizzleHeader.parse(text);
            if (header == null) {
                continue;
            }
            String relative = root.relativize(file)
                    .toString()
                    .replace('\\', '/');
            String current = manifest == null ? null : manifest.version();
            out.println(GuideText.fold(
                    "  " + header.id() + " (" + header.mode() + ", KASL " + header.version() + "에서 추출) " + relative
                            + (header.version()
                                    .equals(current) ? ": 현재 버전과 같은 버전입니다" : "")));
            if (!diff || manifest == null || header.version()
                    .equals(current)) {
                continue;
            }
            printDiff(out, manifest, oldPackage, header, text);
        }
        if (!diff) {
            out.println("  추출한 버전과 현재 버전의 원본 차이: ./kasl upgrade --diff");
        }
    }

    private static void printDiff(PrintStream out, SwizzleManifest manifest, OldPackage oldPackage,
            SwizzleHeader header, String siteText) throws IOException {
        SwizzleManifest.Entry entry = manifest.find(header.id());
        if (entry == null) {
            out.println("    현재 버전에 이 부품이 없습니다(업그레이드 안내를 확인하세요)");
            return;
        }
        String sourcePath = header.mode()
                .equals("wrap") ? entry.wrapTemplate() : entry.source();
        if (sourcePath == null) {
            out.println("    현재 버전의 swizzle.json에 원본이 없습니다");
            return;
        }
        Path newSource = manifest.resolve(sourcePath);
        if (!Files.isRegularFile(newSource)) {
            out.println("    현재 버전의 원본이 없습니다: " + sourcePath);
            return;
        }
        String newText = Files.readString(newSource, StandardCharsets.UTF_8);
        String oldText = oldPackage.read(header.version(), sourcePath);
        String result;
        if (oldText != null) {
            result = LineDiff.unified(sourcePath + " (KASL " + header.version() + ")", oldText,
                    sourcePath + " (KASL " + manifest.version() + ")", newText);
            if (result.isEmpty()) {
                out.println("    원본이 변경되지 않았습니다");
                return;
            }
        } else {
            out.println(GuideText
                    .fold("    KASL " + header.version() + "의 원본을 받지 못했습니다(npm pack). 사이트 파일과 현재 버전의 원본 차이를 표시합니다:"));
            int newline = siteText.indexOf('\n');
            String body = newline < 0 ? "" : siteText.substring(newline + 1);
            result = LineDiff.unified("사이트 파일", body, sourcePath + " (KASL " + manifest.version() + ")", newText);
        }
        result.lines()
                .forEach(line -> out.println("    " + line));
    }

    /** 첫 줄에 swizzle 표시가 있는 파일(이름 순). */
    static List<Path> swizzledFiles(Path frontend) throws IOException {
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(frontend)) {
            return files;
        }
        Files.walkFileTree(frontend, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                Path name = dir.getFileName();
                return !dir.equals(frontend) && name != null && SKIP_DIRECTORIES.contains(name.toString())
                        ? FileVisitResult.SKIP_SUBTREE
                        : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (isSource(file) && SwizzleHeader.parse(firstLine(file)) != null) {
                    files.add(file);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        files.sort(null);
        return files;
    }

    private static boolean isSource(Path file) {
        String name = String.valueOf(file.getFileName())
                .toLowerCase(Locale.ROOT);
        return SOURCE_SUFFIXES.stream()
                .anyMatch(name::endsWith);
    }

    private static String firstLine(Path file) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            return line == null ? "" : line;
        } catch (CharacterCodingException e) {
            return "";
        }
    }
}
