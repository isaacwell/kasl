package dev.isaacwell.kasl.newsite;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.jspecify.annotations.Nullable;

/**
 * 템플릿 원본: 파일의 경로 → 바이트. 경로는 {@code /}로 구분하고 {@code .tmpl}과 {@code __package__}가 남아 있다.
 *
 * <p>
 * jar 안의 {@code kasl/new-site/template.zip}에서 읽는다. 빌드가 {@code tools/kasl-new-site/src/main/site-template}과 KASL 문서의 관리
 * 사본({@code docs/recipes/}, {@code docs/site-guide/} → {@code .claude/kasl/docs/}, {@link ManagedDocs})을 이 zip으로 묶는다.
 */
public final class SiteTemplate {

    static final String RESOURCE = "/kasl/new-site/template.zip";

    private static @Nullable SiteTemplate bundled;

    private final Map<String, byte[]> files;

    /**
     * 경로 → 내용으로 만든다. KASL 문서의 관리 사본({@link ManagedDocs#PREFIX} 아래)은 여기서 사본에 맞게 바꾼다({@link ManagedDocs#rewriteAll}). 그래서
     * jar에서 읽든 KASL 저장소의 작업 폴더에서 읽든 같은 글이 된다.
     */
    public SiteTemplate(Map<String, byte[]> files) {
        TreeMap<String, byte[]> copy = new TreeMap<>();
        files.forEach((path, content) -> copy.put(path, content.clone()));
        this.files = Collections.unmodifiableMap(ManagedDocs.rewriteAll(copy));
    }

    /** 이 jar에 든 템플릿 원본. */
    public static synchronized SiteTemplate bundled() {
        SiteTemplate template = bundled;
        if (template == null) {
            template = load();
            bundled = template;
        }
        return template;
    }

    private static SiteTemplate load() {
        Map<String, byte[]> files = new TreeMap<>();
        try (InputStream in = SiteTemplate.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("템플릿 원본이 jar에 없습니다: " + RESOURCE);
            }
            try (ZipInputStream zip = new ZipInputStream(in)) {
                for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (!entry.isDirectory()) {
                        files.put(entry.getName(), zip.readAllBytes());
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new SiteTemplate(files);
    }

    /** 모든 파일의 경로(이름 순). */
    public Iterable<String> paths() {
        return files.keySet();
    }

    /** 이 경로의 파일 내용. 없으면 null. */
    public byte @Nullable [] read(String path) {
        byte[] content = files.get(path);
        return content == null ? null : content.clone();
    }
}
