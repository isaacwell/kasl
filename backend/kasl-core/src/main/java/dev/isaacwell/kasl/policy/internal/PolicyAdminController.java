package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.policy.PolicyComposeRequest;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyDraftRequest;
import dev.isaacwell.kasl.policy.PolicyEnforceRequest;
import dev.isaacwell.kasl.policy.PolicyEnforcementView;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyRenameView;
import dev.isaacwell.kasl.policy.PolicySectionRequest;
import dev.isaacwell.kasl.policy.PolicySectionsView;
import dev.isaacwell.kasl.policy.PolicyUpdateRequest;
import dev.isaacwell.kasl.policy.PolicyViews.InternalPlanCurrent;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyComparison;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentDetail;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentSummary;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyKindsView;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 처리방침·내부 관리계획·아동용 개인정보 안내·이용약관의 관리 API.
 *
 * <p>
 * 최고관리자 전용이다: 작성과 시행은 최고관리자만 한다. 시행 예약 취소, 삭제, 시행은 재인증이 필요하다. 예외는 시행 중인 내부 관리계획의 읽기 하나로, 로그인한 모든 관리자가 부른다. 초안·이전 버전·승인
 * 기록은 여전히 최고관리자만 본다.
 */
@RestController
@SuperAdminOnly
public class PolicyAdminController {

    /** 관리 API의 주소. */
    public static final String BASE = "/api/admin/policy-documents";

    private final PolicyDocuments documents;

    private final InternalPlanOmissions omissions;

    /**
     * @param documents
     *            문서 서비스
     * @param omissions
     *            내부 관리계획의 생략 기록
     */
    public PolicyAdminController(PolicyDocuments documents, InternalPlanOmissions omissions) {
        this.documents = documents;
        this.omissions = omissions;
    }

    /**
     * 그 종류의 버전 목록(최근 버전부터). 이 목록이 수정 이력이다.
     *
     * @param kind
     *            문서의 종류
     */
    @GetMapping(BASE)
    PageResponse<PolicyDocumentSummary> list(@RequestParam PolicyKind kind, PageRequestParams page) {
        return documents.list(kind, page);
    }

    /**
     * 이 사이트에서 만들 수 있는 문서 종류와 아동용 개인정보 안내의 확인 상태. 아동용 안내는 만 14세 미만 가입을 켠 사이트에만, 이용약관은 회원 모듈이 있는 사이트에만 있다.
     */
    @GetMapping(BASE + "/kinds")
    PolicyKindsView kinds() {
        return documents.kinds();
    }

    /**
     * 처리방침이 바뀐 뒤 아동용 개인정보 안내가 맞는지 확인했다고 적는다(점검 알림이 사라진다). 확인할 것이 없으면 409다.
     */
    @PostMapping(BASE + "/child-privacy/check")
    PolicyKindsView confirmChildPrivacyChecked() {
        return documents.confirmChildPrivacyChecked();
    }

    /**
     * 시행 중인 내부 관리계획(읽기 전용). 모든 관리자에게 열려 있다. 아직 시행한 버전이 없으면 200에 {@code current: null}이고, 생략하기로 기록했으면 그 시각을 함께 준다.
     */
    @GetMapping(BASE + "/internal-plan/current")
    @AuthenticatedOnly
    InternalPlanCurrent currentInternalPlan() {
        return new InternalPlanCurrent(documents.currentInternalPlan(), omissions.inEffect()
                .map(InternalPlanOmission::recordedAt)
                .orElse(null));
    }

