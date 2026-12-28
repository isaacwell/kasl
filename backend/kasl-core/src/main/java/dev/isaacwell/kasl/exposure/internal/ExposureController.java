package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.exposure.ExposureFeature;
import dev.isaacwell.kasl.exposure.ExposureGrade;
import dev.isaacwell.kasl.exposure.ExposureKind;
import dev.isaacwell.kasl.exposure.internal.ExposureService.ExposureAllowedValue;
import dev.isaacwell.kasl.exposure.internal.ExposureService.ExposureFindingView;
import dev.isaacwell.kasl.exposure.internal.ExposureService.ExposureOverview;
import dev.isaacwell.kasl.exposure.internal.ExposureService.ExposureUnhideView;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * "개인정보 노출 점검" 관리 API (메뉴 {@value ExposureFeature#MENU}: 개인정보 처리 메뉴, 조회·수정). 목록에는 찾은 값이 없다: 종류·등급·건수와 개인정보 패턴을 가린
 * 제목뿐이다. 관리 화면이 없는 종류의 글만 [내용 보기]로 글을 그대로 연다.
 */
@RestController
public class ExposureController {

    /** 관리 API의 주소. */
    public static final String BASE = "/api/admin/exposure";

    private static final String MENU = ExposureFeature.MENU;

    private final ExposureService exposures;

    /**
     * @param exposures
     *            노출 예방
     */
    public ExposureController(ExposureService exposures) {
        this.exposures = exposures;
    }

    /** 점검 화면 위쪽의 요약: 검사하는 종류, 마지막으로 다 본 시각, 명단의 줄 수, 숨긴 글의 처리 기한과 그 건수. */
    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    @NotPersonalData("검사하는 종류의 이름과 시각, 날 수, 건수뿐이다")
    ExposureOverview exposureOverview() {
        return exposures.overview();
    }

    /**
     * 점검 목록. 처리 전이 먼저, 확실이 먼저다. {@code hideDeadline}을 주면 처리 기한이 다가왔거나 지난 숨긴 글만, 기한이 이른 것부터 보인다.
     */
    @GetMapping(BASE + "/findings")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    @NotPersonalData("찾은 값을 담지 않는다: 종류·등급·건수와 개인정보 패턴을 가린 제목뿐이다")
    PageResponse<ExposureFindingView> exposureFindings(@RequestParam(required = false) @Nullable String status,
            @RequestParam(required = false) @Nullable ExposureGrade grade,
            @RequestParam(required = false) @Nullable ExposureKind kind,
            @RequestParam(required = false) @Nullable ExposureHideDeadline hideDeadline, PageRequestParams page) {
        return exposures.list(status, grade, kind, hideDeadline, page);
    }

    /**
     * 관리 화면이 없는 종류의 글의 지금 내용(제목과 본문, 글자만). 관리자가 찾은 것이 정말 개인정보인지 확인할 자리다. 글에 개인정보가 들어 있을 수 있으므로 열람이 접속기록에 남는다. 관리 화면이 있는
     * 종류와 없는 글은 404다.
     */
    @GetMapping(BASE + "/findings/{id}/content")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    ExposureContentView exposureContent(@PathVariable long id) {
        ExposureService.FindingContent found = exposures.content(id);
        return new ExposureContentView(found.content()
                .title(),
                found.content()
                        .body(),
                found.targetType() + ":" + found.targetId());
    }

    /** 가린다(콘텐츠는 공개를 내린다). */
    @PostMapping(BASE + "/findings/{id}/hide")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExposureFindingView hideExposure(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExposureVersionRequest body) {
        return exposures.hide(admin, id, body.version());
    }

    /** 가린 것을 되돌리고 지금 내용을 다시 검사한다: 찾은 것이 없으면 처리를 마쳐 목록에서 빼고, 아니면 처리 전으로 둔다. */
    @PostMapping(BASE + "/findings/{id}/unhide")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExposureUnhideView unhideExposure(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExposureVersionRequest body) {
        return exposures.unhide(admin, id, body.version());
    }

    /**
     * 숨긴 글을 지운다(관리 화면이 없는 종류만). 이 메뉴의 수정 권한에 더해 그 글을 다루는 메뉴의 삭제 권한이 있어야 한다(메뉴가 없는 기능의 글은 최고관리자만, 아니면 403). 처리 중인 신고가
     * 있으면 409다.
     */
    @PostMapping(BASE + "/findings/{id}/delete")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ResponseEntity<Void> deleteExposure(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExposureDeleteRequest body) {
        exposures.delete(admin, id, body.version(), body.reason());
        return ResponseEntity.noContent()
                .build();
    }

    /** 작성자가 고친 가린 글을 확인하고, 다시 고치게 가린 채로 둔다. 처리 기한은 늘지 않고, 기한이 지났으면 409다. */
    @PostMapping(BASE + "/findings/{id}/keep-hidden")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExposureFindingView keepHiddenExposure(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExposureVersionRequest body) {
        return exposures.keepHidden(admin, id, body.version());
    }

    /** "문제없음". 그 글의 내용이 바뀌기 전까지 다시 올리지 않는다. */
    @PostMapping(BASE + "/findings/{id}/dismiss")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExposureFindingView dismissExposure(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExposureDismissRequest body) {
        return exposures.dismiss(admin, id, body.version(), body.note());
    }

    /** 허용 값(기관 대표번호, 후원 계좌 등). 기관의 공개 정보다. */
    @GetMapping(BASE + "/allowed-values")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    @NotPersonalData("기관이 공개해도 된다고 등록한 값(대표번호, 후원 계좌)뿐이다")
    List<ExposureAllowedValue> exposureAllowedValues() {
        return exposures.allowedValues();
    }

    /** 허용 값을 더한다. */
    @PostMapping(BASE + "/allowed-values")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExposureAllowedValue addExposureAllowedValue(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ExposureAllowedValueRequest body) {
        return exposures.addAllowedValue(admin, body.value(), body.description());
    }

    /** 허용 값을 지운다. */
    @DeleteMapping(BASE + "/allowed-values/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ResponseEntity<Void> removeExposureAllowedValue(@PathVariable long id) {
        exposures.removeAllowedValue(id);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 글의 지금 내용.
     *
     * @param title
     *            제목. 제목이 없는 종류면 {@code null}
     * @param body
     *            본문(글자만)
     * @param subjectRef
     *            접속기록에 남길 글의 참조
     */
    public record ExposureContentView(@Nullable String title, String body,
            String subjectRef) implements PersonalDataView {
    }

    /**
     * 처리 요청.
     *
     * @param version
     *            읽었을 때의 버전
     */
    public record ExposureVersionRequest(@NotNull Long version) {
    }

    /**
     * 숨긴 글을 지우는 요청.
     *
     * @param version
     *            읽었을 때의 버전
     * @param reason
     *            지우는 사유(감사 로그에 남는다)
     */
    public record ExposureDeleteRequest(@NotNull Long version, @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * "문제없음" 요청.
     *
     * @param version
     *            읽었을 때의 버전
     * @param note
     *            "문제없음"으로 판단한 이유(필수, 500자까지). 감사 로그에 남는다
     */
    public record ExposureDismissRequest(@NotNull Long version, @NotBlank @Size(max = 500) String note) {
    }

    /**
     * 허용 값 더하기.
     *
     * @param value
     *            값(숫자만 남긴다. 이메일은 소문자)
     * @param description
     *            설명(예: 기관 대표번호)
     */
    public record ExposureAllowedValueRequest(@NotBlank @Size(max = 254) String value,
            @NotBlank @Size(max = 200) String description) {
    }
}
