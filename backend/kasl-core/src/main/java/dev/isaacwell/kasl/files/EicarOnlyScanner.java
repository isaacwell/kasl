package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * EICAR 테스트 문자열만 탐지하는 테스트용 검사기. 개발 PC가 {@code clamd} 없이 뜰 때 쓴다. <b>실제 악성프로그램은 잡지 못한다.</b> 운영 환경에서는 이 검사기로 시작할 수 없다.
 *
 * <p>
 * EICAR 문자열은 백신 동작을 확인하려고 만든 해가 없는 68바이트 글자다. 소스에 그대로 적으면 개발 PC의 백신이 이 파일을 잡을 수 있어 둘로 나눠 적는다.
 */
@ModuleApi
public class EicarOnlyScanner implements MalwareScanner {

    /** 탐지했을 때 돌려주는 이름. */
    public static final String SIGNATURE = "Eicar-Test-Signature";

    private static final byte[] EICAR = ("X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-" + "STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")
            .getBytes(StandardCharsets.US_ASCII);

    /**
     * EICAR 테스트 문자열(68바이트). 테스트가 "탐지되는 파일"을 만들 때 쓴다.
     */
    public static byte[] eicar() {
        return EICAR.clone();
    }

    /** 실제 악성프로그램을 잡지 못하므로 운영 환경에서는 쓸 수 없다. */
    @Override
    public boolean testOnly() {
        return true;
    }

    @Override
    public ScanResult scan(InputStream content) {
        try {
            return contains(content, EICAR) ? ScanResult.infected(SIGNATURE) : ScanResult.clean();
        } catch (IOException e) {
            return ScanResult.unavailable("내용을 읽을 수 없음");
        }
    }

    private static boolean contains(InputStream content, byte[] pattern) throws IOException {
        // 패턴의 첫 글자('X')가 패턴 안에서 되풀이되므로 단순 비교 대신 KMP로 찾는다.
        int[] failure = new int[pattern.length];
        for (int i = 1, k = 0; i < pattern.length; i++) {
            while (k > 0 && pattern[i] != pattern[k]) {
                k = failure[k - 1];
            }
            if (pattern[i] == pattern[k]) {
                k++;
            }
            failure[i] = k;
        }
        byte[] buffer = new byte[8192];
        int matched = 0;
        int read;
        while ((read = content.read(buffer)) != -1) {
            for (int i = 0; i < read; i++) {
                while (matched > 0 && buffer[i] != pattern[matched]) {
                    matched = failure[matched - 1];
                }
                if (buffer[i] == pattern[matched]) {
                    matched++;
                }
                if (matched == pattern.length) {
                    return true;
                }
            }
        }
        return false;
    }
}
