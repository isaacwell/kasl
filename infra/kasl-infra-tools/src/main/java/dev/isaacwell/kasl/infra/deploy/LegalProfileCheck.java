package dev.isaacwell.kasl.infra.deploy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * 배포 전에 사이트의 운영 주체의 법적 성격({@code application.yaml}의 {@code kasl.legal})을 본다. 모두 경고만 한다(배포를 막지 않는다).
 *
 * <ul>
 * <li>일곱 질문 가운데 답이 없거나 받지 않는 값인 것이 있으면 앱이 시작하지 않는다고 한 번에 모두 알린다(기본값이 없다). 공공기관·학교({@code public})도 여기에 든다: 앱이 근거와 함께
 * 시작을 거부하고, 그 전에 사이트의 빌드·테스트와 개발용 실행에서 먼저 드러나므로 따로 다루지 않는다. 질문 7(사전조치의무사업자)은 질문 4가 {@code no}면 없어도 된다.
 * <li>물건이나 유료 서비스의 판매({@code sales.kinds})도 답이 없으면 알린다. 값은 앱이 확인한다.
 * <li>운영 주체의 종류가 {@code commercial}인데 질문 6이 {@code not-provider}면 정보통신망법 제2조 ① 3호와 어긋날 수 있다고 알린다(앱도 시작 로그와 점검 알림으로
 * 알린다).
 * </ul>
 *
 * <p>
 * 설정 파일을 YAML 해석기 없이 줄 단위로 읽는다: {@code kasl:} 아래 {@code legal:} 블록의 일곱 키. 질문 2는 값이 있는지만 본다(기관·시설의 코드는 앱이 확인한다). 운영 서버가
 * 환경 변수로 덮어쓴 값은 보지 않는다.
 */
final class LegalProfileCheck {

    /** 사이트 저장소 안의 설정 파일. */
    static final Path SITE_CONFIG = Path.of("backend", "src", "main", "resources", "application.yaml");

    private static final String ORGANIZATION_TYPE = "organization-type";

    /** 운영 주체의 종류로 받는 값(앱의 {@code OrganizationType}과 같게 둔다). */
    static final List<String> ORGANIZATION_TYPES = List.of("nonprofit", "commercial");

    private static final String TELECOM_BUSINESS = "telecom-business";

    /** 질문 6(정보보호 최고책임자)의 키. */
    private static final String CISO = "ciso";

    /** 파는 것의 종류. {@code sales:} 아래에 있다. */
    private static final String SALES_KINDS = "sales.kinds";

    private static final List<String> YES_NO = List.of("yes", "no");

    /**
     * 일곱 질문.
     *
     * @param values
     *            받는 값. 비었으면 값이 있는지만 본다
     */
    private record Question(String key, String label, List<String> values) {
    }

    private static final Question PREVENTIVE_MEASURE = new Question("preventive-measure-operator", "7 사전조치의무사업자",
            YES_NO);

    private static final List<Question> QUESTIONS = List.of(
            new Question(ORGANIZATION_TYPE, "1 운영 주체의 종류", ORGANIZATION_TYPES),
            new Question("child-protection-facilities", "2 아청법 제34조 ②의 기관·시설", List.of()),
            new Question("sensitive-membership", "3 회원 사실의 민감정보", YES_NO),
            new Question(TELECOM_BUSINESS, "4 부가통신사업자", YES_NO),
            new Question("damage-guarantee", "5 손해배상책임 보장", List.of("required", "exempt", "below")),
            new Question(CISO, "6 정보보호 최고책임자", List.of("report", "designate", "not-provider")), PREVENTIVE_MEASURE,
            new Question(SALES_KINDS, "물건이나 유료 서비스의 판매", List.of()));

    private LegalProfileCheck() {
    }

