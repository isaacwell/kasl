package dev.isaacwell.kasl.files;

import java.util.Optional;

/**
 * 이미지의 저장 형식. JPEG(사진)와 PNG(로고, 그림)뿐이다.
 */
public enum ImageFormat {

    /** 사진. 품질 82로 다시 인코딩한다. */
    JPEG("image/jpeg", "jpg"),

    /** 로고와 그림. 투명도를 유지한다. */
    PNG("image/png", "png");

    private final String contentType;

    private final String extension;

    ImageFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    /**
     * 내용 형식({@code image/jpeg}, {@code image/png}).
     */
    public String contentType() {
        return contentType;
    }

    /**
     * 저장 이름의 확장자({@code jpg}, {@code png}).
     */
    public String extension() {
        return extension;
    }

    /**
     * 내용 형식으로 찾는다.
     */
    public static Optional<ImageFormat> ofContentType(String contentType) {
        for (ImageFormat format : values()) {
            if (format.contentType.equals(contentType)) {
                return Optional.of(format);
            }
        }
        return Optional.empty();
    }
}
