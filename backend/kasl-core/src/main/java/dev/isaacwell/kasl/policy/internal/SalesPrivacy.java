package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyRecipient;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * 물건이나 유료 서비스를 파는 사이트의 개인정보 처리방침과 내부 관리계획에 더하는 문장: 주문의 처리, 법령에 따라 보존하는 거래 기록, 결제대행 업체, 분리 보관한 기록의 열람·접속기록·파기. 팔지 않는
 * 사이트에는 이 객체를 만들지 않는다. 문장은 문구 사전의 {@code sales}가 든 키에 있다.
 *
 * <p>
 * 근거: 「개인정보 보호법」 제15조 ① 2호·4호·6호, 제17조, 제20조 ①, 제21조 ③, 제26조, 제30조 ①, 「전자상거래 등에서의 소비자보호에 관한 법률」 제6조와 시행령 제5조의2·제6조.
 */
final class SalesPrivacy {

    /** 결제대행 업체를 수탁자로 적는지의 답: {@code trustee}, {@code not-trustee}, {@code not-used}. */
    static final String ANSWER_PAYMENT_AGENT = PolicyTemplates.ANSWER_PREFIX + "payment-agent-trustee";

    /** 결제대행 업체의 법인 이름의 답. */
    private static final String ANSWER_PAYMENT_AGENT_NAME = ANSWER_PAYMENT_AGENT + ".text";

    /** 수탁자가 아닌 업체에 구매자의 정보를 넘기는지의 답: {@code yes}, {@code no}. */
    private static final String ANSWER_PROVIDES = ANSWER_PAYMENT_AGENT + ".provides";

    /** 넘겨받는 업체의 법인 이름의 답. */
    private static final String ANSWER_RECIPIENT = ANSWER_PAYMENT_AGENT + ".recipient";

    private static final String NOT_TRUSTEE = "not-trustee";

    private static final String PRIVACY = "kasl.policy.template.privacy.";

    private static final String PLAN = "kasl.policy.template.plan.";

    private final PolicyTemplates templates;

    private final Map<String, String> facts;

    private final boolean members;

    private final boolean guests;

    /**
     * @param templates
     *            문구와 작성할 자리를 만드는 템플릿
     * @param facts
     *            지금의 사실과 초안 작성 도우미의 답
     */
    SalesPrivacy(PolicyTemplates templates, Map<String, String> facts) {
        this.templates = templates;
        this.facts = facts;
        this.members = PolicyTemplates.enabled(facts, PolicyTemplates.MODULE_MEMBER);
        this.guests = SalesFacts.guestBuyers(facts);
    }

    // ---- 개인정보 처리방침 ----

    /** 처리 목적·항목 표의 주문 행: 법적 근거, 목적, 항목, 보유 기간. */
    List<String> orderRow() {
        String key = PRIVACY + "processing.sales.";
        String purpose = templates.text(key + (goods() ? "purpose-goods" : "purpose"));
        return List.of(templates.text(key + (goods() ? "basis-recipient" : "basis")),
                members ? templates.text(key + "purpose-members", purpose) : purpose, items(),
                templates.text(key + (members ? "retention-members" : "retention")));
    }

    /** 받는 사람을 따로 적을 수 있는 주문(배송하는 물건)이 있는지. */
    private boolean goods() {
        return SalesFacts.sells(facts, SalesFacts.GOODS);
    }

    /** 구매자가 아닌 받는 사람의 정보에 관한 문장. 배송하는 물건을 팔지 않으면 {@code null}. */
    @Nullable
    String recipient() {
        return goods() ? templates.text(PRIVACY + "processing.sales.recipient") : null;
    }

    /** 사이트가 등록한 거래 기록의 항목. 이름의 문구가 없으면 작성할 자리다. */
    private String items() {
        List<String> items = new ArrayList<>();
        for (String item : split(SalesFacts.ITEMS)) {
            String[] parts = item.split(":", 2);
            String label = templates.optionalText(parts[0]);
            if (label == null) {
                return templates.placeholder(PRIVACY + "processing.sales.items");
            }
            items.add(templates.text(PRIVACY + (parts.length > 1 && parts[1].equals("required")
                    ? "processing.form.item-required"
                    : "processing.form.item-optional"), label));
        }
        return items.isEmpty()
                ? templates.placeholder(PRIVACY + "processing.sales.items")
                : String.join(", ", items);
    }

    /** 표 아래의 "법령에 따라 보존하는 거래 기록"을 여는 문장. */
    String recordsLead() {
        return templates.text(PRIVACY + "processing.sales.records");
    }

    /** 보존하는 거래 기록의 종류마다 기간과 조문. 사이트가 등록한 종류만 적는다. */
    String[] records() {
        return kinds().map(kind -> templates.text(PRIVACY + "processing.sales.record." + kind.code(),
                templates.period(kind.retention()
                        .toString())))
                .toArray(String[]::new);
    }

    /** 보존하는 기록에 든 개인정보. */
    String recordsData() {
        return templates.text(PRIVACY + "processing.sales.records-data");
    }

    /** 파기 항목의 문장: 처리 목적을 이룬 거래 기록(탈퇴한 구매자, 가입하지 않은 구매자)을 분리해 보관하는 것. */
    String destruction() {
        String key = PRIVACY + "destruction.sales-";
        if (!members) {
            return templates.text(key + "guests-only");
        }
        String separated = templates.text(key + "members");
        return guests ? separated + " " + templates.text(key + "guests") : separated;
    }

