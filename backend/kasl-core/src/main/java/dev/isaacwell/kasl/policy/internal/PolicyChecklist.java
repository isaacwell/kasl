package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyKind;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * 법이 문서에 꼭 적으라고 정한 필수 항목과, 그 항목이 본문에 있는지 판정하는 데 쓰는 증거. 시행할 때 시스템이 본문·도우미의 답·사이트 설정으로 판정하고, 판정하지 못한 것만 관리자에게 묻는다. 시스템은
 * "있는지"까지만 말하고 내용이 실제와 같은지는 시행하는 관리자가 확인한다. 항목의 이름과 근거 조문은 화면의 문구 사전에 이름으로 있다.
 *
 * <ul>
 * <li>개인정보 처리방침: 「개인정보 보호법」 제30조 ① 1~7호와 같은 법 시행령 제31조 ① 1~4호.
 * <li>내부 관리계획: 「개인정보의 안전성 확보조치 기준」 제4조 ① 1~18호.
 * <li>아동용 개인정보 안내: 법령이 정한 필수 항목이 없다. 법 제22조의2 ③은 쉬운 양식과 언어만 정하고, 작성지침(2026.4.) 부록 2(135쪽)는 처리방침의 항목을 "모두 포함해야 하는 것은
 * 아님"이라고 한다.
 * <li>이용약관: 신고·조치 절차의 명시(「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제44조의2 ⑤, 제44조의3 ②), 이용 제한의 사유와 절차(「약관의 규제에 관한 법률」 제9조), 중요한 내용의
 * 표시(같은 법 제3조 ①·③), 동의 간주 조항 없음(같은 법 제12조 1호). 약관이 실제 운영과 같은지는 항목이 아니라 본문 확인 문장이 맡는다.
 * </ul>
 */
public final class PolicyChecklist {

    /**
     * 처리방침의 항목. 앞의 열은 법 제30조 ①의 호, 뒤는 시행령 제31조 ①의 호다. "해당되는 경우에만"인 항목: 법 3호(제3자 제공), 3의3호(민감정보 공개), 4호(위탁), 4의2호(가명정보),
     * 7호(자동 수집 장치), 시행령 2호(국외 이전), 4호(국외 직접 수집).
     */
    private static final List<Item> PRIVACY = List.of(
            new Item("privacy-purpose", false, new Column("processing", "purpose")),
            new Item("privacy-retention", false, new Column("processing", "retention")),
            new Item(Item.THIRD_PARTY, true, present("third-party")),
            new Item("privacy-destruction", false, present("destruction")),
            new Item(Item.SENSITIVE, true, present("sensitive-disclosure")),
            new Item(Item.ENTRUSTMENT, true, present("entrustment")),
            new Item(Item.PSEUDONYMIZED, true, present("pseudonymized")),
            new Item("privacy-rights", false, present("rights")),
            new Item("privacy-officer", false, present("officer")),
            new Item(Item.AUTO_COLLECTION, true, present("auto-collection")),
            new Item("privacy-items", false, new Column("processing", "items")),
            new Item(Item.OVERSEAS, true, present("overseas")),
            new Item("privacy-safety", false, present("safety")),
            new Item(Item.OVERSEAS_DIRECT, true, new HostingCountry("overseas")));

    /** 내부 관리계획의 항목(고시 제4조 ① 1~18호). 모두 넣어야 하고, 해당하지 않으면 본문에 "해당 없음"과 사유를 적는다(템플릿의 머리말). */
    private static final List<Item> PLAN = IntStream.rangeClosed(1, 18)
            .mapToObj(number -> new Item("plan-" + number, false, present(Integer.toString(number))))
            .toList();

    /** 회원이 있는 사이트의 이용약관 항목. */
    private static final List<Item> TERMS = List.of(new Item("terms-measures", false, present("measures")),
            new Item("terms-restriction", false, present("restriction", "disputes")),
            new Item("terms-important", false, new Emphasized()),
            new Item("terms-no-deemed-consent", false, new Untouched()));

