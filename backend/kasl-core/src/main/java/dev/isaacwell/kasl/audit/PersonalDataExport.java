package dev.isaacwell.kasl.audit;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;

/**
 * 개인정보가 든 내려받기 파일. "개인정보 처리" 메뉴의 내려받기 API({@code EXPORT})가 돌려준다 (안전성 확보조치 기준 제12조).
 *
 * <p>
 * 코어가 응답을 쓰기 직전에 파일 이름과 형식을 응답 헤더에 싣고, 파일에 담긴 정보주체의 참조와 요청의 사유({@code reason})를 감사 로그에 남긴다. 사유가 없는 요청은 핸들러에 닿기 전에 400으로
 * 거부된다. 기능 코드는 파일의 내용만 만든다.
 *
 * <pre>
 * &#64;GetMapping("/api/admin/members/export")
 * &#64;RequiresPermission(menu = "member", action = PermissionAction.EXPORT)
 * &#64;RequiresReauth
 * PersonalDataExport export() {
 *     return new PersonalDataExport("members.csv", MediaType.parseMediaType("text/csv"), bytes, subjectRefs);
 * }
 * </pre>
 */
public final class PersonalDataExport extends ByteArrayResource {

    private final String filename;

    private final MediaType mediaType;

    private final List<String> subjectRefs;

    /**
     * @param filename
     *            내려받는 파일의 이름
     * @param mediaType
     *            파일의 형식
     * @param content
     *            파일의 내용
     * @param subjectRefs
     *            파일에 담긴 정보주체의 참조({@link PersonalDataView#subjectRef()}와 같은 형식)
     */
    public PersonalDataExport(String filename, MediaType mediaType, byte[] content, List<String> subjectRefs) {
        super(content, filename);
        this.filename = filename;
        this.mediaType = mediaType;
        this.subjectRefs = List.copyOf(subjectRefs);
    }

    @Override
    public String getFilename() {
        return filename;
    }

    /**
     * 파일의 형식.
     */
    public MediaType mediaType() {
        return mediaType;
    }

    /**
     * 파일에 담긴 정보주체의 참조.
     */
    public List<String> subjectRefs() {
        return subjectRefs;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }
}
