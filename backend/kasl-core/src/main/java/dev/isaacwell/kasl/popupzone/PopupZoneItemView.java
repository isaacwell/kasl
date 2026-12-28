package dev.isaacwell.kasl.popupzone;

import dev.isaacwell.kasl.files.ImageDescriptionView;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 관리자 화면의 팝업존 공지 하나.
 *
 * @param id
 *            공지의 id
 * @param title
 *            제목
 * @param text
 *            카드에 늘 보이는 짧은 글. 없으면 {@code null}
 * @param image
 *            편집 화면에 넣을 이미지와 설명. 없으면 {@code null}
 * @param href
 *            누르면 갈 주소. 없으면 {@code null}
 * @param newWindow
 *            새 창으로 여는지
 * @param placement
 *            위치
 * @param locale
 *            언어
 * @param startsAt
 *            게시를 시작하는 시각
 * @param endsAt
 *            게시를 끝내는 시각. 없으면 {@code null}
 * @param state
 *            지금의 게시 상태(예정, 게시 중, 종료). 게시 기간만 본다
 * @param placed
 *            위치가 사이트 화면에 있는지. 거짓이면 게시 기간 안이어도 방문자에게 보이지 않는다(화면에서 자리를 없앤 뒤 남은 공지)
 * @param sortOrder
 *            목록에서의 순서
 * @param version
 *            버전
 */
public record PopupZoneItemView(long id, String title, @Nullable String text, @Nullable ImageDescriptionView image,
        @Nullable String href, boolean newWindow, PopupZonePlacement placement, String locale,
        Instant startsAt,
        @Nullable Instant endsAt, PopupZoneState state, boolean placed, int sortOrder, long version) {
}
