package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import java.io.ByteArrayInputStream;

/**
 * 규칙 위반 견본: 업로드를 FileUploads에 올리지 않고 검사기를 직접 부른다.
 */
public class ScansUploadDirectly {

    private final MalwareScanner scanner;

    public ScansUploadDirectly(MalwareScanner scanner) {
        this.scanner = scanner;
    }

    /** 깨끗한지만 본다(감사 로그·운영 알림·서버 백신의 판별이 빠진다). */
    public boolean clean(byte[] content) {
        return scanner.scan(new ByteArrayInputStream(content))
                .status() == ScanResult.Status.CLEAN;
    }
}
