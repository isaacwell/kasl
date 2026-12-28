package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.NO_CONTACT;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.OFFICER;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.answers;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.confirmed;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.facts;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.generate;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.items;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.previous;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.typed;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.undated;
import static dev.isaacwell.kasl.privacy.IncidentNoticeDraftSamples.with;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.IncidentType;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItem;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItemsAnswer;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Measure;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.PasswordState;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Facts;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.OfficerContact;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 유출 통지문 초안의 골든 테스트: 답 여러 벌로 만든 통지문 전체를 한국어와 영어 파일로 고정한다. 문장이나 규칙을 고치면 받는 사람이 읽을 글 전체가 실패 메시지와 파일로 드러나, 사람이 법정 항목을 함께
 * 읽고 받아들이게 한다.
 *
 * <p>
 * 뜻대로 바뀌었으면 {@code build/incident-notice-golden/<이름>.txt}를 {@code src/test/resources/privacy/incident-notice/}에 옮긴다.
 */
class IncidentNoticeDraftGoldenTest {

    private static final String HOW = "2026년 3월 14일 02시쯤 관리자 계정의 비밀번호가 도용되어 회원 목록이 외부로 전송되었습니다.";

    private static final IncidentNoticeAnswers MEMBER = answers(Map.of(Group.MEMBERS, items(LeakedItem.EMAIL,
            LeakedItem.NICKNAME, LeakedItem.PASSWORD)), PasswordState.HASHED, HOW, Measure.BLOCKED, Measure.PATCHED);

    private static final IncidentNoticeAnswers TWO = answers(Map.of(Group.MEMBERS, items(LeakedItem.EMAIL,
            LeakedItem.NICKNAME), Group.FORM_SUBMITTERS,
            items(LeakedItem.NAME, LeakedItem.MOBILE,
                    LeakedItem.INQUIRY)),
            null, HOW, Measure.BLOCKED);

    /** 통지문 한 벌. */
    record Case(String name, Facts facts, NoticeKind kind, @Nullable NoticePurpose purpose,
            IncidentNoticeAnswers answers, List<String> variants) {

        @Override
        public String toString() {
            return name;
        }
    }

    private static Case breach(String name, IncidentNoticeAnswers answers, Group... groups) {
        List<String> variants = IncidentNoticeDraftGenerator.variants(answers, List.of(groups));
        return new Case(name, facts(IncidentKind.BREACH, OFFICER, null, groups), NoticeKind.BREACH, null, answers,
                variants);
    }

    private static Case typedCase(String name, NoticeKind kind, IncidentType type) {
        IncidentKind incident = kind == NoticeKind.BREACH ? IncidentKind.BREACH : IncidentKind.POSSIBILITY;
        return new Case(name, facts(incident, OFFICER, null, Group.MEMBERS), kind, null, typed(MEMBER, type), List.of(
                IncidentNoticeDraft.ALL, IncidentNoticeDraft.POSTING));
    }

