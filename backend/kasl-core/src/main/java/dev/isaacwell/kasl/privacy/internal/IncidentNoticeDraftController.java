package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.LanguageChoice;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftView;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.TextPreview;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 유출 통지문 작성 API ({@code /api/admin/privacy-incidents/{id}/notice-draft}). 최고관리자 전용이고 재인증이 필요하다. 여기서는 정보주체에게 아무것도 보내지
 * 않는다. 테스트 발송은 로그인한 관리자 자신에게만 가고, 요청에 받는 주소를 넣을 자리가 없다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class IncidentNoticeDraftController {

    private static final String BASE = PrivacyIncidentController.BASE + "/{id}/notice-draft";

    private final Supplier<@Nullable IncidentNoticeDrafts> drafts;

    /**
     * @param drafts
     *            통지문. 메일 발송이 없는 구성이면 {@code null}을 준다
     */
    public IncidentNoticeDraftController(Supplier<@Nullable IncidentNoticeDrafts> drafts) {
        this.drafts = drafts;
    }

    private IncidentNoticeDrafts drafts() {
        IncidentNoticeDrafts found = drafts.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 통지문과, 묻지 않고 보이는 사실. */
    @GetMapping(BASE)
    IncidentNoticeDraftView view(@PathVariable long id) {
        return drafts().view(id);
    }

    /** 통지문을 새로 시작한다. */
    @PostMapping(BASE + "/start")
    IncidentNoticeDraftView start(@PathVariable long id, @Valid @RequestBody StartRequest body) {
        return drafts().start(id, body.kind(), body.purpose(), body.version());
    }

    /** 답을 저장하고 직접 고치지 않은 칸을 다시 만든다. */
    @PutMapping(BASE + "/answers")
    IncidentNoticeDraftView saveAnswers(@PathVariable long id, @Valid @RequestBody AnswersRequest body) {
        return drafts().saveAnswers(id, body.answers(), body.languages(), body.version());
    }

    /** 고친 글을 저장한다. */
    @PutMapping(BASE + "/texts")
    IncidentNoticeDraftView saveTexts(@PathVariable long id, @Valid @RequestBody TextsRequest body) {
        return drafts().saveTexts(id, body.variant(), body.locale(), body.subject(), body.blocks(), body
                .alsoOtherGroups(), body.version());
    }

    /** 고친 글을 버리고 답으로 다시 만든다. */
    @PostMapping(BASE + "/regenerate")
    IncidentNoticeDraftView regenerate(@PathVariable long id, @Valid @RequestBody RegenerateRequest body) {
        return drafts().regenerate(id, body.variant(), body.locale(), body.block(), body.version());
    }

    /** 지금의 이메일 통지문으로 홈페이지 게시문을 만든다. */
    @PostMapping(BASE + "/posting")
    IncidentNoticeDraftView buildPosting(@PathVariable long id, @Valid @RequestBody PostingRequest body) {
        return drafts().buildPosting(id, body.version());
    }

    /** 받는 사람이 보게 될 글. 저장하지 않은 글을 주면 그 글로 만든다. */
    @PostMapping(BASE + "/preview")
    TextPreview preview(@PathVariable long id, @Valid @RequestBody TextPreviewRequest body) {
        return drafts().preview(id, body.variant(), body.locale(), body.subject(), body.blocks());
    }

    /** 저장된 통지문을 로그인한 관리자 자신에게 보낸다. */
    @PostMapping(BASE + "/test-send")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void testSend(@PathVariable long id, @Valid @RequestBody TestSendRequest body,
            @CurrentAdmin AdminPrincipal admin) {
        drafts().testSend(id, body.variant(), body.locale(), body.version(), admin);
    }

    /**
     * 새로 시작하는 요청.
     *
     * @param kind
     *            통지의 종류
     * @param purpose
     *            추가 통지의 목적
     * @param version
     *            화면이 읽은 통지문의 버전. 없었으면 비운다
     */
    public record StartRequest(@Nullable NoticeKind kind, @Nullable NoticePurpose purpose, @Nullable Long version) {
    }

    /**
     * 답의 저장 요청.
     *
     * @param answers
     *            질문의 답
     * @param languages
     *            기본 언어 밖의 언어마다 그 언어의 통지문을 쓰는지
     * @param version
     *            화면이 읽은 통지문의 버전
     */
    public record AnswersRequest(@NotNull IncidentNoticeAnswers answers,
            @Nullable Map<String, LanguageChoice> languages, long version) {
    }

    /**
     * 글의 저장 요청.
     *
     * @param variant
     *            대상
     * @param locale
     *            언어
     * @param subject
     *            제목
     * @param blocks
     *            칸 → 글
     * @param alsoOtherGroups
     *            다른 유출 대상의 통지문에도 같은 글로 저장할 칸
     * @param version
     *            화면이 읽은 통지문의 버전
     */
    public record TextsRequest(@NotNull String variant, @NotNull String locale, @Nullable String subject,
            @Nullable @Size(max = 20) Map<String, String> blocks,
            @Nullable @Size(max = 20) List<String> alsoOtherGroups, long version) {
    }

    /**
     * 다시 만드는 요청.
     *
     * @param variant
     *            대상
     * @param locale
     *            언어
     * @param block
     *            그 칸만. 비우면 통지문 전체
     * @param version
     *            화면이 읽은 통지문의 버전
     */
    public record RegenerateRequest(@NotNull String variant, @NotNull String locale, @Nullable String block,
            long version) {
    }

    /**
     * 게시문을 만드는 요청.
     *
     * @param version
     *            화면이 읽은 통지문의 버전
     */
    public record PostingRequest(long version) {
    }

    /**
     * 미리보기 요청.
     *
     * @param variant
     *            대상
     * @param locale
     *            언어
     * @param subject
     *            저장하지 않은 제목
     * @param blocks
     *            저장하지 않은 칸
     */
    public record TextPreviewRequest(@NotNull String variant, @NotNull String locale, @Nullable String subject,
            @Nullable @Size(max = 20) Map<String, String> blocks) {
    }

    /**
     * 테스트 발송 요청. 받는 주소는 없다: 늘 로그인한 관리자 자신이다.
     *
     * @param variant
     *            대상
     * @param locale
     *            언어
     * @param version
     *            화면이 읽은 통지문의 버전
     */
    public record TestSendRequest(@NotNull String variant, @NotNull String locale, long version) {
    }
}