    /**
     * 배포 전에 보일 경고. 볼 것이 없거나 사이트 설정 파일이 없으면(사이트 저장소 밖에서 실행) 빈 목록이다.
     *
     * @param siteRoot
     *            사이트 저장소의 루트
     */
    static List<String> warnings(Path siteRoot) {
        Path config = siteRoot.resolve(SITE_CONFIG);
        if (!Files.isRegularFile(config)) {
            return List.of();
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(config);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String file = SITE_CONFIG.toString()
                .replace('\\', '/');
        List<String> warnings = new ArrayList<>();
        Map<String, String> values = legalValues(lines);
        List<String> wrong = wrongAnswers(values);
        if (!wrong.isEmpty()) {
            warnings.add("경고: 운영 주체의 법적 성격(kasl.legal)의 답변이 없거나 잘못되었습니다. 앱이 시작되지 않습니다.");
            for (String line : wrong) {
                warnings.add("  - " + line);
            }
            warnings.add("  고객에게 확인해 " + file
                    + "의 kasl.legal에 기재하고 다시 빌드하세요(KASL 문서 docs/site-guide/new-site.md \"운영 주체의 법적 성격\").");
        }
        String organization = values.get(ORGANIZATION_TYPE);
        if ("commercial".equals(organization) && "not-provider".equals(values.get(CISO))) {
            warnings.add("경고: 운영 주체의 종류가 commercial(영리)인데 정보보호 최고책임자(kasl.legal.ciso)가 not-provider입니다.");
            warnings.add("  영리를 목적으로 정보를 제공하거나 매개하면 정보통신서비스 제공자이고(정보통신망법 제2조 ① 3호)"
                    + " 최고책임자를 지정해야 합니다(제45조의3 ①). 자본금 1억원 이하·소기업 등은 신고만 면제됩니다(시행령 제36조의7 ②·③).");
            warnings.add("  고객에게 확인해 " + file + "의 kasl.legal.ciso를 designate나 report로 수정하세요."
                    + " 제공자가 아님이 확인되었으면 그대로 두세요. 배포는 그대로 진행합니다.");
        }
        return List.copyOf(warnings);
    }

    /** 답이 없거나 받지 않는 값인 질문마다 한 줄. 질문 7은 질문 4가 {@code no}면 없어도 된다. */
    private static List<String> wrongAnswers(Map<String, String> values) {
        List<String> wrong = new ArrayList<>();
        for (Question question : QUESTIONS) {
            String value = values.getOrDefault(question.key(), "")
                    .replace("[", "")
                    .replace("]", "")
                    .strip();
            if (value.isEmpty()) {
                if (!question.equals(PREVENTIVE_MEASURE) || !"no".equals(values.get(TELECOM_BUSINESS))) {
                    wrong.add(question.label() + "(" + question.key() + "): 답변이 없습니다" + allowed(question));
                }
            } else if (!question.values()
                    .isEmpty()
                    && !question.values()
                            .contains(value)) {
                wrong.add(question.label() + "(" + question.key() + "): 받지 않는 값입니다(" + value + ")" + allowed(question));
            }
        }
        return wrong;
    }

    private static String allowed(Question question) {
        return question.values()
                .isEmpty()
                        ? ". 해당 없으면 [none]"
                        : ". " + String.join(" | ", question.values()) + " 가운데 하나를 지정합니다";
    }

    private static Map<String, String> legalValues(List<String> lines) {
        Map<String, String> values = new LinkedHashMap<>();
        boolean inKasl = false;
        int legalIndent = -1;
        int childIndent = -1;
        String parent = "";
        @Nullable
        String lastKey = null;
        for (String raw : lines) {
            String line = stripComment(raw);
            if (line.isBlank()) {
                continue;
            }
            int indent = indentOf(line);
            String text = line.strip();
            if (indent == 0) {
                inKasl = text.equals("kasl:");
                legalIndent = -1;
                continue;
            }
            if (!inKasl) {
                continue;
            }
            if (legalIndent < 0) {
                if (text.equals("legal:")) {
                    legalIndent = indent;
                }
                continue;
            }
            if (indent <= legalIndent) {
                legalIndent = text.equals("legal:") ? indent : -1;
                continue;
            }
            if (text.startsWith("- ") && lastKey != null) {
                // 여러 줄로 쓴 목록(- school): 이어 붙인다
                values.merge(lastKey, text.substring(2)
                        .strip(), (before, item) -> before + "," + item);
                continue;
            }
            int colon = text.indexOf(':');
            if (colon > 0) {
                String key = text.substring(0, colon)
                        .strip();
                if (childIndent < 0 || indent <= childIndent) {
                    childIndent = indent;
                    parent = key;
                    lastKey = key;
                } else {
                    // 한 단계 안쪽(sales: 아래의 kinds)은 바깥 키를 붙인다
                    lastKey = parent + "." + key;
                }
                String value = text.substring(colon + 1)
                        .strip()
                        .replace("\"", "")
                        .replace("'", "");
                values.put(lastKey, value);
            }
        }
        return values;
    }

    private static String stripComment(String line) {
        int hash = line.indexOf(" #");
        if (line.stripLeading()
                .startsWith("#")) {
            return "";
        }
        return hash < 0 ? line : line.substring(0, hash);
    }

    private static int indentOf(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }
}
