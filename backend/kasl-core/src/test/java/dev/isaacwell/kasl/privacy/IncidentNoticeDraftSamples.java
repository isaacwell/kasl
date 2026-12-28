package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Contact;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.IncidentType;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItem;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItemsAnswer;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Measure;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.PasswordState;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Facts;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.OfficerContact;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.PreviousNotice;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Request;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** 유출 통지문 초안의 테스트가 함께 쓰는 사고와 답. DB가 없다. */
final class IncidentNoticeDraftSamples {

    static final OfficerContact OFFICER = new OfficerContact("사무국", "윤정호", false, "02-0000-0000",
            "privacy@example.org");

    static final OfficerContact NO_CONTACT = new OfficerContact(null, null, false, null, null);

    private static final Instant KNOWN_AT = Instant.parse("2026-03-16T00:30:00Z");

    private IncidentNoticeDraftSamples() {
    }

    static KaslMessageSource createMessages() {
        KaslMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    static LeakedItemsAnswer items(LeakedItem... items) {
        return new LeakedItemsAnswer(List.of(items), List.of(), false);
    }

    /** 답. 나머지는 비어 있다. */
    static IncidentNoticeAnswers answers(Map<Group, LeakedItemsAnswer> leaked, @Nullable PasswordState password,
            @Nullable String whenAndHow, Measure... measures) {
        return new IncidentNoticeAnswers(IncidentType.LEAK, leaked, password, whenAndHow, false, List.of(measures),
                null, null, null,
                null, null);
    }

    /** 추가 통지나 유출이 아니라는 통지에만 있는 답을 더한다. */
    static IncidentNoticeAnswers with(IncidentNoticeAnswers base, @Nullable String update,
            @Nullable String notLeakedHow, @Nullable Contact contact) {
        return new IncidentNoticeAnswers(base.incidentType(), base.leakedItems(), base.passwordState(),
                base.whenAndHow(), base
                        .whenAndHowUnknown(),
                base.measures(), base.measuresOther(), base.remedy(), contact, update,
                notLeakedHow);
    }

    /** 같은 답의 사고 유형만 바꾼다. */
    static IncidentNoticeAnswers typed(IncidentNoticeAnswers base, IncidentType type) {
        return new IncidentNoticeAnswers(type, base.leakedItems(), base.passwordState(), base.whenAndHow(), base
                .whenAndHowUnknown(), base.measures(), base.measuresOther(), base.remedy(), base.contact(),
                base
                        .update(),
                base.notLeakedHow());
    }

    static Facts facts(IncidentKind kind, OfficerContact officer, @Nullable PreviousNotice previous,
            Group... groups) {
        return new Facts(kind, KNOWN_AT, null, List.of(groups), false, false, "재단법인 데모재단", officer, previous);
    }

    static PreviousNotice previous(NoticeKind kind, @Nullable IncidentNoticeAnswers answers) {
        return new PreviousNotice(kind, Instant.parse("2026-03-17T01:00:00Z"), answers);
    }

    /** 경로마다 날짜가 달라 앞서 알린 날짜를 적을 수 없는 통지. */
    static PreviousNotice undated(NoticeKind kind, @Nullable IncidentNoticeAnswers answers) {
        return new PreviousNotice(kind, null, answers);
    }

    /** 유출 가능성을 알게 된 다음 날 유출을 확인한 사고. */
    static Facts confirmed(Facts base) {
        return new Facts(base.incidentKind(), base.knownAt(), Instant.parse("2026-03-18T02:00:00Z"), base.groups(), base
                .reported(), base.intrusionReported(), base.processorName(), base.officer(), base.previous());
    }

    static DraftText generate(Facts facts, NoticeKind kind, @Nullable NoticePurpose purpose,
            IncidentNoticeAnswers answers, String variant, Locale locale) {
        boolean english = Locale.ENGLISH.equals(locale);
        return new IncidentNoticeDraftGenerator(createMessages()).generate(facts, new Request(kind, purpose, answers,
                variant, locale, english ? "Demo Foundation" : "데모재단", english));
    }
}
