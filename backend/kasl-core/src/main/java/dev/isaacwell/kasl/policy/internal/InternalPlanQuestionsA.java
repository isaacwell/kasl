package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.NONE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PLAN;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.choice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.plan;

import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.PolicyMissingSetting;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter.Input;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 내부 관리계획(고시 제4조 ①)의 운영 방식(운영 위탁, 혼자 운영)과 1~9호. 묻는 것은 묻지 않으면 계획이 사실과 달라지거나 법정 내용이 빠지는 것뿐이고, 나머지 호는 칸이 없이 생성기
 * ({@link PolicyAnswerWriter})만 있다. 그 문장은 셋 가운데 하나다: 설정에서 읽은 값, 법이 모든 개인정보처리자에게 요구하는 조치("~한다"), 법이 개인정보처리자에게 맡긴 방법과
 * 담당자의 기본안. 하는지 모르는 일(내려받기, 보조저장매체)은 "~하면 ~한다"로 적어 하지 않는 일을 한다고 적히지 않게 한다. 실제에 맞게 바꿀 문장은 초안을 만든 뒤 편집기에서 고친다.
 */
public final class InternalPlanQuestionsA {

    /** 홈페이지의 서버 운영이나 유지보수를 외부 업체에 맡겼는지. 맡겼으면 호마다 그 업체가 지킬 일의 문장이 생긴다. */
    static final String AGENCY = "plan-agency";

    /** 혼자 운영하는지. 법적 지위를 판정하지 않고 문장만 고른다. */
    public static final String SOLO = "plan-solo";

    /** 혼자 운영할 때의 선택지. */
    public static final String SOLO_VALUE = "solo";

    /** 운영을 맡겼을 때의 선택지. */
    static final String AGENCY_VALUE = "agency";

    /** 2호: 소상공인이라 보호책임자를 따로 지정하지 않아 대표자가 보호책임자다(법 제31조 ①단서·②). */
    static final String SMALL_BUSINESS = "small-business";

    /** 7호: 백업 파일을 암호화하는지. 백업을 두지 않는 사이트에는 묻지 않는다({@link #backupKept}). */
    static final String BACKUP = "backup";

    /** 7호의 질문. */
    static final String ENCRYPTION = "plan-7";

    /** 교육 방법 가운데 개인정보배움터의 온라인 강의({@link PolicyImports#FACT_TRAINING_METHODS}). */
    private static final String ONLINE = "ONLINE";

    public static final List<Definition> LIST = List.of(
            // 두 질문은 자기 자리가 없어 1호의 자리가 있으면 묻는다. 문장은 호마다의 생성기가 이 답을 보고 고른다
            plan(SOLO, List.of(choice(CHOICE, SOLO_VALUE, "team")), PLAN + "1.blank"),
            plan(AGENCY, List.of(choice(CHOICE, AGENCY_VALUE, NONE)), PLAN + "1.blank"),
            plan("plan-1", List.of(), PLAN + "1.blank").withWriter(InternalPlanQuestionsA::plan1),
            plan("plan-2",
                    List.of(choice("basis", SMALL_BUSINESS, "representative", "executive", "department-head")),
                    PLAN + "2.blank-designation", PLAN + "2.blank").withWriter(InternalPlanQuestionsA::plan2),
            plan("plan-3", List.of(), PLAN + "3.blank").withWriter(InternalPlanQuestionsA::plan3),
            plan("plan-4-purpose", List.of(), PLAN + "4.blank-purpose")
                    .withWriter(InternalPlanQuestionsA::plan4Purpose),
            plan("plan-4-content", List.of(), PLAN + "4.blank-content")
                    .withWriter(InternalPlanQuestionsA::plan4Content),
            plan("plan-4-schedule", List.of(), PLAN + "4.blank-schedule")
                    .withWriter(InternalPlanQuestionsA::plan4Schedule),
            plan("plan-5", List.of(), PLAN + "5.blank").withWriter(InternalPlanQuestionsA::plan5),
            plan("plan-6", List.of(), PLAN + "6.blank").withWriter(InternalPlanQuestionsA::plan6),
            plan(ENCRYPTION, List.of(choice(BACKUP, "server", "storage", "plain")), PLAN + "7.blank")
                    .withWriter(InternalPlanQuestionsA::plan7),
            plan("plan-8", List.of(), PLAN + "8.blank").withWriter(InternalPlanQuestionsA::plan8),
            plan("plan-9", List.of(), PLAN + "9.blank").withWriter(InternalPlanQuestionsA::plan9));

    private InternalPlanQuestionsA() {
    }

