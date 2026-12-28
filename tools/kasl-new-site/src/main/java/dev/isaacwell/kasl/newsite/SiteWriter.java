package dev.isaacwell.kasl.newsite;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * 만든 파일을 폴더에 쓰고 git 저장소를 만든다(CLI가 쓴다. 웹 생성기는 zip으로 묶는다).
 *
 * <p>
 * 실행 비트: POSIX 파일 시스템이면 파일에 준다. Windows에는 실행 비트가 없어서 git 색인에 준다({@code git update-index --chmod=+x}). 그래야 그 저장소를
 * 리눅스·macOS에서 받아도 스크립트가 실행된다. git은 {@code git init}과 {@code git add}까지만 한다. 첫 커밋은 이름과 서명이 사람의 설정이라 사람이 한다.
 */
public final class SiteWriter {

    private SiteWriter() {
    }

    /** 대상 폴더가 없거나 비어 있는지 본다. 아니면 {@link NewSiteException#FAIL}. */
    public static void requireEmpty(Path target) throws IOException {
        if (Files.exists(target)) {
            if (!Files.isDirectory(target)) {
                throw NewSiteException.fail("대상이 폴더가 아닙니다: " + target);
            }
            try (Stream<Path> entries = Files.list(target)) {
                if (entries.findAny()
                        .isPresent()) {
                    throw NewSiteException.fail("대상 폴더가 비어 있지 않습니다: " + target);
                }
            }
        }
    }

    /** 파일을 쓴다. 대상 폴더 밖을 가리키는 경로가 있으면 {@link NewSiteException#FAIL}. */
    public static void write(Path target, List<SiteFile> files) throws IOException {
        Files.createDirectories(target);
        for (SiteFile file : files) {
            Path path = target.resolve(file.path())
                    .normalize();
            if (!path.startsWith(target)) {
                throw NewSiteException.fail("템플릿의 경로가 대상 폴더 밖을 가리킵니다: " + file.path());
            }
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(path, file.content());
            if (file.executable()) {
                makeExecutable(path);
            }
        }
    }

    private static void makeExecutable(Path path) throws IOException {
        PosixFileAttributeView view = Files.getFileAttributeView(path, PosixFileAttributeView.class);
        if (view == null) {
            return;
        }
        Set<PosixFilePermission> permissions = view.readAttributes()
                .permissions();
        permissions.add(PosixFilePermission.OWNER_EXECUTE);
        permissions.add(PosixFilePermission.GROUP_EXECUTE);
        permissions.add(PosixFilePermission.OTHERS_EXECUTE);
        view.setPermissions(permissions);
    }

    /** 이 OS가 파일의 실행 비트를 갖는가. */
    static boolean posix(Path target) {
        return Files.getFileAttributeView(target, PosixFileAttributeView.class) != null;
    }

    /** {@link #gitInit}의 결과. */
    public enum GitInit {
        /** 저장소를 만들고 파일을 스테이징했다. */
        DONE,
        /** 이 PC에 git이 없다. */
        NO_GIT,
        /** git이 오류로 끝났다. git의 출력을 그대로 찍었다. */
        FAILED
    }

    /**
     * {@code git init}과 {@code git add --all}. Windows처럼 실행 비트가 없는 파일 시스템이면 git 색인에 준다.
     *
     * @return 저장소를 만들었는지, 만들지 못했으면 그 까닭
     */
    public static GitInit gitInit(Path target, List<SiteFile> files, PrintStream out)
            throws IOException, InterruptedException {
        GitInit init = git(target, out, "init", "--quiet");
        if (init != GitInit.DONE) {
            return init;
        }
        if (git(target, out, "add", "--all") != GitInit.DONE) {
            throw NewSiteException.fail("git add가 실패했습니다: " + target);
        }
        if (!posix(target)) {
            List<String> command = new ArrayList<>(List.of("update-index", "--chmod=+x", "--"));
            for (SiteFile file : files) {
                if (file.executable()) {
                    command.add(file.path());
                }
            }
            if (command.size() > 3 && git(target, out, command.toArray(String[]::new)) != GitInit.DONE) {
                throw NewSiteException.fail("git update-index --chmod=+x가 실패했습니다: " + target);
            }
        }
        return GitInit.DONE;
    }

    private static GitInit git(Path dir, PrintStream out, String... args) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(gitExecutable());
        command.addAll(List.of(args));
        // Windows의 Java는 인자 안의 큰따옴표를 이스케이프하지 않아 인자가 쪼개진다. kasl-devtools의 WindowsCommandLine도 같은 이유로 막는다
        // (kasl-devtools가 이 모듈에 의존하므로 여기서 그것을 쓸 수 없다)
        for (String arg : command) {
            if (arg.indexOf('"') >= 0) {
                throw new IllegalArgumentException("git 인자에 큰따옴표가 있습니다(Windows에서 쪼개집니다): " + arg);
            }
        }
        Process process;
        try {
            process = new ProcessBuilder(command).directory(dir.toFile())
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException e) {
            return GitInit.NO_GIT;
        }
        process.getOutputStream()
                .close();
        byte[] output = process.getInputStream()
                .readAllBytes();
        if (!process.waitFor(5, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            throw NewSiteException.fail("git " + args[0] + "이 끝나지 않습니다");
        }
        if (process.exitValue() != 0) {
            out.write(output);
            out.flush();
            return GitInit.FAILED;
        }
        return GitInit.DONE;
    }

    private static String gitExecutable() {
        return System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT)
                .startsWith("windows") ? "git.exe" : "git";
    }
}