    private static List<Case> all() {
        List<Case> cases = new ArrayList<>();
        Facts reported = facts(IncidentKind.BREACH, OFFICER, null, Group.MEMBERS);
        cases.add(new Case("breach-member-hashed", new Facts(reported.incidentKind(), reported.knownAt(), null, reported
                .groups(), true, true, reported.processorName(), reported.officer(), null), NoticeKind.BREACH, null,
                MEMBER, List.of(IncidentNoticeDraft.ALL)));
        cases.add(breach("breach-password-plain", answers(Map.of(Group.MEMBERS, items(LeakedItem.LOGIN_ID,
                LeakedItem.PASSWORD)), PasswordState.PLAIN, HOW, Measure.PASSWORD_RESET, Measure.SESSIONS_ENDED),
                Group.MEMBERS));
        cases.add(breach("breach-password-unknown", answers(Map.of(Group.MEMBERS, items(LeakedItem.PASSWORD,
                LeakedItem.MORE_UNKNOWN)), null, HOW, Measure.BLOCKED), Group.MEMBERS));
        cases.add(breach("breach-all-unknown", IncidentNoticeAnswers.EMPTY, Group.MEMBERS));
        cases.add(breach("breach-none-yet", answers(Map.of(Group.MEMBERS, items(LeakedItem.UNKNOWN)), null, null,
                Measure.NONE_YET), Group.MEMBERS));
        cases.add(breach("breach-form-contact", answers(Map.of(Group.FORM_SUBMITTERS, new LeakedItemsAnswer(List.of(
                LeakedItem.NAME, LeakedItem.MOBILE, LeakedItem.HOME_PHONE, LeakedItem.INQUIRY,
                LeakedItem.ATTACHMENT), List.of("소속 기관 이름"), false)), null, HOW, Measure.RETRIEVED,
                Measure.DELETED_CONFIRMED, Measure.POLICE), Group.FORM_SUBMITTERS));
        cases.add(breach("breach-unique-id", answers(Map.of(Group.FORM_SUBMITTERS, items(LeakedItem.NAME,
                LeakedItem.BIRTH_DATE, LeakedItem.ADDRESS, LeakedItem.RRN, LeakedItem.BANK_ACCOUNT, LeakedItem.CARD)),
                null, HOW, Measure.BLOCKED), Group.FORM_SUBMITTERS));
        cases.add(new Case("breach-two-groups", facts(IncidentKind.BREACH, OFFICER, null, Group.MEMBERS,
                Group.FORM_SUBMITTERS), NoticeKind.BREACH, null, TWO,
                List.of("MEMBERS", "FORM_SUBMITTERS",
                        IncidentNoticeDraft.POSTING)));
        cases.add(breach("breach-two-groups-same", answers(Map.of(Group.MEMBERS, items(LeakedItem.EMAIL),
                Group.FORM_SUBMITTERS, new LeakedItemsAnswer(List.of(), List.of(), true)), null, HOW,
                Measure.BLOCKED), Group.MEMBERS, Group.FORM_SUBMITTERS));
        cases.add(new Case("possibility", facts(IncidentKind.POSSIBILITY, OFFICER, null, Group.MEMBERS),
                NoticeKind.POSSIBILITY, null, MEMBER, List.of(IncidentNoticeDraft.ALL, IncidentNoticeDraft.POSTING)));
        cases.add(new Case("breach-after-possibility", confirmed(facts(IncidentKind.BREACH, OFFICER, previous(
                NoticeKind.POSSIBILITY, MEMBER), Group.MEMBERS)), NoticeKind.BREACH, null, MEMBER, List.of(
                        IncidentNoticeDraft.ALL)));
        IncidentNoticeAnswers more = with(answers(Map.of(Group.MEMBERS, items(LeakedItem.EMAIL, LeakedItem.NICKNAME,
                LeakedItem.PASSWORD, LeakedItem.MOBILE)), PasswordState.HASHED, HOW, Measure.BLOCKED,
                Measure.PATCHED), "휴대전화번호도 유출된 것으로 확인되었습니다.", null, null);
        cases.add(new Case("follow-up-update", facts(IncidentKind.BREACH, OFFICER, previous(NoticeKind.BREACH,
                MEMBER), Group.MEMBERS), NoticeKind.FOLLOW_UP, NoticePurpose.UPDATE, more, List.of(
                        IncidentNoticeDraft.ALL)));
        cases.add(new Case("follow-up-correction", facts(IncidentKind.BREACH, OFFICER, previous(NoticeKind.BREACH,
                MEMBER), Group.MEMBERS), NoticeKind.FOLLOW_UP, NoticePurpose.CORRECTION, with(MEMBER,
                        "앞서 유출된 시점을 3월 15일로 알려 드렸으나 3월 14일이 맞습니다.", null, null),
                List.of(IncidentNoticeDraft.ALL,
                        IncidentNoticeDraft.POSTING)));
        // 유출 가능성만 알린 사고: 아직 확인되지 않은 유출을 단정하지 않는다
        cases.add(new Case("possibility-update", facts(IncidentKind.POSSIBILITY, OFFICER, previous(
                NoticeKind.POSSIBILITY, MEMBER), Group.MEMBERS), NoticeKind.FOLLOW_UP, NoticePurpose.UPDATE, with(more,
                        "휴대전화번호도 유출되었을 가능성이 있는 것으로 확인되었습니다.", null, null),
                List.of(IncidentNoticeDraft.ALL,
                        IncidentNoticeDraft.POSTING)));
        cases.add(new Case("possibility-correction", facts(IncidentKind.POSSIBILITY, OFFICER, undated(
                NoticeKind.POSSIBILITY, MEMBER), Group.MEMBERS), NoticeKind.FOLLOW_UP, NoticePurpose.CORRECTION, with(
                        MEMBER, "앞서 의심되는 시점을 3월 15일로 알려 드렸으나 3월 14일이 맞습니다.", null, null),
                List.of(
                        IncidentNoticeDraft.ALL, IncidentNoticeDraft.POSTING)));
        // 분실·도난·위조 등: 제목과 문장이 유형을 따른다
        cases.add(typedCase("breach-loss", NoticeKind.BREACH, IncidentType.LOSS));
        cases.add(typedCase("breach-damage", NoticeKind.BREACH, IncidentType.DAMAGE));
        cases.add(typedCase("possibility-theft", NoticeKind.POSSIBILITY, IncidentType.THEFT));
        // 이 사이트에 계정이 없는 사람: 바꿀 수 없는 비밀번호를 바꾸라고 하지 않는다
        IncidentNoticeAnswers guest = answers(Map.of(Group.GUEST_COMMENTERS, items(LeakedItem.EMAIL,
                LeakedItem.PASSWORD)), PasswordState.HASHED, HOW, Measure.BLOCKED);
        cases.add(breach("breach-guest-password", guest, Group.GUEST_COMMENTERS));
        cases.add(new Case("not-leaked", facts(IncidentKind.POSSIBILITY, OFFICER, previous(NoticeKind.POSSIBILITY,
                MEMBER), Group.MEMBERS), NoticeKind.NOT_LEAKED, null, with(MEMBER, null,
                        "서버의 접속 기록을 모두 확인했고 외부로 전송된 기록이 없었습니다.", null),
                List.of(IncidentNoticeDraft.ALL,
                        IncidentNoticeDraft.POSTING)));
        cases.add(new Case("posting-breach", facts(IncidentKind.BREACH, OFFICER, null, Group.MEMBERS),
                NoticeKind.BREACH, null, MEMBER, List.of(IncidentNoticeDraft.POSTING)));
        cases.add(new Case("no-contact", facts(IncidentKind.BREACH, NO_CONTACT, null, Group.MEMBERS),
                NoticeKind.BREACH, null, MEMBER, List.of(IncidentNoticeDraft.ALL)));
        cases.add(new Case("no-department", facts(IncidentKind.BREACH, new OfficerContact(null, "윤정호", true,
                "02-0000-0000", null), null, Group.MEMBERS), NoticeKind.BREACH, null, MEMBER, List.of(
                        IncidentNoticeDraft.ALL)));
        return cases;
    }

