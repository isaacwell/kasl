package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.NO_CONTACT;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.OFFICER;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.answers;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.facts;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.generate;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.items;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.typed;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.IncidentType;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItem;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItemsAnswer;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Measure;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.PasswordState;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** 유출 통지문 초안의 규칙: 어떤 답에서도 지켜야 하는 것. */
class IncidentNoticeDraftRulesTest {

    /** 유출대응안내서(2026.9)가 잘못된 통지로 든 표현: 뭉뚱그림, 대상을 흐림, 근거 없는 안심, 자기 평가. */
    private static final List<String> FORBIDDEN = List.of(" 등 ", "등입니다", "일부 고객", "일부 회원", "안심", "피해는 없", "가능성은 낮",
            "최선을", "불가피", "etc.", "and so on", "rest assured", "no cause for concern");

    /** 항목이 하나면 개수를 적지 않는다. */
    private static final Pattern KOREAN_COUNT = Pattern.compile("항목은 (.+?)(?: 총 (\\d+)개 항목)?입니다\\.");

    private static List<IncidentNoticeAnswers> createAnswers() {
        List<IncidentNoticeAnswers> all = new ArrayList<>();
        for (LeakedItem item : LeakedItem.values()) {
            all.add(answers(Map.of(Group.MEMBERS, new LeakedItemsAnswer(List.of(item), List.of(), false)), null,
                    null));
        }
        for (Measure measure : Measure.values()) {
            all.add(answers(Map.of(), null, "시험용 경위입니다.", measure));
        }
        Random random = new Random(20261225);
        for (int count = 0; count < 200; count++) {
            List<LeakedItem> items = new ArrayList<>();
            for (LeakedItem item : LeakedItem.values()) {
                if (item.listed() && random.nextInt(3) == 0) {
                    items.add(item);
                }
            }
            List<Measure> measures = new ArrayList<>();
            for (Measure measure : Measure.values()) {
                if (random.nextInt(3) == 0) {
                    measures.add(measure);
                }
            }
            PasswordState[] states = PasswordState.values();
            all.add(answers(Map.of(Group.MEMBERS, new LeakedItemsAnswer(items, List.of(), false)),
                    states[random.nextInt(states.length)], random.nextBoolean() ? "시험용 경위입니다." : null, measures
                            .toArray(Measure[]::new)));
        }
        return all;
    }

    private static DraftText write(NoticeKind kind, IncidentNoticeAnswers answers, Locale locale) {
        IncidentKind incident = kind == NoticeKind.BREACH ? IncidentKind.BREACH : IncidentKind.POSSIBILITY;
        return generate(facts(incident, OFFICER, null, Group.MEMBERS), kind, kind == NoticeKind.FOLLOW_UP
                ? NoticePurpose.UPDATE
                : null, answers, IncidentNoticeDraft.ALL, locale);
    }

    private static Properties load(String suffix) throws IOException {
        Properties loaded = new Properties();
        try (Reader reader = new InputStreamReader(IncidentNoticeDraftRulesTest.class.getResourceAsStream(
                "/messages/kasl/incident-notice" + suffix + ".properties"), StandardCharsets.UTF_8)) {
            loaded.load(reader);
        }
        return loaded;
    }

    @Nested
    @DisplayName("generate 테스트")
    class GenerateTest {

        @ParameterizedTest
        @EnumSource(NoticeKind.class)
        @DisplayName("어떤 답으로 만든 초안에도 뭉뚱그리거나 안심시키는 표현과 찾지 못한 문구가 없다")
        void generate_anyAnswers_hasNoForbiddenWords(NoticeKind kind) {
            // Given
            List<String> found = new ArrayList<>();

            // When
            for (IncidentNoticeAnswers answers : createAnswers()) {
                for (Locale locale : List.of(Locale.KOREAN, Locale.ENGLISH)) {
                    DraftText text = write(kind, answers, locale);
                    String all = text.subject() + "\n" + String.join("\n", text.blocks()
                            .values());
                    FORBIDDEN.stream()
                            .filter(all::contains)
                            .forEach(found::add);
                    if (all.contains("kasl.") || all.contains("{0}") || all.contains("%")) {
                        found.add(all);
                    }
                }
            }

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("선택한 항목은 모두 이름으로 한 번씩 나열되고 그 수가 적힌다")
        void generate_listedItems_countMatches() {
            // Given
            List<String> wrong = new ArrayList<>();

            // When
            for (IncidentNoticeAnswers answers : createAnswers()) {
                List<LeakedItem> chosen = answers.items(Group.MEMBERS, List.of(Group.MEMBERS))
                        .items()
                        .stream()
                        .filter(LeakedItem::listed)
                        .toList();
                String text = write(NoticeKind.BREACH, answers, Locale.KOREAN).blocks()
                        .getOrDefault(IncidentNoticeBlocks.LEAKED_ITEMS, "");
                Matcher matcher = KOREAN_COUNT.matcher(text);
                boolean listed = matcher.find();
                if (listed == chosen.isEmpty() || (listed
                        && ((matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2))) != chosen.size()
                                || List.of(matcher.group(1)
                                        .split(", "))
                                        .stream()
                                        .distinct()
                                        .count() != chosen.size()))) {
                    wrong.add(chosen + " → " + text);
                }
            }

