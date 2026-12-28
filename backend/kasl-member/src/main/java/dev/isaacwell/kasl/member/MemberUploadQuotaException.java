package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.core.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 회원이 올릴 수 있는 총 용량을 넘었다(413, {@code code}는 {@value #CODE}). 응답의 {@code usedBytes}·{@code quotaBytes}로 화면이 남은 용량을 알린다.
 * 파일 하나의 한도를 넘은 것은 이 예외가 아니라 올리기 거부({@code overLimit})다.
 */
public class MemberUploadQuotaException extends ApiException {

    /** 응답의 {@code code}. */
    public static final String CODE = "upload-quota-exceeded";

    private static final long serialVersionUID = 1L;

    private final long usedBytes;

    private final long quotaBytes;

    /**
     * @param usedBytes
     *            지금까지 쓴 용량
     * @param quotaBytes
     *            회원 한 명의 한도
     */
    public MemberUploadQuotaException(long usedBytes, long quotaBytes) {
        super(HttpStatus.CONTENT_TOO_LARGE, CODE, "kasl.member.error.upload-quota");
        this.usedBytes = usedBytes;
        this.quotaBytes = quotaBytes;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("usedBytes", usedBytes, "quotaBytes", quotaBytes);
    }
}
