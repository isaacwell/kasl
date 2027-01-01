package dev.isaacwell.kasl.forms.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 공개 폼의 제출 요청.
 *
 * @param values
 *            항목 이름 → 값. 글 항목은 글자, 예/아니요 항목은 {@code true}/{@code false}
 * @param consent
 *            동의. 동의를 받는 폼이면 꼭 있어야 한다
 * @param website
 *            자동 등록(스팸)을 가리는 칸. 화면은 이 칸을 사람에게 보이지 않게 두고 <b>비워서</b> 보낸다. 값이 있으면 서버는 받은 척만 하고 저장하지 않는다
 * @param idempotencyKey
 *            중복 제출 막기 값. 화면이 양식을 열 때(그리고 [새로 작성하기]를 누를 때)마다 새로 만든 UUID다. 응답을 받지 못해 같은 제출을 다시 보내면 같은 값이 오고, 서버는 그 폼에 같은
 *            값으로 받은 제출이 남아 있으면 새로 저장하지 않고 처음 받은 결과를 돌려준다. 없으면 막지 않는다
 */
public record FormSubmissionRequest(@NotNull @Size(max = 100) Map<String, @Nullable Object> values,
        @Nullable @Valid FormConsentRequest consent, @Nullable @Size(max = 500) String website,
        @Nullable UUID idempotencyKey) {

    /**
     * 동의 체크박스의 값.
     *
     * @param fourteenOrOlder
     *            제출한 사람이 만 14세 이상이라고 직접 체크했는지. 만 14세 미만의 개인정보를 동의로 받으려면 법정대리인의 동의가 있어야 하는데(개인정보 보호법 제22조의2 ①) 공개 폼에는
     *            그것을 받고 확인하는 절차가 없어, 체크하지 않은 제출은 받지 않는다
     * @param collection
     *            개인정보 수집·이용에 동의했는지
     * @param transfer
     *            개인정보의 국외 이전에 동의했는지(수집·이용 동의와 분리된 체크박스). 이 폼에 닿는 국외 이전이 없으면 보지 않는다
     * @param policyVersion
     *            방문자가 읽은 안내가 나온 처리방침의 버전 번호(폼 정의의 {@code policyVersion} 그대로). 그 사이 새 버전이 시행됐으면 서버가 409로 거부하고, 화면은 새 안내로
     *            다시 동의를 받는다
     */
    public record FormConsentRequest(boolean fourteenOrOlder, boolean collection, boolean transfer,
            @Nullable @Size(max = 20) String policyVersion) {
    }
}
