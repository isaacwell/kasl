package dev.isaacwell.kasl.repotools.publictree;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.ExecutableBits;
import dev.isaacwell.kasl.repotools.checkleaks.CheckLeaksCommand;
import dev.isaacwell.kasl.repotools.text.PyText;

/**
 * 내부 저장소의 지금 커밋에서 공개 트리를 꺼낸다. 사람이 빠뜨린 것 때문에 고객 이름이 든 문서나 저장소 밖의 자료가 공개되지 않도록 다음을 차례로 확인한다.
 * <ol>
 * <li>커밋하지 않은 변경(추적하는 파일)이 있으면 멈춘다: 검사한 파일과 꺼낸 파일이 같아야 한다.
 * <li>내부 저장소에서 규칙 검사({@code check leaks}의 규칙 검사, 금지 단어 포함)를 돌린다. 공개할 커밋 메시지 파일을 주면 그 글에도 금지 단어가 없는지 본다.
 * <li>git이 추적하는 지금 커밋만 꺼낸다({@code git archive}. 작업 폴더를 복사하지 않는다: git이 무시하는 법령 원문·사전 검증 코드·작업 사본·빌드 산출물이 따라오지 않는다). 제외
 * 목록({@code scripts/public/exclude.txt})의 경로는 꺼내지 않는다.
 * <li>꺼낸 트리를 본다: 제외 경로가 남지 않았는가, 자리 표시({@code scripts/public/placeholders.txt}의 글자)가 남지 않았는가, {@code NOTICE}에 저작권자 줄이
 * 있는가.
 * </ol>
 * 하나라도 걸리면 결과 폴더를 만들지 않는다(꺼내던 폴더는 지운다). git 저장소로 만들거나 커밋·push하지 않는다: 그것은 사람이 한다.
 */
public final class PublicTree {

    /** 자리 표시 목록(공개 트리에 들어간다. 자기 자신은 찾지 않는다). */
    static final String PLACEHOLDERS_FILE = "scripts/public/placeholders.txt";

    /** 저작권자 줄: "Copyright 2026 이름"(연도는 숫자, "2026-2027"도 된다). 자리 표시는 따로 찾는다. */
    static final Pattern COPYRIGHT = Pattern
            .compile("^Copyright\\s+(?:\\([cC]\\)\\s+|©\\s*)?\\d{4}(?:\\s*[-–]\\s*\\d{4})?\\s+\\S.*$");

    private final Path root;
    private final PrintStream out;

    /**
     * @param root
     *            내부 저장소
     */
    public PublicTree(Path root, PrintStream out) {
        this.root = root;
        this.out = out;
    }

    /**
     * 공개 트리를 꺼낸다.
     *
     * @param dest
     *            결과 폴더. 없거나 비어 있어야 한다(부른 쪽이 정한다)
     * @param messageFile
     *            공개 커밋 메시지를 적은 파일. 주면 금지 단어를 본다
     * @return 통과 0, 걸린 것이 있으면 1
     */
    public int export(Path dest, @Nullable Path messageFile) {
        if (!clean()) {
            out.println(GuideText.fold("공개 트리: 커밋하지 않은 변경이 있습니다. 커밋한 뒤에 다시 실행하세요(꺼내는 것은 지금 커밋입니다)"));
            return Exit.FAIL;
        }
        List<String> excluded = CheckLeaksCommand.excludedPaths(root);
        if (excluded.isEmpty()) {
            out.println("공개 트리: 공개하지 않는 경로 목록(" + CheckLeaksCommand.EXCLUDE_FILE + ")이 없거나 비어 있습니다");
            return Exit.FAIL;
        }
        String commit = git("rev-parse", "HEAD").strip();

        out.println("== 규칙 검사 (비밀 값·개인정보 형식, 내부 주소, 금지 단어. 공개할 파일)");
        out.flush();
        boolean ok = CheckLeaksCommand.rules(root, out) == Exit.OK;
        if (messageFile != null) {
            ok &= messageOk(messageFile);
        }
        if (!ok) {
            out.println("공개 트리: 규칙 검사에 걸린 것이 있어 꺼내지 않았습니다");
            return Exit.FAIL;
        }

        Path partial = dest.resolveSibling(dest.getFileName() + ".partial");
        FileOps.deleteRecursively(partial);
        try {
            extract(commit, excluded, partial);
            out.println();
            out.println("== 꺼낸 트리 확인 (" + commit.substring(0, Math.min(12, commit.length())) + ")");
            List<String> files = files(partial);
            List<String> problems = new ArrayList<>();
            problems.addAll(excludedLeft(files, excluded));
            problems.addAll(placeholdersLeft(partial, files));
            problems.addAll(notice(partial));
            if (!problems.isEmpty()) {
                for (String problem : problems) {
                    out.println("  " + problem);
                }
                out.println("공개 트리: 걸린 것 " + problems.size() + "곳. 결과 폴더를 만들지 않았습니다");
                FileOps.deleteRecursively(partial);
                return Exit.FAIL;
            }
            if (Files.exists(dest)) {
                Files.delete(dest);
            }
            Files.move(partial, dest, StandardCopyOption.ATOMIC_MOVE);
            out.println("  파일 " + files.size() + "개, 뺀 경로: " + String.join(" ", excluded));
            return Exit.OK;
        } catch (IOException e) {
            FileOps.deleteRecursively(partial);
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            FileOps.deleteRecursively(partial);
            throw e;
        }
    }

