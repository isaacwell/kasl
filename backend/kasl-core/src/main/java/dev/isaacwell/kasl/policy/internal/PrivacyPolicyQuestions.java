package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.BASIS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHILD;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.NONE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.OTHER;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PLAN;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PRIVACY;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.ROWS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.TEXT;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.checks;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.choice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.legacyChoice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.privacy;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.rows;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.shared;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.text;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.trustee;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.trusteeRows;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.url;

import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter.Input;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.Option;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * 처리방침의 질문(차례대로): 처리 목적·항목 표, 위탁, 국외 이전, AI. 세 문서가 함께 쓰는 공유 질문(수탁자, 재수탁자, AI 학습 활용)도 여기에 둔다.
 *
 * <p>
 * 질문은 칸(입력란, 라디오, 체크박스, 되풀이 목록)으로 나누고 생성기가 문장을 만든다. 선택지의 낱말은 조문(개인정보 보호법 제15조 ①, 제17조 ①, 제23조 ①, 제28조의8 ①·②)과 작성지침의 작성
 * 예시에서 왔다. 근거를 고르는 질문(처리 근거, 수탁자인지, AI 학습 활용)은 생성기 없이 선택지와 글 칸만 둔다.
 */
public final class PrivacyPolicyQuestions {

    /** 처리방침의 처리 근거·제공 근거를 고르는 칸에서 법령 이름을 적는 칸. */
    static final String LAW = "law";

    /** 재수탁자를 공개한 수탁자의 페이지 주소를 적는 목록. */
    static final String LINKS = "links";

