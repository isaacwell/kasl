package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 화면의 로고와 대표 색.
 *
 * <p>
 * 관리자 화면은 모든 사이트에서 같은 배치·부품을 쓰고, 사이트마다 바꾸는 것은 사이트 이름·로고·대표 색뿐이다. 최고관리자가 사이트 설정 화면의 "기본 정보" 탭에서 개발자 없이 바꾼다.
 * <ul>
 * <li><b>대표 색</b>은 설정 키 {@link SiteSettings#ADMIN_PRIMARY_COLOR}에, 따로 고른 <b>어두운 테마 대표 색</b>과 <b>초점 색</b>은
 * {@link SiteSettings#ADMIN_DARK_PRIMARY_COLOR}·{@link SiteSettings#ADMIN_FOCUS_COLOR}에 둔다(비어 있으면 대표 색에서 계산). 값의 검사(모양,
 * 대비 {@link AdminTheme})는 키의 검사기가 하고, 바꾸면 설정 저장소가 키마다 감사 로그({@code setting.change})에 남긴다. 화면은 저장 전에
 * {@link AdminTheme#palette(String, String, String)}의 결과(이유, 제안 색, 안내)를 받아 보인다.
 * <li><b>로고</b>는 이미지 슬롯 {@value #LOGO_SLOT}로 올린 파일을 소유자 {@link #OWNER}의 자리 {@value #LOGO_ROLE}에 붙인다. 올리기는 다른 이미지와 같은
 * 업로드 검사(형식·크기·악성프로그램 검사)를 거치고, 대체 텍스트가 꼭 있어야 한다(장식으로 둘 수 없다: 사이트를 알아보는 정보다). 로그인 화면에도 보이므로 공개 파일이다. 바꾸기·지우기는 감사
 * 로그({@link SiteAuditAction#ADMIN_LOGO_UPDATE}·{@link SiteAuditAction#ADMIN_LOGO_REMOVE})에 남는다.
 * <li>관리자 화면의 진입 HTML은 고른 값이 기본값과 다를 때 관리자 주소의 테마 스타일({@value #STYLESHEET})을 잇고, 로고가 있으면 주소와 대체 텍스트를 메타로 싣는다. 첫 화면부터 고른
 * 색으로 그려진다(깜빡임 없음). 스타일 파일은 CSP의 {@code style-src 'self'} 안이다(인라인 스타일을 쓰지 않는다).
 * </ul>
 */
public class AdminThemes {

    /** 로고 파일의 소유자 종류이자 감사 기록의 대상 종류. */
    public static final String TYPE = "admin-logo";

    /** 로고가 붙는 자리. */
    public static final String LOGO_ROLE = "logo";

    /** 로고를 올리는 이미지 슬롯(로고와 그림의 슬롯, PNG 투명도 유지). */
    public static final String LOGO_SLOT = "logo";

    /** 로고의 소유자. 하나뿐이라 id는 늘 1이다. */
    public static final Owner OWNER = Owner.of(TYPE, 1);

    /** 관리자 주소 아래 테마 스타일의 파일 이름. */
    public static final String STYLESHEET = "kasl-admin-theme.css";

    private static final String ERROR = "kasl.web.admin-theme.error.";

    private final Settings settings;

    private final StoredFiles files;

    private final LinkedImages images;

    private final AuditLog auditLog;

    /**
     * @param settings
     *            설정 저장소(대표 색)
     * @param files
     *            파일 연결과 공개 이미지
     * @param images
     *            이미지 자리와 대체 텍스트
     * @param auditLog
     *            감사 로그
     */
    public AdminThemes(Settings settings, StoredFiles files, LinkedImages images, AuditLog auditLog) {
        this.settings = settings;
        this.files = files;
        this.images = images;
        this.auditLog = auditLog;
    }

    /** 지금 대표 색(소문자 {@code #rrggbb}). */
    public String primaryColor() {
        return settings.get(SiteSettings.ADMIN_PRIMARY_COLOR);
    }

    /** 대표 색 설정의 버전(저장한 적이 없으면 {@code null}). 바꿀 때 함께 보낸다. */
    public @Nullable Long primaryColorVersion() {
        return settings.find(SiteSettings.ADMIN_PRIMARY_COLOR, null)
                .version();
    }

    /** 따로 고른 어두운 테마 대표 색. 대표 색에서 계산하면 {@code null}. */
    public @Nullable String darkPrimaryColor() {
        return blankToNull(settings.get(SiteSettings.ADMIN_DARK_PRIMARY_COLOR));
    }

    /** 어두운 테마 대표 색 설정의 버전(저장한 적이 없으면 {@code null}). */
    public @Nullable Long darkPrimaryColorVersion() {
        return settings.find(SiteSettings.ADMIN_DARK_PRIMARY_COLOR, null)
                .version();
    }

    /** 따로 고른 초점 색. 대표 색을 쓰면 {@code null}. */
    public @Nullable String focusColor() {
        return blankToNull(settings.get(SiteSettings.ADMIN_FOCUS_COLOR));
    }

    /** 초점 색 설정의 버전(저장한 적이 없으면 {@code null}). */
    public @Nullable Long focusColorVersion() {
        return settings.find(SiteSettings.ADMIN_FOCUS_COLOR, null)
                .version();
    }

    /**
     * 대표 색을 바꾼다. 검사·감사 기록·동시 수정 확인은 설정 저장소가 한다.
     *
     * @param color
     *            고른 색({@code #rrggbb})
     * @param version
     *            읽었을 때의 버전(저장한 적이 없으면 {@code null})
     */
    public void changePrimaryColor(String color, @Nullable Long version) {
        settings.set(SiteSettings.ADMIN_PRIMARY_COLOR, color.toLowerCase(Locale.ROOT),
                new SettingChange(null, version));
    }

    /**
     * 대표 색, 어두운 테마 대표 색, 초점 색을 한 번에 바꾼다. 셋 가운데 하나라도 거부되면 아무것도 바뀌지 않는다. 값이 그대로인 키는 쓰지 않는다(감사 기록도 없다).
     *
     * @param change
     *            고른 값과 읽었을 때의 버전
     */
    @Transactional
    public void changeColors(ColorChange change) {
        if (!primaryColor().equals(change.primaryColor()
                .strip()
                .toLowerCase(Locale.ROOT))) {
            changePrimaryColor(change.primaryColor(), change.version());
        }
        String dark = change.darkPrimaryColor();
        if (dark != null) {
            changeOptional(SiteSettings.ADMIN_DARK_PRIMARY_COLOR, dark, change.darkVersion());
        }
        String focus = change.focusColor();
        if (focus != null) {
            changeOptional(SiteSettings.ADMIN_FOCUS_COLOR, focus, change.focusVersion());
        }
    }

    /** 대표 색을 기본값으로 되돌린다. */
    public void resetPrimaryColor(@Nullable Long version) {
        settings.reset(SiteSettings.ADMIN_PRIMARY_COLOR, null, new SettingChange(null, version));
    }

    /**
     * 대표 색을 기본값으로, 따로 고른 어두운 테마 대표 색과 초점 색을 비움(계산)으로 되돌린다.
     *
     * @param version
     *            대표 색을 읽었을 때의 버전
     * @param darkVersion
     *            어두운 테마 대표 색을 읽었을 때의 버전
     * @param focusVersion
     *            초점 색을 읽었을 때의 버전
     */
    @Transactional
    public void resetColors(@Nullable Long version, @Nullable Long darkVersion, @Nullable Long focusVersion) {
        resetPrimaryColor(version);
        settings.reset(SiteSettings.ADMIN_DARK_PRIMARY_COLOR, null, new SettingChange(null, darkVersion));
        settings.reset(SiteSettings.ADMIN_FOCUS_COLOR, null, new SettingChange(null, focusVersion));
    }

    /** 지금 색의 계산 결과. */
    public AdminTheme.Palette palette() {
        return AdminTheme.palette(primaryColor(), darkPrimaryColor(), focusColor());
    }

    /** 고른 색이 모두 기본값인지 아닌지. 기본값이면 테마 스타일이 필요 없다. */
    public boolean customized() {
        return !AdminTheme.DEFAULT_PRIMARY.equals(primaryColor()) || darkPrimaryColor() != null
                || focusColor() != null;
    }

    /**
     * 관리자 화면의 테마 스타일. 기본값이면 빈 규칙이다.
     *
     * <p>
     * 층(@layer) 밖의 규칙이라 토큰 선언(@layer theme)보다 앞선다. Windows 대비 테마에서는 적용하지 않고, 테마 선택({@code data-theme})과 기기 설정을 화면의 다크
     * 모드 규칙({@code styles/dark.css})과 같은 방식으로 따른다.
     */
    public String stylesheet() {
        if (!customized()) {
            return "/* KASL 관리자 화면: 기본 대표 색 */\n";
        }
        AdminTheme.Palette palette = palette();
        return "/* KASL 관리자 화면의 대표 색 (사이트 설정) */\n" + "@media not (forced-colors: active) {\n"
                + "  :root {" + declarations(palette.light()) + " }\n" + "  :root[data-theme='dark'] {"
                + declarations(palette.dark()) + " }\n" + "  @media (prefers-color-scheme: dark) {\n"
                + "    :root:not([data-theme]) {" + declarations(palette.dark()) + " }\n" + "  }\n" + "}\n";
    }

    /** 스타일 주소에 붙여 바뀐 값을 바로 받게 하는 값. */
    public String stylesheetVersion() {
        String dark = darkPrimaryColor();
        String focus = focusColor();
        return primaryColor().substring(1) + (dark == null ? "" : "-d" + dark.substring(1))
                + (focus == null ? "" : "-f" + focus.substring(1));
    }

    /** 공개 로고(관리자 화면의 머리글·로그인 화면). 없으면 빈 값. */
    public Optional<PublicImage> logo() {
        List<PublicImage> linked = files.publicImages(OWNER, LOGO_ROLE);
        return linked.isEmpty() ? Optional.empty() : Optional.of(linked.get(0));
    }

    /** 편집 화면의 로고 값(파일 id와 대체 텍스트). 없으면 {@code null}. */
    @Transactional(readOnly = true)
    public @Nullable ImageDescriptionView logoForEdit() {
        List<ImageDescriptionView> linked = images.forEdit(OWNER, LOGO_ROLE);
        return linked.isEmpty() ? null : linked.get(0);
    }

    /**
     * 지금 로고의 버전. 바꾸거나 지울 때 함께 보낸다. 로고는 행이 따로 없고 파일 연결뿐이라, 연결된 파일과 대체 텍스트에서 계산한다. 로고가 없으면 {@code null}.
     */
    @Transactional(readOnly = true)
    public @Nullable String logoVersion() {
        return version(logoForEdit());
    }

    /**
     * 로고를 붙이거나 바꾼다. 앞의 로고 파일은 연결이 끊겨 지워진다.
     *
     * @param admin
     *            바꾸는 최고관리자(파일을 붙일 수 있는지 본다)
     * @param image
     *            올린 로고와 대체 텍스트
     * @param version
     *            화면이 읽었을 때의 {@link #logoVersion()}(로고가 없었으면 {@code null})
     * @throws InvalidInputException
     *             대체 텍스트가 없거나 장식으로 둔 때, 붙일 수 없는 파일일 때(400)
     * @throws ConflictException
     *             읽은 뒤에 다른 관리자가 로고를 바꾸거나 지웠을 때(409)
     */
    @Transactional
    public void saveLogo(AdminPrincipal admin, ImageDescriptionRequest image, @Nullable String version) {
        String alt = image.alt() == null
                ? ""
                : image.alt()
                        .strip();
        if (image.altState() != AltState.DESCRIBED || alt.isEmpty()) {
            throw InvalidInputException.of("logo", ERROR + "alt-required");
        }
        // 로그인 화면에도 보이는 공개 그림이다. 붙이기 전에 공개로 알린다
        files.setOwnerVisibility(OWNER, OwnerVisibility.PUBLIC);
        // 위의 저장이 로고의 행을 잠갔다: 동시에 저장한 사람은 먼저 저장한 값을 보고 여기서 멈춘다
        requireCurrent(version);
        images.save(admin, OWNER, LOGO_ROLE, "logo",
                List.of(new ImageDescriptionRequest(image.fileId(), AltState.DESCRIBED, alt, null)));
        auditLog.record(AuditEntry.builder(SiteAuditAction.ADMIN_LOGO_UPDATE)
                .target(TYPE, null)
                .detail("file_id", image.fileId())
                .detail("alt", alt)
                .build());
    }

    /**
     * 로고를 지운다. 머리글과 로그인 화면에는 사이트 이름만 남는다. 로고가 없으면 아무것도 하지 않는다.
     *
     * @param version
     *            화면이 읽었을 때의 {@link #logoVersion()}
     * @throws ConflictException
     *             읽은 뒤에 다른 관리자가 로고를 바꿨을 때(409)
     */
    @Transactional
    public void removeLogo(@Nullable String version) {
        if (files.links(OWNER)
                .isEmpty()) {
            return;
        }
        files.setOwnerVisibility(OWNER, OwnerVisibility.PUBLIC);
        requireCurrent(version);
        files.unlinkAll(OWNER);
        auditLog.record(AuditEntry.builder(SiteAuditAction.ADMIN_LOGO_REMOVE)
                .target(TYPE, null)
                .build());
    }

    private void requireCurrent(@Nullable String version) {
        if (!Objects.equals(version, version(logoForEdit()))) {
            throw new ConflictException();
        }
    }

    private static @Nullable String version(@Nullable ImageDescriptionView logo) {
        if (logo == null) {
            return null;
        }
        String content = logo.fileId() + "\n" + logo.alt();
        return UUID.nameUUIDFromBytes(content.getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    private void changeOptional(SettingKey<String> key, String value, @Nullable Long version) {
        String color = value.strip()
                .toLowerCase(Locale.ROOT);
        if (color.equals(settings.get(key))) {
            return;
        }
        if (color.isEmpty()) {
            settings.reset(key, null, new SettingChange(null, version));
        } else {
            settings.set(key, color, new SettingChange(null, version));
        }
    }

    private static @Nullable String blankToNull(String value) {
        return value.isEmpty() ? null : value;
    }

    private static String declarations(AdminTheme.Colors colors) {
        return " --color-primary: " + colors.primary() + "; --color-on-primary: " + colors.onPrimary()
                + "; --color-primary-fill: " + colors.fill() + "; --color-on-primary-fill: " + colors.onFill()
                + "; --color-selected: " + colors.selected() + "; --color-link: " + colors.link()
                + "; --color-focus-ring: " + colors.focus() + ";";
    }

    /**
     * 색을 한 번에 바꾸는 값.
     *
     * @param primaryColor
     *            대표 색({@code #rrggbb})
     * @param version
     *            대표 색을 읽었을 때의 버전
     * @param darkPrimaryColor
     *            어두운 테마 대표 색. 빈 값이면 비운다(계산), {@code null}이면 그대로 둔다
     * @param darkVersion
     *            어두운 테마 대표 색을 읽었을 때의 버전
     * @param focusColor
     *            초점 색. 빈 값이면 비운다(대표 색), {@code null}이면 그대로 둔다
     * @param focusVersion
     *            초점 색을 읽었을 때의 버전
     */
    public record ColorChange(String primaryColor, @Nullable Long version, @Nullable String darkPrimaryColor,
            @Nullable Long darkVersion, @Nullable String focusColor, @Nullable Long focusVersion) {
    }
}
