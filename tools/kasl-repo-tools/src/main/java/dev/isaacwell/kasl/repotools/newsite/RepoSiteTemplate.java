package dev.isaacwell.kasl.repotools.newsite;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.ManagedDocs;
import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.newsite.SiteGenerator;
import dev.isaacwell.kasl.newsite.SiteQuestions;
import dev.isaacwell.kasl.newsite.SiteRequest;
import dev.isaacwell.kasl.newsite.SiteTemplate;
import dev.isaacwell.kasl.newsite.SiteWriter;

/**
 * KASL 저장소의 템플릿 원본({@code tools/kasl-new-site/src/main/site-template})을 작업 폴더에서 바로 읽는다. 검사(check deploy, test
 * new-site)가 빌드한 jar가 아니라 지금 고친 파일로 사이트를 만들고, 템플릿 지문을 구한다.
 */
public final class RepoSiteTemplate {

    private RepoSiteTemplate() {
    }

    /**
     * 질문의 답에 견본 사이트가 늘 주는 답(기관의 법적 성격 질문 2~6, 보관 기간과 이유, CI: {@link SiteRequest#SAMPLE_CHOICES})을 더한다. 이미 있는 이름은 그대로
     * 둔다.
     */
    public static Map<String, String> withSampleChoices(Map<String, String> given) {
        Map<String, String> all = new TreeMap<>(SiteRequest.SAMPLE_CHOICES);
        all.putAll(given);
        return all;
    }

    /** 저장소 안의 템플릿 원본 폴더. */
    public static Path directory(Path root) {
        return root.resolve(Workspace.SITE_TEMPLATE);
    }

    /**
     * 작업 폴더의 템플릿 원본(경로는 {@code /} 구분). jar의 원본처럼 KASL 문서의 관리 사본({@code docs/recipes/}, {@code docs/site-guide/} →
     * {@code .claude/kasl/docs/}, {@link ManagedDocs})을 함께 넣는다.
     */
    public static SiteTemplate load(Path root) {
        Map<String, byte[]> files = new TreeMap<>();
        walk(directory(root), "", files);
        for (String section : ManagedDocs.SECTIONS) {
            walk(root.resolve("docs")
                    .resolve(section), ManagedDocs.PREFIX + section + "/", files);
        }
        return new SiteTemplate(files);
    }

    private static void walk(Path dir, String prefix, Map<String, byte[]> files) {
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path path : walk.filter(Files::isRegularFile)
                    .toList()) {
                files.put(prefix + dir.relativize(path)
                        .toString()
                        .replace('\\', '/'), Files.readAllBytes(path));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 템플릿 지문: 경로와 내용을 이름 순으로 이은 SHA-256. 템플릿 원본이 바뀌면 달라진다(업그레이드 안내가 필요한지 보는 기준).
     */
    public static String fingerprint(SiteTemplate template) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String path : template.paths()) {
                byte[] content = template.read(path);
                digest.update(path.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(content == null ? new byte[0] : content);
                digest.update((byte) 0);
            }
            return HexFormat.of()
                    .formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 작업 폴더의 템플릿 원본으로 사이트를 만들어 {@code target}에 쓴다(값 검증과 기본값은 생성기와 같다). 관리자 주소와 첫 관리자 아이디를 주지 않으면 자리 표시가 남는다(웹 생성기처럼
     * 사이트에서 {@code site init}이 채운다).
     *
     * @param given
     *            질문의 답({@code site_code} 등)
     * @param version
     *            KASL 버전
     * @param kaslRepo
     *            폴더 저장소의 URI. null이면 넣지 않는다
     */
    public static List<SiteFile> generate(Path root, Path target, Map<String, String> given, String version,
            @Nullable String kaslRepo) throws IOException {
        Map<String, String> answers = SiteQuestions.resolve(given, null);
        List<SiteFile> files = SiteGenerator.generate(SiteRequest.of(answers, version, kaslRepo), load(root));
        SiteWriter.write(target, files);
        return files;
    }
}