    /** 추적하는 파일에 커밋하지 않은 변경이 없는가(새 파일은 꺼내지 않으므로 보지 않는다). */
    private boolean clean() {
        return git("status", "--porcelain", "--untracked-files=no").isBlank();
    }

    private boolean messageOk(Path messageFile) {
        String text;
        try {
            text = Files.readString(messageFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw DevToolException.fail("커밋 메시지 파일을 읽지 못했습니다: " + messageFile);
        }
        List<Integer> lines = CheckLeaksCommand.forbiddenWordLines(root, text);
        if (lines.isEmpty()) {
            out.println("커밋 메시지: 금지 단어 없음");
            return true;
        }
        out.println("== forbidden-word(커밋 메시지): " + lines.size() + "곳");
        for (int line : lines) {
            out.println("  " + messageFile.getFileName() + ":" + line);
        }
        return false;
    }

    /** {@code git archive}로 커밋을 꺼내 {@code target}에 푼다. 제외 경로는 pathspec으로 뺀다. */
    private void extract(String commit, List<String> excluded, Path target) throws IOException {
        Files.createDirectories(target);
        Path tar = target.resolveSibling(target.getFileName() + ".tar");
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString(), "archive", "--format=tar", "-o",
                tar.toString(), commit, "--", "."));
        for (String entry : excluded) {
            command.add(":(exclude,top)" + stripSlashes(entry));
        }
        try {
            ProcResult result = Proc.of(command)
                    .capture()
                    .run();
            if (!result.ok()) {
                throw DevToolException.fail("git archive가 실패했습니다: " + result.stderr()
                        .strip());
            }
            untar(tar, target);
        } finally {
            Files.deleteIfExists(tar);
        }
    }

    /** tar를 푼다. 실행 권한(POSIX)과 심볼릭 링크를 그대로 둔다. 링크를 만들 수 없는 OS면 git처럼 대상 경로를 글로 적은 파일로 둔다. */
    static void untar(Path tar, Path target) throws IOException {
        Path base = target.toAbsolutePath()
                .normalize();
        try (InputStream file = Files.newInputStream(tar);
                TarArchiveInputStream in = new TarArchiveInputStream(new BufferedInputStream(file),
                        StandardCharsets.UTF_8.name())) {
            TarArchiveEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.isGlobalPaxHeader() || entry.isPaxHeader()) {
                    continue;
                }
                Path path = base.resolve(entry.getName())
                        .normalize();
                if (!path.startsWith(base)) {
                    throw DevToolException.fail("트리 밖을 가리키는 항목: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(path);
                } else if (entry.isSymbolicLink()) {
                    Files.createDirectories(path.getParent());
                    try {
                        Files.createSymbolicLink(path, Path.of(entry.getLinkName()));
                    } catch (IOException | UnsupportedOperationException e) {
                        Files.writeString(path, entry.getLinkName(), StandardCharsets.UTF_8);
                    }
                } else {
                    Files.createDirectories(path.getParent());
                    Files.copy(in, path, StandardCopyOption.REPLACE_EXISTING);
                    if ((entry.getMode() & 0100) != 0 && ExecutableBits.posix(path)) {
                        Set<PosixFilePermission> permissions = EnumSet.copyOf(Files.getPosixFilePermissions(path));
                        permissions.addAll(EnumSet.of(PosixFilePermission.OWNER_EXECUTE,
                                PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_EXECUTE));
                        Files.setPosixFilePermissions(path, permissions);
                    }
                }
            }
        }
    }

    /** 트리의 파일과 링크(루트에 대한 {@code /} 경로, 이름 순). */
    static List<String> files(Path tree) throws IOException {
        try (Stream<Path> walk = Files.walk(tree)) {
            return walk.filter(path -> Files.isRegularFile(path) || Files.isSymbolicLink(path))
                    .map(path -> tree.relativize(path)
                            .toString()
                            .replace('\\', '/'))
                    .sorted(PyText.CODE_POINT_ORDER)
                    .toList();
        }
    }

    /** 제외 목록의 경로가 남았는가. git 폴더도 공개 트리에 있으면 안 된다. */
    static List<String> excludedLeft(List<String> files, List<String> excluded) {
        List<String> problems = new ArrayList<>();
        for (String name : files) {
            for (String entry : excluded) {
                if (CheckLeaksCommand.under(name, entry)) {
                    problems.add("공개하지 않는 경로가 남았습니다: " + name);
                }
            }
            if (CheckLeaksCommand.under(name, ".git/")) {
                problems.add("git 폴더가 들어 있습니다: " + name);
            }
        }
        return problems;
    }

    /** 자리 표시가 남은 곳({@code <경로>:<줄>: <자리 표시>}). 자리 표시 목록이 없거나 비면 그것도 걸린 것으로 적는다. */
    static List<String> placeholdersLeft(Path tree, List<String> files) {
        List<String> placeholders = CheckLeaksCommand.readConfLines(tree.resolve(PLACEHOLDERS_FILE));
        if (placeholders.isEmpty()) {
            return List.of("자리 표시 목록(" + PLACEHOLDERS_FILE + ")이 없거나 비어 있습니다");
        }
        List<String> problems = new ArrayList<>();
        for (String name : files) {
            Path path = tree.resolve(name);
            if (name.equals(PLACEHOLDERS_FILE) || Files.isSymbolicLink(path)) {
                continue;
            }
            String text;
            try {
                text = CheckLeaksCommand.decode(Files.readAllBytes(path));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (text == null) {
                continue;
            }
            int number = 0;
            for (String line : PyText.splitlines(text)) {
                number++;
                for (String placeholder : placeholders) {
                    if (line.contains(placeholder)) {
                        problems.add("자리 표시가 남았습니다: " + name + ":" + number + ": " + placeholder);
                    }
                }
            }
        }
        return problems;
    }

    /** {@code NOTICE}에 저작권자 줄({@link #COPYRIGHT})이 있는가. */
    static List<String> notice(Path tree) {
        Path notice = tree.resolve("NOTICE");
        if (!Files.isRegularFile(notice)) {
            return List.of("NOTICE가 없습니다(연도를 숫자로 적은 저작권자 줄, 예: Copyright 2026 이름)");
        }
        String text;
        try {
            text = Files.readString(notice, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String line : PyText.splitlines(text)) {
            if (COPYRIGHT.matcher(line.strip())
                    .matches()) {
                return List.of();
            }
        }
        return List.of("NOTICE에 저작권자 줄(연도를 숫자로 적은 Copyright 줄, 예: Copyright 2026 이름)이 없습니다");
    }

    private String git(String... args) {
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString()));
        command.addAll(List.of(args));
        ProcResult result = Proc.of(command)
                .capture()
                .stderr(Sink.capture())
                .run();
        if (!result.ok()) {
            throw DevToolException.fail("git " + args[0] + "이 실패했습니다: " + result.stderr()
                    .strip());
        }
        return result.out();
    }

    private static String stripSlashes(String entry) {
        String text = entry;
        while (text.endsWith("/")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
