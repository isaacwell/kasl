package dev.isaacwell.kasl.test.archfixture.alpha;

import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;

/**
 * 규칙 위반 견본: 올린 파일의 내용을 컨트롤러가 직접 읽는다(서버 백신이 막은 파트 파일을 차단으로 가르지 못한다).
 */
public class ReadsUploadedPart {

    /** 파트를 바이트로 읽는다. */
    public int size(MultipartFile file) throws IOException {
        return file.getBytes().length;
    }
}