    /** 회원 모듈이 없는 사이트의 이용약관 항목. 계정과 동의가 없으므로 이용 제한·해지(약관법 제9조)와 동의한 것으로 보는 조항(제12조)은 보지 않는다. */
    private static final List<Item> GUEST_TERMS = List.of(
            new Item("terms-measures", false, present("guest.measures")),
            new Item("terms-guest-important", false, new Emphasized()));

    /** 회원도 게시물도 없이 물건이나 유료 서비스를 파는 사이트의 이용약관 항목. 게시물이 없어 조치의 내용과 절차는 보지 않는다. */
    private static final List<Item> BUYER_TERMS = List.of(
            new Item("terms-buyer-important", false, new Emphasized()));

    private PolicyChecklist() {
    }

    /**
     * 항목 하나.
     *
     * @param id
     *            항목 이름
     * @param conditional
     *            법이 "해당되는 경우에만" 정하게 한 항목인지. 사이트가 해당하는지는 {@link PolicyTemplates#applicability}가 정한다
     * @param check
     *            본문에 있는지 보는 방법
     */
    public record Item(String id, boolean conditional, Check check) {

        /** 제3자 제공. */
        public static final String THIRD_PARTY = "privacy-third-party";

        /** 민감정보의 공개 가능성. */
        public static final String SENSITIVE = "privacy-sensitive";

        /** 처리업무의 위탁. */
        public static final String ENTRUSTMENT = "privacy-entrustment";

        /** 가명정보. */
        public static final String PSEUDONYMIZED = "privacy-pseudonymized";

        /** 자동 수집 장치. */
        public static final String AUTO_COLLECTION = "privacy-auto-collection";

        /** 국외 이전. */
        public static final String OVERSEAS = "privacy-overseas";

        /** 국외에서 직접 수집해 처리하는 국가. */
        public static final String OVERSEAS_DIRECT = "privacy-overseas-direct";
    }

    /** 항목이 본문에 있는지 보는 방법. 증거가 되는 항목은 초안 템플릿의 이름({@link PolicyTemplates#sectionHeading})으로 가리킨다. */
    public sealed interface Check {
    }

    /**
     * 그 항목들이 모두 본문에 있고 내용이 있다.
     *
     * @param sections
     *            템플릿의 항목 이름
     */
    public record Present(List<String> sections) implements Check {
    }

    /**
     * 그 항목의 표에 그 열이 있다: 표 하나가 여러 필수 항목을 담으므로 열만 지운 것도 잡는다.
     *
     * @param section
     *            템플릿의 항목 이름
     * @param column
     *            열의 이름({@link PolicyTemplates#processingColumn})
     */
    public record Column(String section, String column) implements Check {
    }

    /**
     * 그 항목에 서버와 데이터베이스가 있는 국가의 이름이 있다.
     *
     * @param section
     *            템플릿의 항목 이름
     */
    public record HostingCountry(String section) implements Check {
    }

    /** 템플릿이 중요한 내용을 굵게 적는 조항마다 본문에도 굵은 표시가 있다. */
    public record Emphasized() implements Check {
    }

    /** 본문의 조항이 모두 템플릿 그대로다: 템플릿에 없는 문장이 없으므로 "그런 조항이 없음"을 시스템이 확인할 수 있다. */
    public record Untouched() implements Check {
    }

    /**
     * 그 종류의 항목(화면에 보일 차례). 없으면 빈 목록.
     *
     * @param kind
     *            문서의 종류
     * @param facts
     *            지금의 사실. 이용약관의 항목은 사이트 구성에 따라 다르다
     */
    public static List<Item> items(PolicyKind kind, Map<String, String> facts) {
        return switch (kind) {
            case PRIVACY_POLICY -> PRIVACY;
            case INTERNAL_PLAN -> PLAN;
            case CHILD_PRIVACY -> List.of();
            case TERMS -> switch (PolicyTemplates.termsAudience(facts)) {
                case MEMBERS, BOTH -> TERMS;
                case GUESTS -> GUEST_TERMS;
                case BUYERS -> BUYER_TERMS;
            };
        };
    }

    private static Present present(String... sections) {
        return new Present(List.of(sections));
    }
}
