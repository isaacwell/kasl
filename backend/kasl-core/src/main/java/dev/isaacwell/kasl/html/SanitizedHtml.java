package dev.isaacwell.kasl.html;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 정화 결과.
 *
 * @param html
 *            저장본. 허용 목록의 태그와 속성만 있고 {@code style}·{@code id}·{@code class}가 없다
 * @param version
 *            정화 규칙 버전. 글의 {@code html_sanitizer_version} 열에 적는다
 * @param issues
 *            저장을 막아야 하는 문제와 건수. 비어 있어야 저장한다
 * @param fileIds
 *            본문에 쓰인 이미지의 파일 id(나온 순서, 겹치지 않게)
 * @param droppedImages
 *            파일 id가 없어 뺀 이미지 수(다른 곳에서 붙여 넣은 주소만 있는 이미지)
 */
public record SanitizedHtml(String html, int version, Map<HtmlIssue, Integer> issues, List<String> fileIds,
        int droppedImages) {

    public SanitizedHtml {
        issues = issues.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(issues));
        fileIds = List.copyOf(fileIds);
    }

    /**
     * 저장해도 되는지(문제가 없는지).
     */
    public boolean clean() {
        return issues.isEmpty();
    }
}
