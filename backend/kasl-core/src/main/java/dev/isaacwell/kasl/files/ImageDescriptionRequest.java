package dev.isaacwell.kasl.files;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * 글에 붙이는 이미지 하나와 그 설명. 본문의 이미지는 저장본 HTML과 따로 이 목록으로 보내고({@link BodyRequest}), 대표 이미지 같은 자리의 이미지도 같은 모양으로 보낸다
 * ({@link LinkedImages}). 설명은 글과 파일의 연결에 둔다.
 *
 * @param fileId
 *            파일 id
 * @param altState
 *            설명 상태: 대체 텍스트를 입력함, 장식용, 설명 요청
 * @param alt
 *            대체 텍스트. {@code DESCRIBED}일 때만 본다
 * @param longDescription
 *            이미지 내용을 옮긴 글. 글자나 도표가 있는 이미지(포스터, 조직도)면 글자를 모두 옮기고 도표의 내용을 풀어 쓴다. 관리자 화면은 "이미지에 글자나 도표가 있음"을 체크하면 필수로 받는다
 * @param focalPoint
 *            잘라 보여 줄 때의 기준점(선택). 보내지 않으면({@code null}) 지금 값을 그대로 둔다: 본문의 이미지처럼 기준점을 쓰지 않는 자리는 보내지 않는다. 기준점을 없애려면
 *            가운데({@code 0.5, 0.5})를 보낸다
 */
public record ImageDescriptionRequest(@NotBlank @Size(max = 64) String fileId, @NotNull AltState altState,
        @Size(max = ImageDescriptionRequest.MAX_ALT) @Nullable String alt,
        @Size(max = ImageDescriptionRequest.MAX_LONG_DESCRIPTION) @Nullable String longDescription,
        @Valid @Nullable FocalPointRequest focalPoint) {

    /**
     * 기준점 없이 만든다.
     */
    public ImageDescriptionRequest(String fileId, AltState altState, @Nullable String alt,
            @Nullable String longDescription) {
        this(fileId, altState, alt, longDescription, null);
    }

    /**
     * 기준점. 가로·세로 각각 0(왼쪽·위)~1(오른쪽·아래)의 비율이다({@link PublicImage.FocalPoint}와 같은 뜻).
     *
     * @param x
     *            가로 위치(0~1)
     * @param y
     *            세로 위치(0~1)
     */
    public record FocalPointRequest(@NotNull @DecimalMin("0") @DecimalMax("1") BigDecimal x,
            @NotNull @DecimalMin("0") @DecimalMax("1") BigDecimal y) {
    }

    /** 대체 텍스트의 최대 길이. */
    public static final int MAX_ALT = 500;

    /** 이미지 내용을 옮긴 글의 최대 길이. */
    public static final int MAX_LONG_DESCRIPTION = 5000;
}
