package dev.isaacwell.kasl.tags.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.tags.Tags;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 태그 입력의 제안 API (관리자 글 편집 화면의 태그 칸). 특정 메뉴의 API가 아니라서 선언은 {@code @AuthenticatedOnly}이고, <b>그 종류의 메뉴의 조회 권한</b>을 본다(번역
 * 현황과 같은 방식).
 */
@RestController
public class TagAdminController {

    /** 기본 주소. 뒤에 콘텐츠 종류가 붙는다. */
    public static final String BASE = "/api/admin/tags";

    private final Tags tags;

    private final ContentTypes types;

    private final KaslLocales locales;

    public TagAdminController(Tags tags, ContentTypes types, KaslLocales locales) {
        this.tags = tags;
        this.types = types;
        this.locales = locales;
    }

    /**
     * 그 종류·언어의 글에 쓰인 태그 중 검색어가 든 것(많이 쓰인 것부터, 최대 20개). 공개 여부와 상관없이 그 종류의 글에 쓰인 태그다.
     *
     * @param locale
     *            글의 언어. 켜지 않은 언어면 400
     * @param q
     *            검색어. 없으면 많이 쓰인 태그
     */
    @GetMapping(BASE + "/{type}")
    @AuthenticatedOnly
    List<String> tagSuggestions(@CurrentAdmin AdminPrincipal admin, @PathVariable String type,
            @RequestParam(name = "locale") String locale,
            @RequestParam(name = "q", required = false) @Nullable String q) {
        ContentType<?> contentType = types.find(type)
                .orElseThrow(NotFoundException::new);
        if (!admin.has(contentType.menu(), PermissionAction.VIEW)) {
            throw new ForbiddenException();
        }
        Locale language = locales.find(locale)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.error.unknown-locale"));
        return tags.suggest(type, language, q);
    }
}
