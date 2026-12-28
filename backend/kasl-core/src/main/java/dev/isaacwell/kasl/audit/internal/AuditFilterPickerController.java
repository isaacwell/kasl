package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetFinder;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.security.internal.ReauthRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 감사 로그 필터의 행위자·대상을 번호 대신 찾아 고르는 API. 관리자는 계정 목록에서 고르고, 대상은 종류에 맞는 찾기(자동 삭제 보류의 대상 찾기와 같은
 * {@link RetentionHoldTargetFinder})로 찾는다. 회원 행위자는 정보주체 찾기({@code context=audit})를 쓴다. 필터의 조회 인자({@code actorId},
 * {@code targetId})에는 화면이 고른 것의 번호를 넣는다.
 *
 * <p>
 * 감사 로그처럼 최고관리자 전용이다. 결과는 개인정보(관리자의 이름, 회원의 닉네임 등)일 수 있으므로 보여 줄 때마다 열람 기록(대상 종류 {@code audit-log}, 참조
 * {@code <종류>:<id>})을 남긴다. 검색어는 남기지 않는다.
 *
 * <p>
 * 재인증은 원래 화면이 재인증을 받는 대상 종류({@link RetentionHoldTargetFinder#requiresReauth})를 찾을 때만 받는다. 화면은 403
 * {@code reauth-required}를 받으면 재인증 창을 띄우고 이어서 찾는다.
 */
@RestController
@SuperAdminOnly
public class AuditFilterPickerController {

    /** 열람 기록의 대상 종류: 감사 로그 화면(정보주체 찾기의 {@code audit}과 같다). */
    static final String SCREEN = "audit-log";

    private static final String BASE = AuditLogController.BASE;

    private final AuditLog auditLog;

    private final Supplier<@Nullable AdminAccounts> accounts;

    private final Supplier<@Nullable RetentionHoldTargetFinder> finder;

    private final AdminPermissionEvaluator evaluator;

    private final MessageSource messages;

    /**
     * @param auditLog
     *            감사 로그(기록에 나온 대상 종류)
     * @param accounts
     *            관리자 계정. 없는 구성이면 {@code null}이고 빈 목록이다
     * @param finder
     *            대상 찾기. 없는 구성이면 {@code null}이고 찾을 수 있는 종류가 없다
     * @param evaluator
     *            재인증이 유효한지
     * @param messages
     *            상태의 이름
     */
    public AuditFilterPickerController(AuditLog auditLog, Supplier<@Nullable AdminAccounts> accounts,
            Supplier<@Nullable RetentionHoldTargetFinder> finder, AdminPermissionEvaluator evaluator,
            MessageSource messages) {
        this.auditLog = auditLog;
        this.accounts = accounts;
        this.finder = finder;
        this.evaluator = evaluator;
        this.messages = messages;
    }

    /**
     * 행위자로 고를 관리자 계정(아이디 순). 이름과 아이디만 준다.
     */
    @GetMapping(BASE + "/admins")
    @PersonalDataMenu(value = SCREEN, superAdminScreen = true)
    List<AuditAdminOption> admins() {
        AdminAccounts found = accounts.get();
        if (found == null) {
            return List.of();
        }
        return found.list()
                .stream()
                .map(account -> new AuditAdminOption(account.id(), account.username(), account.displayName()))
                .toList();
    }

    /**
     * 기록에 나온 대상 종류 가운데 찾아 고를 수 있는 종류. 다른 종류는 화면에서 이름·제목으로 찾는다.
     */
    @GetMapping(BASE + "/target-search-types")
    @NotPersonalData("대상 종류의 이름뿐이다")
    List<String> targetSearchTypes() {
        RetentionHoldTargetFinder found = finder.get();
        if (found == null) {
            return List.of();
        }
        return auditLog.distinctTargetTypes()
                .stream()
                .filter(found::searchable)
                .toList();
    }

    /**
     * 대상을 찾는다. 최근 것부터 한 페이지와 전체 건수를 돌려주고, 열람 기록은 페이지마다 남는다.
     *
     * @param type
     *            대상 종류
     * @param q
     *            검색어(1~100자). 숫자만이면 번호로도 찾는다
     * @param page
     *            페이지와 한 페이지의 행 수
     * @throws ReauthRequiredException
     *             원래 화면이 재인증을 받는 종류인데 재인증하지 않았을 때
     */
    @GetMapping(BASE + "/targets/{type}")
    @PersonalDataMenu(value = SCREEN, superAdminScreen = true)
    PageResponse<AuditTargetOption> searchTargets(@PathVariable String type, @RequestParam String q,
            PageRequestParams page, HttpServletRequest request) {
        return finder(type, request).search(type, q, page)
                .map(found -> AuditTargetOption.of(type, found, messages));
    }

    /**
     * 주소로 들어온 대상 번호의 이름을 다시 보인다. 없거나 찾을 수 없는 종류면 404다. 재인증은 찾기와 같다.
     */
    @GetMapping(BASE + "/targets/{type}/{id}")
    @PersonalDataMenu(value = SCREEN, superAdminScreen = true)
    AuditTargetOption target(@PathVariable String type, @PathVariable long id, HttpServletRequest request) {
        return finder(type, request).find(type, id)
                .map(found -> AuditTargetOption.of(type, found, messages))
                .orElseThrow(NotFoundException::new);
    }

    /** 그 종류를 찾아도 되는지 확인한 찾기. 찾는 메소드는 이것으로만 꺼낸다. */
    private RetentionHoldTargetFinder finder(String type, HttpServletRequest request) {
        RetentionHoldTargetFinder found = finder.get();
        if (found == null) {
            throw new NotFoundException();
        }
        if (found.requiresReauth(type)) {
            Authentication authentication = SecurityContextHolder.getContext()
                    .getAuthentication();
            if (authentication == null || !evaluator.isRecentlyReauthenticated(authentication, request)) {
                throw new ReauthRequiredException();
            }
        }
        return found;
    }

    /**
     * 행위자로 고를 관리자.
     *
     * @param id
     *            계정 id(필터의 {@code actorId})
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     */
    public record AuditAdminOption(long id, String username, String displayName) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return AdminAccount.SUBJECT_TYPE + ":" + id;
        }
    }

    /**
     * 찾은 대상 하나.
     *
     * @param type
     *            대상 종류
     * @param id
     *            대상의 id(필터의 {@code targetId})
     * @param label
     *            대상을 알아볼 이름. 없으면 빈 문자열
     * @param author
     *            글쓴이. 없으면 {@code null}
     * @param date
     *            작성·가입·접수한 날. 없으면 {@code null}
     * @param status
     *            상태의 이름. 없으면 {@code null}
     * @param detail
     *            함께 보일 것. 없으면 {@code null}
     */
    public record AuditTargetOption(String type, long id, String label, @Nullable String author,
            @Nullable LocalDate date, @Nullable String status, @Nullable String detail)
            implements
                PersonalDataView {

        static AuditTargetOption of(String type, RetentionHoldCandidate found, MessageSource messages) {
            return new AuditTargetOption(type, found.id(), found.label(), found.author(), found.date(), found.status(
                    messages), found.detail());
        }

        @Override
        public String subjectRef() {
            return type + ":" + id;
        }
    }
}