    /**
     * 1호 보호 조직: 혼자 운영하면 대표자가 겸한다는 문장, 아니면 보호책임자(사이트 설정)·보호담당자·개인정보취급자·운영 방식. 개인정보취급자는 역할의 이름을 적지 않고 역할과 권한을 가리킨다: 역할을
     * 더하거나 이름을 바꿀 때마다 시행 중인 계획을 다시 승인받지 않게 한다.
     */
    static List<String> plan1(Input in) {
        String key = "plan.1.s.";
        List<String> out = new ArrayList<>();
        if (solo(in)) {
            out.add(in.text(key + "solo"));
        } else {
            String name = in.fact(PolicyContacts.DRAFT_OFFICER_NAME);
            String title = in.fact(PolicyContacts.DRAFT_OFFICER_TITLE);
            if (name == null) {
                in.need(PolicyMissingSetting.OFFICER_NAME);
            }
            out.add(in.text(key + "officer",
                    // 법은 직위를 적게 하지 않는다. 처리방침에서 선택인 값을 여기에서 요구하면 이미 시행한 처리방침이 "갱신 필요"가 된다
                    name == null
                            ? in.missing("officer")
                            : title == null ? name : in.text(key + "officer-value", name, title)));
            out.add(in.text(key + "staff"));
            out.add(in.text(key + "handlers"));
            out.add(in.text(key + "meeting"));
        }
        agencyLine(in, out, key + "agency");
        return out;
    }

    /**
     * 2호 보호책임자의 지정: 지정 근거(법 제31조 ②, 시행령 제32조 ②)와 바꾸는 절차. 시행령 제32조 ③의 기준은 해당할 운영 주체가 드물어 묻지 않고, 해당하게 되면 할 일을 적는다. 소상공인이라
     * 지정하지 않으면 대표자가 보호책임자라는 문장만 쓴다. 성명·직위는 템플릿이 사이트 설정에서 넣는다.
     */
    static List<String> plan2(Input in) {
        String key = "plan.2.s.";
        String basis = in.string("basis");
        if (basis == null) {
            return List.of(in.missing("basis"));
        }
        if (basis.equals(SMALL_BUSINESS)) {
            return List.of(in.text(key + "small-business"));
        }
        return List.of(in.text(key + "designated", in.option("basis", basis)), in.text(key + "large-processor"),
                in.text(key + "procedure"));
    }

    /**
     * 3호 역할과 책임: 보호책임자(법 제31조 ④)와 개인정보취급자의 책임, 사람마다 맡는 일(역할과 권한에 정한 대로). 혼자 운영하면 대표자가 모두 진다. 운영을 맡겼으면 그 업체 계정의 권한 범위.
     */
    static List<String> plan3(Input in) {
        String key = "plan.3.s.";
        List<String> out = new ArrayList<>();
        if (solo(in)) {
            out.add(in.text(key + "solo"));
        } else {
            out.add(in.text(key + "officer"));
            out.add(in.text(key + "handlers"));
            out.add(in.text(key + "role-screen"));
        }
        agencyLine(in, out, key + "agency");
        return out;
    }

    /** 4호 교육의 목적과 대상(고시 제4조 ② 1호). 혼자 운영하면 대상은 대표자 본인이다. */
    static List<String> plan4Purpose(Input in) {
        String key = "plan.4.s.";
        return List.of(in.text(key + "purpose"), in.text(key + (solo(in) ? "targets-solo" : "targets")));
    }

    /**
     * 4호 교육 내용(고시 제4조 ② 2호): 보호책임자의 교육 내용, 개인정보취급자의 교육 내용, 교육 자료(교육 일정에서 정한 방법을 따른다). 혼자 운영하면 대표자가 익힐 내용이다.
     */
    static List<String> plan4Content(Input in) {
        String key = "plan.4.s.";
        List<String> out = new ArrayList<>();
        if (solo(in)) {
            out.add(in.text(key + "content-solo"));
        } else {
            out.add(in.text(key + "content-officer"));
            out.add(in.text(key + "content-handlers"));
        }
        List<String> methods = PolicyImports.trainingMethods(in.facts());
        String materials = !methods.contains(ONLINE) ? "own" : methods.size() == 1 ? "online" : "both";
        // 교육 방법을 알 수 없으면 둘 다 적는다
        out.add(in.text(key + "materials." + (methods.isEmpty() ? "both" : materials)));
        return out;
    }

    /**
     * 4호 교육 일정과 방법(고시 제4조 ② 3호): 시기, 방법, 새로 계정을 받는 사람의 교육, 교육 기록. 앞의 셋은 개인정보취급자 교육 화면의 교육 일정에서 가져온다: 계획과 교육 알림이 같은 기한을
     * 쓴다.
     */
    static List<String> plan4Schedule(Input in) {
        String key = "plan.4.s.";
        List<String> out = new ArrayList<>();
        String interval = in.fact(PolicyImports.FACT_TRAINING_INTERVAL);
        if (interval != null) {
            out.add(in.text(key + "timing." + interval));
        }
        List<String> methods = PolicyImports.trainingMethods(in.facts())
                .stream()
                .map(method -> in.text(key + "method." + method))
                .toList();
        if (!methods.isEmpty()) {
            out.add(in.text(key + (methods.size() == 1 ? "methods.one" : "methods.many"),
                    String.join(", ", methods)));
        }
        String start = in.fact(PolicyImports.FACT_TRAINING_START);
        if (start != null && !solo(in)) {
            out.add(in.text(key + "newcomers." + start));
        }
        out.add(in.text(key + "record"));
        return out;
    }