    public static final List<Definition> LIST = List.of(privacy("identity-basis", true, legacyChoice(BASIS),
            "processing.identity.basis"), privacy("invite-basis", true, legacyChoice(BASIS), "processing.invite.basis"),
            // 개인정보 보호법 제23조 ①의 낱말(사상·신념, 노동조합·정당의 가입, 정치적 견해, 건강, 성생활)
            privacy("sensitive-items", false,
                    List.of(checks("items", "belief", "union", "party", "politics", "health", "sex-life", OTHER)),
                    "processing.sensitive.items").withWriter(PrivacyPolicyQuestions::sensitiveItems),
            // 근거의 차례는 조문이 아니라 흔한 것부터다. 화면이 선택지마다 어떤 상황인지 설명한다
            // 사이트 밖에서 받는 개인정보(종이 신청서, 전화 접수). 사이트 기능의 처리는 개발자가 선언한 것(PersonalDataProcessing)을 적으므로 묻지 않는다: 처리 목적(법 제30조
            // ① 1호), 항목(시행령 제31조 ① 1호), 근거(제15조 ①), 보유 기간(법 제30조 ① 2호)
            privacy("other-processing", false,
                    List.of(choice(CHOICE, NONE, ROWS),
                            rows(ROWS, text("purpose"), text("items"),
                                    choice("basis", "contract", "consent", "legitimate-interest", LAW,
                                            "vital-interest", "public-safety"),
                                    text(LAW).when("basis", LAW), text("retention")).when(CHOICE, ROWS)),
                    "processing.other").withWriter(PrivacyPolicyQuestions::otherProcessing)
                    .withShape(PrivacyPolicyQuestions::otherProcessingRows),
            privacy("identity-trustee", true,
                    legacyChoice(List.of(new Option("trustee", true), new Option("not-trustee", false))),
                    "entrustment.identity.trustee"),
            // 물건이나 유료 서비스를 파는 사이트만. 결제대행 업체가 수탁자인지는 법령과 안내서가 정하지 않았다
            privacy(PolicyTrustees.PAYMENT_AGENT, true,
                    List.of(choice(CHOICE, "trustee", "not-trustee", "not-used"), text(TEXT).when(CHOICE, "trustee"),
                            // 수탁자가 아니면 넘기는 정보는 제3자 제공이다(보호법 제17조). 목적·항목·기간·근거는 제공받는 자 목록이 정한다
                            choice("provides", "yes", "no").when(CHOICE, "not-trustee"),
                            text("recipient").when("provides", "yes")),
                    "entrustment.payment-agent.trustee"),
            // 공유: 처리방침의 공개 목록(법 제26조 ②)과 내부 관리계획 16호의 관리·감독 대상(제26조 ④)은 같은 "수탁자"다
            shared("trustees", false, trusteeRows(true),
                    Map.of(PolicyKind.PRIVACY_POLICY, List.of(PRIVACY + "entrustment.other.trustee"),
                            PolicyKind.INTERNAL_PLAN, List.of(PLAN + "16.trustees"))),
            // 재위탁(법 제26조 ⑥): 재수탁자를 공개한 수탁자의 페이지 주소(작성지침 43쪽)와 직접 적은 재수탁자를 함께 쓸 수 있다.
            // 큰 클라우드와 작은 유지보수 업체를 함께 쓰는 사이트가 있어 둘 가운데 하나만 고르게 하지 않는다
            shared("subcontract", false,
                    List.of(choice(CHOICE, NONE, ROWS),
                            rows(LINKS, trustee("trustee"), url("url")).optional()
                                    .when(CHOICE, ROWS),
                            rows(ROWS, trustee("trustee"), text("subcontractor"), text("task")).optional()
                                    .when(CHOICE, ROWS)),
                    Map.of(PolicyKind.PRIVACY_POLICY, List.of(PRIVACY + "entrustment.subcontract"),
                            PolicyKind.INTERNAL_PLAN, List.of(PLAN + "16.subcontract")))
                    .withWriter(PrivacyPolicyQuestions::subcontract)
                    .withShape(PrivacyPolicyQuestions::subcontractTable)
                    .withEither(LINKS, ROWS),
            // 국외 이전(시행령 제31조 ① 2호): 용도마다 있는지와 업체의 이름·연락처·국가·보유 기간만 묻고, 법 제28조의8 ②의 나머지 사항은 정해 둔 문장으로 적는다.
            // AI 기능으로 보내는 정보는 시스템 설정의 값을 적으므로 묻지 않는다
            privacy(PolicyOverseas.BACKUP, false, PolicyOverseas.backupFields(),
                    "overseas.backup", "overseas.records").withWriter(PolicyOverseas::paragraphs)
                    .withShape(PolicyOverseas::fill),
            privacy(PolicyOverseas.HOSTING, false, PolicyOverseas.fields(),
                    "overseas.hosting", "overseas.hosting-countries").withWriter(PolicyOverseas::paragraphs)
                    .withShape(PolicyOverseas::fill),
            privacy(PolicyOverseas.RELAY, false, PolicyOverseas.fields(),
                    "overseas.relay").withWriter(PolicyOverseas::paragraphs)
                    .withShape(PolicyOverseas::fill),
            privacy(PolicyOverseas.MAIL, false, PolicyOverseas.fields(),
                    "overseas.mail").withWriter(PolicyOverseas::paragraphs)
                    .withShape(PolicyOverseas::fill),
            privacy(PolicyOverseas.OTHERS, false, PolicyOverseas.otherFields(),
                    "overseas.other").withWriter(PolicyOverseas::paragraphs)
                    .withShape(PolicyOverseas::fill),
            // 공유: 같은 데이터 흐름의 법적 성격이라 세 문서가 같아야 한다. 문장은 템플릿이 답을 보고 고른다
            // 제3자 제공이면 그 근거도 적는다(작성지침 37쪽). 흔한 근거(정보주체의 동의)는 고르게 하고 나머지만 법령과 조문을 적는다
            shared("ai-training-role", true,
                    List.of(choice(CHOICE, "entrustment", "third-party"),
                            choice("basis", "consent", OTHER).when(CHOICE, "third-party")),
                    Map.of(PolicyKind.PRIVACY_POLICY,
                            List.of(PRIVACY + "third-party.ai-training", PRIVACY + "third-party.ai-training-table",
                                    PRIVACY + "entrustment.ai.trustee-training",
                                    PRIVACY + "overseas.ai.training-purpose"),
                            PolicyKind.CHILD_PRIVACY, List.of(CHILD + "sharing.ai-training"),
                            PolicyKind.INTERNAL_PLAN, List.of(PLAN + "16.ai-training"))));

    private PrivacyPolicyQuestions() {
    }

    /** 되풀이 목록의 칸 글. 비었으면 그 목록의 빈 칸 자리. */
    static String cell(Input in, Map<String, String> row, String field, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? in.missing(field) : value;
    }

    /** 회원이라는 사실로 드러나는 민감정보의 종류: 표의 항목 칸과 민감정보 항목의 문장에 들어간다. */
    public static List<String> sensitiveItems(Input in) {
        return List.of(in.options("items"));
    }

    /** 표에 없는 처리의 행이 아닌 답: 고르지 않았으면 그 자리, "없음"이면 문장이 없다. */
    static List<String> otherProcessing(Input in) {
        return withoutRows(in);
    }

