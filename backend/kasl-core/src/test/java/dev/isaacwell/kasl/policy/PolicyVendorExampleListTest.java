package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Field;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyExampleChoice;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyExampleNote;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyExampleOption;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyVendorExample;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyVendorExamples;
import dev.isaacwell.kasl.policy.internal.PolicyVendorExampleList;
import dev.isaacwell.kasl.policy.internal.PrivacyPolicyQuestions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 업체 예시의 자료 파일이 질문의 칸과 맞는지 본다. 칸 이름이나 선택지가 바뀌었는데 자료를 고치지 않으면 버튼을 눌러도 칸이 채워지지 않는다.
 */
class PolicyVendorExampleListTest {

    private static final List<Definition> QUESTIONS = PrivacyPolicyQuestions.LIST;

    /** 예시 하나(더 고르는 것이 있으면 선택지마다)가 채우는 값과 그 목록의 칸들. */
    private record Placed(String name, PolicyVendorExample example, Map<String, String> cells, List<Field> columns) {
    }

    private static List<Placed> placed(Locale locale) {
        List<Placed> all = new ArrayList<>();
        for (Definition definition : QUESTIONS) {
            for (PolicyVendorExamples examples : PolicyVendorExampleList.of(definition.id(), locale)) {
                Field list = definition.fields()
                        .stream()
                        .filter(field -> field.id()
                                .equals(examples.field()))
                        .findFirst()
                        .orElseThrow();
                for (PolicyVendorExample example : examples.items()) {
                    String name = definition.id() + "." + examples.field() + "." + example.id();
                    PolicyExampleChoice choice = example.choice();
                    if (choice == null) {
                        all.add(new Placed(name, example, example.cells(), list.columns()));
                        continue;
                    }
                    for (PolicyExampleOption option : choice.options()) {
                        Map<String, String> cells = new HashMap<>(example.cells());
                        cells.putAll(option.cells());
                        all.add(new Placed(name + "." + option.id(), example, cells, list.columns()));
                    }
                }
            }
        }
        return all;
    }

    @Nested
    @DisplayName("of 메서드 테스트")
    class OfTest {

        @Test
        @DisplayName("수탁자, 재수탁자와 국외 이전의 네 용도에 예시가 있고, 그 밖의 국외 이전에는 없다")
        void of_questions_haveExamples() {
            // Given
            List<Definition> questions = QUESTIONS;

            // When
            List<String> lists = questions.stream()
                    .flatMap(question -> PolicyVendorExampleList.of(question.id(), Locale.KOREAN)
                            .stream()
                            .map(examples -> question.id() + "." + examples.field()))
                    .toList();

            // Then
            assertThat(lists).containsExactlyInAnyOrder("trustees.rows", "subcontract.links", "overseas-backup.rows",
                    "overseas-backup.record-rows", "overseas-hosting.rows", "overseas-relay.rows",
                    "overseas-mail.rows");
        }

        @Test
        @DisplayName("채우는 칸과 안내하는 칸이 그 목록에 있고, 선택하는 칸의 값은 선택지에 있고, 글은 칸의 길이를 넘지 않는다")
        void of_cells_fitTheColumns() {
            // Given
            List<Placed> all = placed(Locale.KOREAN);
            List<String> wrong = new ArrayList<>();

            // When
            for (Placed item : all) {
                for (Map.Entry<String, String> cell : item.cells()
                        .entrySet()) {
                    boolean fits = item.columns()
                            .stream()
                            .anyMatch(column -> column.id()
                                    .equals(cell.getKey())
                                    && (column.options()
                                            .isEmpty()
                                                    ? cell.getValue()
                                                            .length() <= column.max()
                                                    : column.options()
                                                            .contains(cell.getValue())));
                    // 접속기록의 목록에는 영어 칸이 없다: 화면이 그 값을 뺀다
                    if (!fits && !cell.getKey()
                            .endsWith("-en")) {
                        wrong.add(item.name() + "." + cell.getKey());
                    }
                }
                for (PolicyExampleNote note : item.example()
                        .notes()) {
                    if (item.columns()
                            .stream()
                            .noneMatch(column -> column.id()
                                    .equals(note.column()))) {
                        wrong.add(item.name() + "의 안내 " + note.column());
                    }
                }
            }

            // Then
            assertThat(wrong).isEmpty();
            assertThat(all).hasSizeGreaterThan(20);
        }

        @Test
        @DisplayName("한 목록의 예시는 이름이 서로 다르고, 예시마다 https 근거 주소와 확인한 날이 있다")
        void of_examples_areDistinctAndSourced() {
            // Given
            List<Placed> all = placed(Locale.KOREAN);

            // When
            List<String> names = all.stream()
                    .map(Placed::name)
                    .toList();

            // Then
            assertThat(names).doesNotHaveDuplicates();
            assertThat(all).allSatisfy(item -> {
                assertThat(item.example()
                        .sources()).isNotEmpty()
                        .allMatch(source -> source.startsWith("https://"));
                assertThat(item.example()
                        .checkedOn()).isNotNull();
            });
        }

        @Test
        @DisplayName("비워 두는 필수 칸에는 어디에서 보는지의 안내가 있다")
        void of_blankRequiredCells_haveNotes() {
            // Given
            List<Placed> all = placed(Locale.KOREAN);

            // When
            List<String> silent = all.stream()
                    .flatMap(item -> item.columns()
                            .stream()
                            .filter(column -> column.required() && column.showWhen() == null && !column.english()
                                    && !item.cells()
                                            .containsKey(column.id())
                                    && item.example()
                                            .notes()
                                            .stream()
                                            .noneMatch(note -> note.column()
                                                    .equals(column.id())))
                            .map(column -> item.name() + "." + column.id()))
                    .toList();

            // Then
            assertThat(silent).isEmpty();
        }

        @Test
        @DisplayName("영어 화면에는 영어 이름과 안내를 보이고 채우는 값은 같다")
        void of_english_translatesLabelsOnly() {
            // Given
            PolicyVendorExample korean = PolicyVendorExampleList.of(PolicyOverseas.BACKUP, Locale.KOREAN)
                    .getFirst()
                    .items()
                    .getFirst();

            // When
            PolicyVendorExample english = PolicyVendorExampleList.of(PolicyOverseas.BACKUP, Locale.ENGLISH)
                    .getFirst()
                    .items()
                    .getFirst();

            // Then
            assertThat(english.cells()).isEqualTo(korean.cells());
            assertThat(english.vendor()).isEqualTo(korean.vendor());
            PolicyExampleChoice koreanChoice = Objects.requireNonNull(korean.choice());
            PolicyExampleChoice englishChoice = Objects.requireNonNull(english.choice());
            assertThat(englishChoice.label()).isEqualTo("Location or jurisdiction of the bucket");
            assertThat(englishChoice.options()).extracting(PolicyExampleOption::cells)
                    .containsExactlyElementsOf(koreanChoice.options()
                            .stream()
                            .map(PolicyExampleOption::cells)
                            .toList());
            assertThat(englishChoice.options()
                    .getFirst()
                    .label()).isEqualTo("jurisdiction set to the United States (us)");
        }
    }
}
