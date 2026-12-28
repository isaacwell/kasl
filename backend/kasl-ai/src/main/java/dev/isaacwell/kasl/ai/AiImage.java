package dev.isaacwell.kasl.ai;

import java.util.Set;

/**
 * 공급자에 보내는 이미지 하나(이미지 입력). 앱은 픽셀을 디코딩하지 않고 보관된 파일의 바이트를 그대로 보낸다.
 */
public final class AiImage {

    private static final Set<String> MEDIA_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final String mediaType;

    private final byte[] data;

    private AiImage(String mediaType, byte[] data) {
        this.mediaType = mediaType;
        this.data = data;
    }

    /**
     * 만든다.
     *
     * @param mediaType
     *            {@code image/jpeg}, {@code image/png}, {@code image/webp} 가운데 하나
     * @param data
     *            파일의 바이트
     */
    public static AiImage of(String mediaType, byte[] data) {
        if (!MEDIA_TYPES.contains(mediaType)) {
            throw new IllegalArgumentException("보낼 수 없는 이미지 형식입니다: " + mediaType);
        }
        if (data.length == 0) {
            throw new IllegalArgumentException("이미지 내용이 비어 있습니다");
        }
        return new AiImage(mediaType, data.clone());
    }

    /** 이미지의 형식. */
    public String mediaType() {
        return mediaType;
    }

    /** 파일의 바이트(복사본). */
    public byte[] data() {
        return data.clone();
    }

    /** 바이트 수. */
    public int size() {
        return data.length;
    }
}
