package dev.isaacwell.kasl.exposure;

import dev.isaacwell.kasl.core.ApiException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 저장하려는 글에 개인정보 노출 후보가 있는데 아직 확인하지 않았다. 응답은 422, {@code code}는 {@code exposure-warning}이고 찾은 것의 요약이
 * {@code findings}(자리·종류·등급·건수·명단 여부)로 실린다. 찾은 값은 싣지 않는다.
 *
 * <p>
 * 막는 것이 아니라 묻는 것이다: 화면이 경고를 보이고 [그대로 저장]이나 [그대로 등록]을 고르면 같은 요청을 헤더
 * {@value ExposureFeature#CONFIRM_HEADER}{@code : true}와 함께 다시 보낸다. 대표번호·후원 계좌처럼 정상인 글이 있어서다.
 */
public class ExposureWarningException extends ApiException {

    /** 오류 종류의 고정된 이름. */
    public static final String CODE = "exposure-warning";

    private static final long serialVersionUID = 1L;

    private final transient List<ExposureFinding> findings;

    /**
     * @param findings
     *            찾은 것(비어 있지 않다)
     */
    public ExposureWarningException(List<ExposureFinding> findings) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, CODE, "kasl.exposure.error.warning", findings.stream()
                .mapToInt(ExposureFinding::count)
                .sum());
        this.findings = List.copyOf(findings);
    }

    /** 찾은 것. */
    public List<ExposureFinding> findings() {
        return findings;
    }

    @Override
    public Map<String, Object> properties() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (ExposureFinding finding : findings) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("field", finding.field());
            item.put("kind", finding.kind()
                    .name());
            item.put("grade", finding.grade()
                    .name());
            item.put("count", finding.count());
            item.put("list", finding.list());
            items.add(item);
        }
        return Map.of("findings", items);
    }
}
