package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * 커밋하는 생성 파일(프론트의 API 타입, {@code build-settings.ts})이 빌드에서 바뀌었는지 본다. 빌드 전후로 파일의 내용(SHA-256)을 찍어 비교한다.
 *
 * <ul>
 * <li>git을 쓰지 않는다: zip으로 받은 폴더에서도 같다. 비교하는 것은 "이번 빌드가 다시 쓴 것"이다(커밋이 아니라 빌드 전의 작업 트리와 비교한다).
 * <li>대상 폴더는 루트에 대한 경로이고 한 단계에 {@code *}를 둘 수 있다(예: {@code frontend/packages/kasl/src/*}{@code /generated}). 폴더 아래 파일을
 * 모두 본다. 없는 폴더는 빈 것으로 본다.
 * <li>새로 생긴 파일, 바뀐 파일, 없어진 파일을 모두 "바뀐 파일"로 센다. 경로는 OS와 무관하게 {@code /}로 적는다.
 * </ul>
 */
public final class GeneratedFiles {

    /** 바뀌었을 때 알리는 머리 줄(빌드는 그대로 통과). */
    public static final String CHANGED = "생성 파일이 변경되었습니다. 커밋에 추가하세요:";

    /** 엄격 모드({@code --check-generated})에서 실패할 때의 머리 줄. */
    public static final String DIFFERENT = "커밋된 생성 파일이 다시 만든 것과 다릅니다:";

    /** 엄격 모드에서 실패할 때의 끝 줄. */
    public static final String KEPT = "다시 만든 파일은 그대로 두었습니다. 확인한 뒤 커밋하세요";

    /** 빌드 명령의 옵션: 생성 파일이 다시 만든 것과 다르면 실패한다(check all과 CI가 쓴다). */
    public static final String CHECK_OPTION = "--check-generated";

    /**
     * 한 시점의 파일 내용.
     *
     * @param hashes
     *            루트에 대한 경로({@code /}) → SHA-256
     */
    public record Snapshot(Map<String, String> hashes) {

        public Snapshot {
            hashes = Map.copyOf(hashes);
        }
    }

    private GeneratedFiles() {
    }

    /**
     * 대상 폴더 아래 파일의 내용을 찍는다.
     *
     * @param root
     *            작업 공간 루트
     * @param dirs
     *            루트에 대한 대상 폴더({@code /}로 잇고, 한 단계에 {@code *}를 둘 수 있다)
     */
    public static Snapshot snapshot(Path root, List<String> dirs) {
        Map<String, String> hashes = new TreeMap<>();
        for (String dir : dirs) {
            for (Path folder : expand(root, dir)) {
                if (!Files.isDirectory(folder)) {
                    continue;
                }
                try (Stream<Path> files = Files.walk(folder)) {
                    for (Path file : files.filter(Files::isRegularFile)
                            .toList()) {
                        hashes.put(relative(root, file), sha256(file));
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException("생성 파일을 읽지 못했습니다: " + folder, e);
                }
            }
        }
        return new Snapshot(hashes);
    }

    /** 두 시점 사이에 생기거나 바뀌거나 없어진 파일(경로 차례). */
    public static List<String> changes(Snapshot before, Snapshot after) {
        Set<String> paths = new TreeSet<>(before.hashes()
                .keySet());
        paths.addAll(after.hashes()
                .keySet());
        List<String> changed = new ArrayList<>();
        for (String path : paths) {
            if (!Objects.equals(before.hashes()
                    .get(path),
                    after.hashes()
                            .get(path))) {
                changed.add(path);
            }
        }
        return changed;
    }

    /** 바뀐 파일을 알린다(없으면 찍지 않는다). */
    public static void announce(PrintStream out, List<String> changed) {
        if (changed.isEmpty()) {
            return;
        }
        out.println(CHANGED);
        for (String path : changed) {
            out.println("  " + path);
        }
        out.flush();
    }

    /** 엄격 모드의 실패 문구(여러 줄). */
    public static String failure(List<String> changed) {
        StringBuilder text = new StringBuilder(DIFFERENT);
        for (String path : changed) {
            text.append("\n  ")
                    .append(path);
        }
        return text.append('\n')
                .append(KEPT)
                .toString();
    }

    private static List<Path> expand(Path root, String dir) {
        List<Path> current = List.of(root);
        for (String part : dir.split("/", -1)) {
            if (part.isEmpty()) {
                continue;
            }
            List<Path> next = new ArrayList<>();
            for (Path base : current) {
                if (!part.equals("*")) {
                    next.add(base.resolve(part));
                    continue;
                }
                if (!Files.isDirectory(base)) {
                    continue;
                }
                try (Stream<Path> children = Files.list(base)) {
                    children.filter(Files::isDirectory)
                            .sorted()
                            .forEach(next::add);
                } catch (IOException e) {
                    throw new UncheckedIOException("폴더를 읽지 못했습니다: " + base, e);
                }
            }
            current = next;
        }
        return current;
    }

    private static String relative(Path root, Path file) {
        return root.relativize(file)
                .toString()
                .replace('\\', '/');
    }

    private static String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(digest.digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
