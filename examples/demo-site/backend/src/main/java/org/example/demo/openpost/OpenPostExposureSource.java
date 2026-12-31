package org.example.demo.openpost;

import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.exposure.ExposureSource;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 회원 이야기를 매일 밤의 개인정보 노출 점검에 제공한다. 누구나 열람하는 글이므로 드러난 개인정보는 [숨김]으로 글과 이미지 주소를 함께 차단한다. 작성자가 수정하면 관리자가 확인한 뒤 해제한다.
 */
@Component
class OpenPostExposureSource implements ExposureSource {

    private final OpenPostService service;

    private final ExposureDeletion deletion;

    OpenPostExposureSource(OpenPostService service) {
        this.service = service;
        this.deletion = new Deletion(service);
    }

    @Override
    public String type() {
        return OpenPostFeature.TYPE;
    }

    @Override
    public String nameKey() {
        return OpenPostFeature.NAME_KEY;
    }

    @Override
    public List<Item> scan(long afterId, int limit) {
        return service.exposureScan(afterId, limit);
    }

    @Override
    public @Nullable String hide(long id) {
        // 숨긴 표시가 따로 있어 해제할 때 필요한 이전 상태가 없다
        service.hideForExposure(id);
        return null;
    }

    @Override
    public void unhide(long id, @Nullable String before) {
        service.unhideForExposure(id);
    }

    @Override
    public TargetState state(long id) {
        return service.exposureState(id);
    }

    /** 회원 이야기에는 관리 화면이 없으므로 노출 점검 화면에서 바로 삭제한다. */
    @Override
    public ExposureDeletion deletion() {
        return deletion;
    }

    /** 작성자만 수정한다. */
    @Override
    public boolean adminEditable() {
        return false;
    }

    /** 점검 화면의 삭제. 권한, 처리 중인 신고, 자동 삭제 보류는 코어가 확인한다. */
    private record Deletion(OpenPostService service) implements ExposureDeletion.OnFindings {

        /** 관리자 메뉴가 없는 기능이라 최고관리자만 삭제한다. */
        @Override
        public @Nullable String menu() {
            return null;
        }

        /** 휴지통이 없다. */
        @Override
        public boolean restorable() {
            return false;
        }

        @Override
        public String noticeKey() {
            return service.uploadsEnabled()
                    ? OpenPostFeature.EXPOSURE_DELETE_NOTICE_KEY
                    : OpenPostFeature.EXPOSURE_DELETE_NOTICE_NO_IMAGES_KEY;
        }

        @Override
        public ExposureDeletion.@Nullable Content content(long id) {
            return service.exposureContent(id);
        }

        @Override
        public ExposureDeletion.@Nullable Author author(long id) {
            return service.exposureAuthor(id);
        }

        @Override
        public void delete(long id) {
            service.deleteForExposure(id);
        }
    }
}
