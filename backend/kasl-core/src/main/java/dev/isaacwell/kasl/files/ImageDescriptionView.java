package dev.isaacwell.kasl.files;

import org.jspecify.annotations.Nullable;

/**
 * 글에 붙은 이미지 하나의 설명({@link ImageDescriptionRequest}의 짝). 에디터의 {@code EditorImageDescription}과 같은 모양이다.
 *
 * @param fileId
 *            파일 id
 * @param altState
 *            설명 상태
 * @param alt
 *            대체 텍스트. {@code DESCRIBED}가 아니면 빈 문자열
 * @param longDescription
 *            이미지 내용을 옮긴 글. 없으면 빈 문자열
 * @param focalPoint
 *            잘라 보여 줄 때의 기준점. 정하지 않았으면 {@code null}
 */
public record ImageDescriptionView(String fileId, AltState altState, String alt, String longDescription,
        PublicImage.@Nullable FocalPoint focalPoint) {

    /**
     * 기준점 없이 만든다.
     */
    public ImageDescriptionView(String fileId, AltState altState, String alt, String longDescription) {
        this(fileId, altState, alt, longDescription, null);
    }
}
