package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.InternalPlanQuestionsA.agencyLine;
import static dev.isaacwell.kasl.policy.internal.InternalPlanQuestionsA.solo;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.NONE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PLAN;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.choice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.plan;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.PolicyMissingSetting;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter.Input;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 내부 관리계획(고시 제4조 ①)의 10~18호. 16호 바로 뒤의 공유 질문(수탁자, 재수탁자, AI 학습 활용)은 {@link PrivacyPolicyQuestions}에 있다. 묻는 것은 11호의 서버가
 * 있는 곳뿐이고 나머지 호는 생성기({@link PolicyAnswerWriter})만 있다(문장의 기준은 {@link InternalPlanQuestionsA}). 15호는 "해당 없음"으로 적은 항목과 그
 * 사유를 모은다({@link #NOT_APPLICABLE}).
 */
public final class InternalPlanQuestionsB {

    /** 운영을 맡겼는지(1~9호의 파일에 있는 질문). */
    private static final String AGENCY = InternalPlanQuestionsA.AGENCY;

    private static final String AGENCY_VALUE = InternalPlanQuestionsA.AGENCY_VALUE;

    /** {@link #SERVER}의 선택지: 클라우드나 데이터센터 업체의 시설. */
    private static final String CLOUD = "cloud";

    /** 11호의 질문. */
    static final String PLACE = "plan-11";

    /** 11호: 서버가 있는 곳. */
    static final String SERVER = "server";

    /** 11호: 서버가 직접 쓰는 건물 안에 있다는 선택지. */
    static final String OWN_ROOM = "own-room";

    /** 수탁자(처리방침과 함께 쓰는 질문). */
    static final String TRUSTEES = "trustees";

    /**
     * 15호가 모으는 "해당 없음"의 규칙: 호, 사유의 문장 키({@code plan.15.na.<이름>}), "해당 없음"인지. 호의 문장에 "해당 없음"이 생기면 여기에도 더한다.
     *
     * @param item
     *            호
     * @param reason
     *            사유의 문장 키({@code plan.15.na.} 뒤). 인자 {@code {0}}에는 {@link #detail}이 돌려준 글이 들어간다
     * @param applies
     *            "해당 없음"이면 사유에 넣을 글(없으면 빈 글), 아니면 {@code null}
     */
    record NotApplicable(int item, String reason, Function<Input, @Nullable String> applies) {

        /** 사유에 넣을 글. 해당하지 않으면 {@code null}. */
        @Nullable
        String detail(Input input) {
            return applies.apply(input);
        }
    }

    /** 15호가 모으는 "해당 없음" (호의 차례). */
    static final List<NotApplicable> NOT_APPLICABLE = List.of(
            new NotApplicable(11, "room", in -> CLOUD.equals(in.other(PLACE, SERVER)) ? "" : null),
            new NotApplicable(14, "intrusion", InternalPlanQuestionsB::notProvider),
            new NotApplicable(16, "trustees", in -> noTrustees(in) ? "" : null));

    public static final List<Definition> LIST = List.of(
            plan("plan-10", List.of(), PLAN + "10.blank").withWriter(InternalPlanQuestionsB::plan10),
            plan(PLACE, List.of(choice(SERVER, CLOUD, OWN_ROOM)), PLAN + "11.blank")
                    .withWriter(InternalPlanQuestionsB::plan11),
            plan("plan-12", List.of(), PLAN + "12.blank").withWriter(InternalPlanQuestionsB::plan12),
            plan("plan-13", List.of(), PLAN + "13.blank-media", PLAN + "13.blank")
                    .withWriter(InternalPlanQuestionsB::plan13),
            plan("plan-14", List.of(), PLAN + "14.blank").withWriter(InternalPlanQuestionsB::plan14),
            plan("plan-15", List.of(), PLAN + "15.blank").withWriter(InternalPlanQuestionsB::plan15),
            plan("plan-16", List.of(), PLAN + "16.blank").withWriter(InternalPlanQuestionsB::plan16),
            plan("plan-18", List.of(), PLAN + "18.blank").withWriter(InternalPlanQuestionsB::plan18));

    private InternalPlanQuestionsB() {
    }

    // ---- 생성기 ----

    /** 10호 취약점 점검: 주기와 대상, 기록, 구성 요소의 알려진 취약점, 조치. 일반 개인정보처리자에게는 법이 정한 주기가 없어 연 1회는 기본안이다. */
    static List<String> plan10(Input in) {
        String key = "plan.10.s.";
        return List.of(in.text(key + "cycle"), in.text(key + "record"), in.text(key + "components"),
                in.text(key + "fix"));
    }

    /** 11호 물리적 안전조치(고시 제10조): 서버가 있는 곳(내부이면 출입통제), 서류·보조저장매체의 보관과 반출입. */
    static List<String> plan11(Input in) {
        String key = "plan.11.s.";
        String server = in.string(SERVER);
        return List.of(server == null ? in.missing(SERVER) : in.text(key + server), in.text(key + "storage"),
                in.text(key + (solo(in) ? "media-solo" : "media")));
    }

    /** 12호 출력·복사: 꼭 필요할 때만 인쇄하고, 인쇄물을 잠가 보관하고 파기한다(고시 제12조). */
    static List<String> plan12(Input in) {
        return List.of(in.text("plan.12.s.printed"));
    }

    /** 13호 파기: 종이 문서와 저장매체의 파기 방법(고시 제13조 ①), 파기 기록. 백업 날수를 모르면 그 자리를 남긴다. */
    static List<String> plan13(Input in) {
        String key = "plan.13.s.";
        List<String> out = new ArrayList<>();
        out.add(in.text(key + "paper"));
        out.add(in.text(key + "media"));
        out.add(in.text(key + (solo(in) ? "record-solo" : "record")));
        // 백업 날수를 설정에 적지 않은 사이트: 백업의 보관 기간은 앱이 모른다
        if (in.fact(RetentionChoices.FACT_BACKUP_DAYS) == null) {
            out.add(in.text("placeholder", in.text(key + "backup-blank")));
        }
        return out;
    }

    /**
     * 14호 유출사고 대응: 긴급 조치, 통지·신고 담당(보호책임자), 연락망, 재발 방지, 「정보통신망법」 제48조의3의 침해사고 신고(①)와 이용자 통지(④), 운영을 맡겼으면 그 업체가 알리는 일.
     */
    static List<String> plan14(Input in) {
        String key = "plan.14.s.";
        List<String> out = new ArrayList<>();
        boolean solo = solo(in);
        out.add(in.text(key + (solo ? "first-solo" : "first")));
        out.add(in.text(key + (AGENCY_VALUE.equals(in.other(AGENCY, CHOICE)) ? "actions-agency" : "actions")));
        if (!solo) {
            out.add(in.text(key + "notice"));
        }
        String name = in.fact(PolicyContacts.DRAFT_OFFICER_NAME);
        // 처리방침과 같이 전화번호나 이메일 가운데 하나면 된다: 여기에서만 전화번호를 요구하면 이미 시행한 처리방침이 "갱신 필요"가 된다
        String phone = in.fact(PolicyContacts.DRAFT_OFFICER_PHONE);
        String contact = phone == null ? in.fact(PolicyContacts.DRAFT_OFFICER_EMAIL) : phone;
        if (name == null) {
            in.need(PolicyMissingSetting.OFFICER_NAME);
        }
        if (contact == null) {
            in.need(PolicyMissingSetting.OFFICER_CONTACT);
        }
        out.add(in.text(key + "contacts", name == null || contact == null
                ? in.missing("officer")
                : in.text(key + "contact-officer", name, contact)));
        out.add(in.text(key + "prevention"));
        // 운영 주체의 법적 성격은 답이 있어야 앱이 뜨므로 신고 대상인지는 늘 정해져 있다
        String notProvider = notProvider(in);
        if (notProvider == null) {
            // 신고(제48조의3 ①)와 함께 정해진 침해사고의 이용자 통지(같은 조 ④, 2026. 3. 31. 신설, 시행령 제58조의9)를 한 문단에 쓴다
            out.add(in.text(key + "intrusion", ComplianceDefaults.INCIDENT_REPORT_DEADLINE.toHours(),
                    in.text(key + (solo ? "representative" : "officer"))));
        } else {
            out.add(in.text(key + "intrusion-none", notProvider));
        }
        agencyLine(in, out, key + "agency");
        return out;
    }

    /** 15호 위험 분석: 하는 때와 방법, 결과를 남기는 곳, 다른 호에서 모은 "해당 없음" 항목과 사유. */
    static List<String> plan15(Input in) {
        String key = "plan.15.s.";
        List<String> excluded = new ArrayList<>();
        for (NotApplicable rule : NOT_APPLICABLE) {
            String detail = rule.detail(in);
            if (detail != null) {
                excluded.add(in.text(key + "na-item", rule.item(), in.text("plan.15.na." + rule.reason(), detail)));
            }
        }
        return List.of(in.text(key + "when"), in.text(key + "method"), in.text(key + "results"), excluded.isEmpty()
                ? in.text(key + "na-none")
                : in.text(key + "na", String.join("; ", excluded)));
    }

    /**
     * 16호 수탁자 관리·감독: 교육, 감독 시기와 확인 방법, 기록, 운영을 맡겼으면 그 업체도 같다는 문장(법 제26조 ④). 수탁자가 하나도 없으면(수탁자 없음, 운영을 맡기지 않음, 사실로 아는 수탁자
     * 없음) "해당 없음"이다.
     */
    static List<String> plan16(Input in) {
        String key = "plan.16.s.";
        if (noTrustees(in)) {
            return List.of(in.text(key + "none"));
        }
        List<String> out = new ArrayList<>();
        out.add(in.text(key + "training"));
        out.add(in.text(key + "supervision"));
        out.add(in.text(key + "record"));
        agencyLine(in, out, key + "agency");
        return out;
    }

    /** 18호 그 밖의 사항: 더 정한 조치는 편집기에서 적는다. */
    static List<String> plan18(Input in) {
        return List.of(in.text("plan.18.s.none"));
    }

    // ---- 부품 ----

    /** 운영 주체의 법적 성격이 "정보통신서비스 제공자가 아님"이면 그 사유(14호의 문장과 같다). */
    private static @Nullable String notProvider(Input in) {
        return PolicyImports.NOT_PROVIDER.equals(PolicyImports.intrusion(in.facts()))
                ? in.text("plan.14.s.intrusion-reason")
                : null;
    }

    /**
     * 수탁자는 없다고 답하고 운영은 맡겼다고 답했는지. 이대로면 처리방침은 위탁이 없다고 쓰고 내부 관리계획은 수탁자가 운영한다고 쓴다. 어느 답이 틀렸는지는 알 수 없어 고치지 않고 알린다.
     *
     * @param trustees
     *            수탁자 질문에서 고른 것. 답하지 않았으면 {@code null}
     * @param agency
     *            운영 위탁 질문에서 고른 것. 답하지 않았으면 {@code null}
     */
    static boolean agencyMismatch(@Nullable String trustees, @Nullable String agency) {
        return NONE.equals(trustees) && AGENCY_VALUE.equals(agency);
    }

    /**
     * 수탁자가 하나도 없는지: 처리방침의 "그 밖의 수탁자"가 없음이고, 운영을 맡기지 않았고, 사실로 아는 수탁자(AI 서비스 제공 업체, 본인확인 업체)도 없다. 답하지 않은 질문이 있으면 없다고 보지
     * 않는다.
     */
    private static boolean noTrustees(Input in) {
        return noTrustees(in::other, in.facts());
    }

    private static boolean noTrustees(BiFunction<String, String, @Nullable String> answers,
            Map<String, String> facts) {
        return NONE.equals(answers.apply(TRUSTEES, CHOICE)) && NONE.equals(answers.apply(AGENCY, CHOICE))
                && !PolicyTemplates.factTrustees(facts, answers.apply("ai-training-role", CHOICE),
                        answers.apply("identity-trustee", CHOICE), answers.apply(PolicyTrustees.PAYMENT_AGENT, CHOICE));
    }
}
