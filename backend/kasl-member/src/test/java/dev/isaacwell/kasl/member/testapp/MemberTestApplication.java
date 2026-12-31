package dev.isaacwell.kasl.member.testapp;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.member.IdentityVerifier;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.MemberExtension;
import dev.isaacwell.kasl.member.MemberField;
import dev.isaacwell.kasl.member.MemberFieldClass;
import dev.isaacwell.kasl.member.MemberOnlyPages;
import dev.isaacwell.kasl.member.SocialIdentity;
import dev.isaacwell.kasl.member.SocialLoginProvider;
import dev.isaacwell.kasl.member.VerifiedIdentity;
import dev.isaacwell.kasl.member.WithdrawalNotice;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.web.PublicPageProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Period;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import dev.isaacwell.kasl.publishing.ContentVisibility;

/**
 * 사이트 앱 역할을 하는 테스트용 앱. 코어와 회원 모듈의 자동 구성으로 뜨고, 사이트가 더할 수 있는 것을 둔다: 선택 동의 항목 하나, 회원 콘텐츠를 가진 기능(글) 하나, 부가 정보(소속·직분) 하나, 회원
 * 공개 화면, 테스트용 본인인증 업체와 소셜 로그인 제공자(둘 다 실제 통신 없음).
 */
@SpringBootApplication
public class MemberTestApplication {

    /** 테스트용 동의 항목의 이름. */
    public static final String CONSENT = "birthday";

    /** 테스트용 회원 공개 화면의 주소. */
    public static final String NOTES_PAGE = "/member-notes";

    /** 테스트용 1:1 문의 폼(답변하는 공개 폼)의 이름. */
    public static final String QUESTION_FORM = "question";

    /** 테스트용 1:1 문의 폼. 로그인한 회원이 내면 내 정보의 "내 문의"에 보인다. */
    @Bean
    PublicForm questionForm() {
        return PublicForm.builder(QUESTION_FORM, "site.form.question.label")
                .field(FormField.email("email", "site.form.question.email")
                        .asRequired())
                .field(FormField.multiline("message", "site.form.question.message")
                        .asRequired())
                .purpose("site.form.question.purpose")
                .retention(Period.ofMonths(6))
                .alternativeContact("site.form.question.alternative")
                .replyable()
                .build();
    }

    /** 회원이 편집기로 쓰는 본문을 담는 테스트용 소유자 종류. 글의 테이블은 없다: 본문의 저장과 출력만 본다. */
    public static final String MEMBER_BODY = "member-essay";

    /** 글쓴이도 지금 고칠 수 없는 글(신고로 가린 글)의 id. */
    public static final long LOCKED_MEMBER_BODY_ID = 409L;

    @Bean
    FileOwnerType memberEssayFiles() {
        return FileOwnerType.superAdminOnly(MEMBER_BODY)
                .withMemberBody(id -> id != LOCKED_MEMBER_BODY_ID);
    }

    @Bean
    MemberConsentItem birthdayConsent() {
        return new MemberConsentItem(CONSENT, "site.member.consent.birthday.name", "site.member.consent.birthday",
                "site.member.consent.birthday.data", "1");
    }

    /** 테스트용 회원 공개 화면: 회원이 쓴 글의 목록과 상세. 첫 HTML에는 내용이 없다. */
    @Bean
    PublicPageProvider memberNotePages() {
        return MemberOnlyPages.of(NOTES_PAGE, NOTES_PAGE + "/:id");
    }

    /** 테스트용 본인인증 업체를 빼는 설정의 이름. {@code false}면 업체 연동이 없는 사이트가 된다. */
    public static final String FAKE_IDENTITY_PROPERTY = "member-test.fake-identity";

    @Bean
    @ConditionalOnProperty(name = FAKE_IDENTITY_PROPERTY, havingValue = "true", matchIfMissing = true)
    FakeIdentityVerifier fakeIdentityVerifier() {
        return new FakeIdentityVerifier();
    }

    /** 테스트용 소셜 로그인 제공자를 빼는 설정의 이름. {@code false}면 소셜 로그인이 없는 사이트가 된다. */
    public static final String FAKE_SOCIAL_PROPERTY = "member-test.fake-social";

    @Bean
    @ConditionalOnProperty(name = FAKE_SOCIAL_PROPERTY, havingValue = "true", matchIfMissing = true)
    FakeSocialProvider fakeSocialProvider() {
        return new FakeSocialProvider();
    }

