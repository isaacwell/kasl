package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 제공 기록·대장과 제공받는 자 목록의 근거 조문. 호는 따로 둔다({@code basis_item}): 제17조 ① 2호이면 그 정보를 모은 근거인 제15조 ①의 호, 제18조 ②이면 그 항의 호다.
 *
 * <p>
 * 제17조 근거(동의 제공, 수집 목적 범위의 제공, 추가적인 제공)는 제공받는 자 목록에서만 고른다: 처리방침의 "제3자 제공" 절과 동의 고지가 목록에서 나오므로, 목록을 거치지 않은 제17조 제공은
 * 처리방침에서 빠진다.
 */
@ModuleApi
public enum BasisArticle {

    /** 영장(형사소송법 등). 수사기관 요청이 영장일 때만. */
    WARRANT,

    /** 개인정보 보호법 제17조 ① 1호: 정보주체의 동의를 받은 제공. */
    A17_1_1,

    /**
     * 제17조 ① 2호: 제15조 ① 2·3·5·6·7호로 모은 목적 범위의 제공. 호는 그 정보를 모은 근거(제15조 ①의 호)이고 3호는 공공기관만이다. 4호(계약)로 모은 정보는 이 근거로 줄 수
     * 없다({@link ComplianceDefaults#PROVISION_COLLECTION_ITEMS}).
     */
    A17_1_2,

    /** 제17조 ④: 동의 없는 추가적인 제공. 시행령 제14조의2 ①의 네 고려 사항의 판단이 꼭 있다. */
    A17_4,

    /** 제18조 ②: 목적 외 이용·제공. 호는 그 항의 호이고 5~9호는 공공기관만이다. */
    A18_2;

    /** 판단 글 하나의 최대 길이. */
    public static final int JUDGEMENT_MAX = 1000;

    /** 제15조 ① 6호(정당한 이익)로 모은 정보의 제공에서 받는 판단 칸의 이름. */
    public static final String LEGITIMATE_INTEREST = "legitimateInterest";

    private Set<Integer> itemSet() {
        return switch (this) {
            case A17_1_2 -> ComplianceDefaults.PROVISION_COLLECTION_ITEMS;
            case A18_2 -> ComplianceDefaults.PURPOSE_OUT_ITEMS;
            default -> Set.of();
        };
    }

    /** 호를 함께 고르는 조문인지. */
    public boolean hasItem() {
        return !itemSet().isEmpty();
    }

    /** 고를 수 있는 모양의 호(공공기관 전용 포함, 차례대로). */
    public List<Integer> items() {
        return itemSet().stream()
                .sorted()
                .toList();
    }

    /** 공공기관만 쓸 수 있는 호인지. 공공기관은 지원 대상이 아니므로 이런 호는 늘 고를 수 없다. */
    public boolean publicOnly(int item) {
        return switch (this) {
            case A17_1_2 -> ComplianceDefaults.COLLECTION_PUBLIC_ONLY_ITEMS.contains(item);
            case A18_2 -> ComplianceDefaults.PURPOSE_OUT_PUBLIC_ONLY_ITEMS.contains(item);
            default -> false;
        };
    }

    /** 그 호가 이 조문의 호인지. */
    public boolean accepts(int item) {
        return itemSet().contains(item);
    }

    /** 제17조의 제공인지(제공받는 자 목록에서만 고른다). */
    public boolean article17() {
        return this == A17_1_1 || this == A17_1_2 || this == A17_4;
    }

    /**
     * 판단 글이 꼭 있어야 하는 칸. 제15조 ① 6호로 모은 정보의 제17조 ① 2호 제공은 정당한 이익이 명백히 우선하는 까닭, 제17조 ④는 시행령 제14조의2 ①의 네 고려 사항이다. 없으면 빈
     * 목록이다.
     */
    public List<String> judgementFields(@Nullable Integer item) {
        if (this == A17_4) {
            return ComplianceDefaults.ADDITIONAL_PROVISION_FACTORS;
        }
        if (this == A17_1_2 && item != null && item == ComplianceDefaults.COLLECTION_LEGITIMATE_INTEREST_ITEM) {
            return List.of(LEGITIMATE_INTEREST);
        }
        return List.of();
    }

    /**
     * 근거 조문 칸(다른 법률의 조문)이 꼭 있는지: 제18조 ② 2호(다른 법률의 특별한 규정)와, 제15조 ① 2호(법률의 특별한 규정·법령상 의무)로 모은 정보의 제17조 ① 2호 제공.
     */
    public boolean requiresNote(@Nullable Integer item) {
        return (this == A18_2 || this == A17_1_2) && item != null && item == 2;
    }

    /**
     * 시행령 제15조의3 ② 4호("법률에 특별한 규정이 있거나 법령 상 의무를 준수하기 위하여 이용·제공한 개인정보의 정보주체")에 들 수 있는 근거인지. 이용·제공 내역 통지의 점검 표가 따로 보이고 운영
     * 주체가 넣을지 고른다(범위는 빈틈).
     */
    public boolean legalDutyCandidate(@Nullable Integer item) {
        return requiresNote(item);
    }
}
