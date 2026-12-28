package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;
import org.jspecify.annotations.Nullable;

/**
 * 한 글에서 이미지에 붙인 설명. 글을 저장할 때 본문과 함께 {@code { fileId, altState, alt, longDescription }} 목록으로 온다.
 *
 * @param altState
 *            설명 상태
 * @param altText
 *            대체 텍스트. {@link AltState#DESCRIBED}이면 꼭 있어야 하고, 그 밖의 상태에서는 저장하지 않는다
 * @param longDescription
 *            이미지 내용을 옮긴 글(포스터의 글자, 도표의 내용). 없으면 {@code null}
 */
@ModuleApi
public record ImageDescription(AltState altState, @Nullable String altText, @Nullable String longDescription) {

    /**
     * 값을 다듬고 상태와 맞는지 확인한다.
     *
     * @throws IllegalArgumentException
     *             {@link AltState#DESCRIBED}인데 대체 텍스트가 비었을 때
     */
    public ImageDescription {
        altText = blankToNull(altText);
        longDescription = blankToNull(longDescription);
        if (altState == AltState.DESCRIBED && altText == null) {
            throw new IllegalArgumentException("대체 텍스트를 입력한 상태(DESCRIBED)에는 대체 텍스트가 있어야 합니다");
        }
        if (altState != AltState.DESCRIBED) {
            altText = null;
        }
    }

    /**
     * 대체 텍스트를 입력한 설명.
     */
    public static ImageDescription described(String altText) {
        return new ImageDescription(AltState.DESCRIBED, altText, null);
    }

    /**
     * 장식용 이미지.
     */
    public static ImageDescription decorative() {
        return new ImageDescription(AltState.DECORATIVE, null, null);
    }

    /**
     * 다른 관리자에게 설명을 맡긴 이미지.
     */
    public static ImageDescription requested() {
        return new ImageDescription(AltState.REQUESTED, null, null);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
