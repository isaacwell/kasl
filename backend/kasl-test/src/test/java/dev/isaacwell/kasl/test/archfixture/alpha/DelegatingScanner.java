package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import java.io.InputStream;

/**
 * 규칙을 지키는 견본: 다른 검사기에 넘기는 검사기 구현(사이트가 기관 백신을 감쌀 때). 검사기 구현이 검사기를 부르는 것은 된다.
 */
public class DelegatingScanner implements MalwareScanner {

    private final MalwareScanner delegate;

    public DelegatingScanner(MalwareScanner delegate) {
        this.delegate = delegate;
    }

    @Override
    public ScanResult scan(InputStream content) {
        return delegate.scan(content);
    }
}
