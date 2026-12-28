package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 초안 작성 도우미의 질문 목록 스냅숏. 질문의 받는 모양(선택지, 자리, 법의 빈틈 여부)이 바뀌었는데 버전을 올리지 않으면 사이트에 저장된 옛 답이 새 뜻으로 초안에 들어간다. 사람이 놓쳐도 이 테스트가
 * 실패해 드러나게 한다.
 *
 * <p>
 * 질문을 바꾸는 법: 뜻이 바뀌면 {@code rev}를 올리고 {@code history}에 {@code Change(새 버전, CONFIRM)}을, 선택지를 더하기만 했으면
 * {@code Change(새 버전, KEEP)}을 더한다. 새 질문은 {@link PolicyQuestions#CATALOG}를 올리고 {@code since}를 그 값으로 둔다. 없앤 질문은
 * {@link PolicyQuestions#RETIRED}에 둔다. 그다음 실패 메시지가 보이는 새 스냅숏으로 {@code policy-questions-catalog.txt}를 고친다. 화면의 바뀐 내용
 * 문구({@code kasl.policy.questions.q.<id>.change.<rev>})와 업그레이드 안내도 함께 고친다.
 */
class PolicyQuestionsCatalogTest {

    private static final String SNAPSHOT = "policy-questions-catalog.txt";

    private static final String CATALOG_LINE = "catalog=";

    /** 버전에 따라 답의 뜻이 달라지는 부분(문구는 빼고): 칸의 이름·종류·선택지·필수·조건·길이, 자리, 파생. */
    private static String signature(PolicyQuestions.Definition definition) {
        String fields = definition.fields()
                .stream()
                .map(PolicyQuestionsCatalogTest::field)
                .collect(Collectors.joining(","));
        String keys = definition.keys()
                .entrySet()
                .stream()
                .map(entry -> entry.getKey()
                        .name() + "=" + String.join(",", entry.getValue()))
                .collect(Collectors.joining(";"));
        return (definition.lawGap() ? "law-gap" : "-") + "|" + fields
                + (definition.either()
                        .isEmpty() ? "" : "(either " + String.join("/", definition.either()) + ")")
                + "|" + keys + "|" + Objects.requireNonNullElse(definition.derivedFrom(), "-");
    }

    private static String field(PolicyQuestions.Field field) {
        PolicyQuestions.ShowWhen when = field.showWhen();
        PolicyQuestions.ShowWhen also = field.alsoWhen();
        String condition = when == null
                ? ""
                : "?" + (when.question() == null ? "" : when.question() + ".") + when.field()
                        + (when.negate() ? "!=" : "=") + String.join("/", when.values());
        String columns = field.columns()
                .isEmpty()
                        ? ""
                        : "{" + field.columns()
                                .stream()
                                .map(PolicyQuestionsCatalogTest::field)
                                .collect(Collectors.joining(",")) + "}";
        return field.id() + ":" + field.kind() + (field.options()
                .isEmpty() ? "" : "[" + String.join("/", field.options()) + "]")
                + (field.required() ? "" : "(optional)")
                + (field.max() == 0 ? "" : "<" + field.max()) + columns + condition
                + (also == null ? "" : "&" + also.field() + "=" + String.join("/", also.values()))
                + (field.auto() ? "(auto)" : "") + (field.english() ? "(en)" : "");
    }

    private static String generate() {
        StringBuilder text = new StringBuilder();
        text.append(CATALOG_LINE)
                .append(PolicyQuestions.CATALOG)
                .append('\n');
        for (PolicyQuestions.Definition definition : PolicyQuestions.QUESTIONS) {
            text.append(definition.id())
                    .append(' ')
                    .append(definition.rev())
                    .append(' ')
                    .append(signature(definition))
                    .append('\n');
        }
        return text.toString();
    }

    private static String read() throws IOException {
        try (InputStream in = PolicyQuestionsCatalogTest.class.getResourceAsStream(SNAPSHOT)) {
            if (in == null) {
                return "";
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** 스냅숏의 질문 이름 → [버전, 받는 모양]. */
    private static Map<String, String[]> parse(String snapshot) {
        Map<String, String[]> lines = new LinkedHashMap<>();
        for (String line : snapshot.lines()
                .toList()) {
            if (line.isBlank() || line.startsWith(CATALOG_LINE)) {
                continue;
            }
            String[] parts = line.split(" ", 3);
            lines.put(parts[0], new String[]{parts[1], parts[2]});
        }
        return lines;
    }

    private static int snapshotCatalog(String snapshot) {
        for (String line : snapshot.lines()
                .toList()) {
            if (line.startsWith(CATALOG_LINE)) {
                return Integer.parseInt(line.substring(CATALOG_LINE.length())
                        .strip());
            }
        }
        return 0;
    }

    @Test
    @DisplayName("받는 모양이 바뀐 질문은 버전을 올리고 바뀐 기록을 남겼고, 새 질문과 없앤 질문은 질문 목록의 버전에 맞다")
    void catalog_changes_areVersioned() throws IOException {
        // Given
        String snapshot = read();
        Map<String, String[]> before = parse(snapshot);
        int beforeCatalog = snapshotCatalog(snapshot);

        // When
        List<String> problems = new ArrayList<>();
        for (PolicyQuestions.Definition definition : PolicyQuestions.QUESTIONS) {
            String[] old = before.get(definition.id());
            if (old == null) {
                if (definition.since() != PolicyQuestions.CATALOG || PolicyQuestions.CATALOG <= beforeCatalog) {
                    problems.add(definition.id() + ": 새 질문을 더했으면 CATALOG를 올리고 since를 그 값으로 두세요");
                }
                continue;
            }
            int oldRev = Integer.parseInt(old[0]);
            if (!old[1].equals(signature(definition)) && definition.rev() <= oldRev) {
                problems.add(definition.id() + ": 답을 받는 형식이 바뀌었습니다. rev를 올리고 history에 Change를 더하세요");
            }
            for (int rev = oldRev + 1; rev <= definition.rev(); rev++) {
                int wanted = rev;
                if (definition.history()
                        .stream()
                        .noneMatch(change -> change.rev() == wanted)) {
                    problems.add(definition.id() + ": history에 " + rev + "버전의 Change가 없습니다");
                }
            }
        }
        for (Map.Entry<String, String[]> old : before.entrySet()) {
            boolean exists = PolicyQuestions.QUESTIONS.stream()
                    .anyMatch(definition -> definition.id()
                            .equals(old.getKey()));
            boolean retired = PolicyQuestions.RETIRED.stream()
                    .anyMatch(item -> item.id()
                            .equals(old.getKey()));
            if (!exists && !retired) {
                problems.add(old.getKey() + ": 없앤 질문은 RETIRED에 넣으세요(같은 이름을 다시 쓰지 않도록)");
            }
        }
        for (PolicyQuestions.Retired retired : PolicyQuestions.RETIRED) {
            if (PolicyQuestions.QUESTIONS.stream()
                    .anyMatch(definition -> definition.id()
                            .equals(retired.id()))) {
                problems.add(retired.id() + ": 없앤 질문의 이름은 다시 쓸 수 없습니다. 새 이름을 쓰세요");
            }
        }

        // Then
        assertThat(problems).as("질문 목록의 변경 규칙")
                .isEmpty();
        assertThat(snapshot).as("규칙을 지켰으면 src/test/resources/dev/isaacwell/kasl/policy/" + SNAPSHOT + "를 이 내용으로 고치세요")
                .isEqualTo(generate());
    }
}
