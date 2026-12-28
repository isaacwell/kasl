package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.settings.InvalidSettingValueException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 화면의 로고와 대표 색 API.
 *
 * <p>
 * 보기는 로그인한 관리자 누구나(화면이 그 값으로 그려지고, 바꿀 수 없는 사람에게는 읽기 전용으로 보인다), 바꾸기와 색 확인은 최고관리자만이다. 되돌릴 수 있는 화면 모양 하나를 바꾸고 개인정보·권한·보안
 * 설정을 건드리지 않아 재인증과 사유는 받지 않는다(사이트 이름, 인증마크와 같다). 바꾼 것은 감사 로그에 남는다.
 */
@RestController
public class AdminThemeController {

    /** API의 주소. */
    public static final String BASE = "/api/admin/admin-theme";

    private final AdminThemes themes;

    /**
     * @param themes
     *            관리자 화면의 로고와 대표 색
     */
    public AdminThemeController(AdminThemes themes) {
        this.themes = themes;
    }

    /** 지금 값과 두 테마의 계산 결과. */
    @GetMapping(BASE)
    @AuthenticatedOnly
    AdminThemeState adminTheme(@CurrentAdmin AdminPrincipal admin) {
        return state(admin);
    }

    /**
     * 고른 색을 저장하기 전에 계산해 본다. 저장하지 않는다. 문제가 있으면 이유와 같은 색상의 더 진한 제안 색이, 초점 색이 대표 색과 거의 같으면 안내가 온다.
     */
    @PostMapping(BASE + "/check")
    @SuperAdminOnly
    AdminTheme.Palette check(@Valid @RequestBody ColorRequest body) {
        String color = color("primaryColor", body.primaryColor());
        String dark = optional("darkPrimaryColor", body.darkPrimaryColor());
        String focus = optional("focusColor", body.focusColor());
        return AdminTheme.palette(color, dark, focus);
    }

    /**
     * 대표 색과, 따로 고른 어두운 테마 대표 색·초점 색을 바꾼다. 빈 값은 비움(대표 색에서 계산), 빠진 값은 그대로다. 읽었을 때의 버전을 함께 보낸다(동시 수정 409).
     */
    @PutMapping(BASE + "/color")
    @SuperAdminOnly
    AdminThemeState changeColor(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody ColorRequest body) {
        try {
            themes.changeColors(new AdminThemes.ColorChange(body.primaryColor(), body.version(),
                    body.darkPrimaryColor(), body.darkVersion(), body.focusColor(), body.focusVersion()));
        } catch (InvalidSettingValueException e) {
            throw InvalidInputException.of(field(e.keyName()), e.messageKey());
        }
        return state(admin);
    }

    /** 대표 색을 기본값(녹색)으로, 따로 고른 어두운 테마 대표 색·초점 색을 비움으로 되돌린다. */
    @DeleteMapping(BASE + "/color")
    @SuperAdminOnly
    AdminThemeState resetColor(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody(required = false) @Nullable ResetRequest body) {
        if (body == null) {
            themes.resetColors(null, null, null);
        } else {
            themes.resetColors(body.version(), body.darkVersion(), body.focusVersion());
        }
        return state(admin);
    }

    /** 로고를 붙이거나 바꾼다. 대체 텍스트가 꼭 있어야 한다. 읽었을 때의 버전을 함께 보낸다(동시 수정 409). */
    @PutMapping(BASE + "/logo")
    @SuperAdminOnly
    AdminThemeState saveLogo(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody LogoRequest body) {
        themes.saveLogo(admin, body.logo(), body.version());
        return state(admin);
    }

    /** 로고를 지운다. 읽었을 때의 버전을 함께 보낸다(동시 수정 409). */
    @DeleteMapping(BASE + "/logo")
    @SuperAdminOnly
    ResponseEntity<AdminThemeState> removeLogo(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody(required = false) @Nullable LogoRemoveRequest body) {
        themes.removeLogo(body == null ? null : body.version());
        return ResponseEntity.ok(state(admin));
    }

    private AdminThemeState state(AdminPrincipal admin) {
        return new AdminThemeState(themes.primaryColor(), AdminTheme.DEFAULT_PRIMARY, themes.primaryColorVersion(),
                themes.darkPrimaryColor(), themes.darkPrimaryColorVersion(), themes.focusColor(),
                themes.focusColorVersion(), themes.palette(), themes.logoForEdit(), themes.logoVersion(), themes.logo()
                        .orElse(null),
                themes.stylesheetVersion(), admin.superAdmin());
    }

