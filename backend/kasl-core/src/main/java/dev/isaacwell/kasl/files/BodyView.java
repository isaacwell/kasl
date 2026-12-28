package dev.isaacwell.kasl.files;

import java.util.List;

/**
 * 글을 열 때 에디터에 넣는 본문: 저장본 HTML과 이미지별 설명 목록({@link BodyRequest}의 짝).
 *
 * @param html
 *            저장본
 * @param images
 *            본문에 든 이미지의 설명. 아직 설명 상태를 정하지 않은 이미지는 없다
 */
public record BodyView(String html, List<ImageDescriptionView> images) {

    public BodyView {
        images = List.copyOf(images);
    }
}
