package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 웹 접근성 품질인증 마크의 관리 API. 최고관리자 전용이다: 모든 공개 페이지에 보이는 법적 표시라 사이트 설정 화면과 같은 권한에 둔다. 되돌릴 수 있는 공개 표시 하나를 바꾸고 개인정보·권한·보안 설정을
 * 건드리지 않아 재인증은 두지 않는다(시스템 점검 예정 안내와 같다). 적기·고치기·지우기는 감사 로그에 남는다.
 */
@RestController
@SuperAdminOnly
public class AccessibilityMarkController {

    /** 관리 API의 주소. */
    public static final String BASE = "/api/admin/accessibility-mark";

    private final AccessibilityMarks marks;

    /**
     * @param marks
     *            인증마크
     */
    public AccessibilityMarkController(AccessibilityMarks marks) {
        this.marks = marks;
    }

    /** 적은 정보(없으면 {@code mark}가 {@code null})와 화면이 쓰는 값. 인증기관은 채워 두지 않는다(지정 기관이 여럿이고 이름이 바뀐다). */
    @GetMapping(BASE)
    AccessibilityMarkState accessibilityMark() {
        return new AccessibilityMarkState(marks.current()
                .orElse(null), AccessibilityMarks.ALERT_DAYS_BEFORE,
                AccessibilityMarks.MAX_CERTIFIER_LENGTH, AccessibilityMarks.MAX_SCOPE_LENGTH);
    }

    /** 정보를 적거나 고친다. 고칠 때는 읽었을 때의 버전({@code version})을 함께 보낸다. */
    @PutMapping(BASE)
    AccessibilityMark saveAccessibilityMark(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody AccessibilityMarkRequest body) {
        return marks.save(admin, new AccessibilityMarks.Draft(body.certifier(), body.certifiedOn(), body.expiresOn(),
                body.scope(), body.imageFileId()), body.version());
    }

    /** 정보와 그림을 지운다. 공개 화면에서 바로 빠진다. */
    @DeleteMapping(BASE)
    ResponseEntity<Void> deleteAccessibilityMark() {
        marks.delete();
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 인증마크 화면의 상태.
     *
     * @param mark
     *            적은 정보. 없으면 {@code null}
     * @param alertDaysBefore
     *            만료 며칠 전부터 갱신을 알리는지
     * @param maxCertifierLength
     *            인증기관 이름의 최대 길이
     * @param maxScopeLength
     *            인증 범위의 최대 길이
     */
    public record AccessibilityMarkState(@Nullable AccessibilityMark mark, int alertDaysBefore, int maxCertifierLength,
            int maxScopeLength) {
    }

    /**
     * 정보를 적는 요청.
     *
     * @param certifier
     *            인증기관
     * @param certifiedOn
     *            인증일(한국 날짜)
     * @param expiresOn
     *            만료일(한국 날짜)
     * @param scope
     *            인증 범위
     * @param imageFileId
     *            올린 마크 그림의 파일 id
     * @param version
     *            고칠 때 읽었을 때의 버전. 새로 적을 때는 {@code null}
     */
    public record AccessibilityMarkRequest(@NotNull @Size(max = 400) String certifier, @NotNull LocalDate certifiedOn,
            @NotNull LocalDate expiresOn, @NotNull @Size(max = 1200) String scope,
            @NotBlank @Size(max = 64) String imageFileId, @Nullable Long version) {
    }
}
