package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.CommentActionRequest;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.Action;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.BulkRequest;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.BulkResult;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.ClosedRequest;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.CommentAdminView;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.ReplyEditRequest;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.ReplyRequest;
import dev.isaacwell.kasl.comment.internal.CommentAdmin.ThreadView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentReceipt;
import dev.isaacwell.kasl.comment.internal.CommentGuards.BannedWordRequest;
import dev.isaacwell.kasl.comment.internal.CommentGuards.BannedWordView;
import dev.isaacwell.kasl.comment.internal.CommentGuards.BlockRequest;
import dev.isaacwell.kasl.comment.internal.CommentGuards.BlockView;
import dev.isaacwell.kasl.comment.internal.CommentSettings.SettingRequest;
import dev.isaacwell.kasl.comment.internal.CommentSettings.SettingView;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 댓글의 관리자 API. 메뉴 {@code comments}(승인 대기 큐, 모든 댓글, 글별 댓글, 관리자 답글, 방문자 막기)와 {@code comment-settings}(댓글을 쓸 수 있는 사람·검토
 * 방식, 금지어, 막은 방문자). 댓글은 그 글의 메뉴 보기 권한이 함께 있어야 보인다.
 */
@RestController
public class CommentAdminController {

    /** 댓글 관리. */
    public static final String BASE = CommentFeature.ADMIN_API;

    /** 댓글 설정. */
    public static final String SETTINGS = "/api/admin/comment-settings";

    private final CommentAdmin admin;

    private final CommentSettings settings;

    private final CommentGuards guards;

    private final TransactionTemplate transaction;

    private final BooleanSupplier termsCoverGuests;

    private final BooleanSupplier privacyCoversGuests;

    /**
     * @param admin
     *            관리자 쪽 서비스
     * @param settings
     *            설정
     * @param guards
     *            금지어·막은 방문자
     * @param transaction
     *            트랜잭션
     * @param termsCoverGuests
     *            시행 중인 이용약관이 비회원이 쓴 댓글도 다루는지. 아니면 비회원 댓글을 받지 않는다({@link Comments}와 같은 판정)
     * @param privacyCoversGuests
     *            시행 중인 처리방침이 비회원 댓글도 다루는지. 아니면 비회원 댓글을 받지 않는다({@link Comments}와 같은 판정)
     */
    public CommentAdminController(CommentAdmin admin, CommentSettings settings, CommentGuards guards,
            TransactionTemplate transaction, BooleanSupplier termsCoverGuests,
            BooleanSupplier privacyCoversGuests) {
        this.admin = admin;
        this.settings = settings;
        this.guards = guards;
        this.transaction = transaction;
        this.termsCoverGuests = termsCoverGuests;
        this.privacyCoversGuests = privacyCoversGuests;
    }

    /**
     * 비회원 댓글의 상태. 댓글 관리와 댓글 설정 화면이 막힌 이유를 알리는 데 쓴다.
     *
     * @param blockedByTerms
     *            비회원 댓글을 켠 곳이 있는데 그것을 다루는 이용약관이 시행 중이 아니라 받지 않고 있는지
     * @param blockedByPrivacy
     *            비회원 댓글을 켠 곳이 있는데 그것을 다루는 개인정보 처리방침이 시행 중이 아니라 받지 않고 있는지
     * @param guestsOnly
     *            회원 모듈이 없어 비회원만 댓글을 쓰는 사이트인지. 이 사이트의 이용약관은 모두 비회원의 게시물에 관한 것이라, 비회원 댓글의 조항을 따로 넣으라고 안내하지 않는다
     */
    public record GuestStatusView(boolean blockedByTerms, boolean blockedByPrivacy, boolean guestsOnly) {
    }

    private GuestStatusView guestStatusView() {
        boolean enabled = settings.guestsEnabledAnywhere();
        return new GuestStatusView(enabled && !termsCoverGuests.getAsBoolean(), enabled && !privacyCoversGuests
                .getAsBoolean(),
                !settings.membersAvailable());
    }