            // Then
            assertThat(wrong).isEmpty();
        }

        @Test
        @DisplayName("유출 가능성 통지에는 어떤 답에서도 손해배상 칸이 없고, 확인되면 다시 알리겠다는 칸이 있다 (시행령 제39조의2 ②)")
        void generate_possibility_hasFollowUpInsteadOfRights() {
            // Given
            List<IncidentNoticeAnswers> all = createAnswers();

            // When
            List<DraftText> texts = all.stream()
                    .map(answers -> write(NoticeKind.POSSIBILITY, answers, Locale.KOREAN))
                    .toList();

            // Then
            assertThat(texts).allSatisfy(text -> assertThat(text.blocks()).containsKey(IncidentNoticeBlocks.FOLLOW_UP)
                    .doesNotContainKey(IncidentNoticeBlocks.RIGHTS));
        }

        @ParameterizedTest
        @EnumSource(value = IncidentType.class, names = "LEAK", mode = EnumSource.Mode.EXCLUDE)
        @DisplayName("분실·도난·위조 등으로 고른 사고의 통지문은 어느 종류든 유출이라고 적지 않는다 (제23조 ②의 유출등)")
        void generate_otherTypes_neverSayLeaked(IncidentType type) {
            // Given
            IncidentNoticeAnswers answers = typed(answers(Map.of(Group.MEMBERS, items(LeakedItem.NAME,
                    LeakedItem.MORE_UNKNOWN)), null, null, Measure.values()), type);
            List<String> found = new ArrayList<>();

            // When
            for (NoticeKind kind : NoticeKind.values()) {
                for (Locale locale : List.of(Locale.KOREAN, Locale.ENGLISH)) {
                    DraftText text = write(kind, answers, locale);
                    found.add(text.subject() + "\n" + String.join("\n", text.blocks()
                            .values()));
                }
            }

            // Then
            assertThat(found).allSatisfy(text -> assertThat(text).doesNotContain("유출", "leak"));
        }

        @ParameterizedTest(name = "처리방침의 연락처 {0} → 빠진 칸 {1}")
        @CsvSource({"true, response", "false, 'response, contact'"})
        @DisplayName("하나도 답하지 않아도 초안이 나오고, 빠진 칸은 대응조치와 (처리방침에 없을 때) 연락처뿐이다")
        void generate_noAnswers_missesOnlyWhatOnlyAdminKnows(boolean contactKnown, String expected) {
            // Given
            IncidentNoticeAnswers answers = IncidentNoticeAnswers.EMPTY;

            // When
            DraftText text = generate(facts(IncidentKind.BREACH, contactKnown ? OFFICER : NO_CONTACT, null,
                    Group.MEMBERS), NoticeKind.BREACH, null, answers, IncidentNoticeDraft.ALL, Locale.KOREAN);

            // Then
            assertThat(String.join(", ", IncidentNoticeBlocks.missing(NoticeKind.BREACH, null, text.blocks(), text
                    .untranslated()))).isEqualTo(expected);
        }

        @Test
        @DisplayName("초안의 문장은 한국어와 영어 두 파일에 모두 있다")
        void messages_bothLanguages_haveSameKeys() throws IOException {
            // Given
            Properties korean = load("");

            // When
            Properties english = load("_en");

            // Then
            assertThat(english.stringPropertyNames()).isEqualTo(korean.stringPropertyNames());
        }
    }

    @Nested
    @DisplayName("missing 테스트")
    class MissingTest {

        @ParameterizedTest(name = "{0} {1}")
        @CsvSource({"BREACH, , 'intro, leakedItems, whenAndHow, mitigation, response, contact, rights'",
                "POSSIBILITY, , 'intro, leakedItems, whenAndHow, mitigation, response, contact, followUp'",
                "FOLLOW_UP, UPDATE, 'intro, update, contact'", "FOLLOW_UP, CORRECTION, 'intro, correction, contact'",
                "NOT_LEAKED, , 'intro, result, contact'"})
        @DisplayName("빈 통지문에서 빠졌다고 알리는 칸은 통지의 종류마다 정한 법정 항목이다 (제34조 ①, 시행령 제39조~제39조의3)")
        void missing_emptyText_listsRequired(NoticeKind kind, @Nullable NoticePurpose purpose, String expected) {
            // Given
            Map<String, String> blocks = Map.of();

            // When
            List<String> missing = IncidentNoticeBlocks.missing(kind, purpose, blocks, List.of());

            // Then
            assertThat(missing).containsExactlyInAnyOrder(expected.split(", "));
        }
    }
}