    /**
     * 테스트용 본인인증 업체. 실제 업체와 통신하지 않는다: 결과 값 {@code token}이 {@code ok|<요청 번호>|<DI>|<성명>|<성인 여부>} 모양이고 요청 번호가 회원 모듈이 넘긴 것과
     * 같으면 통과한다(실제 업체의 결과에 요청 번호가 들어 있는 것을 흉내 낸다).
     */
    public static final class FakeIdentityVerifier implements IdentityVerifier {

        /** 업체의 이름. */
        public static final String PROVIDER = "fake-identity";

        @Override
        public String provider() {
            return PROVIDER;
        }

        @Override
        public Map<String, String> startParameters(String requestId) {
            return Map.of("request", "fake-request-" + requestId);
        }

        @Override
        public Optional<VerifiedIdentity> verify(String requestId, Map<String, String> response) {
            String token = response.get("token");
            if (token == null || !token.startsWith("ok|")) {
                return Optional.empty();
            }
            String[] parts = token.split("\\|", -1);
            if (parts.length != 5 || !parts[1].equals(requestId)) {
                return Optional.empty();
            }
            return Optional.of(new VerifiedIdentity(parts[2], null, parts[3], Boolean.parseBoolean(parts[4])));
        }
    }

    /**
     * 테스트용 소셜 로그인 제공자. 실제 제공자와 통신하지 않는다: 인가 코드 {@code code-<식별자>}를 그 식별자로 바꿔 준다.
     */
    public static final class FakeSocialProvider implements SocialLoginProvider {

        /** 제공자의 이름. */
        public static final String KEY = "fake-social";

        @Override
        public String key() {
            return KEY;
        }

        @Override
        public URI authorizationUri(String state, URI redirectUri) {
            return URI.create("https://social.example.net/authorize?state=" + state + "&redirect_uri=" + redirectUri);
        }

        @Override
        public Optional<SocialIdentity> exchange(String code, URI redirectUri) {
            return code.startsWith("code-")
                    ? Optional.of(new SocialIdentity(code.substring("code-".length())))
                    : Optional.empty();
        }
    }

    @Bean
    NoteHandler noteHandler(JdbcClient jdbcClient, AuditLog auditLog) {
        return new NoteHandler(jdbcClient, auditLog);
    }

    @Bean
    NoteReportTarget noteReportTarget(JdbcClient jdbcClient) {
        return new NoteReportTarget(jdbcClient);
    }

    /**
     * 테스트용 신고 대상: 회원이 쓴 글({@code site.member_note}). 막으면 {@code hidden}, 지우면 내용을 바꾼다.
     */
    public static final class NoteReportTarget implements ReportTarget {

        /** 대상 찾기는 이 테스트에서 쓰지 않는다(시작 검사만 채운다). */
        @Override
        public RetentionHoldTargetSearch targetSearch() {
            return new RetentionHoldTargetSearch() {

                @Override
                public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
                    return PageResponse.of(List.of(), page, 0);
                }

                @Override
                public Optional<RetentionHoldCandidate> find(long id) {
                    return Optional.empty();
                }
            };
        }

        /** 콘텐츠의 종류. */
        public static final String TYPE = "member-note";

        private final JdbcClient jdbcClient;

        NoteReportTarget(JdbcClient jdbcClient) {
            this.jdbcClient = jdbcClient;
        }

        @Override
        public String type() {
            return TYPE;
        }

        @Override
        public ContentVisibility visibility() {
            return ContentVisibility.publicContent();
        }

        @Override
        public ReportEditPolicy editPolicy() {
            return ReportEditPolicy.notEditable("테스트용 글은 고치는 경로가 없다");
        }

        @Override
        public boolean exists(long targetId) {
            return jdbcClient.sql("SELECT count(*) FROM site.member_note WHERE id = :id")
                    .param("id", targetId)
                    .query(Integer.class)
                    .single() > 0;
        }

        @Override
        public String publicPath(long targetId) {
            return "/notes/" + targetId;
        }

        @Override
        public @Nullable Long authorMemberId(long targetId) {
            return jdbcClient.sql("SELECT member_id FROM site.member_note WHERE id = :id AND member_id IS NOT NULL")
                    .param("id", targetId)
                    .query(Long.class)
                    .optional()
                    .orElse(null);
        }

