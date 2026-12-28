package dev.isaacwell.kasl.popupzone;

import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 팝업존 공지의 등록·수정 요청.
 *
 * @param title
 *            공지의 제목
 * @param text
 *            카드에 늘 보이는 짧은 글. 이미지 카드면 비워도 된다
 * @param image
 *            이미지와 설명. 없으면 이미지를 뗀다. 이미지는 콘텐츠 규칙(대체 텍스트, 글자나 도표가 있으면 그 내용을 옮긴 글)을 따른다
 * @param href
 *            누르면 갈 주소: 사이트 안의 경로({@code /notices/12})나 {@code https://} 주소. 없으면 누를 수 없는 카드다
 * @param newWindow
 *            새 창으로 여는지
 * @param placement
 *            위치
 * @param locale
 *            공지의 언어. 등록할 때만 본다(없으면 기본 언어)
 * @param startsAt
 *            게시를 시작하는 시각
 * @param endsAt
 *            게시를 끝내는 시각. 없으면 내릴 때까지 게시한다
 * @param version
 *            수정할 때 화면이 읽은 공지의 버전. 등록할 때는 보지 않는다
 */
public record PopupZoneItemRequest(@NotBlank @Size(max = 200) String title, @Nullable @Size(max = 4000) String text,
        @Nullable @Valid ImageDescriptionRequest image, @Nullable @Size(max = 500) String href,
        boolean newWindow,
        @NotNull PopupZonePlacement placement, @Nullable String locale, @NotNull Instant startsAt,
        @Nullable Instant endsAt, @Nullable Long version) {
}