    /**
     * 로그인한 관리자가 시행 중인 내부 관리계획의 그 버전을 열었다고 적는다. 읽기 화면이 본문을 보인 뒤 부르고, 그 관리자의 대시보드에서 새 버전을 읽어 달라는 알림이 사라진다. 그 버전이 지금 시행 중인
     * 버전이 아니면 409다.
     */
    @PostMapping(BASE + "/internal-plan/{version}/read")
    @AuthenticatedOnly
    ResponseEntity<Void> markInternalPlanRead(@CurrentAdmin AdminPrincipal admin, @PathVariable int version) {
        documents.markInternalPlanRead(admin, version);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 버전 하나의 상세: 저장본과 출력본, 남은 자리 수, 설정 요약과 지금 값의 비교.
     */
    @GetMapping(BASE + "/{id}")
    PolicyDocumentDetail get(@PathVariable long id) {
        return documents.get(id);
    }

    /**
     * 직전 버전과 이 버전의 본문. 비교표는 화면이 만든다.
     */
    @GetMapping(BASE + "/{id}/comparison")
    PolicyComparison compare(@PathVariable long id) {
        return documents.compare(id);
    }

    /**
     * 초안의 항목들과 지금의 사실·답으로 다시 만든 모습. 초안이 아니면 409다.
     */
    @GetMapping(BASE + "/{id}/sections")
    PolicySectionsView sections(@PathVariable long id) {
        return documents.sections(id);
    }

    /**
     * 초안의 항목 하나를 다시 만든다. 다른 사람이 먼저 고쳤으면 409, 본문이나 지금의 템플릿에 그 항목이 없으면 400이다.
     */
    @PostMapping(BASE + "/{id}/sections/regenerate")
    PolicyDocumentDetail regenerateSection(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PolicySectionRequest body) {
        return documents.regenerateSection(admin, id, body);
    }

    /**
     * 지금의 템플릿에서 없어진 항목을 초안에서 지운다. 다른 사람이 먼저 고쳤으면 409, 그런 항목이 아니면 400이다.
     */
    @PostMapping(BASE + "/{id}/sections/remove")
    PolicyDocumentDetail removeSection(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PolicySectionRequest body) {
        return documents.removeSection(admin, id, body);
    }

    /**
     * 초안 작성 도우미의 답으로 초안의 본문 전체를 바꾼다. 다른 사람이 먼저 고쳤으면 409다.
     */
    @PostMapping(BASE + "/{id}/compose")
    PolicyDocumentDetail compose(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PolicyComposeRequest body) {
        return documents.compose(admin, id, body);
    }

    /**
     * "이름만 바꾼 새 버전" 도우미: 옛 처리자 이름을 지금 이름으로 바꾼 본문. 저장하지 않는다. 바꿀 이름이 없으면 400이다.
     */
    @GetMapping(BASE + "/{id}/processor-rename")
    PolicyRenameView processorRename(@PathVariable long id) {
        return documents.renameProcessor(id);
    }

    /**
     * 초안을 만든다. 그 종류에 초안이나 시행 예정 버전이 이미 있으면 409다.
     */
    @PostMapping(BASE)
    ResponseEntity<PolicyDocumentDetail> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody PolicyDraftRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documents.createDraft(admin, body));
    }

    /**
     * 초안을 고친다. 초안이 아니면 409다(시행 중인 버전은 고치지 않고 새 버전을 만든다).
     */
    @PutMapping(BASE + "/{id}")
    PolicyDocumentDetail update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PolicyUpdateRequest body) {
        return documents.update(admin, id, body);
    }

    /**
     * 초안을 시행하는 화면이 쓰는 값: 먼저 채울 것, 시스템이 확인한 것, 관리자에게 물을 것. 초안이 아니면 409다.
     */
    @GetMapping(BASE + "/{id}/enforcement")
    PolicyEnforcementView enforcement(@PathVariable long id) {
        return documents.enforcement(id);
    }

    /**
     * 초안을 시행한다(시행일이 뒤면 시행 예정). {@code [작성 필요} 표시가 남았거나, 본문을 확인하지 않았거나 물은 것에 답하지 않았거나, 권장 예고 일수보다 이른데 사유가 없으면 400이다. 화면이
     * 읽은 뒤에 물을 것이 달라졌으면 409다.
     */
    @PostMapping(BASE + "/{id}/enforce")
    @RequiresReauth
    PolicyDocumentDetail enforce(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PolicyEnforceRequest body) {
        return documents.enforce(admin, id, body);
    }

    /**
     * 시행 예정을 취소해 초안으로 되돌린다.
     */
    @PostMapping(BASE + "/{id}/cancel-schedule")
    @RequiresReauth
    PolicyDocumentDetail cancelSchedule(@CurrentAdmin AdminPrincipal admin, @PathVariable long id) {
        return documents.cancelSchedule(admin, id);
    }

    /**
     * 초안을 지운다. 초안이 아니면 409다.
     */
    @DeleteMapping(BASE + "/{id}")
    @RequiresReauth
    ResponseEntity<Void> delete(@PathVariable long id) {
        documents.delete(id);
        return ResponseEntity.noContent()
                .build();
    }
}
