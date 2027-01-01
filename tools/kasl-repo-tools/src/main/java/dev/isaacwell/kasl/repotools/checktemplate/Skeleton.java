package dev.isaacwell.kasl.repotools.checktemplate;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.repotools.newsite.RepoSiteTemplate;

/**
 * 템플릿 지문({@code test new-site} ①-3). 이미 만든 사이트는 템플릿 원본의 변경을 받지 못한다(KASL이 관리하는 파일 밖의 파일은 사이트의 것이다). 그래서 템플릿이 바뀐 버전에는
 * 사이트가 할 일을 적은 업그레이드 안내가 있어야 한다. 릴리스할 때 지문을 {@code scripts/skeleton-released.txt}에
 * 적고({@code ./kasl-repo release freeze <버전>}), 다음 버전의 검사가 그것과 비교한다.
 */
public final class Skeleton {

    private Skeleton() {
    }

    /** 릴리스한 버전 하나의 지문. */
    record Released(String version, String fingerprint) {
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

    /** 릴리스 목록(파일 순서). 없거나 비었으면 빈 목록. {@code #}로 시작하는 줄과 빈 줄은 버린다. */
    static List<Released> released(Path file) throws IOException {
        List<Released> found = new ArrayList<>();
        if (!Files.isRegularFile(file)) {
            return found;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                continue;
            }
            String[] parts = text.split("\\s+", -1);
            if (parts.length != 2) {
                throw new IllegalStateException(file + ": 줄의 모양이 '<버전> <지문>'이 아닙니다: " + text);
            }
            found.add(new Released(parts[0], parts[1]));
        }
        return found;
    }

    /**
     * 지금 지문을 직전 릴리스와 비교한다.
     *
     * @param current
     *            지금 템플릿 지문
     * @param version
     *            지금 KASL 버전(gradle.properties의 version)
     * @param notesDir
     *            업그레이드 안내 폴더
     */
    static Result compare(List<Released> released, String current, String version, Path notesDir) {
        List<String> lines = new ArrayList<>();
        lines.add("템플릿 지문: " + current);
        if (released.isEmpty()) {
            lines.add(
                    "릴리스한 버전이 없습니다: 첫 릴리스 때 ./kasl-repo release freeze " + version + "로 이 지문을 적으세요");
            return new Result(lines, true, true);
        }
        Released last = released.getLast();
        lines.add("직전 릴리스: " + last.version() + " " + last.fingerprint());
        if (last.fingerprint()
                .equals(current)) {
            lines.add("템플릿이 직전 릴리스와 같습니다");
            return new Result(lines, true, false);
        }
        if (last.version()
                .equals(version)) {
            lines.add("템플릿이 릴리스한 버전 " + version + "에서 바뀌었는데 버전 번호가 그대로입니다: 버전 번호를 높이고 업그레이드 안내를 쓰세요");
            return new Result(lines, false, false);
        }
        Path notes = notesDir.resolve(version + ".txt");
        if (!Files.isRegularFile(notes)) {
            lines.add("템플릿이 " + last.version() + "에서 바뀌었는데 이 버전의 업그레이드 안내가 없습니다: " + notes
                    + " (이미 만든 사이트가 할 일을 적으세요. 형식은 kasl-devtools의 core.upgrade.UpgradeNotes)");
            return new Result(lines, false, false);
        }
        lines.add("템플릿이 " + last.version() + "에서 바뀌었고 이 버전의 업그레이드 안내가 있습니다: " + notes.getFileName());
        return new Result(lines, true, false);
    }

    /** {@code release freeze <버전>}의 한 단계: 지금 지문을 그 버전으로 적는다. 같은 버전의 줄이 있으면 바꾼다. */
    public static int freeze(Path root, String version, PrintStream out) throws IOException {
        String fingerprint = RepoSiteTemplate.fingerprint(RepoSiteTemplate.load(root));
        Path file = root.resolve(CheckTemplateCommand.SKELETON_RELEASED);
        record(file, version, fingerprint);
        out.println("템플릿 지문을 적었습니다: " + version + " " + fingerprint + " (" + file + ")");
        return Exit.OK;
    }

    /**
     * 릴리스 목록에 그 버전의 지문을 적는다. 같은 버전의 줄이 있으면 바꾼다. 줄 끝은 OS와 관계없이 LF다: 저장소에 커밋하는 파일이라 Windows에서
     * {@code Files.write(path, lines)}의 CRLF로 쓰면 작업 사본이 {@code .gitattributes}(LF)와 달라진다.
     */
    static void record(Path file, String version, String fingerprint) throws IOException {
        StringBuilder text = new StringBuilder();
        if (Files.isRegularFile(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.strip()
                        .startsWith(version + " ")) {
                    text.append(line)
                            .append('\n');
                }
            }
        }
        text.append(version)
                .append(' ')
                .append(fingerprint)
                .append('\n');
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    /** 지금 지문. 템플릿 원본이 없으면 null. */
    static @Nullable String current(Path root) {
        Path dir = RepoSiteTemplate.directory(root);
        return Files.isDirectory(dir) ? RepoSiteTemplate.fingerprint(RepoSiteTemplate.load(root)) : null;
    }
}
