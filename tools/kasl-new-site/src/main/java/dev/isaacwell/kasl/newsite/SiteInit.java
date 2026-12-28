package dev.isaacwell.kasl.newsite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * 사이트의 비밀스러운 값(관리자 주소, 첫 관리자 아이디)을 이 PC에서 채운다.
 *
 * <p>
 * 두 값은 짐작하기 어려워야 하므로 웹 생성기의 서버를 거치면 안 된다. 그래서 생성 핵심은 자리 표시({@link #placeholder}: {@code KASL-INIT-admin_path},
 * {@code KASL-INIT-admin_username})만 넣고, 이 클래스가 사이트 폴더의 글 파일에서 자리 표시를 찾아 바꾼다. kasl-devtools의 {@code site init}과 이 생성기의
 * CLI가 같은 코드를 부른다. 자리 표시는 관리자 주소의 형식(/로 시작)과 아이디의 형식(소문자)에 맞지 않아, 채우지 않은 채로는 앱이 시작하지 않는다.
 *
 * <p>
 * 주지 않은 값은 무작위로 만든다. 관리자 주소는 {@code /mgr-} 뒤에 16진수 24자리(96비트), 첫 관리자 아이디는 {@code owner-} 뒤에 16진수 8자리(32비트)이고, 운영체제의 암호용
 * 난수({@link SecureRandom})를 쓴다.
 */
public final class SiteInit {

    private static final String PREFIX = "KASL-INIT-";

    /** 자리 표시를 찾지 않는 폴더(git, 내려받은 의존성, 빌드 산출물). */
    private static final Set<String> SKIP_DIRECTORIES = Set.of(".git", "node_modules", "build", "dist", ".gradle");

    private static final SecureRandom RANDOM = new SecureRandom();

    private SiteInit() {
    }

    /** 값의 자리 표시. */
    public static String placeholder(String name) {
        return PREFIX + name;
    }

    /** 무작위 관리자 주소(96비트). */
    public static String randomAdminPath() {
        return "/mgr-" + randomHex(12);
    }

    /** 무작위 첫 관리자 아이디(32비트). */
    public static String randomAdminUsername() {
        return "owner-" + randomHex(4);
    }

    private static String randomHex(int bytes) {
        byte[] value = new byte[bytes];
        RANDOM.nextBytes(value);
        return HexFormat.of()
                .formatHex(value);
    }

    /**
     * 채운 결과.
     *
     * @param changedFiles
     *            바꾼 파일(사이트 루트에 대한 {@code /} 구분 경로, 이름 순). 비었으면 이미 채운 사이트다
     * @param adminPathGenerated
     *            관리자 주소를 무작위로 만들었는가
     * @param adminUsernameGenerated
     *            첫 관리자 아이디를 무작위로 만들었는가
     */
    public record Result(List<String> changedFiles, boolean adminPathGenerated, boolean adminUsernameGenerated) {

        /** 채울 자리가 없었다(이미 채운 사이트). */
        public boolean alreadyDone() {
            return changedFiles.isEmpty();
        }
    }

    /**
     * 사이트 폴더의 자리 표시를 채운다.
     *
     * @param adminPath
     *            관리자 주소. null이면 무작위로 만든다
     * @param adminUsername
     *            첫 관리자 아이디. null이면 무작위로 만든다
     * @throws NewSiteException
     *             준 값이 검증에 걸릴 때({@link NewSiteException#INVALID})
     */
    public static Result apply(Path root, @Nullable String adminPath, @Nullable String adminUsername)
            throws IOException {
        check(SiteQuestions.ADMIN_PATH, adminPath);
        check(SiteQuestions.ADMIN_USERNAME, adminUsername);
        String path = adminPath == null ? randomAdminPath() : adminPath;
        String username = adminUsername == null ? randomAdminUsername() : adminUsername;
        String pathMark = placeholder(SiteQuestions.ADMIN_PATH);
        String usernameMark = placeholder(SiteQuestions.ADMIN_USERNAME);
        List<String> changed = new ArrayList<>();
        boolean[] seen = new boolean[2];
        for (Path file : textFiles(root)) {
            byte[] bytes = Files.readAllBytes(file);
            if (TextFiles.isBinary(bytes)) {
                continue;
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (!text.contains(PREFIX)) {
                continue;
            }
            seen[0] |= text.contains(pathMark);
            seen[1] |= text.contains(usernameMark);
            String replaced = text.replace(pathMark, path)
                    .replace(usernameMark, username);
            if (!replaced.equals(text)) {
                Files.writeString(file, replaced, StandardCharsets.UTF_8);
                changed.add(root.relativize(file)
                        .toString()
                        .replace('\\', '/'));
            }
        }
        changed.sort(null);
        return new Result(changed, seen[0] && adminPath == null, seen[1] && adminUsername == null);
    }

    private static void check(String name, @Nullable String value) {
        if (value != null) {
            String error = SiteQuestions.validate(name, value);
            if (error != null) {
                throw NewSiteException.invalid(name + ": " + error);
            }
        }
    }

    private static List<Path> textFiles(Path root) throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                Path name = dir.getFileName();
                if (!dir.equals(root) && name != null && SKIP_DIRECTORIES.contains(name.toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile()) {
                    files.add(file);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return files;
    }
}
