package org.example.demo.memberpost;

import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.exposure.ExposureSource;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 회원 글을 밤마다의 개인정보 노출 점검에 내준다. 회원 글은 코어의 콘텐츠 종류가 아니라 자기 표를 가진 기능이라 이렇게 등록한다. 회원에게 보이는 글의 제목과 본문을 내주고, [숨김]은 노출 가리기
 * 표시({@code exposure_hidden})다.
 *
 * <p>
 * 회원 글에는 관리 화면이 없다: 관리자가 내용을 확인하고 숨긴 글을 지우는 일은 점검 화면에서 한다({@link Deletion}). 가린 글의 자리에는 숨긴 사실만 남고, 내용과 이유는 글쓴이 본인에게만
 * 보인다. 글쓴이가 고치면 노출 점검에 "작성자가 수정함"으로 올라 관리자가 확인한 뒤 숨김을 해제한다({@code MemberPostService.update}).
 */
@Component
class MemberPostExposureSource implements ExposureSource {

    private final MemberPostService service;

    private final ExposureDeletion deletion;

    MemberPostExposureSource(MemberPostService service) {
        this.service = service;
        this.deletion = new Deletion(service);
    }

    @Override
    public String type() {
        return MemberPostFeature.TYPE;
    }

    @Override
    public String nameKey() {
        return MemberPostFeature.NAME_KEY;
    }

    @Override
    public List<Item> scan(long afterId, int limit) {
        return service.exposureScan(afterId, limit);
    }

    @Override
    public @Nullable String hide(long id) {
        // 가림은 따로 둔 열(exposure_hidden)이라, 해제할 때 되살릴 이전 상태를 돌려줄 필요가 없다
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

    /** 회원 글에는 관리 화면이 없으므로 노출 점검 화면에서 바로 지운다. */
    @Override
    public ExposureDeletion deletion() {
        return deletion;
    }

    /** 회원 글은 글쓴이만 고친다. */
    @Override
    public boolean adminEditable() {
        return false;
    }

    /**
     * 점검 화면에서 지우기. 권한, 처리 중인 신고, 자동 삭제 보류는 코어가 확인하므로 여기서는 이 기능의 사정만 알리고 기존 삭제 경로를 부른다.
     */
    private record Deletion(MemberPostService service) implements ExposureDeletion.OnFindings {

        /** 관리자 메뉴가 없는 기능이라 최고관리자만 지운다. */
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
                    ? MemberPostFeature.EXPOSURE_DELETE_NOTICE_KEY
                    : MemberPostFeature.EXPOSURE_DELETE_NOTICE_NO_IMAGES_KEY;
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