    /** 권리 항목의 문장: 보존하는 거래 기록은 삭제 요구가 있어도 기간 동안 보존한다. */
    String rights() {
        return templates.text(PRIVACY + "rights.sales");
    }

    /** 위탁 표의 결제대행 업체 행. 수탁자가 아니라고 답하면 답이 행을 지운다. */
    List<String> paymentAgentRow() {
        return List.of(templates.placeholder(PRIVACY + "entrustment.payment-agent.trustee"),
                templates.text(PRIVACY + "entrustment.payment-agent.task"));
    }

    /** 결제대행 업체가 수탁자가 아니라고 답했을 때 그 업체에 직접 입력하는 정보와 사이트가 넘기는 정보의 안내. 아니면 {@code null}. */
    @Nullable
    String paymentAgentDirect() {
        if (!NOT_TRUSTEE.equals(facts.get(ANSWER_PAYMENT_AGENT))) {
            return null;
        }
        return templates.text(PRIVACY + ("no".equals(facts.get(ANSWER_PROVIDES))
                ? "entrustment.payment-agent.direct-only"
                : "entrustment.payment-agent.direct"));
    }

    /**
     * 수탁자가 아닌 결제대행 업체에 넘기는 정보 가운데 아직 적지 못한 것의 자리(제3자 제공 항목). 넘긴다고 답한 업체가 제공받는 자 목록에 없으면 자리가 남아 시행할 수 없다. 다 적었거나 넘기지 않으면
     * {@code null}.
     *
     * @param recipients
     *            제공받는 자 목록. 제공의 목적, 항목, 보유 기간, 근거는 이 목록이 정한다
     */
    @Nullable
    String paymentAgentBlank(List<PolicyRecipient> recipients) {
        if (!NOT_TRUSTEE.equals(facts.get(ANSWER_PAYMENT_AGENT))) {
            return null;
        }
        // 넘기는지 답하지 않은 답은 끝낸 답이 아니라 여기까지 오지 않는다(위탁 표에 작성할 자리가 남는다)
        String name = facts.get(ANSWER_RECIPIENT);
        if (!"yes".equals(facts.get(ANSWER_PROVIDES)) || name == null || registered(recipients, name)) {
            return null;
        }
        // 업체가 둘 이상이면 쉼표로 이어 적는다
        String missing = Stream.of(name.split(","))
                .map(String::strip)
                .filter(agent -> !agent.isEmpty() && !registered(recipients, agent))
                .collect(Collectors.joining(", "));
        return missing.isEmpty()
                ? null
                : templates.placeholder(PRIVACY + "third-party.payment-agent-blank", missing);
    }

    private static boolean registered(List<PolicyRecipient> recipients, String name) {
        return recipients.stream()
                .anyMatch(recipient -> recipient.name()
                        .strip()
                        .equalsIgnoreCase(name.strip()));
    }

    /** 수탁자가 아닌 결제대행 업체에 구매자의 정보를 넘긴다고 답했는지. */
    static boolean paymentAgentProvided(Map<String, String> facts) {
        return SalesFacts.sells(facts) && NOT_TRUSTEE.equals(facts.get(ANSWER_PAYMENT_AGENT))
                && "yes".equals(facts.get(ANSWER_PROVIDES));
    }

    /** 결제대행 업체를 수탁자로 볼지: 수탁자가 아니거나 쓰지 않는다고 답하기 전에는 수탁자로 본다. */
    static boolean paymentAgentTrustee(Map<String, String> facts, @Nullable String answer) {
        return SalesFacts.sells(facts) && !NOT_TRUSTEE.equals(answer) && !"not-used".equals(answer);
    }

    // ---- 내부 관리계획 ----

    /** 내부 관리계획의 그 호에 더하는 문장. 없으면 빈 목록. */
    List<String> planLines(int number) {
        return switch (number) {
            case 5 -> List.of(templates.text(PLAN + (!guests
                    ? "5.sales"
                    : members ? "5.sales-both" : "5.sales-guests")));
            case 8 -> List.of(templates.text(PLAN + "8.sales"));
            case 13 -> {
                String purge = templates.text(PLAN + "13.sales", kinds()
                        .map(kind -> templates.text(kind.labelKey()) + " " + templates.period(kind.retention()
                                .toString()))
                        .collect(Collectors.joining(", ")));
                List<String> lines = new ArrayList<>(List.of(purge));
                if (members) {
                    lines.add(templates.text(PLAN + "13.sales-separated"));
                }
                if (guests) {
                    lines.add(templates.text(PLAN + "13.sales-separated-guests"));
                }
                yield lines;
            }
            case 16 -> {
                String name = facts.get(ANSWER_PAYMENT_AGENT_NAME);
                yield "trustee".equals(facts.get(ANSWER_PAYMENT_AGENT)) && name != null
                        ? List.of(templates.text(PLAN + "16.payment-agent", name))
                        : List.of();
            }
            default -> List.of();
        };
    }

    private Stream<TradeRecordKind> kinds() {
        List<String> codes = split(SalesFacts.RECORDS);
        return Stream.of(TradeRecordKind.values())
                .filter(kind -> codes.contains(kind.code()));
    }

    private List<String> split(String fact) {
        return Stream.of(facts.getOrDefault(fact, "")
                .split(","))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .toList();
    }
}
