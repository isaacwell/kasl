package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.publishing.internal.ImageDescriptionRequests.RequestedPost;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "설명을 기다리는 이미지" 화면의 목록. 로그인한 관리자 누구나 부르지만, 메뉴의 수정 권한이 있는 종류의 글만 온다(최고관리자는 모두).
 */
@RestController
public class ImageDescriptionRequestsController {

    /** 주소. */
    public static final String PATH = "/api/admin/image-descriptions/requested";

    private final ImageDescriptionRequests requests;

    public ImageDescriptionRequestsController(ImageDescriptionRequests requests) {
        this.requests = requests;
    }

    @GetMapping(PATH)
    @AuthenticatedOnly
    List<RequestedPost> requested(@CurrentAdmin AdminPrincipal admin) {
        return requests.requested(admin);
    }
}
