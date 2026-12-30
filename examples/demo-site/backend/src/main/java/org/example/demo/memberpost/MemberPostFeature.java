package org.example.demo.memberpost;

import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.member.MemberBodies;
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
 * 회원 글 견본을 코어에 알리는 등록: 파일 소유자 종류, 자동 삭제 보류의 대상 종류, 처리방침에 적을 처리 내용, 회원 공개 화면의 주소, 다시 적용 처리기. 탈퇴 처리와 신고 대상은
 * {@link MemberPostService}가 구현한 빈이다.
 */
@Configuration(proxyBeanMethods = false)
public class MemberPostFeature {

    /** 기능 이름. 파일 소유자 종류, 신고의 {@code targetType}, 탈퇴 처리의 이름에 함께 쓴다. */
    public static final String TYPE = "member-post";

    /** 글을 담은 테이블. 회원만 보는 글의 공개 범위와 보관 성격 선언이 함께 쓴다. */
    public static final String TABLE = "site.member_post";

    /** 종류 이름의 메시지 키(관리자 화면의 "회원 글"). */
    public static final String NAME_KEY = "site.member-post.name";

    /** 임시조치된 글을 고치려 할 때(409)의 문구 키. */
    public static final String BLOCKED_KEY = "site.member-post.error.blocked";

    /** 신고로 삭제한 글을 고치려 할 때(409)의 문구 키. */
    public static final String REMOVED_KEY = "site.member-post.error.removed";

    /** 기관 요청이나 저작권 게시중단으로 가린 글을 고치려 할 때(409)의 문구 키. */
    public static final String LEGAL_BLOCKED_KEY = "site.member-post.error.legal-blocked";

    /** 보호자 동의를 기다리는 회원이 글을 고치려 할 때(409)의 문구 키. */
    public static final String GUARDIAN_KEY = "site.member-post.error.guardian";

    /** 노출 점검 화면에서 지울 때 확인 창에 보일 안내(함께 지워지는 것)의 문구 키. */
    public static final String EXPOSURE_DELETE_NOTICE_KEY = "site.member-post.exposure.delete-notice";

    /** 회원의 이미지 올리기를 쓰지 않는 사이트의 안내: 이미지를 말하지 않는다. */
    public static final String EXPOSURE_DELETE_NOTICE_NO_IMAGES_KEY = "site.member-post.exposure.delete-notice.no-images";

    /** 공개 화면의 주소. */
    public static final String PAGE = "/member-posts";

    /**
     * 관리자 메뉴가 없는 기능이라, 관리자 화면에서 이 글의 파일은 최고관리자만 미리 볼 수 있다. 본문은 회원이 쓰므로 회원 본문으로 표시한다: 저장과 출력을 {@code MemberBodies}로만 할 수
     * 있다. 신고로 조치했거나 보호자 동의를 기다리는 글이면 글쓴이도 고칠 수 없으므로 편집용 이미지 주소를 주지 않는다.
     */
    @Bean
    FileOwnerType memberPostFiles(MemberPostRepository repository) {
        return FileOwnerType.superAdminOnly(TYPE)
                .withMemberBody(repository::isEditable);
    }

    /**
     * 자동 삭제 보류를 회원 글 하나에 직접 걸 수 있게 한다. 댓글의 보류는 원글을 붙잡지 않으므로 영장·요청서가 원글도 덮으면 이 종류로 건다. 회원에 건 보류는 등록하지 않아도 그 회원이 쓴 글을
     * 덮는다. 보류 등록 화면에서 회원 글을 제목으로 찾고 결과에 글쓴이의 지금 닉네임을 함께 보인다: 종류는 찾기 없이 만들 수 없다. 글쓴이로 찾으려면 회원을 찾아 회원에 건다.
     */
    @Bean
    RetentionHoldType memberPostRetentionType(JdbcClient jdbcClient, MemberPostRepository repository,
            MemberLookup members, StoredFiles files, MemberBodies bodies) {
        // 영장·법령 근거의 보류는 등록하는 순간 글과 이미지의 사본을 뜬다: 사본을 내주는 쪽 없이는 종류를 만들 수 없다
        return RetentionHoldType.of(TYPE, NAME_KEY, HoldTargetReauth.NOT_REQUIRED,
                new MemberPostHoldTargetSearch(RetentionHoldTargetSearch.sql(jdbcClient,
                        MemberPostRepository.HOLD_SEARCH_SQL), repository, members),
                new MemberPostHoldSnapshots(jdbcClient, files, bodies));
    }

    /**
     * 회원 글 테이블의 보관 성격: 위의 보류 종류로 지킨다. 영장·법령 근거의 보류는 걸 때 사본을 뜨므로 글쓴이의 수정·삭제는 보류를 묻지 않는다.
     */
    @Bean
    RetentionTables memberPostRetentionTables(
            @Qualifier("memberPostRetentionType") RetentionHoldType memberPostRetentionType) {
        return RetentionTables.heldBy(memberPostRetentionType, TABLE);
    }

    /** 새 글 알림 설정의 보관 성격. */
    @Bean
    RetentionTables memberPostNoticeRetentionTables() {
        return RetentionTables.notHeld("회원의 새 글 알림 설정: 설정 값이다", MemberPostNotices.TABLE);
    }

    /**
     * 처리방침에 적을 처리 내용: 회원이 쓴 글의 저장과 게시. 목록과 상세가 글쓴이의 닉네임을 다른 회원에게 보인다. 글은 {@code messages/site/member-post.properties}의
     * {@code site.member-post.policy.*}에 있고, 저장하는 열이나 삭제 규칙을 고치면 함께 고친다.
     */
    @Bean
    PersonalDataProcessing memberPostProcessing() {
        return PersonalDataProcessing
                .of(TYPE, ProcessingBasis.CONTRACT, ProcessingSubjects.SITE_USERS, MemberNickname.SHOWN_TO_OTHERS,
                        "site.member-post.policy")
                .withTables(TABLE, MemberPostNotices.TABLE)
                .withEmails();
    }

    /**
     * 복원 뒤 다시 적용: 회원이 지웠던 글을 다시 지운다. 코어의 휴지통을 거치지 않고 직접 지우는 기능은 이렇게 처리기를 등록한다({@code docs/recipes/README.md} "다시 적용
     * 기록"). 대상이 이미 없으면 건너뛴다(여러 번 실행해도 같다).
     */
    @Bean
    ReplayHandler memberPostDeleteReplayHandler(MemberPostService service) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return MemberPostService.REPLAY_DELETE;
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

    /**
     * 회원 공개 화면: 첫 HTML과 sitemap에 글의 내용을 넣지 않는다. 프론트의 라우트({@code features/member-post})와 같은 글자다.
     */
    @Bean
    PublicPageProvider memberPostPages() {
        return MemberOnlyPages.of(PAGE, PAGE + "/new", PAGE + "/:id", PAGE + "/:id/edit");
    }
}