    @GetMapping(BASE + "/guest-status")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.VIEW)
    GuestStatusView guestStatus() {
        return guestStatusView();
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.VIEW)
    PageResponse<CommentAdminView> list(@CurrentAdmin AdminPrincipal principal,
            @RequestParam(required = false) @Nullable String status,
            @RequestParam(required = false) @Nullable String type, @RequestParam(required = false) @Nullable Long id,
            @RequestParam(required = false) @Nullable Long sameVisitorOf,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return admin.list(principal, status, type, id, sameVisitorOf, q, page);
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.VIEW)
    CommentAdminView get(@CurrentAdmin AdminPrincipal principal, @PathVariable long id) {
        return admin.get(principal, id);
    }

    @PostMapping(BASE + "/{id}/actions")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.UPDATE)
    CommentAdminView act(@CurrentAdmin AdminPrincipal principal, @PathVariable long id,
            @Valid @RequestBody CommentActionRequest body) {
        requireDelete(principal, body.action());
        return admin.act(principal, id, body);
    }

    @PostMapping(BASE + "/bulk")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.UPDATE)
    List<BulkResult> bulk(@CurrentAdmin AdminPrincipal principal, @Valid @RequestBody BulkRequest body) {
        requireDelete(principal, body.action());
        return admin.bulk(principal, body);
    }

    @PostMapping(BASE + "/{id}/reply")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.UPDATE)
    ResponseEntity<CommentReceipt> reply(@CurrentAdmin AdminPrincipal principal, @PathVariable long id,
            @Valid @RequestBody ReplyRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(admin.reply(principal, id, body));
    }

    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.UPDATE)
    CommentAdminView editReply(@CurrentAdmin AdminPrincipal principal, @PathVariable long id,
            @Valid @RequestBody ReplyEditRequest body) {
        return admin.editReply(principal, id, body);
    }

    @PostMapping(BASE + "/{id}/block-visitor")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.UPDATE)
    ResponseEntity<BlockView> blockVisitor(@CurrentAdmin AdminPrincipal principal, @PathVariable long id,
            @Valid @RequestBody BlockRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(admin.blockVisitor(principal, id, body));
    }

    @GetMapping(BASE + "/threads/{type}/{id}")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.VIEW)
    ThreadView thread(@CurrentAdmin AdminPrincipal principal, @PathVariable String type, @PathVariable long id) {
        return admin.thread(principal, type, id);
    }

    @PutMapping(BASE + "/threads/{type}/{id}/closed")
    @RequiresPermission(menu = CommentFeature.MENU, action = PermissionAction.UPDATE)
    ThreadView close(@CurrentAdmin AdminPrincipal principal, @PathVariable String type, @PathVariable long id,
            @Valid @RequestBody ClosedRequest body) {
        return admin.setClosed(principal, type, id, body);
    }

    // ---- 설정 ----

    @GetMapping(SETTINGS)
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.VIEW)
    List<SettingView> settings() {
        return settings.list();
    }

    @PutMapping(SETTINGS)
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.UPDATE)
    SettingView updateSetting(@CurrentAdmin AdminPrincipal principal, @Valid @RequestBody SettingRequest body) {
        return settings.update(body, principal);
    }

    @GetMapping(SETTINGS + "/guest-status")
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.VIEW)
    GuestStatusView settingsGuestStatus() {
        return guestStatusView();
    }

    @GetMapping(SETTINGS + "/banned-words")
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.VIEW)
    List<BannedWordView> bannedWords() {
        return guards.bannedWords();
    }

    @PostMapping(SETTINGS + "/banned-words")
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.UPDATE)
    ResponseEntity<BannedWordView> addBannedWord(@CurrentAdmin AdminPrincipal principal,
            @Valid @RequestBody BannedWordRequest body) {
        BannedWordView created = transaction.execute(status -> guards.addBannedWord(body, principal));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(created);
    }

    @DeleteMapping(SETTINGS + "/banned-words/{id}")
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.UPDATE)
    ResponseEntity<Void> deleteBannedWord(@PathVariable long id) {
        transaction.executeWithoutResult(status -> guards.deleteBannedWord(id));
        return ResponseEntity.noContent()
                .build();
    }

    @GetMapping(SETTINGS + "/blocks")
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.VIEW)
    List<BlockView> blocks() {
        return guards.blocks();
    }

    @DeleteMapping(SETTINGS + "/blocks/{id}")
    @RequiresPermission(menu = CommentFeature.SETTINGS_MENU, action = PermissionAction.UPDATE)
    ResponseEntity<Void> unblock(@PathVariable long id) {
        transaction.executeWithoutResult(status -> guards.unblock(id));
        return ResponseEntity.noContent()
                .build();
    }

    private static void requireDelete(AdminPrincipal principal, Action action) {
        if (action == Action.DELETE && !principal.has(CommentFeature.MENU, PermissionAction.DELETE)) {
            throw new ForbiddenException();
        }
    }

}
