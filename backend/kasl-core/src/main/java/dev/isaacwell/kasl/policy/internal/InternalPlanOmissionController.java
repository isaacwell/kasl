package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.legal.OrganizationType;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내부 관리계획의 생략 기록 API. 최고관리자만 부른다. 재인증은 받지 않는다(기록과 취소는 감사 로그에 남는다).
 */
@RestController
@SuperAdminOnly
public class InternalPlanOmissionController {

    /** 생략 기록의 주소. */
    public static final String OMISSION_PATH = "/api/admin/policy-documents/internal-plan/omission";

    private final InternalPlanOmissions omissions;

    /**
     * @param omissions
     *            생략 기록
     */
    public InternalPlanOmissionController(InternalPlanOmissions omissions) {
        this.omissions = omissions;
    }

    /**
     * 생략 기록의 응답.
     *
     * @param omission
     *            지금의 기록. 생략하지 않았으면 {@code null}
     * @param organizationType
     *            운영 주체의 종류. 화면이 고른 구분과 맞지 않을 때의 안내를 고른다(비영리가 소상공인을, 영리가 개인·단체를 고를 때)
     * @param planExists
     *            시행 중이거나 시행을 예약한 내부 관리계획이 있는지. 있으면 화면이 생략함으로 기록하는 버튼 대신 그 계획이 적용된다고 알린다
     */
    public record InternalPlanOmissionView(@Nullable InternalPlanOmission omission,
            OrganizationType organizationType, boolean planExists) {
    }

    /** 지금의 기록. */
    @GetMapping(OMISSION_PATH)
    InternalPlanOmissionView current() {
        return view(omissions.current()
                .orElse(null));
    }

    /** 생략한다고 기록한다. */
    @PutMapping(OMISSION_PATH)
    InternalPlanOmissionView record(@CurrentAdmin AdminPrincipal admin,
            @RequestBody InternalPlanOmissionRequest request) {
        return view(omissions.record(admin, request));
    }

    /** 생략 기록을 취소한다. */
    @DeleteMapping(OMISSION_PATH)
    InternalPlanOmissionView cancel() {
        omissions.cancel();
        return view(null);
    }

    private InternalPlanOmissionView view(@Nullable InternalPlanOmission omission) {
        return new InternalPlanOmissionView(omission, omissions.organizationType(), omissions.planExists());
    }
}
