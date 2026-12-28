package dev.isaacwell.kasl.devtools.site.samples;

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
 * 견본 기능의 원본: 데모 사이트의 소스(경로는 데모 사이트 폴더에 대한 {@code /} 구분 경로 → 바이트). jar 안의 {@code kasl/samples/samples.zip}에서 읽는다(빌드의
 * {@code packSamples}가 {@code examples/demo-site}를 묶는다). 도구와 같은 jar라 사이트의 KASL 버전과 맞는다.
 */
public final class SampleBundle {

    static final String RESOURCE = "/kasl/samples/samples.zip";

    private static @Nullable SampleBundle bundled;

    private final Map<String, byte[]> files;

    /** 경로 → 내용으로 만든다(테스트). */
    public SampleBundle(Map<String, byte[]> files) {
        TreeMap<String, byte[]> copy = new TreeMap<>();
        files.forEach((path, content) -> copy.put(path, content.clone()));
        this.files = Collections.unmodifiableMap(copy);
    }

    /** 이 jar에 든 견본. */
    public static synchronized SampleBundle bundled() {
        SampleBundle bundle = bundled;
        if (bundle == null) {
            bundle = load();
            bundled = bundle;
        }
        return bundle;
    }

    private static SampleBundle load() {
        Map<String, byte[]> files = new TreeMap<>();
        try (InputStream in = SampleBundle.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("견본이 jar에 없습니다: " + RESOURCE);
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
        return new SampleBundle(files);
    }

    /** 경로 → 내용(이름 순, 바꿀 수 없다. 내용 배열은 고치지 않는다). */
    public Map<String, byte[]> files() {
        return files;
    }
}
