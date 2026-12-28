package dev.isaacwell.kasl.popupzone;

import dev.isaacwell.kasl.files.PublicImage;
import org.jspecify.annotations.Nullable;

/**
 * 방문자에게 내보내는 팝업존 공지 하나. 프론트의 {@code <PopupZone items={…}>}에 넘기는 값이다.
 *
 * @param id
 *            공지의 id
 * @param title
 *            공지의 제목. "전체 보기" 목록과 카드의 이름으로 쓴다
 * @param image
 *            이미지 카드의 이미지({@code <Image file={…}>}와 같은 모양). 글자나 도표가 있는 이미지면 그 내용을 옮긴 글이 {@code longDescription}에 있고, 화면은
 *            카드 링크 밖의 펼침("이미지 내용 글로 보기")으로 보인다. 글 카드면 {@code null}
 * @param text
 *            카드에 늘 보이는 짧은 글. 없으면 {@code null}
 * @param href
 *            누르면 갈 주소(사이트 안의 경로나 {@code https://} 주소). 없으면 누를 수 없는 카드다
 * @param newWindow
 *            새 창으로 여는지. 화면이 새 창 알림을 붙인다 (KWCAG 7.2.1)
 * @param placement
 *            위치
 */
public record PopupZoneCard(long id, String title, @Nullable PublicImage image, @Nullable String text,
        @Nullable String href, boolean newWindow, PopupZonePlacement placement) {
}
