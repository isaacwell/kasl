package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 설명이 끝나지 않은 이미지(설명 요청, 아직 정하지 않음) 때문에 할 수 없는 일. 응답은 409, {@code code}는 {@code description-required}이고 이미지 수가
 * {@code imageCount}로 실린다.
 *
 * <ul>
 * <li>공개할 수 없다({@code Publishing}): 이미지만 빼고 공개하지 않는다. 이미지가 빠지면 글의 뜻이 달라질 수 있기 때문이다.
 * <li>이미 공개된 글에 설명 요청 이미지를 넣을 수 없다({@link LinkedImages}, {@link HtmlBodies#save}): 글을 임시로 돌린 뒤 요청한다.
 * </ul>
 *
 * <p>
 * 다른 사람이 먼저 고친 409({@code conflict})와 달리 화면이 "다시 불러오기"가 아니라 이미지 설명을 채우게 안내해야 하므로 {@code code}로 구분한다.
 */
public class DescriptionRequiredException extends ApiException {

    /** 오류 종류의 고정된 이름. */
    public static final String CODE = "description-required";

    private static final long serialVersionUID = 1L;

    private final int count;

    /**
     * 공개할 수 없다.
     *
     * @param count
     *            설명이 필요한 이미지 수
     */
    public DescriptionRequiredException(int count) {
        this("kasl.publishing.error.description-required", count);
    }

    private DescriptionRequiredException(String messageKey, int count) {
        super(HttpStatus.CONFLICT, CODE, messageKey, count);
        this.count = count;
    }

    /**
     * 이미 공개된 글에 설명 요청 이미지를 넣으려 했다.
     *
     * @param count
     *            설명 요청으로 넣으려 한 이미지 수
     */
    public static DescriptionRequiredException requestedOnPublished(int count) {
        return new DescriptionRequiredException("kasl.files.error.requested-on-published", count);
    }

    /**
     * 설명이 필요한 이미지 수.
     */
    public int count() {
        return count;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("imageCount", count);
    }
}
