package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.publishing.Translations;
import dev.isaacwell.kasl.publishing.Translations.Original;
import dev.isaacwell.kasl.publishing.TranslationViews.Entry;
import dev.isaacwell.kasl.publishing.TranslationViews.Overview;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 번역 묶음과 "번역 만들기"의 관리자 API. 권한은 글의 종류가 속한 메뉴로 서비스가 본다.
 */
@RestController
public class TranslationController {

    /** 기본 주소. */
    public static final String BASE = "/api/admin/translations";

    private final Translations translations;

    public TranslationController(Translations translations) {
        this.translations = translations;
    }

    /**
     * 번역 만들기를 지원하는 종류(콘텐츠 종류 이름).
     */
    @GetMapping(BASE + "/types")
    @AuthenticatedOnly
    List<String> types() {
        return translations.supportedTypes();
    }

    /**
     * 글의 번역 현황: 켠 언어마다 같은 묶음의 글.
     */
    @GetMapping(BASE + "/{type}/{id}")
    @AuthenticatedOnly
    Overview overview(@CurrentAdmin AdminPrincipal admin, @PathVariable String type, @PathVariable long id) {
        return translations.overview(admin, type, id);
    }

    /**
     * 원문의 글자와 이미지 설명(번역 화면에 원문으로 보인다).
     */
    @GetMapping(BASE + "/{type}/{id}/original")
    @AuthenticatedOnly
    Original original(@CurrentAdmin AdminPrincipal admin, @PathVariable String type, @PathVariable long id) {
        return translations.original(admin, type, id);
    }

    /**
     * 번역 글 만들기의 요청. {@code title}·{@code body}를 보내지 않으면 원문을 그대로 복사한다.
     *
     * @param aiTranslated
     *            AI가 만든 번역 초안을 사람이 확인하고 저장한다(AI 모듈이 있는 사이트에서 "AI 번역"으로 기록한다)
     */
    record TranslationDraftRequest(@NotBlank @Size(max = 35) String locale, @Nullable @Size(max = 200) String title,
            @Nullable @Valid BodyRequest body, @Nullable Boolean aiTranslated) {
    }

    /**
     * 번역 글(임시) 만들기. 만든 글은 같은 묶음에 들어가고, 공개는 사람이 따로 한다.
     */
    @PostMapping(BASE + "/{type}/{id}/drafts")
    @AuthenticatedOnly
    @ResponseStatus(HttpStatus.CREATED)
    Entry createDraft(@CurrentAdmin AdminPrincipal admin, @PathVariable String type, @PathVariable long id,
            @RequestBody @Valid TranslationDraftRequest request) {
        return translations.createDraft(admin, type, id, request.locale(), request.title(), request.body(),
                Boolean.TRUE.equals(request.aiTranslated()));
    }
}