        /** 테스트용 글은 글쓴이가 지우는 경로가 없다. 그래서 잠가 둘 것이 없는 대상으로 답한다. */
        @Override
        public void finishDeletion(long targetId) {
            ReportTarget.nothingToFinish();
        }

        @Override
        public List<Long> heldDeletionIds() {
            return ReportTarget.noHeldDeletions();
        }

        @Override
        public @Nullable HeldContent heldContent(long targetId) {
            return ReportTarget.nothingHeld();
        }

        @Override
        public void block(long targetId) {
            setHidden(targetId, true);
        }

        @Override
        public void unblock(long targetId) {
            setHidden(targetId, false);
        }

        @Override
        public boolean visibleToOthers(long targetId) {
            return jdbcClient.sql("SELECT count(*) FROM site.member_note WHERE id = :id AND NOT hidden")
                    .param("id", targetId)
                    .query(Integer.class)
                    .single() > 0;
        }

        @Override
        public void remove(long targetId) {
            jdbcClient.sql("UPDATE site.member_note SET body = '삭제된 게시물입니다', hidden = true WHERE id = :id")
                    .param("id", targetId)
                    .update();
        }

        private void setHidden(long targetId, boolean hidden) {
            jdbcClient.sql("UPDATE site.member_note SET hidden = :hidden WHERE id = :id")
                    .param("id", targetId)
                    .param("hidden", hidden)
                    .update();
        }
    }

    @Bean
    ProfileExtension profileExtension(JdbcClient jdbcClient) {
        return new ProfileExtension(jdbcClient);
    }

    /** 테스트용 사이트 테이블의 보관 성격. */
    @Bean
    RetentionTables testSiteRetentionTables() {
        return RetentionTables.notHeld("시험용 사이트 테이블", "site.member_note", "site.member_profile");
    }

    /**
     * 테스트용 부가 정보의 값: 소속(일반)과 직분(민감정보로 분류).
     *
     * @param department
     *            소속
     * @param position
     *            직분
     */
    public record MemberProfile(
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.profile.department") @NotBlank @Size(max = 40) String department,
            @MemberField(value = MemberFieldClass.SENSITIVE, label = "site.member.profile.position") @Nullable @Size(max = 40) String position) {
    }

    /**
     * 테스트용 사이트 부가 정보({@code site.member_profile}, 회원과 1:1).
     */
    public static final class ProfileExtension implements MemberExtension<MemberProfile> {

        /** 부가 정보의 이름. */
        public static final String KEY = "profile";

        private final JdbcClient jdbcClient;

        ProfileExtension(JdbcClient jdbcClient) {
            this.jdbcClient = jdbcClient;
        }

        @Override
        public String key() {
            return KEY;
        }

        @Override
        public Class<MemberProfile> type() {
            return MemberProfile.class;
        }

        @Override
        public @Nullable MemberProfile find(long memberId) {
            return jdbcClient.sql("SELECT department, position FROM site.member_profile WHERE member_id = :memberId")
                    .param("memberId", memberId)
                    .query((result, rowNumber) -> new MemberProfile(String.valueOf(result.getString(1)), result
                            .getString(2)))
                    .optional()
                    .orElse(null);
        }

        @Override
        public void save(long memberId, MemberProfile value) {
            jdbcClient.sql("""
                    INSERT INTO site.member_profile (member_id, department, position)
                    VALUES (:memberId, :department, :position)
                    ON CONFLICT (member_id) DO UPDATE SET department = EXCLUDED.department, position = EXCLUDED.position
                    """)
                    .param("memberId", memberId)
                    .param("department", value.department())
                    .param("position", value.position())
                    .update();
        }

        @Override
        public void delete(long memberId) {
            jdbcClient.sql("DELETE FROM site.member_profile WHERE member_id = :memberId")
                    .param("memberId", memberId)
                    .update();
        }
    }

    /**
     * 테스트용 회원 콘텐츠 기능({@code site.member_note}). 야간 정리를 일부러 실패하게 할 수 있다.
     */
    public static class NoteHandler implements MemberContentHandler {

        /** 단체의 이름으로 게시한 글의 앞부분. 회원이 "모두 삭제"를 선택해도 남는다. */
        public static final String GROUP_PREFIX = "[단체] ";

        private final JdbcClient jdbcClient;

        private final AuditLog auditLog;

        private volatile boolean failing;

        NoteHandler(JdbcClient jdbcClient, AuditLog auditLog) {
            this.jdbcClient = jdbcClient;
            this.auditLog = auditLog;
        }

        /**
         * 야간 정리가 실패하게 하거나 다시 되게 한다.
         */
        public void failing(boolean fail) {
            this.failing = fail;
        }

        @Override
        public String key() {
            return "member-note";
        }

        @Override
        public void detach(long memberId, MemberContentChoice choice) {
            boolean delete = choice == MemberContentChoice.DELETE;
            jdbcClient.sql("""
                    UPDATE site.member_note
                       SET member_id = NULL, hidden = :delete AND NOT starts_with(body, :group),
                           purge_pending = :delete AND NOT starts_with(body, :group)
                     WHERE member_id = :memberId
                    """)
                    .param("memberId", memberId)
                    .param("group", GROUP_PREFIX)
                    .param("delete", delete)
                    .update();
        }

        @Override
        public Set<String> withdrawalNoticeKeys() {
            return Set.of("site.member-note.withdrawal.kept");
        }

        @Override
        public List<WithdrawalNotice> withdrawalNotices(long memberId) {
            return List.of(WithdrawalNotice.keptRegardless("site.member-note.withdrawal.kept", jdbcClient.sql(
                    "SELECT count(*) FROM site.member_note WHERE member_id = :memberId AND starts_with(body, :group)")
                    .param("memberId", memberId)
                    .param("group", GROUP_PREFIX)
                    .query(Long.class)
                    .single()));
        }

        @Override
        public void hideAuthorContent(long memberId) {
            jdbcClient.sql("UPDATE site.member_note SET author_hidden = true WHERE member_id = :memberId")
                    .param("memberId", memberId)
                    .update();
        }

        @Override
        public void showAuthorContent(long memberId) {
            jdbcClient.sql("UPDATE site.member_note SET author_hidden = false WHERE member_id = :memberId")
                    .param("memberId", memberId)
                    .update();
        }

        @Override
        public int purgeDetached() {
            if (failing) {
                throw new IllegalStateException("시험: 야간 정리 실패");
            }
            return jdbcClient
                    .sql("UPDATE site.member_note SET body = '삭제된 게시물입니다', purge_pending = false WHERE purge_pending")
                    .update();
        }

        @Override
        public String ownContentNameKey() {
            return "site.member-note.name";
        }

        @Override
        public List<OwnContent> ownContent(long memberId, int offset, int limit) {
            return jdbcClient.sql("""
                    SELECT id, body, created_at FROM site.member_note WHERE member_id = :memberId AND NOT hidden
                     ORDER BY id DESC LIMIT :limit OFFSET :offset
                    """)
                    .param("memberId", memberId)
                    .param("limit", limit)
                    .param("offset", offset)
                    .query((result, rowNumber) -> new OwnContent(result.getLong(1), OwnContent.summarize(result
                            .getString(2)), result.getTimestamp(3)
                                    .toInstant()))
                    .list();
        }

        /** 행위자를 정하지 않은 감사 기록을 남긴다: 요청에서 행위자를 찾는 길을 테스트가 본다. */
        @Override
        @Transactional
        public void deleteOwn(long memberId, long id) {
            int deleted = jdbcClient.sql("DELETE FROM site.member_note WHERE id = :id AND member_id = :memberId")
                    .param("id", id)
                    .param("memberId", memberId)
                    .update();
            if (deleted == 0) {
                throw new NotFoundException();
            }
            auditLog.record(AuditEntry.builder(NoteAuditAction.CONTENT_PURGE)
                    .detail("handler", key())
                    .build());
        }
    }

    /** 사이트가 정하는 감사 기록 종류의 자리. 회원 모듈의 종류는 내부 타입이라 사이트 역할의 코드가 쓰지 않는다. 테스트가 찾는 코드는 모듈의 야간 정리와 같다. */
    enum NoteAuditAction implements AuditActionType {

        CONTENT_PURGE;

        @Override
        public String code() {
            return "member.content.purge";
        }

        @Override
        public String messageKey() {
            return "kasl.audit.action.member.content.purge";
        }

        @Override
        public AuditCategory category() {
            return AuditCategory.SYSTEM;
        }
    }
}