    /** 색 칸의 값을 소문자 {@code #rrggbb}로. 모양이 아니면 그 칸의 오류다. */
    private static String color(String field, String value) {
        String color = value.strip()
                .toLowerCase(Locale.ROOT);
        if (!AdminTheme.isColor(color)) {
            throw InvalidInputException.of(field, "kasl.web.admin-theme.error.color");
        }
        return color;
    }

    /** 고르지 않아도 되는 색 칸. 비었거나 빠졌으면 {@code null}(대표 색에서 계산). */
    private static @Nullable String optional(String field, @Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return color(field, value);
    }

    private static String field(String keyName) {
        if (SiteSettings.ADMIN_DARK_PRIMARY_COLOR.name()
                .equals(keyName)) {
            return "darkPrimaryColor";
        }
        if (SiteSettings.ADMIN_FOCUS_COLOR.name()
                .equals(keyName)) {
            return "focusColor";
        }
        return "primaryColor";
    }

    /**
     * 관리자 화면 모양의 지금 상태.
     *
     * @param primaryColor
     *            대표 색
     * @param defaultPrimaryColor
     *            기본 대표 색
     * @param version
     *            대표 색 설정의 버전(저장한 적이 없으면 {@code null})
     * @param darkPrimaryColor
     *            따로 고른 어두운 테마 대표 색. 대표 색에서 계산하면 {@code null}
     * @param darkVersion
     *            어두운 테마 대표 색 설정의 버전
     * @param focusColor
     *            따로 고른 초점 색. 대표 색을 쓰면 {@code null}
     * @param focusVersion
     *            초점 색 설정의 버전
     * @param palette
     *            두 테마의 계산 결과
     * @param logo
     *            편집할 로고(파일 id와 대체 텍스트). 없으면 {@code null}
     * @param logoVersion
     *            로고의 버전. 바꾸거나 지울 때 함께 보낸다. 로고가 없으면 {@code null}
     * @param logoImage
     *            공개 로고(주소). 없으면 {@code null}
     * @param stylesheetVersion
     *            테마 스타일 주소에 붙이는 값
     * @param editable
     *            이 관리자가 바꿀 수 있는지(최고관리자)
     */
    public record AdminThemeState(String primaryColor, String defaultPrimaryColor, @Nullable Long version,
            @Nullable String darkPrimaryColor, @Nullable Long darkVersion, @Nullable String focusColor,
            @Nullable Long focusVersion, AdminTheme.Palette palette, @Nullable ImageDescriptionView logo,
            @Nullable String logoVersion, @Nullable PublicImage logoImage,
            String stylesheetVersion, boolean editable) {
    }

    /**
     * 색을 바꾸거나 계산해 보는 요청.
     *
     * @param primaryColor
     *            고른 대표 색({@code #rrggbb})
     * @param version
     *            대표 색을 읽었을 때의 버전. 확인에는 쓰지 않는다
     * @param darkPrimaryColor
     *            어두운 테마 대표 색. 빈 값이면 대표 색에서 계산, 빠지면(바꾸기에서) 그대로
     * @param darkVersion
     *            어두운 테마 대표 색을 읽었을 때의 버전
     * @param focusColor
     *            초점 색. 빈 값이면 대표 색, 빠지면(바꾸기에서) 그대로
     * @param focusVersion
     *            초점 색을 읽었을 때의 버전
     */
    public record ColorRequest(@NotBlank @Size(max = 7) String primaryColor, @Nullable Long version,
            @Nullable @Size(max = 7) String darkPrimaryColor, @Nullable Long darkVersion,
            @Nullable @Size(max = 7) String focusColor, @Nullable Long focusVersion) {
    }

    /**
     * 기본값으로 되돌리는 요청.
     *
     * @param version
     *            대표 색을 읽었을 때의 버전
     * @param darkVersion
     *            어두운 테마 대표 색을 읽었을 때의 버전
     * @param focusVersion
     *            초점 색을 읽었을 때의 버전
     */
    public record ResetRequest(@Nullable Long version, @Nullable Long darkVersion, @Nullable Long focusVersion) {
    }

    /**
     * 로고를 붙이는 요청.
     *
     * @param logo
     *            올린 로고 파일과 대체 텍스트
     * @param version
     *            로고를 읽었을 때의 버전. 로고가 없었으면 {@code null}
     */
    public record LogoRequest(@NotNull @Valid ImageDescriptionRequest logo,
            @Nullable @Size(max = 64) String version) {
    }

    /**
     * 로고를 지우는 요청.
     *
     * @param version
     *            로고를 읽었을 때의 버전
     */
    public record LogoRemoveRequest(@Nullable @Size(max = 64) String version) {
    }
}
