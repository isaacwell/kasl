package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.web.AiCrawlerPolicy;
import java.util.List;

/**
 * 공개 화면과 검색엔진에 쓰는 코어의 설정 키.
 *
 * <p>
 * 관리자가 화면에서 바꾸는 값이라 yaml이 아니라 설정 저장소에 둔다. 사이트 설정 API({@code /api/admin/settings})로 바꾼다.
 */
public final class SiteSettings {

    private static final int MAX_NAME_LENGTH = 100;

    private static final int MAX_VERIFICATION_LENGTH = 200;

    /**
     * 사이트 이름(언어별). 첫 HTML의 "페이지 제목 - 사이트명", {@code og:site_name}, JSON-LD의 단체 이름에 쓴다. 비어 있으면 제목에 사이트 이름을 붙이지 않는다. 방문자가
     * 어느 사이트인지 알 수 있게 꼭 채울 값이라 처음에 비어 있으면 화면이 경고로 보이고, 한 번 정하면 비울 수 없다.
     */
    public static final SettingKey<String> SITE_NAME = SettingKey.builder("kasl.site.name", SettingTypes.STRING, "")
            .group(SettingGroup.BASIC)
            .localized()
            .required()
            .maxLength(MAX_NAME_LENGTH)
            .build();

    /**
     * AI 크롤러 허용 여부. 저장된 값이 없으면 yaml의 {@code kasl.seo.ai-crawlers}를 따른다(기본값 공급자). 보안 설정이라 최고관리자 전용이고 재인증과 사유가 필요하다.
     */
    public static final SettingKey<AiCrawlerPolicy> AI_CRAWLERS = SettingKey
            .builder("kasl.seo.ai-crawlers", SettingTypes.enumOf(AiCrawlerPolicy.class), AiCrawlerPolicy.BLOCK)
            .defaultFrom(binder -> binder.bindOrCreate("kasl.seo", KaslProperties.Seo.class)
                    .aiCrawlers())
            .group(SettingGroup.SEARCH)
            .access(SettingAccess.superAdmin())
            .requiresReauthentication()
            .requiresReason()
            .build();

    /**
     * AI 크롤러 설정을 바꾼 뒤 운영자가 앞단(CDN·WAF)에 맞춰야 할 값({@code BLOCK}·{@code ALLOW}). 비어 있으면 기다리는 것이 없다.
     * 코드({@link AiCrawlerSync})만 읽고 쓰는 내부 상태라 사이트 설정 API에 나오지 않는다.
     */
    public static final SettingKey<String> AI_CRAWLERS_EDGE_PENDING = SettingKey
            .builder("kasl.seo.ai-crawlers-edge-pending", SettingTypes.STRING, "")
            .internal()
            .build();

    /** Google Search Console의 소유 확인 값. 있으면 첫 HTML에 메타 태그로 넣는다. */
    public static final SettingKey<String> GOOGLE_SITE_VERIFICATION = verification(
            "kasl.seo.google-site-verification");

    /** 네이버 서치어드바이저의 소유 확인 값. */
    public static final SettingKey<String> NAVER_SITE_VERIFICATION = verification("kasl.seo.naver-site-verification");

    /**
     * 관리자 화면의 대표 색({@code #rrggbb}, 소문자). 기본은 녹색({@link AdminTheme#DEFAULT_PRIMARY}). 밝은·어두운 테마 모두에서 대비를 맞출 수 있는 색만 받는다
     * ({@link AdminTheme}). 최고관리자가 사이트 설정의 "기본 정보" 탭에서 전용 API({@code /api/admin/admin-theme})로 바꾼다: 저장 전에 이유와 제안 색을 보여야
     * 해서 범용 설정 API로는 볼 수만 있다. 되돌릴 수 있는 화면 모양이라 사이트 이름처럼 재인증·사유를 받지 않는다.
     */
    public static final SettingKey<String> ADMIN_PRIMARY_COLOR = SettingKey
            .builder("kasl.admin-theme.primary-color", SettingTypes.STRING, AdminTheme.DEFAULT_PRIMARY)
            .group(SettingGroup.BASIC)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .validator(value -> !AdminTheme.isColor(value)
                    ? "kasl.web.admin-theme.error.color"
                    : AdminTheme.usable(value)
                            ? null
                            : "kasl.web.admin-theme.error.contrast")
            .build();

    /**
     * 관리자 화면의 어두운 테마 대표 색({@code #rrggbb}, 소문자). 비어 있으면 대표 색에서 계산한다. 어떤 색이든 코어가 어두운 바탕에 맞게 밝기를 옮겨 쓰므로 모양만 본다. 대표 색과 같은
     * 전용 API로 바꾼다.
     */
    public static final SettingKey<String> ADMIN_DARK_PRIMARY_COLOR = SettingKey
            .builder("kasl.admin-theme.dark-primary-color", SettingTypes.STRING, "")
            .group(SettingGroup.BASIC)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .validator(value -> value.isEmpty() || AdminTheme.isColor(value)
                    ? null
                    : "kasl.web.admin-theme.error.color")
            .build();

    /**
     * 관리자 화면의 초점 색({@code #rrggbb}, 소문자). 비어 있으면 대표 색과 같다. 밝은 테마에서 초점이 놓이는 바탕과 3:1 이상인 색만 받는다. 대표 색과 같은 전용 API로 바꾼다.
     */
    public static final SettingKey<String> ADMIN_FOCUS_COLOR = SettingKey
            .builder("kasl.admin-theme.focus-color", SettingTypes.STRING, "")
            .group(SettingGroup.BASIC)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .validator(value -> value.isEmpty()
                    ? null
                    : !AdminTheme.isColor(value)
                            ? "kasl.web.admin-theme.error.color"
                            : AdminTheme.focusUsable(value)
                                    ? null
                                    : "kasl.web.admin-theme.error.focus-contrast")
            .build();

    private SiteSettings() {
    }

    /**
     * 코어가 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(SITE_NAME, ADMIN_PRIMARY_COLOR, ADMIN_DARK_PRIMARY_COLOR, ADMIN_FOCUS_COLOR,
                GOOGLE_SITE_VERIFICATION, NAVER_SITE_VERIFICATION, AI_CRAWLERS,
                AI_CRAWLERS_EDGE_PENDING);
    }

    private static SettingKey<String> verification(String name) {
        return SettingKey.builder(name, SettingTypes.STRING, "")
                .group(SettingGroup.SEARCH)
                .maxLength(MAX_VERIFICATION_LENGTH)
                // 메타 태그의 값으로만 쓰이는 짧은 토큰이다. 태그를 닫는 글자는 받지 않는다(첫 HTML에서도 이스케이프한다).
                .validator(value -> !value.matches("[A-Za-z0-9_=.:-]*")
                        ? "kasl.web.settings.error.verification"
                        : null)
                .build();
    }
}