    static Stream<Arguments> cases() {
        return all().stream()
                .flatMap(sample -> Stream.of(Arguments.of(sample, "ko"), Arguments.of(sample, "en")));
    }

    /** 통지문 전체와, 화면이 빠졌다고 알리는 칸. */
    private static String render(Case sample, Locale locale) {
        StringBuilder out = new StringBuilder();
        for (String variant : sample.variants()) {
            DraftText text = generate(sample.facts(), sample.kind(), sample.purpose(), sample.answers(), variant,
                    locale);
            out.append("==== ")
                    .append(variant)
                    .append(" ====\n제목: ")
                    .append(text.subject())
                    .append('\n');
            text.blocks()
                    .forEach((id, block) -> out.append("\n[")
                            .append(id)
                            .append("]\n")
                            .append(block)
                            .append('\n'));
            out.append("\n번역하지 않은 칸: ")
                    .append(String.join(", ", text.untranslated()))
                    .append("\n빠진 칸: ")
                    .append(String.join(", ", IncidentNoticeBlocks.missing(sample.kind(), sample.purpose(), text
                            .blocks(), text.untranslated())))
                    .append("\n");
        }
        return out.toString();
    }

    @Nested
    @DisplayName("generate 테스트")
    class GenerateTest {

        @ParameterizedTest(name = "{0}.{1}")
        @MethodSource("dev.isaacwell.kasl.privacy.IncidentNoticeDraftGoldenTest#cases")
        @DisplayName("초안 전체가 고정한 파일과 같다(바뀌면 build/incident-notice-golden의 새 글을 읽고 옮긴다)")
        void generate_sample_matchesGolden(Case sample, String language) throws IOException {
            // Given
            String name = sample.name() + "." + language + ".txt";
            String expected;
            try (InputStream in = IncidentNoticeDraftGoldenTest.class.getResourceAsStream(
                    "/privacy/incident-notice/" + name)) {
                expected = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }

            // When
            String actual = render(sample, Locale.forLanguageTag(language));

            // Then
            Path out = Path.of("build", "incident-notice-golden", name);
            Files.createDirectories(out.getParent());
            Files.writeString(out, actual);
            assertThat(actual).as("바뀐 글이 맞으면 %s를 src/test/resources/privacy/incident-notice/에 옮깁니다", out)
                    .isEqualTo(expected);
        }
    }
}