    /** 표에 없는 처리: 처리 목적·항목 표의 행들(근거, 목적, 항목, 보유 기간). "없음"이면 그 행을 지운다. */
    public static @Nullable Fill otherProcessingRows(Input in) {
        String choice = in.string(CHOICE);
        if (choice == null) {
            return null;
        }
        return NONE.equals(choice)
                ? Fill.dropRow()
                : Fill.rows(tableRows(in, ROWS, 4, row -> List.of(processingBasis(in, row),
                        cell(in, row, ROWS, "purpose"), cell(in, row, ROWS, "items"),
                        cell(in, row, ROWS, "retention"))));
    }

    /** 처리 근거의 말. 제15조 ① 2호(법령상 의무)는 근거 법령을 함께 적는다. */
    private static String processingBasis(Input in, Map<String, String> row) {
        String basis = row.get("basis");
        if (basis == null || basis.isBlank()) {
            return in.missing(ROWS);
        }
        return LAW.equals(basis)
                ? in.text("answer.basis." + basis, cell(in, row, LAW, LAW))
                : in.text("answer.basis." + basis);
    }

    /** 되풀이 목록이 있는 질문에서 목록이 아닌 답의 문장: 고르지 않았으면 그 자리, "없음"이면 문장이 없다. */
    private static List<String> withoutRows(Input in) {
        return in.string(CHOICE) == null ? List.of(in.missing(CHOICE)) : List.of();
    }

    /** 되풀이 목록의 답을 표의 행들로. 적은 행이 없으면 첫 칸만 빈 칸의 자리인 한 행이다. */
    private static List<List<String>> tableRows(Input in, String field, int columns,
            Function<Map<String, String>, List<String>> cells) {
        List<List<String>> rows = in.rows(field)
                .stream()
                .map(cells)
                .toList();
        if (!rows.isEmpty()) {
            return rows;
        }
        List<String> blank = new ArrayList<>(Collections.nCopies(columns, ""));
        blank.set(0, in.missing(field));
        return List.of(blank);
    }

    /** 재수탁자의 표를 만들 수 없는 답: 고르지 않았거나 두 목록이 모두 비었으면 작성할 자리로 남기고, "없음"이거나 수탁자가 없으면 그 문장을 지운다. */
    public static List<String> subcontract(Input in) {
        String choice = in.string(CHOICE);
        if (NONE.equals(choice) || in.noTrustees()) {
            return List.of();
        }
        return List.of(in.missing(choice == null ? CHOICE : LINKS));
    }

    /**
     * 처리방침 위탁 항목의 ⑥과 내부 관리계획 16호의 재수탁자 표. 페이지로 공개한 수탁자의 행은 주소를 글로 늘어놓지 않고 이름 있는 링크로 둔다. 그 페이지가 업체의 처리방침이 아닐 수 있어 "재수탁자
     * 목록"이라고 적는다.
     */
    public static @Nullable Fill subcontractTable(Input in) {
        List<Map<String, String>> links = in.rows(LINKS);
        List<Map<String, String>> direct = in.rows(ROWS);
        String choice = in.string(CHOICE);
        if (choice == null || NONE.equals(choice) || in.noTrustees() || (links.isEmpty() && direct.isEmpty())) {
            return null;
        }
        String key = "privacy.s.subcontract";
        List<List<Fill.Cell>> rows = new ArrayList<>();
        for (Map<String, String> row : links) {
            String trustee = trusteeCell(in, row, LINKS);
            String url = row.get("url");
            rows.add(List.of(Fill.Cell.text(trustee), url == null || url.isBlank()
                    ? Fill.Cell.text(cell(in, row, LINKS, "url"))
                    : new Fill.Cell(in.text(key + ".link", trustee), url),
                    Fill.Cell.text(in.text(key + ".link-task"))));
        }
        for (Map<String, String> row : direct) {
            rows.add(Stream.of("trustee", "subcontractor", "task")
                    .map(column -> Fill.Cell.text(column.equals("trustee")
                            ? trusteeCell(in, row, ROWS)
                            : cell(in, row, ROWS, column)))
                    .toList());
        }
        String lead = in.key()
                .startsWith(PLAN) ? "plan.16.s.subcontract" : key;
        return Fill.linkedTable(in.text(links.isEmpty() ? lead : lead + ".linked"), in.text(key + ".caption"),
                Stream.of("trustee", "subcontractor", "task")
                        .map(column -> in.text(key + "." + column))
                        .toList(),
                rows);
    }

    /** 고른 수탁자. 고른 뒤에 수탁자 목록에서 빠졌거나 이름이 바뀐 업체는 위탁 표에 없으므로 작성할 자리로 남긴다. */
    private static String trusteeCell(Input in, Map<String, String> row, String field) {
        String name = row.get("trustee");
        return name != null && in.trustees()
                .contains(name) ? name : in.missing(field);
    }
}
