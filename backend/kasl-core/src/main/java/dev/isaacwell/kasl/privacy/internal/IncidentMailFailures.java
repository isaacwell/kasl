package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.mail.MailBatchFailures;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.privacy.DataSubjects;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel.NoticeRecipient;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 유출 통지의 이메일을 끝내 전송하지 못한 사람 찾기. 받지 못한 정보주체에게는 다른 방법으로 알려야 하므로(개인정보 보호법 제34조 ①) 누구인지 관리자에게 보인다.
 *
 * <p>
 * 이 목적으로 따로 보관하는 것은 없다. 통지를 받기로 한 기록의 지금 이메일({@link IncidentNoticeChannel#recipients})을 발송 대기의 결과와 맞춰 본다. 그래서 발송 대기의 행을
 * 지운 뒤에는({@link MailOutbox#RETENTION}) 알 수 없고, 탈퇴·파기·삭제로 기록이 없어진 사람은 수만 알 수 있다.
 */
public class IncidentMailFailures {

    /** 한 사람의 기록이 많을 때 보이는 기록 수. */
    static final int RECORDS_PER_PERSON = 20;

    private final PrivacyIncidents incidents;

    private final IncidentNoticeDraftRepository repository;

    private final Supplier<List<IncidentNoticeChannel>> channels;

    private final MailOutbox outbox;

    private final DataSubjects subjects;

    /**
     * @param incidents
     *            유출 사고
     * @param repository
     *            통지의 메일 묶음
     * @param channels
     *            메일 통지 경로(켠 모듈의 것)
     * @param outbox
     *            발송 대기
     * @param subjects
     *            기록의 이름과 날짜
     */
    public IncidentMailFailures(PrivacyIncidents incidents, IncidentNoticeDraftRepository repository,
            Supplier<List<IncidentNoticeChannel>> channels, MailOutbox outbox, DataSubjects subjects) {
        this.incidents = incidents;
        this.repository = repository;
        this.channels = channels;
        this.outbox = outbox;
        this.subjects = subjects;
    }

    /**
     * 그 통지의 이메일을 끝내 전송하지 못한 사람(한 이메일이 한 사람).
     *
     * @throws NotFoundException
     *             그 사고의 이메일 통지가 아닐 때(404)
     */
    public FailedRecipients find(long incidentId, long noticeId, PageRequestParams page) {
        PrivacyIncident.Notice notice = incidents.find(incidentId)
                .orElseThrow(NotFoundException::new)
                .notices()
                .stream()
                .filter(candidate -> candidate.id() == noticeId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        long batchId = repository.findMailBatch(noticeId)
                .orElseThrow(NotFoundException::new);
        Map<String, List<NoticeRecipient>> people = channels.get()
                .stream()
                .filter(channel -> channel.key()
                        .equals(notice.channel()))
                .flatMap(channel -> channel.recipients(noticeId)
                        .stream())
                .collect(Collectors.groupingBy(recipient -> recipient.email()
                        .toLowerCase(Locale.ROOT), TreeMap::new, Collectors.toList()));
        MailBatchFailures failures = outbox.batchFailures(batchId, people.keySet());
        List<String> shown = new ArrayList<>(failures.failed());
        if (failures.unmatched() > 0) {
            // 통지한 뒤에 이메일을 바꾼 사람은 받았는지 가릴 수 없다. 찾지 못한 실패가 있을 때만 함께 보인다
            shown.addAll(failures.unknown());
        }
        shown.sort(Comparator.comparing((String email) -> failures.unknown()
                .contains(email))
                .thenComparing(Comparator.naturalOrder()));
        List<String> onPage = shown.stream()
                .skip(page.offset())
                .limit(page.size())
                .toList();
        Map<String, DataSubjectCandidate> described = describe(onPage.stream()
                .flatMap(email -> records(people, email).stream())
                .toList());
        List<FailedRecipient> items = onPage.stream()
                .map(email -> {
                    List<NoticeRecipient> all = people.getOrDefault(email, List.of());
                    return new FailedRecipient(all.getFirst()
                            .email(),
                            failures.unknown()
                                    .contains(email),
                            all.size(), records(people, email).stream()
                                    .map(recipient -> toRecord(recipient, described.get(ref(recipient))))
                                    .toList());
                })
                .toList();
        return new FailedRecipients(failures.forgotten(), failures.unmatched(), PageResponse.of(items, page, shown
                .size()));
    }

    private static List<NoticeRecipient> records(Map<String, List<NoticeRecipient>> people, String email) {
        return people.getOrDefault(email, List.of())
                .stream()
                .limit(RECORDS_PER_PERSON)
                .toList();
    }

    private Map<String, DataSubjectCandidate> describe(List<NoticeRecipient> recipients) {
        Map<String, DataSubjectCandidate> described = new HashMap<>();
        recipients.stream()
                .collect(Collectors.groupingBy(NoticeRecipient::type, Collectors.mapping(NoticeRecipient::id, Collectors
                        .toList())))
                .forEach((type, ids) -> subjects.find(type)
                        .ifPresent(kind -> subjects.describe(kind, ids)
                                .forEach(candidate -> described.put(kind.ref(candidate.id()), candidate))));
        return described;
    }

    private static String ref(NoticeRecipient recipient) {
        return recipient.type() + ":" + recipient.id();
    }

    private static FailedRecord toRecord(NoticeRecipient recipient, @Nullable DataSubjectCandidate described) {
        return described == null
                ? new FailedRecord(ref(recipient), recipient.type(), recipient.id(), null, null, null)
                : new FailedRecord(ref(recipient), recipient.type(), recipient.id(), described.label(), described
                        .date(), described.parent());
    }

    /**
     * 전송하지 못한 사람들.
     *
     * @param forgotten
     *            발송 대기의 행을 지워 누구에게 전송하지 못했는지 이제 알 수 없는지
     * @param unmatched
     *            전송하지 못했지만 받을 사람을 찾을 수 없는 이메일의 수(탈퇴·파기·삭제했거나 이메일을 바꾼 사람의 것)
     * @param people
     *            사람들
     */
    public record FailedRecipients(boolean forgotten, int unmatched, PageResponse<FailedRecipient> people) {
    }

    /**
     * 전송하지 못한 사람 하나.
     *
     * @param email
     *            지금 이메일
     * @param addressChanged
     *            통지한 뒤에 이메일이 바뀌어, 이 사람에게 전송하지 못했는지 알 수 없는지
     * @param recordCount
     *            이 사람의 기록 수
     * @param records
     *            이 사람의 기록(20개까지)
     */
    public record FailedRecipient(String email, boolean addressChanged, int recordCount, List<FailedRecord> records) {

        /** 기록에 이메일이 남지 않게 한다. */
        @Override
        public String toString() {
            return "FailedRecipient[records=" + records + "]";
        }
    }

    /**
     * 통지를 받기로 한 기록.
     *
     * @param ref
     *            정보주체 참조({@code member:42})
     * @param type
     *            종류
     * @param id
     *            기록 id
     * @param label
     *            알아볼 이름(닉네임, 폼 이름 등)
     * @param date
     *            가입·제출·작성한 날
     * @param parent
     *            기록이 속한 묶음의 키(폼 제출이면 폼의 키). 화면이 관리 화면의 주소를 만든다
     */
    public record FailedRecord(String ref, String type, long id, @Nullable String label, @Nullable LocalDate date,
            @Nullable String parent) {
    }
}
