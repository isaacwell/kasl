package dev.isaacwell.kasl.legal.internal;

import dev.isaacwell.kasl.legal.ChildProtectionFacility;
import dev.isaacwell.kasl.legal.CisoDesignation;
import dev.isaacwell.kasl.legal.DamageGuarantee;
import dev.isaacwell.kasl.legal.LegalNotices;
import dev.isaacwell.kasl.legal.OrganizationType;
import dev.isaacwell.kasl.legal.PreventiveMeasureOperator;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.legal.SensitiveMembership;
import dev.isaacwell.kasl.legal.SiteLegalProfile;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.legal.SiteSales;
import dev.isaacwell.kasl.legal.TelecomBusiness;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 운영 주체의 법적 성격의 관리 API. 보기만 한다: 답은 설정 파일({@code kasl.legal})에만 있고 개발자가 고쳐 배포한다.
 *
 * <ul>
 * <li>{@code GET /api/admin/legal-profile}: 일곱 답과 그 답으로 바뀌는 것. 최고관리자 전용.
 * <li>{@code GET /api/admin/legal-profile/notices}: 다른 화면(신고 처리, 댓글 설정, 유출 통지, 처리방침)이 안내 문구를 고르는 판단. 로그인한 모든 관리자.
 * </ul>
 */
@RestController
public class LegalProfileController {

    /** 운영 주체의 법적 성격 API의 주소. */
    public static final String BASE = "/api/admin/legal-profile";

    private final SiteLegalProfiles profiles;

    /**
     * @param profiles
     *            운영 주체의 법적 성격
     */
    public LegalProfileController(SiteLegalProfiles profiles) {
        this.profiles = profiles;
    }

    /** 일곱 답과 그 답으로 바뀌는 것. */
    @GetMapping(BASE)
    @SuperAdminOnly
    LegalProfileView get() {
        return view();
    }

    /** 다른 화면이 안내에 쓰는 판단. */
    @GetMapping(BASE + "/notices")
    @AuthenticatedOnly
    LegalNotices notices() {
        return profiles.notices();
    }

    private LegalProfileView view() {
        SiteLegalProfile profile = profiles.current();
        return new LegalProfileView(profile.organizationType(), profile.childProtectionFacilities(),
                profile.sensitiveMembership(), profile.telecomBusiness(), profile.damageGuarantee(), profile.ciso(),
                profile.preventiveMeasureOperator(), SalesView.of(profile), profiles.notices());
    }

    /**
     * 운영 주체의 법적 성격.
     *
     * @param organizationType
     *            질문 1. 운영 주체의 종류
     * @param childProtectionFacilities
     *            질문 2. 아청법 제34조 ②의 기관·시설(해당 없으면 빈 목록)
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
     *            물건이나 유료 서비스의 판매. 팔지 않으면 null
     * @param notices
     *            답에서 끌어낸 판단
     */
    public record LegalProfileView(OrganizationType organizationType,
            List<ChildProtectionFacility> childProtectionFacilities, SensitiveMembership sensitiveMembership,
            TelecomBusiness telecomBusiness, DamageGuarantee damageGuarantee, CisoDesignation ciso,
            PreventiveMeasureOperator preventiveMeasureOperator, @Nullable SalesView sales, LegalNotices notices) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public LegalProfileView {
            childProtectionFacilities = List.copyOf(childProtectionFacilities);
        }
    }

    /**
     * 물건이나 유료 서비스의 판매(개발자가 설정 파일에 선언한 것).
     *
     * @param kinds
     *            파는 것의 종류
     * @param guestBuyers
     *            가입하지 않은 사람도 주문하는지
     * @param recurring
     *            정기 결제
     * @param nonprofit
     *            비영리 단체의 판매인지(질문 4·6의 답을 다시 보라고 알린다)
     */
    public record SalesView(List<SalesKind> kinds, boolean guestBuyers, RecurringPayment recurring,
            boolean nonprofit) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public SalesView {
            kinds = List.copyOf(kinds);
        }

        static @Nullable SalesView of(SiteLegalProfile profile) {
            SiteSales sales = profile.sales();
            return sales.sells()
                    ? new SalesView(sales.kinds(), sales.guestBuyers(), sales.recurring(), profile.nonprofitSales())
                    : null;
        }
    }
}