    /** 5호 접근 권한: 업무가 바뀌거나 퇴직할 때 알리고 권한을 바꾸는 절차(고시 제5조 ②)와 권한을 주는 것의 승인. 혼자 운영하면 대표자만 계정을 쓴다. */
    static List<String> plan5(Input in) {
        String key = "plan.5.s.";
        return solo(in)
                ? List.of(in.text(key + "solo"))
                : List.of(in.text(key + "change"), in.text(key + "approve"));
    }

    /**
     * 6호 접근통제: 관리자 화면 접속 제한의 지금 설정(IP 접근 제어에서 가져옴)과 바꿀 때의 승인, 업무용 기기와 그 관리(고시 제6조 ③·⑤). 운영을 맡겼으면 그 업체의 서버 접속 방법.
     */
    static List<String> plan6(Input in) {
        String key = "plan.6.s.";
        List<String> out = new ArrayList<>();
        List<String> limits = new ArrayList<>();
        Boolean domesticOnly = PolicyImports.domesticOnly(in.facts());
        if (domesticOnly != null) {
            limits.add(in.text(key + "domestic-only." + (domesticOnly ? "on" : "off")));
        }
        Boolean allowOnly = PolicyImports.allowOnly(in.facts());
        if (allowOnly != null) {
            limits.add(in.text(key + "allow-only." + (allowOnly ? "used" : "unused")));
        }
        out.add(limits.isEmpty()
                ? in.text(key + "access")
                : in.text(key + "access-limits", String.join(", ", limits)));
        if (!solo(in)) {
            out.add(in.text(key + "approve"));
        }
        out.add(in.text(key + "devices"));
        agencyLine(in, out, key + "agency");
        return out;
    }

    /**
     * 7호 암호화: 내려받은 파일은 암호화한 뒤에만 저장하고 업무가 끝나면 지운다는 문장, 백업의 암호화(설정의 보관 날수가 0이면 백업을 두지 않는다는 문장). 고시 제7조 ⑤의 의무는 이용자의 개인정보와
     * 고유식별정보·생체인식정보에만 있지만 모든 사이트에 같은 문장을 쓰고, 문장에는 조문 번호를 넣지 않는다.
     */
    static List<String> plan7(Input in) {
        String key = "plan.7.s.";
        String backup = in.string(BACKUP);
        String kept;
        if (!backupKept(in.facts())) {
            kept = in.text(key + "no-backup");
        } else if (backup == null) {
            kept = in.missing(BACKUP);
        } else {
            kept = in.text(key + "backup-" + backup);
        }
        return List.of(in.text(key + "download"), kept);
    }

    /** 백업을 두는지: 설정에 적은 보관 날수가 0이 아니면 둔다. 날수를 모르면 두는 것으로 본다. */
    static boolean backupKept(Map<String, String> facts) {
        return !"0".equals(facts.get(RetentionChoices.FACT_BACKUP_DAYS));
    }

    /**
     * 8호 접속기록 점검: 점검하는 사람과 보고(점검 화면은 최고관리자만 연다), 근무 시간의 기준(근무 시간 외 판정의 기준 설정). 혼자 운영하면 대표자가 점검한다. 운영을 맡겼으면 그 업체가 내는 자료.
     */
    static List<String> plan8(Input in) {
        String key = "plan.8.s.";
        List<String> out = new ArrayList<>();
        out.add(in.text(key + (solo(in) ? "solo" : "inspector")));
        // 근무 시간: 근무 시간 외 판정의 기준에서 가져온 값. 모르면 그 기준을 가리키기만 한다
        String hours = PolicyImports.workHours(in.fact(PolicyImports.FACT_WORK_HOURS), in.messages());
        out.add(hours == null ? in.text(key + "work-hours") : in.text(key + "work-hours-set", hours));
        agencyLine(in, out, key + "agency");
        return out;
    }

    /** 9호 악성프로그램 방지(고시 제9조): 서버의 보안 프로그램, 찾았을 때의 조치, 보안 업데이트와 바로 적용하지 못할 때의 보완 조치, 업무용 PC의 보안 프로그램. */
    static List<String> plan9(Input in) {
        String key = "plan.9.s.";
        return List.of(in.text(key + "server"), in.text(key + (solo(in) ? "detected-solo" : "detected")),
                in.text(key + "updates"), in.text(key + "pc"));
    }

    // ---- 공용 ----

    /** 혼자 운영한다고 답했는지. */
    static boolean solo(Input in) {
        return SOLO_VALUE.equals(in.other(SOLO, CHOICE));
    }

    /**
     * 운영 업체(수탁자)의 문장: 운영을 맡겼으면 넣고, 맡기지 않았으면 쓰지 않는다. 답하지 않았으면 그 자리가 남는다(시행할 수 없다).
     *
     * @param sentence
     *            문장의 키
     */
    static void agencyLine(Input in, List<String> out, String sentence) {
        String agency = in.other(AGENCY, CHOICE);
        if (agency == null) {
            out.add(in.text("placeholder", in.text("missing.agency")));
        } else if (AGENCY_VALUE.equals(agency)) {
            out.add(in.text(sentence));
        }
    }
}
