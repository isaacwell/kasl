package dev.isaacwell.kasl.devtools.core.upgrade;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.GradleProperties;
import dev.isaacwell.kasl.devtools.core.SemVer;

/**
 * 어느 안내를 볼지 고르고 사이트에 돌린다. {@code upgrade} 명령과 릴리스 빌드({@code release build})가 쓴다.
 *
 * <p>
 * 볼 안내: 버전이 {@code kaslUpgradedVersion} 초과, {@code kaslVersion} 이하인 것(SemVer 순서, {@link SemVer}).
 * {@code kaslUpgradedVersion}이 없으면 {@code kaslVersion} 이하의 안내를 모두 본다.
 *
 * <p>
 * 릴리스 빌드가 부르는 곳은 {@link #pendingRequired(Path)} 하나다: 비어 있지 않으면 빌드를 거부하고 그 줄들을 찍는다.
 *
 * <pre>{@code
 * List<String> pending = UpgradeGate.pendingRequired(context.root());
 * if (!pending.isEmpty()) {
 *     pending.forEach(context.err()::println);
 *     throw DevToolException.fail("업그레이드 안내의 필수 항목이 남았습니다: ./kasl upgrade");
 * }
 * }</pre>
 */
public final class UpgradeGate {

    /** 안내 파일의 자리(jar 안). */
    static final String RESOURCE_DIR = "/kasl/upgrade/";

    /** 빌드가 만드는 안내 파일 목록(한 줄에 버전 하나). */
    static final String INDEX = RESOURCE_DIR + "index.txt";

    private UpgradeGate() {
    }

    /**
     * 항목 하나를 돌린 결과.
     *
     * @param item
     *            항목
     * @param results
     *            검사마다의 결과
     */
    public record ItemResult(UpgradeNotes.Item item, List<UpgradeChecks.Result> results) {

        public ItemResult {
            results = List.copyOf(results);
        }

        /** 검사가 있고 모두 통과했는가. */
        public boolean done() {
            return !results.isEmpty() && results.stream()
                    .allMatch(UpgradeChecks.Result::passed);
        }

        /** 남아서 릴리스 빌드를 막는가: 필수 항목인데 검사 중 하나라도 통과하지 못했다(검사가 없는 필수 항목은 막지 않는다). */
        public boolean blocking() {
            return item.level() == UpgradeNotes.Level.REQUIRED && results.stream()
                    .anyMatch(result -> !result.passed());
        }
    }

    /**
     * 버전 하나의 안내를 돌린 결과.
     *
     * @param notes
     *            안내
     * @param items
     *            항목마다의 결과
     */
    public record NotesResult(UpgradeNotes notes, List<ItemResult> items) {

        public NotesResult {
            items = List.copyOf(items);
        }
    }

    /** 이 도구에 든 안내 전부(버전 순). */
    public static List<UpgradeNotes> bundled() {
        List<UpgradeNotes> all = new ArrayList<>();
        String index = resource(INDEX);
        if (index == null) {
            return all;
        }
        for (String line : index.split("\n", -1)) {
            String version = line.strip();
            if (version.isEmpty()) {
                continue;
            }
            String text = resource(RESOURCE_DIR + version + ".txt");
            if (text == null) {
                throw new IllegalStateException("업그레이드 안내가 jar에 없습니다: " + version);
            }
            all.add(UpgradeNotes.parse(version, text));
        }
        all.sort(Comparator.comparing(notes -> SemVer.parse(notes.version())));
        return all;
    }

    /** {@code from} 초과 {@code to} 이하인 안내. {@code from}이 null이면 {@code to} 이하 전부. */
    public static List<UpgradeNotes> applicable(List<UpgradeNotes> all, @Nullable String from, String to) {
        SemVer upper = SemVer.parse(to);
        SemVer lower = from == null ? null : SemVer.parse(from);
        List<UpgradeNotes> selected = new ArrayList<>();
        for (UpgradeNotes notes : all) {
            SemVer version = SemVer.parse(notes.version());
            if (version.compareTo(upper) <= 0 && (lower == null || version.compareTo(lower) > 0)) {
                selected.add(notes);
            }
        }
        return selected;
    }

    /** 안내를 사이트에 돌린다. */
    public static List<NotesResult> evaluate(Path root, List<UpgradeNotes> notes) {
        List<NotesResult> results = new ArrayList<>();
        for (UpgradeNotes note : notes) {
            List<ItemResult> items = new ArrayList<>();
            for (UpgradeNotes.Item item : note.items()) {
                List<UpgradeChecks.Result> checks = new ArrayList<>();
                for (UpgradeNotes.Check check : item.checks()) {
                    checks.add(UpgradeChecks.evaluate(root, check));
                }
                items.add(new ItemResult(item, checks));
            }
            results.add(new NotesResult(note, items));
        }
        return results;
    }

    /**
     * 릴리스 빌드를 막는 남은 필수 항목. 사이트의 {@code gradle.properties}에서 {@code kaslUpgradedVersion}과 {@code kaslVersion}을 읽어 이 도구에
     * 든 안내를 돌린다.
     *
     * @return 남은 필수 항목마다 한 줄({@code KASL <버전>: <제목> (<검사>: <까닭>)}). 없으면 빈 목록
     * @throws IllegalStateException
     *             {@code kaslVersion}이 없을 때
     */
    public static List<String> pendingRequired(Path root) {
        return pendingRequired(root, bundled());
    }

    /**
     * {@link #pendingRequired(Path)}와 같되 볼 안내를 받는다(테스트가 항목이 있는 안내를 준다).
     *
     * @param all
     *            안내 전부(이 가운데 사이트의 버전 범위에 드는 것만 돌린다)
     */
    public static List<String> pendingRequired(Path root, List<UpgradeNotes> all) {
        Path properties = GradleProperties.of(root);
        String to = GradleProperties.get(properties, GradleProperties.KASL_VERSION);
        if (to == null) {
            throw new IllegalStateException(properties + "에 kaslVersion이 없습니다");
        }
        String from = GradleProperties.get(properties, GradleProperties.KASL_UPGRADED_VERSION);
        return pendingRequired(evaluate(root, applicable(all, from, to)));
    }

    /** 돌린 결과에서 남은 필수 항목의 줄. */
    public static List<String> pendingRequired(List<NotesResult> results) {
        List<String> lines = new ArrayList<>();
        for (NotesResult notes : results) {
            for (ItemResult item : notes.items()) {
                if (!item.blocking()) {
                    continue;
                }
                List<String> failed = new ArrayList<>();
                for (UpgradeChecks.Result result : item.results()) {
                    if (!result.passed()) {
                        failed.add(result.check()
                                .describe() + ": " + result.detail());
                    }
                }
                lines.add("KASL " + notes.notes()
                        .version() + ": "
                        + item.item()
                                .title()
                        + " (" + String.join("; ", failed) + ")");
            }
        }
        return lines;
    }

    private static @Nullable String resource(String name) {
        try (InputStream in = UpgradeGate.class.getResourceAsStream(name)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
