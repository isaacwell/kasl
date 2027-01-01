package org.example.demo.openpost;

import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.member.MemberOnlyPages;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.web.PublicPageProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 이야기 견본을 코어에 등록한다. 탈퇴 처리와 신고 대상은 {@link OpenPostService}가 구현한 빈이다.
 */
@Configuration(proxyBeanMethods = false)
public class OpenPostFeature {

    /** 기능 이름. 파일 소유자 종류, 신고의 {@code targetType}, 탈퇴 처리의 이름에 함께 사용한다. */
    public static final String TYPE = "open-post";

    /** 글을 저장하는 테이블. */
    public static final String TABLE = "site.open_post";

    /** 종류 이름의 메시지 키. */
    public static final String NAME_KEY = "site.open-post.name";

    /** 임시조치된 글을 수정하려 할 때(409)의 문구 키. */
    public static final String BLOCKED_KEY = "site.open-post.error.blocked";

    /** 신고로 삭제한 글을 수정하려 할 때(409)의 문구 키. */
    public static final String REMOVED_KEY = "site.open-post.error.removed";

    /** 법적 요청에 따라 숨긴 글을 수정하려 할 때(409)의 문구 키. */
    public static final String LEGAL_BLOCKED_KEY = "site.open-post.error.legal-blocked";

    /** 보호자 동의를 기다리는 회원이 글을 수정하려 할 때(409)의 문구 키. */
    public static final String GUARDIAN_KEY = "site.open-post.error.guardian";

    /** 노출 점검 화면에서 삭제할 때 함께 삭제되는 것의 안내. */
    public static final String EXPOSURE_DELETE_NOTICE_KEY = "site.open-post.exposure.delete-notice";

    /** 회원의 이미지 업로드를 사용하지 않는 사이트의 안내: 이미지를 언급하지 않는다. */
    public static final String EXPOSURE_DELETE_NOTICE_NO_IMAGES_KEY = "site.open-post.exposure.delete-notice.no-images";

    /** 공개 화면의 주소. */
    public static final String PAGE = "/open-posts";

    /** 작성자 화면의 주소. */
    public static final String MINE_PAGE = PAGE + "/mine";

    /** 본문은 회원이 작성하고, 대표 이미지를 공유 이미지({@code og:image})로 사용한다. */
    @Bean
    FileOwnerType openPostFiles(OpenPostRepository repository) {
        return FileOwnerType.superAdminOnly(TYPE)
                .withRepresentativeRole(OpenPostContents.COVER)
                .withMemberBody(repository::isEditable);
    }

    /** 자동 삭제 보류를 글 하나에 등록할 수 있게 한다. */
    @Bean
    RetentionHoldType openPostRetentionType(JdbcClient jdbcClient, OpenPostRepository repository,
            MemberLookup members, StoredFiles files, OpenPostContents contents) {
        return RetentionHoldType.of(TYPE, NAME_KEY, HoldTargetReauth.NOT_REQUIRED,
                new OpenPostHoldTargetSearch(RetentionHoldTargetSearch.sql(jdbcClient,
                        OpenPostRepository.HOLD_SEARCH_SQL), repository, members),
                new OpenPostHoldSnapshots(jdbcClient, files, contents));
    }

    /** 글 테이블은 위의 보류 종류로 지킨다. */
    @Bean
    RetentionTables openPostRetentionTables(@Qualifier("openPostRetentionType") RetentionHoldType type) {
        return RetentionTables.heldBy(type, TABLE);
    }

    /**
     * 처리방침에 넣을 처리 내용. 문구는 {@code messages/site/open-post.properties}의 {@code site.open-post.policy.*}에 있다. 저장하는 열이나 삭제
     * 규칙, 공개 범위를 변경하면 함께 수정한다.
     */
    @Bean
    PersonalDataProcessing openPostProcessing() {
        return PersonalDataProcessing
                .of(TYPE, ProcessingBasis.CONTRACT, ProcessingSubjects.SITE_USERS, MemberNickname.SHOWN_TO_OTHERS,
                        "site.open-post.policy")
                .withTables(TABLE);
    }

    /** 복원 뒤 다시 적용: 삭제한 글을 다시 삭제한다. */
    @Bean
    ReplayHandler openPostDeleteReplayHandler(OpenPostService service) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return OpenPostService.REPLAY_DELETE;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                long id;
                try {
                    id = Long.parseLong(record.target()
                            .id());
                } catch (NumberFormatException e) {
                    return ReplayResult.skipped("글의 id가 숫자가 아닙니다");
                }
                return service.deleteForReplay(id) ? ReplayResult.applied() : ReplayResult.skipped("이미 없는 글");
            }
        };
    }

    /** 작성자의 화면(등록, 내 글, 수정)은 회원만 사용한다. 목록과 상세는 {@link OpenPostPublicPages}가 맡는다. */
    @Bean
    PublicPageProvider openPostMemberPages() {
        return MemberOnlyPages.of(PAGE + "/new", MINE_PAGE, MINE_PAGE + "/:id", MINE_PAGE + "/:id/edit");
    }
}
