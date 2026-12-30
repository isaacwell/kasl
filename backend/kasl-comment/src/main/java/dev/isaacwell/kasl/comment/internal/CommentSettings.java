package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget.CommentScope;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import jakarta.validation.constraints.NotNull;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글 대상과 그 설정. 코드가 기본값을 정하고({@link CommentTarget}), 관리자 화면 "댓글 설정"이 기능(과 게시판)마다 바꾼다. 바꾼 값은
 * {@code kasl.comment_target_setting}에 두고 감사 기록 {@code comment.setting.update}(전후 값)를 남긴다. 묶음(게시판)의 값이 없으면 기능
 * 전체({@code *})의 값, 그것도 없으면 코드의 기본값이다.
 */
public class CommentSettings {

    private final Map<String, CommentTarget> targets;

    private final boolean membersAvailable;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param targets
     *            기능이 등록한 댓글 대상
     * @param membersAvailable
     *            회원 모듈이 있는지
     * @param jdbcClient
     *            DB 연결
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @throws IllegalStateException
     *             종류가 겹칠 때, 회원 모듈이 없는데 기본값이 회원 댓글을 받거나 회원만 보는 콘텐츠일 때
     */
    public CommentSettings(List<CommentTarget> targets, boolean membersAvailable,
            JdbcClient jdbcClient, AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        Map<String, CommentTarget> byType = new LinkedHashMap<>();
        for (CommentTarget target : targets) {
            if (byType.put(target.type(), target) != null) {
                throw new IllegalStateException("댓글 대상이 두 번 등록됐습니다: " + target.type());
            }
            if (!membersAvailable && target.membersOnly()) {
                throw new IllegalStateException("댓글 대상 " + target.type()
                        + "은(는) 회원만 보는 콘텐츠인데 회원 모듈(kasl-member)이 없습니다. 회원 모듈을 의존성에 추가하거나 이 대상을 제외하세요");
            }
            if (!membersAvailable && target.defaultAudience()
                    .members()) {
                throw new IllegalStateException("댓글 대상 " + target.type() + "의 기본값이 회원 댓글을 받는데(" + target
                        .defaultAudience() + ") 회원 모듈(kasl-member)이 없습니다. 기본값을 GUESTS나 OFF로 두세요");
            }
        }
        this.targets = byType;
        this.membersAvailable = membersAvailable;
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 등록된 대상(등록한 순서). */
    public List<CommentTarget> targets() {
        return List.copyOf(targets.values());
    }

    /** 종류의 대상. */
    public Optional<CommentTarget> target(String type) {
        return Optional.ofNullable(targets.get(type));
    }

    /** 회원 모듈이 있는지. */
    public boolean membersAvailable() {
        return membersAvailable;
    }

    /**
     * 글 하나에 적용할 설정: 묶음의 값, 기능 전체의 값, 코드의 기본값 순서로 찾는다. 회원 모듈이 없으면 회원 댓글을 받는 값은 받지 않는 쪽으로 좁힌다. 회원만 보는 콘텐츠는 비회원 댓글을 받는 값을
     * 받지 않는 쪽으로 좁힌다(저장된 값이 어떻든).
     */
    public Policy effective(CommentTarget target, String scope) {
        Map<String, Row> rows = rows(target.type());
        Row row = rows.get(scope);
        if (row == null) {
            row = rows.get(CommentTarget.ALL_SCOPES);
        }
        Policy policy = row == null
                ? new Policy(target.defaultAudience(), target.defaultMemberReview(), target.defaultGuestReview())
                : new Policy(row.audience(), row.memberReview(), row.guestReview());
        if (target.membersOnly()) {
            policy = policy.withoutGuests();
        }
        return membersAvailable ? policy : policy.withoutMembers();
    }

    /**
     * 관리자 화면의 설정 목록: 기능마다(묶음이 있으면 묶음마다) 지금 값과 기본값.
     */
    public List<SettingView> list() {
        List<SettingView> views = new ArrayList<>();
        for (CommentTarget target : targets.values()) {
            Map<String, Row> rows = rows(target.type());
            Policy defaults = new Policy(target.defaultAudience(), target.defaultMemberReview(), target
                    .defaultGuestReview());
            views.add(view(target, CommentTarget.ALL_SCOPES, null, rows, defaults));
            for (CommentScope scope : target.scopes()) {
                views.add(view(target, scope.id(), scope.label(), rows, defaults));
            }
        }
        return views;
    }

    private SettingView view(CommentTarget target, String scope, @Nullable String label, Map<String, Row> rows,
            Policy defaults) {
        Row row = rows.get(scope);
        Policy current = effective(target, scope);
        return new SettingView(target.type(), target.menu(), scope, label, current.audience(), current
                .memberReview(), current.guestReview(), row != null, defaults.audience(),
                row == null
                        ? 0
                        : row.version(),
                target.membersOnly());
    }

    /**
     * 설정을 바꾼다. 감사 기록에 전후 값을 남긴다. 비회원 댓글을 켜고 끄면 처리방침 사실이 바뀐다("갱신 필요").
     *
     * @throws NotFoundException
     *             등록되지 않은 종류
     * @throws InvalidInputException
     *             회원 모듈이 없는데 회원 댓글을 받게 할 때, 회원만 보는 콘텐츠에 비회원 댓글을 받게 할 때
     * @throws ConflictException
     *             버전이 다를 때
     */
    public SettingView update(SettingRequest request, AdminPrincipal admin) {
        CommentTarget target = target(request.type()).orElseThrow(NotFoundException::new);
        if (!request.scope()
                .equals(CommentTarget.ALL_SCOPES) && target.scopes()
                        .stream()
                        .noneMatch(scope -> scope.id()
                                .equals(request.scope()))) {
            throw InvalidInputException.of("scope", "kasl.comment.error.scope");
        }
        if (!membersAvailable && request.audience()
                .members()) {
            throw InvalidInputException.of("audience", "kasl.comment.error.audience-members");
        }
        if (target.membersOnly() && request.audience()
                .guests()) {
            throw InvalidInputException.of("audience", "kasl.comment.error.audience-members-only");
        }
        SettingView updated = transaction.execute(status -> {
            Policy before = effective(target, request.scope());
            Row row = rows(target.type()).get(request.scope());
            long version = row == null ? 0 : row.version();
            if (request.version() != null && request.version() != version) {
                throw new ConflictException();
            }
            Instant now = clock.instant();
            jdbcClient.sql("""
                    INSERT INTO kasl.comment_target_setting (owner_type, scope, audience, member_review, guest_review,
                                                             updated_by, updated_at)
                    VALUES (:type, :scope, :audience, :memberReview, :guestReview, :by, :now)
                    ON CONFLICT (owner_type, scope) DO UPDATE
                       SET audience = EXCLUDED.audience, member_review = EXCLUDED.member_review,
                           guest_review = EXCLUDED.guest_review, updated_by = EXCLUDED.updated_by,
                           updated_at = EXCLUDED.updated_at, version = kasl.comment_target_setting.version + 1
                    """)
                    .param("type", target.type())
                    .param("scope", request.scope())
                    .param("audience", request.audience()
                            .name())
                    .param("memberReview", request.memberReview()
                            .name())
                    .param("guestReview", request.guestReview()
                            .name())
                    .param("by", admin.id())
                    .param("now", Timestamp.from(now))
                    .update();
            Policy after = new Policy(request.audience(), request.memberReview(), request.guestReview());
            auditLog.record(AuditEntry.builder(CommentAuditAction.SETTING_UPDATE)
                    .target(CommentFeature.SETTINGS_MENU, target.type() + ":" + request.scope())
                    .detail("before", before.describe())
                    .detail("after", after.describe())
                    .build());
            Map<String, Row> rows = rows(target.type());
            String label = target.scopes()
                    .stream()
                    .filter(scope -> scope.id()
                            .equals(request.scope()))
                    .map(CommentScope::label)
                    .findFirst()
                    .orElse(null);
            return view(target, request.scope(), label, rows, new Policy(target.defaultAudience(), target
                    .defaultMemberReview(), target.defaultGuestReview()));
        });
        if (updated == null) {
            throw new IllegalStateException("댓글 설정을 바꾸지 못했습니다");
        }
        return updated;
    }

    /**
     * 비회원 댓글을 받는 곳이 하나라도 있는지(처리방침 사실).
     */
    public boolean guestsEnabledAnywhere() {
        for (CommentTarget target : targets.values()) {
            if (effective(target, CommentTarget.ALL_SCOPES).audience()
                    .guests()) {
                return true;
            }
            for (CommentScope scope : target.scopes()) {
                if (effective(target, scope.id()).audience()
                        .guests()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 회원 댓글을 받는 곳이 하나라도 있는지(처리방침 사실). */
    public boolean membersEnabledAnywhere() {
        for (CommentTarget target : targets.values()) {
            if (effective(target, CommentTarget.ALL_SCOPES).audience()
                    .members()) {
                return true;
            }
            for (CommentScope scope : target.scopes()) {
                if (effective(target, scope.id()).audience()
                        .members()) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, Row> rows(String type) {
        Map<String, Row> rows = new LinkedHashMap<>();
        jdbcClient.sql("""
                SELECT scope, audience, member_review, guest_review, version
                  FROM kasl.comment_target_setting
                 WHERE owner_type = :type
                """)
                .param("type", type)
                .query((result, rowNumber) -> rows.put(String.valueOf(result.getString(1)), new Row(CommentAudience
                        .valueOf(result.getString(2)), CommentReview.valueOf(result.getString(3)),
                        CommentReview
                                .valueOf(result.getString(4)),
                        result.getLong(5))))
                .list();
        return rows;
    }

    private record Row(CommentAudience audience, CommentReview memberReview, CommentReview guestReview,
            long version) {
    }

    /**
     * 글 하나에 적용하는 설정.
     *
     * @param audience
     *            댓글을 쓸 수 있는 사람
     * @param memberReview
     *            회원 댓글의 검토 방식
     * @param guestReview
     *            비회원 댓글의 검토 방식
     */
    public record Policy(CommentAudience audience, CommentReview memberReview, CommentReview guestReview) {

        /** 회원 모듈이 없을 때: 회원 댓글을 받지 않는다. */
        Policy withoutMembers() {
            CommentAudience narrowed = switch (audience) {
                case MEMBERS -> CommentAudience.OFF;
                case BOTH -> CommentAudience.GUESTS;
                default -> audience;
            };
            return new Policy(narrowed, memberReview, guestReview);
        }

        /** 회원만 보는 콘텐츠: 비회원 댓글을 받지 않는다. */
        Policy withoutGuests() {
            CommentAudience narrowed = switch (audience) {
                case GUESTS -> CommentAudience.OFF;
                case BOTH -> CommentAudience.MEMBERS;
                default -> audience;
            };
            return new Policy(narrowed, memberReview, guestReview);
        }

        String describe() {
            return audience.name() + "/" + memberReview.name() + "/" + guestReview.name();
        }
    }

    /**
     * 관리자 화면의 설정 한 줄.
     *
     * @param type
     *            기능의 종류
     * @param menu
     *            기능의 관리자 메뉴
     * @param scope
     *            묶음({@code *}는 기능 전체)
     * @param scopeLabel
     *            묶음의 이름(기능 전체면 {@code null})
     * @param audience
     *            지금 댓글을 쓸 수 있는 사람
     * @param memberReview
     *            지금 회원 댓글의 검토 방식
     * @param guestReview
     *            지금 비회원 댓글의 검토 방식
     * @param customized
     *            관리자가 바꾼 값인지(아니면 기본값이나 기능 전체의 값을 따른다)
     * @param defaultAudience
     *            코드의 기본 댓글을 쓸 수 있는 사람
     * @param version
     *            버전(바꿀 때 대조한다)
     * @param membersOnly
     *            회원만 보는 콘텐츠인지(비회원 댓글을 받게 할 수 없다)
     */
    public record SettingView(String type, String menu, String scope, @Nullable String scopeLabel,
            CommentAudience audience, CommentReview memberReview, CommentReview guestReview, boolean customized,
            CommentAudience defaultAudience, long version, boolean membersOnly) {
    }

    /**
     * 설정 바꾸기 요청.
     *
     * @param type
     *            기능의 종류
     * @param scope
     *            묶음({@code *}는 기능 전체)
     * @param audience
     *            댓글을 쓸 수 있는 사람
     * @param memberReview
     *            회원 댓글의 검토 방식
     * @param guestReview
     *            비회원 댓글의 검토 방식
     * @param version
     *            읽은 버전(저장된 값이 없으면 0). 비우면 대조하지 않는다
     */
    public record SettingRequest(@NotNull String type, @NotNull String scope, @NotNull CommentAudience audience,
            @NotNull CommentReview memberReview, @NotNull CommentReview guestReview, @Nullable Long version) {
    }
}
