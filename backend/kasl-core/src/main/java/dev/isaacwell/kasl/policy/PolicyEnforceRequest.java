package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 시행 요청.
 *
 * @param effectiveDate
 *            시행일(한국 시간의 날짜). 오늘이면 바로 시행하고, 뒤의 날짜면 그날 0시에 시행한다(그때까지 예고 중)
 * @param approval
 *            승인 기록. 내부 관리계획은 꼭 있어야 한다
 * @param lockVersion
 *            화면이 읽은 {@code lockVersion}
 * @param earlyReason
 *            처리방침을 바꾸는 시행일이 권장 예고 일수({@link PolicyNotice})보다 이를 때의 사유(오탈자 정정 등). 그때는 꼭 있어야 하고 감사 로그에 남는다. 권장보다 이르지 않으면
 *            쓰지 않는다. 회원에게 불리한 약관 변경은 사유가 있어도 예고 기간보다 이르게 시행할 수 없다
 * @param adverseChange
 *            이용약관을 바꾸는 버전에 회원에게 불리한 변경이 있는지. 시행 중인 이용약관이 있으면 꼭 답해야 하고, 첫 버전이나 다른 문서에는 보내지 않는다. 참이면 권장 예고 일수가 길어지고, 시행한
 *            뒤 회원에게 다시 동의를 받는다
 * @param majorChange
 *            처리방침을 바꾸는 버전에 중대한 변경이 있는지(처리 항목·목적 변경, 제3자 제공·국외 이전 추가). 시행 중인 처리방침이 있을 때만 보낸다. 참이면 권장 예고 일수가 길어진다
 * @param reconsentRequired
 *            처리방침의 이 버전부터 정보주체에게 동의를 다시 받아야 하는 변경인지. 중대한 변경일 때만 참일 수 있다
 * @param bodyConfirmed
 *            시행하는 관리자가 본문을 읽었고 실제와 같다고 확인했는지. 꼭 참이어야 한다
 * @param reviewToken
 *            화면이 읽은 판정의 표시({@code PolicyEnforcementView.reviewToken}). 그 사이에 확인할 것이 달라졌으면 409다
 * @param answers
 *            시스템이 판정하지 못해 물은 것({@code PolicyEnforcementView.questions})의 이름마다 답. 모두 답해야 한다
 * @param changeReason
 *            이용약관을 바꾸는 이유. 물건이나 유료 서비스를 파는 사이트가 시행 중인 이용약관을 바꿀 때 꼭 있어야 하고 방문자에게 보인다. 다른 때에는 보내지 않는다
 */
@ModuleApi
public record PolicyEnforceRequest(@NotNull LocalDate effectiveDate, @Valid @Nullable PolicyApprovalRequest approval,
        @NotNull Long lockVersion, @Size(max = 500) @Nullable String earlyReason, @Nullable Boolean adverseChange,
        @Nullable Boolean majorChange, @Nullable Boolean reconsentRequired, @Nullable Boolean bodyConfirmed,
        @NotNull @Size(max = 64) String reviewToken,
        @Size(max = 200) @Nullable Map<String, PolicyEnforceAnswer> answers,
        @Size(max = 500) @Nullable String changeReason) {

    /** 답을 고칠 수 없게 복사한다. 값이 없는 답은 답하지 않은 것으로 본다. */
    public PolicyEnforceRequest {
        answers = answers == null
                ? Map.of()
                : answers.entrySet()
                        .stream()
                        .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                        .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * 승인 기록의 입력.
     *
     * @param name
     *            승인자 이름
     * @param title
     *            승인자 직위
     * @param approvedOn
     *            승인일. 오늘보다 뒤일 수 없다
     * @param reference
     *            결재 문서 번호(선택)
     */
    public record PolicyApprovalRequest(@NotBlank @Size(max = 50) String name, @NotBlank @Size(max = 100) String title,
            @NotNull LocalDate approvedOn, @Size(max = 100) @Nullable String reference) {
    }
}
