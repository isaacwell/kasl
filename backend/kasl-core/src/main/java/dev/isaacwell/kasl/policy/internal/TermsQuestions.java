package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.TERMS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.TEXT;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.choice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.number;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.terms;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.text;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import java.util.List;

/**
 * 이용약관의 질문. 가입 방식, 만 14세 미만 가입, 장기 미이용 계정의 삭제처럼 설정이 이미 정한 것은 묻지 않고 {@code TermsTemplates}가 사실에서 채운다.
 *
 * <p>
 * AI·자동 프로그램에 의한 가입을 받을지는 법이 정하지 않은 운영 방침이라 처음 값과 권장을 두지 않는다. 법 해석을 고르는 것이 아니므로 사유({@code lawGap})도 받지 않는다. 가입할 수 있는
 * 사람은 관리자가 가입할 사람을 정하는 승인제·초대제에서만 묻는다(그 자리가 그때만 초안에 있다).
 *
 * <p>
 * 회원 모듈이 없는 사이트의 초안에는 가입에 관한 자리가 없어 게시물의 종류만 묻는다. 문의처는 처리방침에 적는 정보의 연락처로 채운다.
 *
 * <p>
 * 파는 사이트에는 청약철회 기간을 더 묻는다. 법이 정한 기간보다 길게 약속할 수는 있고 줄일 수는 없다(전자상거래법 제17조 ①, 제35조). 배송하는 물건을 팔면 구매자가 마음을 바꾸었을 때 처음 배송비를
 * 누가 부담하는지도 묻는다: 소비자보호 지침 Ⅲ.1.나가 약정에 맡겼고, 적지 않으면 구매자에게 유리하게 읽힌다(약관법 제5조 ②). 파는 것의 종류와 정기 결제의 해지는 설정이, 구매자의 문의를 받는 연락처는
 * 사업자 정보가 정하고, 배송비의 금액처럼 상품마다 다른 것은 상품 화면과 주문 화면이 보인다.
 */
public final class TermsQuestions {

    /** AI·자동 프로그램에 의한 가입을 받을지. */
    static final String AUTOMATED_SIGNUP = "terms-automated-signup";

    /** 구매를 취소(청약철회)할 수 있는 기간. */
    static final String WITHDRAWAL = "terms-sales-withdrawal";

    /** 구매자가 마음을 바꾸어 청약철회를 하면 주문할 때 지급한 배송비를 돌려주는지. */
    static final String SHIPPING = "terms-sales-shipping";

    /** 법이 정한 기간보다 길게 약속한 일수의 칸. */
    static final String WITHDRAWAL_DAYS = "withdrawal-days";

    /** 약속할 수 있는 가장 긴 일수. 법의 한도가 아니라 잘못 적은 수를 막는 값이다. */
    private static final int WITHDRAWAL_DAYS_MAX = 365;

    static final List<Definition> LIST = List.of(
            terms(AUTOMATED_SIGNUP, List.of(choice(CHOICE, "disallow", "allow")), TERMS + "automated-signup"),
            terms("terms-eligibility", List.of(text(TEXT)), TERMS + "eligibility"),
            terms("terms-post-kind", List.of(text(TEXT)), TERMS + "post-kind"),
            terms(WITHDRAWAL, List.of(choice(CHOICE, "statutory", "longer"),
                    number(WITHDRAWAL_DAYS, WITHDRAWAL_DAYS_MAX).when(CHOICE, "longer")), TERMS + "sales-withdrawal"),
            // 배송하는 물건을 파는 사이트만(그 자리가 그때만 초안에 있다)
            terms(SHIPPING, List.of(choice(CHOICE, "refund", "keep")), TERMS + "sales-shipping"));

    private TermsQuestions() {
    }

    /** 수 칸에 적을 수 있는 가장 작은 수. 청약철회 기간은 법이 정한 기간보다 길어야 한다. */
    static int minimum(String field) {
        return field.equals(WITHDRAWAL_DAYS) ? ComplianceDefaults.PURCHASE_WITHDRAWAL_DAYS + 1 : 0;
    }
}
