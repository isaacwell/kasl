package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.EnumSet;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 운영 주체의 법적 성격: 일곱 질문의 답과 판매의 선언. 답은 설정 파일({@code kasl.legal})에만 있다. 동작을 가르는 판단은 이 record의 메서드로만 한다(기능마다 답을 다시 해석하지
 * 않는다).
 *
 * @param organizationType
 *            질문 1. 운영 주체의 종류
 * @param childProtectionFacilities
 *            질문 2. 아청법 제34조 ②의 기관·시설(해당 없으면 빈 목록). enum의 순서로 정리하고 겹친 것과 {@link ChildProtectionFacility#NONE}은 뺀다
 * @param sensitiveMembership
 *            질문 3. 회원이라는 사실만으로 민감정보가 드러나는지
 * @param telecomBusiness
 *            질문 4. 부가통신사업 신고 여부
 * @param damageGuarantee
 *            질문 5. 손해배상책임 보장(개인정보 보호법 제39조의7)의 대상인지
 * @param ciso
 *            질문 6. 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3)
 * @param preventiveMeasureOperator
 *            질문 7. 사전조치의무사업자인지(전기통신사업법 시행령 제30조의6 ①)
 * @param sales
 *            물건이나 유료 서비스의 판매. 팔지 않으면 {@link SiteSales#NONE}
 */
@ModuleApi
public record SiteLegalProfile(OrganizationType organizationType,
        List<ChildProtectionFacility> childProtectionFacilities, SensitiveMembership sensitiveMembership,
        TelecomBusiness telecomBusiness, DamageGuarantee damageGuarantee, CisoDesignation ciso,
        PreventiveMeasureOperator preventiveMeasureOperator, SiteSales sales) {

    /**
     * 목록을 enum의 순서로 정리하고 고칠 수 없게 한다.
     */
    public SiteLegalProfile {
        EnumSet<ChildProtectionFacility> set = EnumSet.noneOf(ChildProtectionFacility.class);
        set.addAll(childProtectionFacilities);
        set.remove(ChildProtectionFacility.NONE);
        childProtectionFacilities = List.copyOf(set);
    }

    /** 운영 주체의 종류가 영리인지. 정보통신서비스 제공자인지는 {@link #informationServiceProvider()}로 본다. */
    public boolean commercial() {
        return organizationType.commercial();
    }

    /**
     * 정보통신서비스 제공자로 다루는지(정보통신망법 제2조 ① 3호). 침해사고 신고와 이용자 통지(제48조의3), 임시조치(제44조의2)를 의무로 표시한다. 하나라도 그렇다고 답했으면 제공자다:
     * 부가통신사업자는 전기통신사업자라 영리가 아니어도 제공자이고, 정보보호 최고책임자의 지정은 제공자에게만 있는 의무다. 영리는 정보를 제공하는지에 따라 아닐 수도 있지만 더 엄격한 쪽으로 본다.
     */
    public boolean informationServiceProvider() {
        return telecomBusiness == TelecomBusiness.YES || ciso != CisoDesignation.NOT_PROVIDER || commercial();
    }

    /** 질문 6을 "정보통신서비스 제공자 아님"으로 답했는데 다른 답으로는 제공자이면 그 이유, 아니면 {@code null}. */
    public @Nullable ProviderAnswersConflict providerAnswersConflict() {
        if (telecomWithoutCiso()) {
            return ProviderAnswersConflict.TELECOM;
        }
        return commercialWithoutCiso() ? ProviderAnswersConflict.COMMERCIAL : null;
    }

    /**
     * 영리 목적의 운영 주체인데 질문 6을 "정보통신서비스 제공자 아님"으로 답했는지. 영리를 목적으로 정보를 제공하거나 매개하면 정보통신서비스 제공자이므로(정보통신망법 제2조 ① 3호) 답이 원문과 어긋날
     * 수 있다. 막지 않고(고객의 판단을 존중) 시작 로그·점검 알림·배포 점검으로 알린다.
     */
    public boolean commercialWithoutCiso() {
        return commercial() && ciso == CisoDesignation.NOT_PROVIDER;
    }

    /**
     * 부가통신사업(질문 4)이 "예"인데 질문 6을 "정보통신서비스 제공자 아님"으로 답했는지. 정보통신망법 제2조 ① 3호는 전기통신사업자를 정보통신서비스 제공자에 넣고, 전기통신사업법 제2조 8호는 신고가
     * 면제된 사업자도 전기통신사업자에 넣으므로 두 답은 함께 맞을 수 없다. 새 사이트 생성기는 이 답을 받지 않지만, 이미 만든 사이트는 막지 않고 시작 로그와 점검 알림으로 알린다: 버전을 올린 사이트가
     * 갑자기 멈추지 않게 한다.
     */
    public boolean telecomWithoutCiso() {
        return telecomBusiness == TelecomBusiness.YES && ciso == CisoDesignation.NOT_PROVIDER;
    }

    /**
     * 비영리 단체인데 물건이나 유료 서비스를 파는지. 비영리 단체도 판매를 업으로 하면 전자상거래법의 통신판매업자이고, 영리를 목적으로 정보를 제공하면 정보통신서비스 제공자일 수 있다. 막지 않고 시작 로그와
     * "운영 주체의 법적 성격" 화면에서 알린다.
     */
    public boolean nonprofitSales() {
        return !commercial() && sales.sells();
    }

    /** 아청법 제34조 ②의 신고의무 기관인지. */
    public boolean childProtectionReporter() {
        return !childProtectionFacilities.isEmpty();
    }

    /** 회원 정보를 민감정보로 다루는지(별도 동의, 유출 신고 기준 1명). */
    public boolean sensitive() {
        return sensitiveMembership.sensitive();
    }

    /** 방문자 접속 로그의 보관 근거를 통신비밀보호법으로 적는지. */
    public boolean communicationsSecrecyBasis() {
        return telecomBusiness == TelecomBusiness.YES;
    }

    /**
     * 불법촬영물등인지 판단하기 어려울 때 방송미디어통신심의위원회에 심의를 요청할 수 있는지. 법령이 심의 요청을 정한 사람은 조치의무사업자(전기통신사업법 제22조의5 ①, 시행령 제30조의5 ③)라
     * 부가통신사업자인 사이트만 요청한다. 아니면 관리자가 직접 판단한다.
     */
    public boolean illegalFilmingReview() {
        return telecomBusiness == TelecomBusiness.YES;
    }

    /** 손해배상책임 보장의 보험·공제 가입이나 준비금 적립을 안내하고 이행했는지 묻는지. */
    public boolean damageGuaranteeDuty() {
        return damageGuarantee.duty();
    }

    /** 정보보호 최고책임자의 지정·신고를 안내하고 이행했는지 묻는지. */
    public boolean cisoReportDuty() {
        return ciso.reportDuty();
    }

    /**
     * 사전조치의무사업자의 의무(유통방지 고시 제5조 ④의 불법촬영물등 신고 기록 3년, 제8조의 사전 안내는 시작 검사로, 제5조 ③의 한 차례 연장은 서버가)를 강제하는지.
     */
    public boolean preventiveMeasureDuty() {
        return preventiveMeasureOperator.enforced();
    }
}
