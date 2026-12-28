package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyExampleChoice;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyExampleNote;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyExampleOption;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyVendorExample;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyVendorExamples;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

/**
 * 초안 작성 도우미의 "예시로 채우기"에 보이는 업체 목록. 업체가 공개한 사실과 관리자가 볼 곳을 자료 파일({@code kasl/policy/vendor-examples.json})에 근거 주소, 확인한 날과
 * 함께 둔다. 화면이 관리자가 버튼을 눌렀을 때만 칸에 넣고, 답으로 저장된 뒤에는 이 목록과 관계가 없다.
 */
public final class PolicyVendorExampleList {

    private static final ClassPathResource RESOURCE = new ClassPathResource("kasl/policy/vendor-examples.json");

    private static final Source SOURCE = read();

    private PolicyVendorExampleList() {
    }

    private record Text(String ko, String en) {

        String in(Locale locale) {
            return locale.getLanguage()
                    .equals(Locale.ENGLISH.getLanguage()) ? en : ko;
        }
    }

    private record Note(String column, String ko, String en) {
    }

    private record Option(String id, Text label, Map<String, String> cells) {
    }

    /** 저장소의 위치처럼 예시를 선택한 뒤 더 고르는 값과 그에 따라 채우는 칸. */
    private record Choice(Text label, Text help, List<Option> options) {
    }

    private record Example(String question, String field, String id, String vendor, Text label,
            Map<String, String> cells, List<Note> notes, @Nullable String choice, List<String> sources,
            LocalDate checkedOn) {
    }

    private record Source(Map<String, Choice> choices, List<Example> examples) {
    }

    private static Source read() {
        try (InputStream in = RESOURCE.getInputStream()) {
            return JsonMapper.builder()
                    .build()
                    .readValue(in, Source.class);
        } catch (IOException e) {
            throw new UncheckedIOException("업체 예시 목록을 읽지 못했습니다: " + RESOURCE.getPath(), e);
        }
    }

    /** 그 질문의 되풀이 목록마다의 예시. 없으면 빈 목록. */
    public static List<PolicyVendorExamples> of(String question, Locale locale) {
        Map<String, List<PolicyVendorExample>> byField = new LinkedHashMap<>();
        for (Example example : SOURCE.examples()) {
            if (example.question()
                    .equals(question)) {
                byField.computeIfAbsent(example.field(), field -> new ArrayList<>())
                        .add(view(example, locale));
            }
        }
        return byField.entrySet()
                .stream()
                .map(entry -> new PolicyVendorExamples(entry.getKey(), PolicyQuestions.MAX_ROWS, entry.getValue()))
                .toList();
    }

    private static PolicyVendorExample view(Example example, Locale locale) {
        return new PolicyVendorExample(example.id(), example.vendor(), example.label()
                .in(locale), example.cells(),
                example.notes()
                        .stream()
                        .map(note -> new PolicyExampleNote(note.column(), new Text(note.ko(), note.en()).in(locale)))
                        .toList(),
                choice(example.choice(), locale), example.sources(), example.checkedOn());
    }

    private static @Nullable PolicyExampleChoice choice(@Nullable String name, Locale locale) {
        if (name == null) {
            return null;
        }
        Choice choice = Objects.requireNonNull(SOURCE.choices()
                .get(name), name);
        return new PolicyExampleChoice(choice.label()
                .in(locale),
                choice.help()
                        .in(locale),
                choice.options()
                        .stream()
                        .map(option -> new PolicyExampleOption(option.id(), option.label()
                                .in(locale), option.cells()))
                        .toList());
    }
}
