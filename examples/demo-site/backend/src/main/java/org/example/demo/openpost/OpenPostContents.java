package org.example.demo.openpost;

import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.member.MemberBodies;
import dev.isaacwell.kasl.member.MemberImages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 글의 본문과 대표 이미지를 함께 읽는 곳. 대표 이미지의 설명도 공개되는 글이다: 노출 검사, 관리자의 확인 화면, 보류의 사본이 모두 여기의 값을 사용해 한 곳에서 빠지는 일이 없게 한다.
 */
@Component
class OpenPostContents {

    /** 대표 이미지의 자리. */
    static final String COVER = "cover";

    private final MemberBodies bodies;

    private final MemberImages images;

    private final StoredFiles files;

    OpenPostContents(MemberBodies bodies, MemberImages images, StoredFiles files) {
        this.bodies = bodies;
        this.images = images;
        this.files = files;
    }

    static Owner owner(long id) {
        return Owner.of(OpenPostFeature.TYPE, id);
    }

    /** 노출 검사에 넘길 값. 등록, 수정, 야간 점검이 같은 값을 넘긴다. 화면이 이름을 표시할 수 있는 자리는 제목과 본문이라 대표 이미지의 설명은 본문에 붙인다. */
    Map<String, String> exposureFields(long id, String title, String html) {
        return Map.of("title", title, "body", withCover(id, bodies.exposureText(owner(id), html)));
    }

    /** 관리자가 읽을 본문: 글자만이라 회원이 넣은 링크·이미지·동영상이 관리자 화면에서 동작하지 않는다. */
    String reviewText(long id, String html, Locale locale) {
        return withCover(id, bodies.reviewText(owner(id), html, locale));
    }

    private String withCover(long id, String text) {
        List<String> lines = new ArrayList<>(List.of(text));
        for (ImageDescriptionView cover : images.forEdit(owner(id), COVER)) {
            lines.add(cover.alt());
            lines.add(cover.longDescription());
        }
        return String.join("\n", lines.stream()
                .filter(line -> !line.isBlank())
                .toList());
    }

    /** 대표 이미지와 본문의 이미지. 주소는 서명된 임시 주소다: 글을 열람할 수 있는 사람인지 확인한 뒤에 호출한다. */
    List<PublicImage> signedImages(long id) {
        List<PublicImage> all = new ArrayList<>(files.signedImages(owner(id), COVER));
        all.addAll(files.signedImages(owner(id), StoredFiles.BODY_ROLE));
        return all;
    }
}
