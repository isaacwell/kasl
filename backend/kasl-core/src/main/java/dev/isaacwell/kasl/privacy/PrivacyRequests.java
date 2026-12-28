package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.PrivacyInputs.optionalText;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.require;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.requirePastDate;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.requireText;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.exposure.ExposureDetector;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Channel;
import dev.isaacwell.kasl.privacy.PrivacyRequest.ContentResult;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Kind;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Outcome;
import dev.isaacwell.kasl.privacy.PrivacyRequest.RefusalBasis;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Relation;
import dev.isaacwell.kasl.privacy.PrivacyRequest.RepresentativeProof;
import dev.isaacwell.kasl.privacy.PrivacyRequest.WithdrawnChoice;
import dev.isaacwell.kasl.privacy.internal.HoldLinkedRow;
import dev.isaacwell.kasl.privacy.internal.PrivacyAuditAction;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestRepository.RequestValues;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestRepository;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.security.KeyedHasher;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 정보주체 요구 기록 (개인정보 보호법 제35~38조).
 *
 * <p>
 * 회원이 아닌 사람이 했거나 전화·메일·서면·방문으로 온 열람·정정·삭제·처리정지·동의 철회 요구를 "접수 → 본인 확인 → 결정 → 통지"로 적는다. 받은 날부터 10일 기한을 세어 점검 알림을 띄운다. 자동
 * 삭제 보류 대상 본인의 열람 요구도 같은 기록이다: 보류가 이어진 요구는 결정·통지를 최고관리자만 하고, "정보가 없다"로 답하지 못한다. 보류 정보 자체는 이 영역이 모른다(
 * {@link PrivacyHoldLinks}로 묻는다).
 *
 * <p>
 * 요구한 사람의 이름·연락처 원문은 결과를 알릴 때까지만 둔다. 다음 요구와 이의는 원문 없이 키 있는 해시로 잇는다.
 */
@ModuleApi
public class PrivacyRequests {

    /** 보류 화면에서 답한 날을 적어 종결한 요구의 통지 방법 값. */
    public static final String HOLD_NOTICE_METHOD = "retention-hold";

    private final PrivacyRequestRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate transaction;

    private final Supplier<PrivacyHoldLinks> holds;

    private final KeyedHasher requesterHasher;

    private final Clock clock;

    private final ExposureDetector exposureDetector;

    /** 처리를 마친 기록을 두는 기간: 사이트가 고른 값 ({@code kasl.legal.records-retention-years}). */
    private final Period retention;

    private final Supplier<List<WithdrawnContent>> withdrawnContents;

    private final DataSubjects subjects;

    private final ProvisionLedger ledger;

    /**
     * @param repository
     *            요구의 저장소
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param transaction
     *            트랜잭션
     * @param holds
     *            보류에 묻는 자리. 쓸 때마다 꺼낸다
     * @param requesterHasher
     *            요구한 사람의 키 있는 해시
     * @param retention
     *            처리를 마친 기록을 두는 기간(사이트가 고른 값)
     * @param clock
     *            현재 시각의 출처
     * @param withdrawnContents
     *            탈퇴한 회원이 남긴 글을 지우는 기능들. 회원 모듈이 없으면 비어 있다. 쓸 때마다 꺼낸다
     * @param subjects
     *            등록된 정보주체 종류(요구의 정보주체 기록)
     * @param ledger
     *            제공 대장(열람 요구의 "제3자 제공 현황")
     */
    public PrivacyRequests(PrivacyRequestRepository repository, AuditLog auditLog, AuditContextProvider contextProvider,
            TransactionTemplate transaction, Supplier<PrivacyHoldLinks> holds, KeyedHasher requesterHasher,
            Period retention, Clock clock, Supplier<List<WithdrawnContent>> withdrawnContents, DataSubjects subjects,
            ProvisionLedger ledger) {
        this.withdrawnContents = withdrawnContents;
        this.subjects = subjects;
        this.ledger = ledger;
        this.repository = repository;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.transaction = transaction;
        this.holds = holds;
        this.requesterHasher = requesterHasher;
        this.retention = retention;
        this.clock = clock;
        this.exposureDetector = new ExposureDetector(clock);
    }

    /** 처리를 마친 기록을 두는 해 수: 사이트가 고른 값. 화면이 자동 파기까지의 기간을 보인다. */
    public int retentionYears() {
        return retention.getYears();
    }

    /** 오늘(한국 날짜). */
    public LocalDate today() {
        return KstTime.today(clock);
    }

    // ---- 조회 ----

    /**
     * 요구 하나. {@link PrivacyRequest#holdId()}는 저장된 값이 아니라 지금 이 요구를 묶는 보류다({@link #withCurrentHolds}).
     */
    public Optional<PrivacyRequest> find(long id) {
        return repository.find(id)
                .map(request -> withCurrentHolds(List.of(request)).get(0));
    }

    /**
     * 요구마다 지금 묶는 보류를 채운다. 있으면 최고관리자만 처리한다.
     *
     * <ol>
     * <li>접수하거나 보류 화면에서 이은 보류가 살아 있으면 그 보류
     * <li>아니면 요구의 회원에게 걸린 살아 있는 보류
     * <li>둘 다 없으면 없음. 이은 보류가 끝났으면 담당자가 처리한다
     * </ol>
     *
     * <p>
     * 저장한 연결만 보면 홈페이지로 받은 요구, 나중에 회원을 이은 요구, 요구 뒤에 걸린 보류를 놓친다. 잇는 자리마다 다시 적는 대신 읽을 때 정해 빠뜨릴 자리를 없앤다.
     */
    private List<PrivacyRequest> withCurrentHolds(List<PrivacyRequest> requests) {
        if (requests.isEmpty()) {
            return requests;
        }
        PrivacyHoldLinks links = holds.get();
        Set<Long> active = links.active(requests.stream()
                .map(PrivacyRequest::holdId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        Map<Long, Long> members = new HashMap<>(repository.linkedMembers(requests.stream()
                .map(PrivacyRequest::id)
                .toList(), MEMBER_TYPE));
        for (PrivacyRequest request : requests) {
            Long member = memberOf(request.subjectRef());
            if (member != null) {
                members.put(request.id(), member);
            }
        }
        Map<Long, Long> memberHolds = links.memberHolds(Set.copyOf(members.values()));
        return requests.stream()
                .map(request -> {
                    Long stored = request.holdId();
                    if (stored != null && active.contains(stored)) {
                        return request;
                    }
                    Long member = members.get(request.id());
                    return request.withHoldId(member == null ? null : memberHolds.get(member));
                })
                .toList();
    }

    private static @Nullable Long memberOf(@Nullable String ref) {
        if (ref == null || !ref.startsWith(MEMBER_TYPE + ":")) {
            return null;
        }
        return DataSubjects.parse(ref, "subjectRefs")
                .id();
    }

    /**
     * 목록(받은 날 최근 것부터).
     *
     * @param open
     *            참이면 종결하지 않은 것만, 거짓이면 종결한 것만, {@code null}이면 모두
     */
    public List<PrivacyRequest> list(@Nullable Boolean open, long offset, int limit) {
        return withCurrentHolds(repository.list(open, offset, limit));
    }

    /** 그때부터 받아 적은 요구의 수(대시보드의 "이번 주"). */
    public long receivedSince(Instant since) {
        return repository.countCreatedSince(since);
    }

    /** 목록의 전체 수. */
    public long count(@Nullable Boolean open) {
        return repository.count(open);
    }

    /** 그 정보주체의 요구(최근 것부터). 상세끼리 잇는 링크에 쓴다. */
    public List<PrivacyRequest> ofSubject(String subjectRef) {
        return withCurrentHolds(repository.ofSubject(subjectRef));
    }

    /** 그 요구의 정보주체 기록(참조 순서). */
    public List<String> subjectRefsOf(long id) {
        return repository.subjectRefs(id);
    }

    /**
     * 그 요구의 "제3자 제공 현황" (시행령 제41조 ① 2호·4호): 요구에 고른 정보주체 기록에 이어진 "보임" 행(이용 구분으로 나눔)과, 원본 명단에서 확인해야 하는 사이트 기록 밖의 사람 "보임"
     * 행. 숨김 행은 건수도 주지 않는다. 원본 확인 결과는 {@link #unlistedChecksOf(long)}.
     */
    public AccessView accessView(long id) {
        PrivacyRequest request = find(id).orElseThrow(NotFoundException::new);
        List<String> refs = new ArrayList<>(repository.subjectRefs(id));
        String main = request.subjectRef();
        if (main != null && !refs.contains(main)) {
            refs.add(main);
        }
        return new AccessView(ledger.accessProvisionsOf(refs), ledger.shownUnlisted(), ledger
                .shownOutsideContinuous());
    }

    /** 결정 때 적은 계속 제공 목록 항목의 원본 확인 결과. */
    public List<RecipientCheckRecord> recipientChecksOf(long id) {
        return repository.recipientChecks(id);
    }

    /** 결정 때 적은 원본 명단 확인 결과. */
    public List<UnlistedCheckRecord> unlistedChecksOf(long id) {
        return repository.unlistedChecks(id);
    }

    /**
     * 그 보류들에 이어진 요구(받은 날 순서). 접수하거나 보류 화면에서 이은 것(저장된 연결)과, 지금 그 보류가 묶는 요구({@link #withCurrentHolds})다. 요구를 받은 뒤에 걸린 보류도
     * 요구 화면과 같은 말을 하게 한다. 돌려주는 {@link PrivacyRequest#holdId()}는 물은 보류다.
     */
    public List<PrivacyRequest> ofHolds(List<Long> holdIds) {
        if (holdIds.isEmpty()) {
            return List.of();
        }
        List<PrivacyRequest> found = new ArrayList<>(repository.ofHolds(holdIds));
        Set<Long> members = Set.copyOf(holds.get()
                .heldMembers(holdIds)
                .values());
        if (members.isEmpty()) {
            return found;
        }
        Set<Long> asked = Set.copyOf(holdIds);
        withCurrentHolds(repository.ofMembers(members, MEMBER_TYPE)).stream()
                .filter(request -> request.holdId() != null && asked.contains(request.holdId()))
                .filter(request -> found.stream()
                        .noneMatch(linked -> linked.id() == request.id() && Objects.equals(linked.holdId(), request
                                .holdId())))
                .toList()
                .forEach(found::add);
        found.sort(Comparator.comparing(PrivacyRequest::receivedOn)
                .thenComparingLong(PrivacyRequest::id));
        return found;
    }

    // ---- 접수와 고치기 ----

    /**
     * 요구를 접수한다. 회원의 요구이면 그 회원에게 걸린 살아 있는 보류에 잇는다. 감사 로그 {@code privacy.request.register}.
     *
     * @throws InvalidInputException
     *             빠진 값, 앞날(400)
     */
    public PrivacyRequest register(RequestForm requested) {
        SubjectChoice choice = checkSubjects(requested, List.of());
        RequestForm form = choice.form();
        RequestValues checked = check(form);
        refuseNewIdNumbers(checked.identityCheck(), checked.representativeProofNote(), null);
        boolean withdrawn = checkWithdrawn(form, checked);
        AuditActor actor = contextProvider.current()
                .actor();
        Long memberId = form.memberId();
        Long holdId = memberId == null
                ? null
                : holds.get()
                        .memberHold(memberId);
        Long id = transaction.execute(status -> {
            long created = repository.insert(checked, dueOn(checked.receivedOn()), holdId, PrivacyInputs.adminId(
                    actor), repository.recorderName(actor), clock.instant());
            if (withdrawn) {
                repository.markWithdrawn(created, true);
            }
            repository.replaceSubjects(created, choice.refs());
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_REGISTER)
                    .target(PrivacyFeature.REQUEST_TYPE, created)
                    .subjectRef(auditRefs(checked.subjectRef(), choice.refs()))
                    .detail("received_on", checked.receivedOn()
                            .toString())
                    .detail("channel", checked.channel()
                            .name())
                    .detail("kinds", checked.kinds()
                            .stream()
                            .map(Enum::name)
                            .toList())
                    .detail("relation", checked.relation()
                            .name())
                    .detail("representative_proof", proofName(checked.representativeProof()))
                    .detail("hold_linked", holdId != null)
                    .detail("withdrawn_content", withdrawn)
                    .build());
            return created;
        });
        return find(require(id, "id")).orElseThrow();
    }

    /**
     * 종결 전의 요구를 고친다. 받은 날을 바꾸면 기한도 다시 센다. 감사 로그 {@code privacy.request.update}.
     *
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않거나, 보류에 이어졌는데 최고관리자가 아닐 때(409). 받은 날이 기한을 정하므로 결정과 같이 다룬다
     */
    public PrivacyRequest update(long id, RequestForm requested, long version, boolean superAdmin) {
        PrivacyRequest existing = lockable(id, superAdmin);
        List<String> stored = repository.subjectRefs(id);
        String main = existing.subjectRef();
        List<String> linked = new ArrayList<>(stored);
        if (main != null) {
            linked.add(main);
        }
        SubjectChoice choice = checkSubjects(requested, linked);
        RequestForm form = choice.form();
        RequestValues checked = keepMainSubject(keepActionNote(check(form), existing), requested, choice, main);
        refuseNewIdNumbers(checked.identityCheck(), checked.representativeProofNote(), existing);
        // 보류한 게시물은 정보주체의 종류가 아니다. 요구의 대상({@code subject_ref})으로 남아 있으면 기록 목록에는 넣지 않는다
        List<String> refs = choice.refs()
                .stream()
                .filter(ref -> stored.contains(ref) || !ref.equals(checked.subjectRef()) || registered(ref))
                .toList();
        if (existing.outcome() != null && existing.outcome() != Outcome.WITHDRAWN) {
            // 결정한 뒤에 고쳐도 결정 전의 조건(본인 확인 방법, 대리권을 확인한 서류)이 남아 있어야 한다.
            // "거둬들임"으로 정한 요구는 처음부터 비어 있을 수 있다(확인하기 전에 거둬들임)
            if (checked.identityCheck() == null) {
                throw InvalidInputException.of("identityCheck", "kasl.privacy.error.identityCheck-decided");
            }
            requireProof(checked.relation(), checked.representativeProof());
        }
        boolean withdrawn = checkWithdrawn(form, checked);
        PrivacyRequest.WithdrawnRecord before = existing.withdrawn();
        if (before != null && before.choice() != null && !withdrawn) {
            throw new ConflictException("kasl.privacy.error.withdrawn-decided");
        }
        AuditActor actor = contextProvider.current()
                .actor();
        transaction.executeWithoutResult(status -> {
            int updated = repository.update(id, version, checked, dueOn(checked.receivedOn()), repository
                    .recorderName(actor), clock.instant());
            if (updated == 0) {
                throw new ConflictException();
            }
            repository.markWithdrawn(id, withdrawn);
            repository.replaceSubjects(id, refs);
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_UPDATE)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .subjectRef(auditRefs(checked.subjectRef(), choice.refs()))
                    .detail("received_on", checked.receivedOn()
                            .toString())
                    .detail("identity_recorded", checked.identityCheck() != null)
                    .detail("relation", checked.relation()
                            .name())
                    .detail("representative_proof", proofName(checked.representativeProof()))
                    .detail("action_recorded", checked.actionNote() != null)
                    .detail("action_replaced", replaced(existing.actionNote(), checked.actionNote()))
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 열람을 연기하고 그 사유와 이의제기 방법을 알린 날을 적는다 (제35조 ③ 후단, 시행령 제42조 ②). 연기 중에는 날짜 기한이 없다("지체 없이"). 감사 로그
     * {@code privacy.request.defer}.
     *
     * @throws ConflictException
     *             열람 요구가 아니거나 종결했거나, 보류에 이어졌는데 최고관리자가 아닐 때(409)
     */
    public PrivacyRequest defer(long id, Deferral deferral, long version, boolean superAdmin) {
        PrivacyRequest existing = lockable(id, superAdmin);
        if (!existing.kinds()
                .contains(Kind.ACCESS)) {
            throw new ConflictException("kasl.privacy.error.defer-access-only");
        }
        String reason = requireText(deferral.reason(), "deferredReason", 500);
        LocalDate notifiedOn = requirePastDate(deferral.notifiedOn(), "deferredNotifiedOn", today());
        if (notifiedOn.isBefore(existing.receivedOn())) {
            throw InvalidInputException.of("deferredNotifiedOn", "kasl.privacy.error.deferredNotifiedOn");
        }
        String objection = requireText(deferral.objectionMethod(), "objectionMethod", 500);
        transaction.executeWithoutResult(status -> {
            int updated = repository.defer(id, version, reason, notifiedOn, objection, actorName(), clock.instant());
            if (updated == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_DEFER)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .subjectRef(existing.subjectRef())
                    .detail("notified_on", notifiedOn.toString())
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 결과를 정한다. 본인·대리인 확인 방법이 먼저 있어야 하고(시행령 제46조 ①), 대리인의 요구이면 대리권을 확인한 서류의 종류도 있어야 한다(시행령 제45조 ②). 결과가 "거둬들임"이면 둘 다 비워도
     * 된다: 다른 사람에게 개인정보를 주지 않았음을 보일 확인 기록의 목적이 없고, 서류를 내기 전에 그만둔 사람에게 받을 수 없으며, 받지 않은 서류를 더 요구하지 않는다(표준 개인정보 보호지침 제34조).
     * 대신 거둬들인 경로와 사유(처리 메모)가 꼭 있다(다른 사람이 본인인 척 거둬들였는지 볼 수 있게). 거절·일부 제한은 근거와 이의제기 방법이 꼭 있다(제35조 ④, 제37조 ④, 제38조 ⑤).
     * 공공기관 전용 근거는 고를 수 없다(공공기관은 KASL의 지원 대상이 아니다). 감사 로그 {@code privacy.request.decide}(확인 방법은 적었는지만).
     *
     * @throws InvalidInputException
     *             확인 방법·근거·이의제기 방법이 없거나 맞지 않을 때(400)
     * @throws ConflictException
     *             종결했거나, 보류에 이어졌는데 최고관리자가 아니거나 "정보 없음"일 때(409)
     */
    public PrivacyRequest decide(long id, Decision decision, long version, boolean superAdmin) {
        PrivacyRequest existing = lockable(id, superAdmin);
        if (decision.outcome() == Outcome.UNVERIFIED) {
            // 확인되지 않아 닫는 결과는 확인 요청의 기록과 통지를 함께 받는 따로 된 동작으로만 정한다
            throw InvalidInputException.of("outcome", "kasl.privacy.error.outcome-unverified");
        }
        String identity = optionalText(decision.identityCheck(), "identityCheck", 500);
        if (identity == null && decision.outcome() != Outcome.WITHDRAWN) {
            // 거둬들임은 확인 없이 정할 수 있어, 비워 보낸 것을 비운 대로 적는다
            identity = existing.identityCheck();
        }
        // 확인한 서류도 같다: 거둬들임이면 비워 보낸 것을 비운 대로 적는다(위임받은 대리인은 위임장으로 정해진다)
        ProofValues proof = decision.representativeProof() == null && decision.outcome() != Outcome.WITHDRAWN
                ? checkProof(existing.relation(), existing.representativeProof(), existing.representativeProofNote())
                : checkProof(existing.relation(), decision.representativeProof(), decision.representativeProofNote());
        refuseNewIdNumbers(identity, proof.note(), existing);
        // 탈퇴 회원 글의 결정은 결과를 보내지 않는다(고른 처리에서 정해진다): 거둬들임이 아니면 확인이 있어야 한다
        boolean confirms = decision.outcome() != Outcome.WITHDRAWN;
        if (confirms) {
            if (identity == null) {
                throw InvalidInputException.of("identityCheck", "kasl.privacy.error.identityCheck");
            }
            requireProof(existing.relation(), proof.proof());
        }
        if (existing.withdrawn() != null && confirms) {
            return decideWithdrawn(existing, require(identity, "identityCheck"), proof, decision, version);
        }
        RefusalBasis requested = decision.refusalBasis();
        if (requested != null && !requested.selectable()) {
            throw InvalidInputException.of("refusalBasis", "kasl.privacy.error.refusal-kind");
        }
        Outcome outcome = require(decision.outcome(), "outcome");
        if (outcome == Outcome.NO_DATA && existing.holdId() != null) {
            throw new ConflictException("kasl.privacy.error.no-data-held");
        }
        if (outcome == Outcome.PARTIAL && !existing.kinds()
                .contains(Kind.ACCESS)) {
            throw InvalidInputException.of("outcome", "kasl.privacy.error.partial-access-only");
        }
        RefusalBasis basis = null;
        String refusalNote = optionalText(decision.refusalNote(), "refusalNote", 500);
        String objection = optionalText(decision.objectionMethod(), "objectionMethod", 500);
        if (outcome == Outcome.PARTIAL || outcome == Outcome.REFUSED) {
            basis = require(decision.refusalBasis(), "refusalBasis");
            if (basis.publicOnly()) {
                throw InvalidInputException.of("refusalBasis", "kasl.privacy.error.refusal-public-only");
            }
            RefusalBasis chosen = basis;
            if (existing.kinds()
                    .stream()
                    .noneMatch(kind -> chosen.kinds()
                            .contains(kind))) {
                throw InvalidInputException.of("refusalBasis", "kasl.privacy.error.refusal-kind");
            }
            if (basis == RefusalBasis.OTHER_LAW && refusalNote == null) {
                throw InvalidInputException.of("refusalNote", "kasl.privacy.error.refusalNote");
            }
            if (objection == null) {
                objection = existing.objectionMethod();
            }
            if (objection == null) {
                throw InvalidInputException.of("objectionMethod", "kasl.privacy.error.objectionMethod");
            }
        } else {
            refusalNote = null;
        }
        String action = optionalText(decision.actionNote(), "actionNote", 500);
        if (outcome == Outcome.WITHDRAWN && action == null) {
            // 확인 없이 닫을 수 있는 결과라 다른 사람이 본인인 척 거둬들였는지 나중에 볼 수 있게 경로와 사유를 꼭 남긴다
            throw InvalidInputException.of("actionNote", "kasl.privacy.error.actionNote-withdrawn");
        }
        List<UnlistedCheck> checks = checkUnlisted(existing, outcome, decision.unlistedChecks());
        List<RecipientCheck> recipientChecks = checkRecipients(existing, outcome, decision.recipientChecks());
        String checkedIdentity = identity;
        RefusalBasis checkedBasis = basis;
        String checkedNote = refusalNote;
        String checkedObjection = objection == null ? existing.objectionMethod() : objection;
        transaction.executeWithoutResult(status -> {
            String name = actorName();
            Instant now = clock.instant();
            int updated = repository.decide(id, version, checkedIdentity, proof.proof(), proof.note(), outcome,
                    checkedBasis, checkedNote, checkedObjection, action, name, now);
            if (updated == 0) {
                throw new ConflictException();
            }
            repository.replaceUnlistedChecks(id, checks, name, now);
            repository.replaceRecipientChecks(id, recipientChecks, name, now);
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_DECIDE)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .subjectRef(existing.subjectRef())
                    .detail("unlisted_checks", checks.stream()
                            .map(check -> check.provisionId() + ":"
                                    + (Boolean.TRUE.equals(check.included()) ? "included" : "not-included"))
                            .toList())
                    .detail("recipient_checks", recipientChecks.stream()
                            .map(check -> check.recipientId() + ":"
                                    + (Boolean.TRUE.equals(check.included()) ? "included" : "not-included"))
                            .toList())
                    .detail("outcome", outcome.name())
                    .detail("refusal_basis", checkedBasis == null ? null : checkedBasis.name())
                    .detail("identity_recorded", checkedIdentity != null)
                    .detail("representative_proof", proofName(proof.proof()))
                    .detail("action_recorded", action != null)
                    .detail("action_replaced", replaced(existing.actionNote(), action))
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 결과를 알린 날과 방법을 적어 종결한다. 요구한 사람의 이름·연락처 원문을 같은 트랜잭션에서 비운다(해시는 남는다). 감사 로그 {@code privacy.request.notify}.
     *
     * @throws ConflictException
     *             결과를 정하지 않았거나 종결했거나, 보류에 이어졌는데 최고관리자가 아닐 때(409)
     */
    public PrivacyRequest notify(long id, Notice notice, long version, boolean superAdmin) {
        PrivacyRequest existing = lockable(id, superAdmin);
        if (existing.outcome() == null) {
            throw new ConflictException("kasl.privacy.error.undecided");
        }
        LocalDate notifiedOn = requirePastDate(notice.notifiedOn(), "notifiedOn", today());
        if (notifiedOn.isBefore(existing.receivedOn())) {
            throw InvalidInputException.of("notifiedOn", "kasl.privacy.error.notifiedOn");
        }
        String method = requireText(notice.method(), "noticeMethod", 200);
        transaction.executeWithoutResult(status -> {
            int updated = repository.close(id, version, notifiedOn, method, actorName(), clock
                    .instant());
            if (updated == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_NOTIFY)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .subjectRef(existing.subjectRef())
                    .detail("notified_on", notifiedOn.toString())
                    .detail("late", notifiedOn.isAfter(existing.dueOn()) && existing.deferredReason() == null)
                    .build());
        });
        return find(id).orElseThrow();
    }

    /** 본인(대리인) 확인을 요청한 기록의 최대 수. KASL 값이지 법정 값이 아니다. */
    public static final int VERIFICATION_REQUESTS_MAX = 10;

    /** 확인을 요청한 방법 하나의 길이. */
    public static final int VERIFICATION_METHOD_MAX = 200;

    /**
     * 본인(대리인) 확인이 되지 않아 처리하지 못한 것으로 닫는다. 거절이 아니다: 거절 근거를 고르지 않고 근거는 시행령 제46조 ①(대리인이면 제45조 ②도)로 정해져 있다. 확인을 요청한 기록(날짜,
     * 연락 경로, 요청한 확인 방법. 하나 이상), 확인되지 않은 까닭, 이의제기 방법, 지금 닫는 까닭, 결과를 알린 날과 방법이 꼭 있고, 수집 때 받지 않은 서류를 내지 않았다는 이유로 닫지 않는다는
     * 안내를 읽었다는 표시가 있어야 한다(표준 개인정보 보호지침 제34조 ①②). 한 번에 종결하고 이름·연락처 원문을 비운다. 기다리는 기간이나 재요청 횟수는 법에 없어 코드로 정하지 않는다: 언제 닫을지는
     * 관리자가 정하고 까닭을 적는다. 같은 사람이 다시 요구하는 것은 막지 않는다. 감사 로그 {@code privacy.request.close-unverified}(까닭, 요청한 날과 경로, 알린 날.
     * 요청한 방법의 글과 이름·연락처는 넣지 않는다).
     *
     * @throws InvalidInputException
     *             빠졌거나 맞지 않는 값(400)
     * @throws ConflictException
     *             종결했거나 결과를 정했거나, 본인의 요구인데 본인 확인 방법을 적었거나, 보류에 이어졌는데 최고관리자가 아니거나, 버전이 맞지 않을 때(409)
     */
    public PrivacyRequest closeUnverified(long id, UnverifiedClosing closing, long version, boolean superAdmin) {
        PrivacyRequest existing = lockable(id, superAdmin);
        if (existing.outcome() != null) {
            throw new ConflictException("kasl.privacy.error.unverified-decided");
        }
        if (existing.relation() == Relation.SELF && existing.identityCheck() != null) {
            throw new ConflictException("kasl.privacy.error.unverified-identity-recorded");
        }
        LocalDate today = today();
        List<VerificationEntry> given = closing.verificationRequests() == null
                ? List.of()
                : closing.verificationRequests();
        if (given.isEmpty()) {
            throw InvalidInputException.of("verificationRequests", "kasl.privacy.error.verificationRequests");
        }
        if (given.size() > VERIFICATION_REQUESTS_MAX) {
            throw InvalidInputException.of("verificationRequests", "kasl.privacy.error.verificationRequests-limit",
                    VERIFICATION_REQUESTS_MAX);
        }
        List<PrivacyRequest.VerificationRequest> requests = new ArrayList<>();
        LocalDate latest = existing.receivedOn();
        for (int index = 0; index < given.size(); index++) {
            VerificationEntry item = given.get(index);
            String prefix = "verificationRequests[" + index + "].";
            LocalDate requestedOn = item.requestedOn();
            if (requestedOn == null || requestedOn.isAfter(today) || requestedOn.isBefore(existing.receivedOn())) {
                throw InvalidInputException.of(prefix + "requestedOn", "kasl.privacy.error.verificationRequestedOn");
            }
            PrivacyRequest.ContactChannel channel = item.channel();
            if (channel == null) {
                throw InvalidInputException.of(prefix + "channel", "kasl.privacy.error.verificationChannel");
            }
            String method = item.method() == null
                    ? null
                    : item.method()
                            .strip();
            if (method == null || method.isEmpty() || method.length() > VERIFICATION_METHOD_MAX) {
                throw InvalidInputException.of(prefix + "method", "kasl.privacy.error.verificationMethod");
            }
            exposureDetector.refuseIdNumber(prefix + "method", method);
            requests.add(new PrivacyRequest.VerificationRequest(requestedOn, channel, method));
            if (requestedOn.isAfter(latest)) {
                latest = requestedOn;
            }
        }
        requests.sort((left, right) -> left.requestedOn()
                .compareTo(right.requestedOn()));
        PrivacyRequest.UnverifiedReason reason = require(closing.reason(), "unverifiedReason");
        String objection = requireText(closing.objectionMethod(), "objectionMethod", 500);
        String note = requireText(closing.closingNote(), "closingNote", 500);
        if (!Boolean.TRUE.equals(closing.acknowledged())) {
            throw InvalidInputException.of("acknowledged", "kasl.privacy.error.acknowledged");
        }
        LocalDate notifiedOn = requirePastDate(closing.notifiedOn(), "notifiedOn", today);
        if (notifiedOn.isBefore(latest)) {
            throw InvalidInputException.of("notifiedOn", "kasl.privacy.error.notifiedOn-unverified");
        }
        String method = requireText(closing.noticeMethod(), "noticeMethod", 200);
        PrivacyRequest.UnverifiedRecord record = new PrivacyRequest.UnverifiedRecord(reason, requests);
        transaction.executeWithoutResult(status -> {
            int updated = repository.closeUnverified(id, version, record, objection, note, notifiedOn, method,
                    actorName(), clock.instant());
            if (updated == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_CLOSE_UNVERIFIED)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .subjectRef(existing.subjectRef())
                    .detail("outcome", Outcome.UNVERIFIED.name())
                    .detail("relation", existing.relation()
                            .name())
                    .detail("reason", reason.name())
                    .detail("verification_requests", requests.stream()
                            .map(item -> item.requestedOn() + ":" + item.channel()
                                    .name())
                            .toList())
                    .detail("acknowledged", true)
                    .detail("notified_on", notifiedOn.toString())
                    .detail("late", notifiedOn.isAfter(existing.dueOn()) && existing.deferredReason() == null)
                    .build());
        });
        return find(id).orElseThrow();
    }

    // ---- 정보주체 기록과 제3자 제공 현황 ----

    /**
     * 요구의 정보주체 기록을 검사한다. 새로 고른 기록은 등록된 종류이고 지금 있어야 한다. 이미 이어진 기록은 다시 묻지 않는다: 자동 삭제 보류에서 만든 요구의 대상은 게시물이거나 파기된 회원일 수
     * 있는데, 화면이 그대로 돌려보낸 대상을 거부하면 접수 내용을 고칠 수 없다. 회원 기록은 하나까지이고 {@code memberId}가 된다. {@code memberId}만 주면 그 회원을 기록에
     * 넣는다(회원 종류가 등록된 사이트).
     */
    private SubjectChoice checkSubjects(RequestForm form, List<String> linked) {
        List<String> given = form.subjectRefs() == null ? List.of() : form.subjectRefs();
        if (given.size() > PrivacyFeature.REQUEST_MAX_SUBJECTS) {
            throw InvalidInputException.of("subjectRefs", "kasl.privacy.error.request-subjects-limit",
                    PrivacyFeature.REQUEST_MAX_SUBJECTS);
        }
        Set<String> refs = new LinkedHashSet<>();
        for (String ref : given) {
            refs.add(DataSubjects.parse(ref, "subjectRefs")
                    .toString());
        }
        List<String> fresh = refs.stream()
                .filter(ref -> !linked.contains(ref))
                .toList();
        subjects.requireExisting(fresh, "subjectRefs");
        List<Long> members = refs.stream()
                .map(ref -> DataSubjects.parse(ref, "subjectRefs"))
                .filter(ref -> MEMBER_TYPE.equals(ref.type()))
                .map(DataSubjects.Ref::id)
                .toList();
        Long memberId = form.memberId();
        if (members.size() > 1 || (memberId != null && !members.isEmpty() && !members.contains(memberId))) {
            throw InvalidInputException.of("subjectRefs", "kasl.privacy.error.request-subjects-member");
        }
        if (memberId == null && !members.isEmpty()) {
            memberId = members.get(0);
        } else if (memberId != null && members.isEmpty() && subjects.find(MEMBER_TYPE)
                .isPresent()) {
            refs.add(MEMBER_TYPE + ":" + memberId);
        }
        RequestForm resolved = new RequestForm(form.receivedOn(), form.channel(), form.kinds(), form.relation(), form
                .requestDetail(), form.identityCheck(), form.representativeProof(), form.representativeProofNote(),
                memberId, form.requesterName(), form.requesterContact(), form.actionNote(), form.withdrawnContent(),
                List.copyOf(refs));
        return new SubjectChoice(resolved, List.copyOf(refs));
    }

    private boolean registered(String ref) {
        return subjects.find(DataSubjects.parse(ref, "subjectRefs")
                .type())
                .isPresent();
    }

    /**
     * 요구의 대상({@code subject_ref}). 고른 기록에 회원이 있으면 그 회원이고, 없으면 있던 대상을 둔다. 관리자가 고른 목록에서 있던 대상을 뺐으면 비운다.
     */
    private static RequestValues keepMainSubject(RequestValues values, RequestForm requested, SubjectChoice choice,
            @Nullable String main) {
        if (values.subjectRef() != null || main == null) {
            return values;
        }
        boolean removed = requested.subjectRefs() != null && !choice.refs()
                .contains(main);
        if (removed) {
            return values;
        }
        return new RequestValues(values.receivedOn(), values.channel(), values.kinds(), values.relation(), values
                .detail(), values.identityCheck(), values.representativeProof(), values.representativeProofNote(),
                main, values.name(), values.contact(), values.requesterKey(), values.actionNote());
    }

    /**
     * 열람 요구를 결정할 때 사이트 기록 밖의 사람 "보임" 행마다 원본 명단에서 확인한 결과가 꼭 있다. 열람을 거절하거나 거둬들였으면 받지 않는다.
     */
    private List<UnlistedCheck> checkUnlisted(PrivacyRequest existing, Outcome outcome,
            @Nullable List<UnlistedCheck> given) {
        if (!existing.kinds()
                .contains(Kind.ACCESS) || outcome == Outcome.REFUSED || outcome == Outcome.WITHDRAWN) {
            return List.of();
        }
        List<PrivacyProvision> unlisted = ledger.shownUnlisted();
        Map<Long, UnlistedCheck> byId = new LinkedHashMap<>();
        if (given != null) {
            for (UnlistedCheck check : given) {
                if (check == null || check.included() == null) {
                    throw InvalidInputException.of("unlistedChecks", "kasl.privacy.error.unlisted-checks");
                }
                byId.put(check.provisionId(), check);
            }
        }
        List<UnlistedCheck> checks = new ArrayList<>();
        for (PrivacyProvision row : unlisted) {
            UnlistedCheck check = byId.get(row.id());
            if (check == null) {
                throw InvalidInputException.of("unlistedChecks", "kasl.privacy.error.unlisted-checks");
            }
            checks.add(new UnlistedCheck(row.id(), check.included(), row.recipientOrg()));
        }
        return checks;
    }

    /**
     * 열람 요구를 결정할 때 원본에서 확인해야 하는 계속 제공 "보임" 목록 항목(사이트 밖에서 받은 동의, 대상이 기록 밖의 사람)마다 확인 결과가 꼭 있다(대장의 사이트 기록 밖의 사람 행과 같다).
     */
    private List<RecipientCheck> checkRecipients(PrivacyRequest existing, Outcome outcome,
            @Nullable List<RecipientCheck> given) {
        if (!existing.kinds()
                .contains(Kind.ACCESS) || outcome == Outcome.REFUSED || outcome == Outcome.WITHDRAWN) {
            return List.of();
        }
        Map<Long, RecipientCheck> byId = new LinkedHashMap<>();
        if (given != null) {
            for (RecipientCheck check : given) {
                if (check == null || check.included() == null) {
                    throw InvalidInputException.of("recipientChecks", "kasl.privacy.error.unlisted-checks");
                }
                byId.put(check.recipientId(), check);
            }
        }
        List<RecipientCheck> checks = new ArrayList<>();
        for (ProvisionRecipient recipient : ledger.shownOutsideContinuous()) {
            RecipientCheck check = byId.get(recipient.id());
            if (check == null) {
                throw InvalidInputException.of("recipientChecks", "kasl.privacy.error.unlisted-checks");
            }
            checks.add(new RecipientCheck(recipient.id(), check.included(), recipient.name()));
        }
        return checks;
    }

    private static @Nullable String auditRefs(@Nullable String main, List<String> refs) {
        Set<String> all = new LinkedHashSet<>();
        if (main != null) {
            all.add(main);
        }
        all.addAll(refs);
        return all.isEmpty() ? null : String.join(",", all);
    }

    /** 회원 종류의 이름(회원 모듈이 등록한다). 코어는 회원 모듈에 기대지 않으므로 이름만 안다. */
    private static final String MEMBER_TYPE = "member";

    /**
     * 검사를 마친 정보주체 기록.
     *
     * @param form
     *            회원 번호를 맞춘 입력
     * @param refs
     *            저장할 참조
     */
    private record SubjectChoice(RequestForm form, List<String> refs) {
    }

    // ---- 탈퇴 회원이 남긴 글 ----

    /** 한 결정에서 지정할 수 있는 글의 수. */
    public static final int CONTENT_LIMIT = 50;

    /**
     * 탈퇴한 회원이 남긴 글을 지울 수 있는 기능들(등록한 순서). 비어 있으면 이 종류의 요구를 받지 않는다(회원 모듈이 없는 사이트).
     */
    public List<WithdrawnContent> withdrawnTypes() {
        return withdrawnContents.get();
    }

    /**
     * 탈퇴한 회원이 남긴 글 하나와 관리자 삭제의 자동 삭제 보류 답. 회원이 아직 있는 글, 비회원·관리자의 글, 없는 글은 비어 있다.
     *
     * @throws InvalidInputException
     *             모르는 종류(400)
     */
    public Optional<FoundContent> findWithdrawn(String type, long contentId) {
        WithdrawnContent handler = handler(type);
        return handler.find(contentId)
                .map(item -> new FoundContent(handler, item, item.erased()
                        ? AdminPurgeCheck.FREE
                        : handler.eraseCheck(contentId)));
    }

    /**
     * 공개 주소로 탈퇴한 회원이 남긴 글을 찾는다. 사이트 주소({@code https://…})는 떼고 경로와 {@code #} 뒤 조각으로 묻는다.
     */
    public Optional<FoundContent> findWithdrawnByAddress(String address) {
        String path = pathOf(address.strip());
        for (WithdrawnContent handler : withdrawnContents.get()) {
            Optional<Long> contentId = handler.idFromPath(path);
            if (contentId.isPresent()) {
                return findWithdrawn(handler.type(), contentId.get());
            }
        }
        return Optional.empty();
    }

    /** 주소에서 사이트 주소를 뗀 경로(경로가 없으면 {@code /}). */
    static String pathOf(String address) {
        int scheme = address.indexOf("://");
        if (scheme < 0) {
            return address;
        }
        int start = scheme + 3;
        int slash = address.indexOf('/', start);
        int hash = address.indexOf('#', start);
        if (slash < 0 || (hash >= 0 && hash < slash)) {
            return hash < 0 ? "/" : "/" + address.substring(hash);
        }
        return address.substring(slash);
    }

    private WithdrawnContent handler(String type) {
        return withdrawnContents.get()
                .stream()
                .filter(found -> found.type()
                        .equals(type))
                .findFirst()
                .orElseThrow(() -> InvalidInputException.of("contents", "kasl.privacy.error.content-type"));
    }

    private boolean checkWithdrawn(RequestForm form, RequestValues checked) {
        if (!Boolean.TRUE.equals(form.withdrawnContent())) {
            return false;
        }
        if (withdrawnContents.get()
                .isEmpty()) {
            throw InvalidInputException.of("withdrawnContent", "kasl.privacy.error.withdrawn-unavailable");
        }
        if (!checked.kinds()
                .contains(Kind.DELETION)) {
            throw InvalidInputException.of("kinds", "kasl.privacy.error.withdrawn-deletion");
        }
        if (form.memberId() != null) {
            throw InvalidInputException.of("memberId", "kasl.privacy.error.withdrawn-member");
        }
        return true;
    }

    /**
     * 탈퇴 회원 글의 결정: 관리자가 고른 처리(기본값 없음)와 근거·까닭을 받고, 지우는 선택이면 지정한 글을 같은 트랜잭션에서 지운다. 지우면 결과는 "처리함", 지우지 않으면 "거절"이고 까닭과 이의제기
     * 방법을 알린다(제36조 ④, 시행령 제43조 ③). 결정은 한 번만 한다(지운 글은 되돌릴 수 없다).
     */
    private PrivacyRequest decideWithdrawn(PrivacyRequest existing, String identity, ProofValues proof,
            Decision decision, long version) {
        PrivacyRequest.WithdrawnRecord record = require(existing.withdrawn(), "withdrawn");
        if (record.choice() != null) {
            throw new ConflictException("kasl.privacy.error.withdrawn-decided");
        }
        WithdrawnChoice choice = require(decision.withdrawnChoice(), "withdrawnChoice");
        String reason = requireText(decision.withdrawnReason(), "withdrawnReason", 500);
        List<ContentRef> requested = decision.contents();
        List<ContentRef> refs = requested == null
                ? List.of()
                : requested.stream()
                        .distinct()
                        .toList();
        if (refs.size() > CONTENT_LIMIT) {
            throw InvalidInputException.of("contents", "kasl.privacy.error.contents-limit", CONTENT_LIMIT);
        }
        if (choice.erases() && refs.isEmpty()) {
            throw InvalidInputException.of("contents", "kasl.privacy.error.contents");
        }
        List<FoundContent> targets = new ArrayList<>();
        for (ContentRef ref : refs) {
            targets.add(findWithdrawn(ref.type(), ref.id()).orElseThrow(() -> InvalidInputException.of("contents",
                    "kasl.privacy.error.content-not-withdrawn")));
        }
        String objection = optionalText(decision.objectionMethod(), "objectionMethod", 500);
        if (objection == null) {
            objection = existing.objectionMethod();
        }
        if (!choice.erases() && objection == null) {
            throw InvalidInputException.of("objectionMethod", "kasl.privacy.error.objectionMethod");
        }
        String holdReason = optionalText(decision.holdReason(), "holdReason", 500);
        String action = optionalText(decision.actionNote(), "actionNote", 500);
        Outcome outcome = choice.erases() ? Outcome.DONE : Outcome.REFUSED;
        RefusalBasis basis = choice.erases() ? null : RefusalBasis.WITHDRAWN_KEPT;
        String note = choice.erases() ? null : reason;
        String checkedObjection = objection;
        long id = existing.id();
        transaction.executeWithoutResult(status -> {
            Instant now = clock.instant();
            int updated = repository.decide(id, version, identity, proof.proof(), proof.note(), outcome, basis,
                    note, checkedObjection, action, actorName(), now);
            if (updated == 0) {
                throw new ConflictException();
            }
            repository.decideWithdrawn(id, choice, reason, now);
            List<String> results = new ArrayList<>();
            for (FoundContent target : targets) {
                String type = target.handler()
                        .type();
                long contentId = target.item()
                        .id();
                ContentResult result = choice.erases() ? erase(target, holdReason) : ContentResult.KEPT;
                repository.insertContent(id, type, contentId, result);
                results.add(type + ":" + contentId + ":" + result.name());
                if (result != ContentResult.KEPT) {
                    auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_CONTENT_ERASE)
                            .target(type, contentId)
                            .detail("request_id", id)
                            .detail("choice", choice.name())
                            .detail("result", result.name())
                            .detail("hold_reason", target.check() == AdminPurgeCheck.REASON_REQUIRED
                                    ? holdReason
                                    : null)
                            .build());
                }
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_DECIDE)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .subjectRef(existing.subjectRef())
                    .detail("outcome", outcome.name())
                    .detail("refusal_basis", basis == null ? null : basis.name())
                    .detail("representative_proof", proofName(proof.proof()))
                    .detail("action_recorded", action != null)
                    .detail("action_replaced", replaced(existing.actionNote(), action))
                    .detail("withdrawn_choice", choice.name())
                    .detail("contents", results)
                    .build());
        });
        return find(id).orElseThrow();
    }

    private static ContentResult erase(FoundContent target, @Nullable String holdReason) {
        if (target.item()
                .erased()) {
            return ContentResult.ERASED;
        }
        WithdrawnContent.Erasure erasure = target.handler()
                .erase(target.item()
                        .id(), holdReason);
        return erasure == WithdrawnContent.Erasure.HELD ? ContentResult.HELD : ContentResult.ERASED;
    }

    private PrivacyRequest lockable(long id, boolean superAdmin) {
        PrivacyRequest existing = find(id).orElseThrow(NotFoundException::new);
        if (existing.closed()) {
            throw new ConflictException("kasl.privacy.error.closed");
        }
        if (existing.holdId() != null && !superAdmin) {
            throw new SuperAdminRequiredException();
        }
        return existing;
    }

    // ---- 홈페이지 접수와 "요구가 아님" ----

    /**
     * 방문자가 홈페이지의 요구 화면({@code /privacy-request})에서 낸 요구를 받는다 (시행령 제41조 ② 2호·3호, 제43조 ①, 제44조 ①). 제출이 바로 요구 기록이 된다: 받은
     * 날은 오늘(한국 날짜), 경로는 {@link Channel#ONLINE}, 기한은 받은 날부터 10일이다. 본인 확인·정보주체 기록·대리권 서류는 비워 두고 담당자가 확인해 적는다(시행령 제46조).
     * 감사 로그 {@code privacy.request.receive-online}에는 종류, 요구한 사람, 받은 날만 남긴다(이름·연락처·내용은 넣지 않는다).
     *
     * <p>
     * 사람에게 보이지 않는 칸({@code website})에 값이 있으면 자동 등록으로 보고 받은 것처럼 답하되 저장하지 않는다(공개 폼과 같다).
     *
     * @param form
     *            방문자가 낸 값
     * @param recorderName
     *            기록의 "적은 사람" 칸에 넣을 이름(메시지 값 "홈페이지 접수")
     * @throws InvalidInputException
     *             빠졌거나 맞지 않는 값(400). 칸 이름은 화면과 같다
     */
    public OnlineReceipt receiveOnline(OnlineForm form, String recorderName) {
        LocalDate today = today();
        LocalDate dueOn = dueOn(today);
        String website = form.website();
        if (website != null && !website.isBlank()) {
            // 거부하면 칸의 뜻을 알려 주게 된다
            return new OnlineReceipt(null, today, dueOn);
        }
        List<FieldMessage> errors = new ArrayList<>();
        List<Kind> kinds = form.kinds() == null
                ? List.of()
                : List.copyOf(new LinkedHashSet<>(form.kinds()));
        if (kinds.isEmpty()) {
            errors.add(FieldMessage.of("kinds", "kasl.privacy.online.error.kinds"));
        }
        Relation relation = form.relation();
        if (relation == null) {
            errors.add(FieldMessage.of("relation", "kasl.privacy.online.error.relation"));
        }
        String detail = onlineText(form.requestDetail(), "requestDetail", ONLINE_DETAIL_MAX, errors);
        String name = onlineText(form.requesterName(), "requesterName", ONLINE_NAME_MAX, errors);
        String contact = onlineText(form.requesterContact(), "requesterContact", ONLINE_CONTACT_MAX, errors);
        if (contact != null && !contactLooksValid(contact)) {
            errors.add(FieldMessage.of("requesterContact", "kasl.privacy.online.error.requesterContact"));
        }
        if (!errors.isEmpty() || relation == null || detail == null || name == null || contact == null) {
            throw new InvalidInputException(errors);
        }
        RequestValues values = new RequestValues(today, Channel.ONLINE, kinds, relation, detail, null, null, null,
                null, name, contact, requesterHasher.hash(name + "\n" + contact), null);
        Long id = transaction.execute(status -> {
            long created = repository.insert(values, dueOn, null, null, recorderName, clock.instant());
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_RECEIVE_ONLINE)
                    .actor(AuditActor.system(ONLINE_ACTOR))
                    .target(PrivacyFeature.REQUEST_TYPE, created)
                    .detail("received_on", today.toString())
                    .detail("kinds", kinds.stream()
                            .map(Enum::name)
                            .toList())
                    .detail("relation", relation.name())
                    .build());
            return created;
        });
        return new OnlineReceipt(require(id, "id"), today, dueOn);
    }

    /**
     * 홈페이지로 받았지만 요구가 아닌 제출(광고, 장난, 빈 내용)을 지운다. 요구가 아닌 것을 보관할 근거가 없고, 그대로 두면 기한 알림이 쌓인다. 본인 확인이 안 되는 요구는 여기서 닫지 않는다. 감사
     * 로그 {@code privacy.request.dismiss}(사유, 종류, 받은 날).
     *
     * @throws ConflictException
     *             홈페이지 접수가 아니거나, 종결·결정·연기했거나, 본인 확인을 적었거나, 보류가 묶고 있거나, 버전이 맞지 않을 때(409). 보류가 묶는데 최고관리자가 아니면 다른 처리와 같이
     *             최고관리자가 필요하다고 답한다
     * @throws InvalidInputException
     *             사유가 없거나 500자를 넘을 때(400)
     */
    public void dismiss(long id, @Nullable String reason, long version, boolean superAdmin) {
        PrivacyRequest existing = find(id).orElseThrow(NotFoundException::new);
        if (existing.holdId() != null && !superAdmin) {
            throw new SuperAdminRequiredException();
        }
        if (!dismissible(existing)) {
            throw new ConflictException("kasl.privacy.error.dismiss-unavailable");
        }
        String checked = requireText(reason, "dismissReason", 500);
        transaction.executeWithoutResult(status -> {
            if (repository.deleteDismissed(id, version) == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_DISMISS)
                    .target(PrivacyFeature.REQUEST_TYPE, id)
                    .detail("reason", checked)
                    .detail("received_on", existing.receivedOn()
                            .toString())
                    .detail("kinds", existing.kinds()
                            .stream()
                            .map(Enum::name)
                            .toList())
                    .build());
        });
    }

    /**
     * "요구가 아님"으로 지울 수 있는지: 홈페이지 접수이고, 본인 확인·결정·연기·종결 전이며, 자동 삭제 보류에 이어지지 않았다.
     */
    public boolean dismissible(PrivacyRequest request) {
        return request.channel() == Channel.ONLINE && !request.closed() && request.outcome() == null
                && request.identityCheck() == null && request.deferredReason() == null && request.holdId() == null
                && !holds.get()
                        .covers(PrivacyFeature.REQUEST_TYPE, request.id(), null);
    }

    private static @Nullable String onlineText(@Nullable String value, String field, int max,
            List<FieldMessage> errors) {
        if (value == null || value.isBlank()) {
            errors.add(FieldMessage.of(field, "kasl.privacy.online.error." + field));
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            errors.add(FieldMessage.of(field, "kasl.privacy.online.error." + field + "-length", max));
            return null;
        }
        return stripped;
    }

    /** 결과를 받을 연락처가 이메일 주소나 전화번호처럼 보이는지. 연락이 닿는지는 담당자가 본인 확인 때 안다. */
    static boolean contactLooksValid(String contact) {
        if (ONLINE_EMAIL.matcher(contact)
                .matches()) {
            return true;
        }
        if (!ONLINE_PHONE.matcher(contact)
                .matches()) {
            return false;
        }
        long digits = contact.chars()
                .filter(Character::isDigit)
                .count();
        return digits >= 8 && digits <= 15;
    }

    /** 홈페이지 요구의 감사 로그 행위자 이름. */
    public static final String ONLINE_ACTOR = "privacy-request-online";

    /** 홈페이지 요구의 내용 길이. 관리자 접수와 같다. */
    public static final int ONLINE_DETAIL_MAX = 1000;

    /** 홈페이지 요구의 이름 길이. */
    public static final int ONLINE_NAME_MAX = 100;

    /** 홈페이지 요구의 연락처 길이. */
    public static final int ONLINE_CONTACT_MAX = 200;

    private static final Pattern ONLINE_EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private static final Pattern ONLINE_PHONE = Pattern.compile("[0-9+()\\- ]+");

    // ---- 자동 삭제 보류의 열람 요구 ----

    /**
     * 자동 삭제 보류 화면의 "본인의 열람 요구"를 적는다. 보류 영역이 보류를 확인한 뒤 부른다. 그 보류에 이어진 가장 최근 요구가 열려 있으면 그것을 고치고, 종결했으면 받은 날이 같을 때만 고치고(답한
     * 날을 비우면 다시 연다) 다르면 새 요구를 만든다. 답한 날을 적으면 통지 방법 {@link #HOLD_NOTICE_METHOD}로 종결한다.
     *
     * @param holdId
     *            보류
     * @param subjectRef
     *            보류 대상 본인의 참조(없으면 {@code null})
     * @param receivedOn
     *            받은 날
     * @param channel
     *            받은 경로. 비면 "기록하지 않음"
     * @param note
     *            처리 메모
     * @param answeredOn
     *            답한 날
     * @param allowNew
     *            새 요구를 만들어도 되는지(해제한 보류에는 새 요구를 적지 않는다)
     * @throws InvalidInputException
     *             받은 날이나 답한 날이 앞날이거나 답한 날이 받은 날보다 앞설 때(400)
     * @throws ConflictException
     *             새 요구를 만들 수 없을 때(409)
     */
    public PrivacyRequest recordForHold(long holdId, @Nullable String subjectRef, LocalDate receivedOn,
            @Nullable Channel channel, @Nullable String note, @Nullable LocalDate answeredOn, boolean allowNew) {
        LocalDate today = today();
        if (receivedOn.isAfter(today)) {
            throw InvalidInputException.of("requestedOn", "kasl.retention.error.access-future");
        }
        if (answeredOn != null && (answeredOn.isAfter(today) || answeredOn.isBefore(receivedOn))) {
            throw InvalidInputException.of("answeredOn", "kasl.retention.error.access-answered");
        }
        String checkedNote = optionalText(note, "accessNote", 500);
        Channel checkedChannel = channel == null ? Channel.UNRECORDED : channel;
        List<PrivacyRequest> linked = ofHolds(List.of(holdId));
        PrivacyRequest latest = linked.isEmpty() ? null : linked.get(linked.size() - 1);
        boolean reuse = latest != null && (!latest.closed() || latest.receivedOn()
                .equals(receivedOn));
        if (latest != null && latest.closed() && reuse && !HOLD_NOTICE_METHOD.equals(latest.noticeMethod())) {
            // 요구 기록 화면에서 결과를 알린 요구는 보류 화면에서 다시 열지 않는다
            throw new ConflictException("kasl.privacy.error.closed");
        }
        if (!reuse && !allowNew) {
            throw new ConflictException("kasl.retention.error.released");
        }
        Long reuseId = reuse && latest != null ? latest.id() : null;
        AuditActor actor = contextProvider.current()
                .actor();
        Instant now = clock.instant();
        Instant closedAt = answeredOn == null ? null : now;
        String method = answeredOn == null ? null : HOLD_NOTICE_METHOD;
        Long id = transaction.execute(status -> {
            long target;
            if (reuseId != null) {
                target = reuseId;
                repository.updateForHold(target, holdId, receivedOn, dueOn(receivedOn), checkedChannel, checkedNote,
                        answeredOn, method, closedAt, repository.recorderName(actor), now);
            } else {
                target = repository.insertForHold(holdId, subjectRef, receivedOn, dueOn(receivedOn), checkedChannel,
                        checkedNote, answeredOn, method, closedAt, PrivacyInputs.adminId(actor), repository
                                .recorderName(actor),
                        now);
            }
            auditLog.record(AuditEntry.builder(reuseId != null
                    ? PrivacyAuditAction.REQUEST_UPDATE
                    : PrivacyAuditAction.REQUEST_REGISTER)
                    .target(PrivacyFeature.REQUEST_TYPE, target)
                    .subjectRef(subjectRef)
                    .detail("hold_id", holdId)
                    .detail("received_on", receivedOn.toString())
                    .detail("note_recorded", checkedNote != null)
                    .detail("answered_on", answeredOn == null ? null : answeredOn.toString())
                    .build());
            return target;
        });
        return find(require(id, "id")).orElseThrow();
    }

    // ---- 점검 알림 ----

    /**
     * 종결하지 않고 연기하지도 않은 요구 가운데 기한이 {@link PrivacyFeature#REQUEST_ALERT_DAYS_BEFORE}일 안으로 다가왔거나 지난 것, 그리고 1년 넘게 열린 것의 수.
     */
    public Due due() {
        LocalDate today = today();
        LocalDate soonLimit = today.plusDays(PrivacyFeature.REQUEST_ALERT_DAYS_BEFORE);
        PrivacyRequestRepository.DueCounts counts = repository.dueCounts(today, soonLimit, today.minus(
                PrivacyFeature.REQUEST_LONG_OPEN));
        boolean holdOnly = counts.soon() + counts.overdue() > 0 && withCurrentHolds(repository.dueRows(soonLimit))
                .stream()
                .allMatch(request -> request.holdId() != null);
        return new Due(counts.soon(), counts.overdue(), counts.earliest(), counts.longOpen(), holdOnly);
    }

    /** 홈페이지로 받고 본인 확인·결정 전인 열린 요구의 수와 가장 이른 기한 (점검 알림). */
    public OnlinePrivacyRequests onlineNew() {
        return repository.onlineNew();
    }

    // ---- 파기 ----

    /**
     * 종결 시각이 그 시각보다 앞선 요구를 지운다. 보류가 덮는 것은 건너뛴다. 감사 로그는 부르는 쪽이 남긴다({@link #purgeExpired()}).
     *
     * @return 지운 수
     */
    public long destroyClosedBefore(Instant cutoff) {
        List<Long> ids = closedCandidates(cutoff);
        if (ids.isEmpty()) {
            return 0;
        }
        return repository.delete(ids);
    }

    /**
     * 자동 파기: 종결 뒤 사이트가 고른 기간이 지난 요구를 지우고 감사 로그 {@code privacy.request.purge}에 건수를 남긴다. 예약 작업이 부른다.
     */
    public long purgeExpired() {
        if (holds.get()
                .autoDeletionPaused()) {
            // 백업에서 복원한 뒤 며칠: 사라진 보류를 다시 등록할 때까지 쉰다
            return 0;
        }
        Instant cutoff = ZonedDateTime.ofInstant(clock.instant(), KstTime.ZONE)
                .minus(retention)
                .toInstant();
        Long deleted = transaction.execute(status -> {
            long count = destroyClosedBefore(cutoff);
            if (count > 0) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.REQUEST_PURGE)
                        .actor(AuditActor.system("privacy-purge"))
                        .channel(AuditChannel.SYSTEM)
                        .detail("count", count)
                        .detail("retention", retention.toString())
                        .build());
            }
            return count;
        });
        return deleted == null ? 0 : deleted;
    }

    private List<Long> closedCandidates(Instant cutoff) {
        PrivacyHoldLinks links = holds.get();
        return repository.closedBefore(cutoff)
                .stream()
                .filter(row -> !links.covers(PrivacyFeature.REQUEST_TYPE, row.id(), row.holdId()))
                .map(HoldLinkedRow::id)
                .toList();
    }

    // ---- 도우미 ----

    private static LocalDate dueOn(LocalDate receivedOn) {
        return receivedOn.plusDays(ComplianceDefaults.DATA_SUBJECT_REQUEST_DEADLINE_DAYS);
    }

    private String actorName() {
        return repository.recorderName(contextProvider.current()
                .actor());
    }

    private RequestValues check(RequestForm form) {
        LocalDate receivedOn = requirePastDate(form.receivedOn(), "receivedOn", today());
        Channel channel = require(form.channel(), "channel");
        if (channel == Channel.UNRECORDED) {
            throw InvalidInputException.of("channel", "kasl.privacy.error.channel");
        }
        List<Kind> kinds = form.kinds();
        if (kinds == null || kinds.isEmpty()) {
            throw InvalidInputException.of("kinds", "kasl.privacy.error.kinds");
        }
        Set<Kind> unique = new LinkedHashSet<>(kinds);
        Relation relation = require(form.relation(), "relation");
        String detail = requireText(form.requestDetail(), "requestDetail", 1000);
        String identity = optionalText(form.identityCheck(), "identityCheck", 500);
        ProofValues proof = checkProof(relation, form.representativeProof(), form.representativeProofNote());
        Long memberId = form.memberId();
        String subjectRef = memberId == null ? null : "member:" + memberId;
        String name = optionalText(form.requesterName(), "requesterName", 100);
        String contact = optionalText(form.requesterContact(), "requesterContact", 200);
        String key = name == null && contact == null
                ? null
                : requesterHasher.hash((name == null ? "" : name) + "\n" + (contact == null ? "" : contact));
        String action = optionalText(form.actionNote(), "actionNote", 500);
        return new RequestValues(receivedOn, channel, List.copyOf(unique), relation, detail, identity, proof
                .proof(), proof.note(), subjectRef, name, contact, key, action);
    }

    /**
     * 대리권을 확인한 서류 (시행령 제45조 ②). 본인이면 고르지 않는다. 위임받은 대리인은 늘 위임장(고시 별지 제11호서식)이라 비워 보내도 위임장으로 적는다. 법정대리인은 위임장·법정대리인임을 증명하는
     * 서류·그 밖 가운데 고르고, "그 밖"이면 방법을 꼭 적는다. 서류의 원문이나 번호는 받지 않는다(표준 개인정보 보호지침 제11조 ⑤). 접수 때는 비워도 되고 결정 전에 있어야
     * 한다({@link #requireProof}).
     *
     * @throws InvalidInputException
     *             요구한 사람에게 고를 수 없는 서류이거나, "그 밖"인데 방법이 없거나, "그 밖"이 아닌데 방법을 적었을 때(400)
     */
    private static ProofValues checkProof(Relation relation, @Nullable RepresentativeProof requested,
            @Nullable String rawNote) {
        String note = optionalText(rawNote, "representativeProofNote", REPRESENTATIVE_PROOF_NOTE_MAX);
        RepresentativeProof proof = requested == null && relation == Relation.DELEGATE
                ? RepresentativeProof.POWER_OF_ATTORNEY
                : requested;
        if (proof != null && !proof.allowedFor(relation)) {
            throw InvalidInputException.of("representativeProof", "kasl.privacy.error.representativeProof-relation");
        }
        if (proof == RepresentativeProof.OTHER && note == null) {
            throw InvalidInputException.of("representativeProofNote", "kasl.privacy.error.representativeProofNote");
        }
        if (proof != RepresentativeProof.OTHER && note != null) {
            throw InvalidInputException.of("representativeProofNote",
                    "kasl.privacy.error.representativeProofNote-unused");
        }
        return new ProofValues(proof, note);
    }

    /**
     * 확인한 방법에 신분증의 번호를 새로 적지 못하게 한다(개인정보 보호법 제24조, 제24조의2). 저장된 것과 같은 값은 거절하지 않는다: 화면이 채워 보내는 값이라, 거절하면 이미 받은 요구를 기한 안에
     * 처리하지 못할 수 있다.
     */
    private void refuseNewIdNumbers(@Nullable String identityCheck, @Nullable String proofNote,
            @Nullable PrivacyRequest stored) {
        if (stored == null || !Objects.equals(identityCheck, stored.identityCheck())) {
            exposureDetector.refuseIdNumber("identityCheck", identityCheck);
        }
        if (stored == null || !Objects.equals(proofNote, stored.representativeProofNote())) {
            exposureDetector.refuseIdNumber("representativeProofNote", proofNote);
        }
    }

    /**
     * 처리 메모는 결정 단계의 칸이라 접수 고치기 화면에 없다. 고치기에서 비워 보내면 있던 메모를 둔다("거둬들임"의 경로·사유가 고치기로 지워지지 않게).
     */
    private static RequestValues keepActionNote(RequestValues values, PrivacyRequest existing) {
        if (values.actionNote() != null || existing.actionNote() == null) {
            return values;
        }
        return new RequestValues(values.receivedOn(), values.channel(), values.kinds(), values.relation(), values
                .detail(), values.identityCheck(), values.representativeProof(), values.representativeProofNote(),
                values.subjectRef(), values.name(), values.contact(), values.requesterKey(), existing.actionNote());
    }

    /** 대리인의 요구이면 대리권을 확인한 서류가 있어야 결정한다. */
    private static void requireProof(Relation relation, @Nullable RepresentativeProof proof) {
        if (relation.needsProof() && proof == null) {
            throw InvalidInputException.of("representativeProof", "kasl.privacy.error.representativeProof");
        }
    }

    /**
     * 있던 처리 메모(조치 내역)를 다른 글로 바꾸거나 비웠는지. 자유롭게 쓴 글이라 감사 로그에 글은 남기지 않고, 누가 언제 바꿨는지만 알 수 있게 한다. 법이 남기게 하는 것은 요구한 사람에게 알린
     * 결과이고(제35조~제37조), 알려서 종결하면 메모도 고칠 수 없다.
     */
    private static boolean replaced(@Nullable String before, @Nullable String after) {
        return before != null && !before.equals(after);
    }

    private static @Nullable String proofName(@Nullable RepresentativeProof proof) {
        return proof == null ? null : proof.name();
    }

    /** 확인 서류 "그 밖"의 방법의 길이. */
    public static final int REPRESENTATIVE_PROOF_NOTE_MAX = 200;

    /**
     * 검사를 마친 확인 서류.
     *
     * @param proof
     *            서류의 종류
     * @param note
     *            "그 밖"의 방법
     */
    private record ProofValues(@Nullable RepresentativeProof proof, @Nullable String note) {
    }

    /**
     * 접수·고치기의 입력.
     *
     * @param receivedOn
     *            받은 날(오늘이거나 그 전)
     * @param channel
     *            받은 경로
     * @param kinds
     *            요구 종류(하나 이상)
     * @param relation
     *            요구한 사람
     * @param requestDetail
     *            무엇을 요구했는지(1,000자. 개인정보 원문을 적지 않는다)
     * @param identityCheck
     *            본인·대리인을 확인한 방법(결정 전에 꼭 있다)
     * @param representativeProof
     *            대리인이면 대리권을 확인한 서류(결정 전에 꼭 있다. 위임받은 대리인은 비우면 위임장)
     * @param representativeProofNote
     *            그 서류가 "그 밖"이면 그 방법(200자)
     * @param memberId
     *            회원의 요구이면 그 회원
     * @param requesterName
     *            결과를 알릴 이름
     * @param requesterContact
     *            결과를 알릴 연락처
     * @param actionNote
     *            한 조치
     * @param withdrawnContent
     *            탈퇴한 회원이 남긴 글의 삭제 요구인지. 참이면 삭제 요구여야 하고 회원을 지정하지 않는다
     * @param subjectRefs
     *            이 요구의 정보주체 기록({@code member:42}, {@code form-submission:7} 등, 100개까지). 회원은 하나까지이고 {@code memberId}가 된다
     */
    public record RequestForm(@Nullable LocalDate receivedOn, @Nullable Channel channel, @Nullable List<Kind> kinds,
            @Nullable Relation relation, @Nullable String requestDetail, @Nullable String identityCheck,
            @Nullable RepresentativeProof representativeProof, @Nullable String representativeProofNote,
            @Nullable Long memberId, @Nullable String requesterName, @Nullable String requesterContact,
            @Nullable String actionNote, @Nullable Boolean withdrawnContent, @Nullable List<String> subjectRefs) {

        /**
         * 정보주체 기록 없이 만든다(회원 번호만).
         */
        public RequestForm(@Nullable LocalDate receivedOn, @Nullable Channel channel, @Nullable List<Kind> kinds,
                @Nullable Relation relation, @Nullable String requestDetail, @Nullable String identityCheck,
                @Nullable RepresentativeProof representativeProof, @Nullable String representativeProofNote,
                @Nullable Long memberId, @Nullable String requesterName, @Nullable String requesterContact,
                @Nullable String actionNote, @Nullable Boolean withdrawnContent) {
            this(receivedOn, channel, kinds, relation, requestDetail, identityCheck, representativeProof,
                    representativeProofNote, memberId, requesterName, requesterContact, actionNote, withdrawnContent,
                    null);
        }
    }

    /**
     * 열람 요구의 "제3자 제공 현황".
     *
     * @param provisions
     *            요구의 정보주체 기록에 이어진 "보임" 행(제3자 제공과 목적 외 이용으로 나눔)
     * @param unlisted
     *            원본 명단에서 확인해야 하는 사이트 기록 밖의 사람 "보임" 행
     * @param outsideContinuous
     *            원본에서 확인해야 하는 계속 제공 "보임" 목록 항목
     */
    public record AccessView(ProvisionLedger.AccessProvisions provisions, List<PrivacyProvision> unlisted,
            List<ProvisionRecipient> outsideContinuous) {

        /** 고칠 수 없게 복사한다. */
        public AccessView {
            unlisted = List.copyOf(unlisted);
            outsideContinuous = List.copyOf(outsideContinuous);
        }
    }

    /**
     * 계속 제공 목록 항목 하나를 원본(동의서, 받는 자와의 약정 명단)에서 확인한 결과.
     *
     * @param recipientId
     *            목록 항목
     * @param included
     *            이 사람이 대상이었는지(꼭 고른다)
     * @param recipientName
     *            받는 자(저장할 때 목록에서 채운다. 입력에서는 비워 둔다)
     */
    public record RecipientCheck(long recipientId, @Nullable Boolean included, @Nullable String recipientName) {

        /** 입력: 목록 항목과 결과. */
        public RecipientCheck(long recipientId, @Nullable Boolean included) {
            this(recipientId, included, null);
        }
    }

    /**
     * 저장된 계속 제공 목록 항목의 원본 확인 결과.
     *
     * @param recipientId
     *            목록 항목(항목이 파기돼도 남는다)
     * @param recipientName
     *            받는 자
     * @param included
     *            대상이었는지
     * @param checkedAt
     *            확인을 적은 시각
     * @param checkedByName
     *            적은 관리자
     */
    public record RecipientCheckRecord(long recipientId, String recipientName, boolean included, Instant checkedAt,
            String checkedByName) {
    }

    /**
     * 사이트 기록 밖의 사람 행 하나를 원본 명단에서 확인한 결과.
     *
     * @param provisionId
     *            대장 행
     * @param included
     *            원본 명단에 이 사람이 있었는지(꼭 고른다)
     * @param recipientOrg
     *            받은 곳(저장할 때 대장에서 채운다. 입력에서는 비워 둔다)
     */
    public record UnlistedCheck(long provisionId, @Nullable Boolean included, @Nullable String recipientOrg) {

        /** 입력: 대장 행과 결과. */
        public UnlistedCheck(long provisionId, @Nullable Boolean included) {
            this(provisionId, included, null);
        }
    }

    /**
     * 저장된 원본 명단 확인 결과.
     *
     * @param provisionId
     *            대장 행(대장 행이 파기돼도 남는다)
     * @param recipientOrg
     *            받은 곳
     * @param included
     *            원본 명단에 있었는지
     * @param checkedAt
     *            확인을 적은 시각
     * @param checkedByName
     *            적은 관리자
     */
    public record UnlistedCheckRecord(long provisionId, String recipientOrg, boolean included, Instant checkedAt,
            String checkedByName) {
    }

    /**
     * 열람 연기.
     *
     * @param reason
     *            연기의 사유
     * @param notifiedOn
     *            연기를 알린 날
     * @param objectionMethod
     *            이의제기 방법
     */
    public record Deferral(@Nullable String reason, @Nullable LocalDate notifiedOn, @Nullable String objectionMethod) {
    }

    /**
     * 결정.
     *
     * @param identityCheck
     *            본인·대리인을 확인한 방법(접수 때 적었으면 비워도 된다)
     * @param representativeProof
     *            대리권을 확인한 서류(접수 때 골랐으면 비워도 된다)
     * @param representativeProofNote
     *            그 서류가 "그 밖"이면 그 방법
     * @param outcome
     *            결과
     * @param refusalBasis
     *            거절·일부 제한의 근거
     * @param refusalNote
     *            근거의 설명
     * @param objectionMethod
     *            이의제기 방법
     * @param actionNote
     *            한 조치
     * @param withdrawnChoice
     *            탈퇴 회원 글의 요구에서 고른 처리
     * @param withdrawnReason
     *            그 근거·까닭
     * @param contents
     *            지정한 글(지우는 선택이면 하나 이상)
     * @param holdReason
     *            근거가 "기타"인 자동 삭제 보류가 덮는 글을 지울 때의 까닭
     * @param unlistedChecks
     *            열람 요구: 사이트 기록 밖의 사람 "보임" 행마다 원본 명단에서 확인한 결과. 열람을 거절하거나 거둬들이지 않으면 행마다 꼭 있다
     * @param recipientChecks
     *            열람 요구: 원본에서 확인해야 하는 계속 제공 "보임" 목록 항목마다 확인한 결과. 같은 때 꼭 있다
     */
    public record Decision(@Nullable String identityCheck, @Nullable RepresentativeProof representativeProof,
            @Nullable String representativeProofNote, @Nullable Outcome outcome, @Nullable RefusalBasis refusalBasis,
            @Nullable String refusalNote, @Nullable String objectionMethod,
            @Nullable String actionNote, @Nullable WithdrawnChoice withdrawnChoice, @Nullable String withdrawnReason,
            @Nullable List<ContentRef> contents, @Nullable String holdReason,
            @Nullable List<UnlistedCheck> unlistedChecks, @Nullable List<RecipientCheck> recipientChecks) {

        /**
         * 원본 명단 확인 없이 만든다.
         */
        public Decision(@Nullable String identityCheck, @Nullable RepresentativeProof representativeProof,
                @Nullable String representativeProofNote, @Nullable Outcome outcome,
                @Nullable RefusalBasis refusalBasis, @Nullable String refusalNote, @Nullable String objectionMethod,
                @Nullable String actionNote, @Nullable WithdrawnChoice withdrawnChoice,
                @Nullable String withdrawnReason, @Nullable List<ContentRef> contents, @Nullable String holdReason) {
            this(identityCheck, representativeProof, representativeProofNote, outcome, refusalBasis, refusalNote,
                    objectionMethod, actionNote, withdrawnChoice, withdrawnReason, contents, holdReason, null, null);
        }

        /**
         * 탈퇴 회원 글과 확인 서류의 칸 없이 만든다(확인 서류는 접수 때 고른 것을 쓴다).
         */
        public Decision(@Nullable String identityCheck, @Nullable Outcome outcome,
                @Nullable RefusalBasis refusalBasis, @Nullable String refusalNote, @Nullable String objectionMethod,
                @Nullable String actionNote) {
            this(identityCheck, null, null, outcome, refusalBasis, refusalNote, objectionMethod, actionNote, null,
                    null, null, null, null, null);
        }
    }

    /**
     * 지정한 글.
     *
     * @param type
     *            콘텐츠 종류
     * @param id
     *            글의 id
     */
    public record ContentRef(String type, long id) {
    }

    /**
     * 찾은 탈퇴 회원의 글.
     *
     * @param handler
     *            그 종류의 기능
     * @param item
     *            글의 요약
     * @param check
     *            관리자 삭제의 자동 삭제 보류 답
     */
    public record FoundContent(WithdrawnContent handler, WithdrawnContent.Item item, AdminPurgeCheck check) {
    }

    /**
     * 결과 통지.
     *
     * @param notifiedOn
     *            알린 날
     * @param method
     *            알린 방법
     */
    public record Notice(@Nullable LocalDate notifiedOn, @Nullable String method) {
    }

    /**
     * 본인(대리인) 확인을 요청한 기록 하나의 입력.
     *
     * @param requestedOn
     *            요청한 날
     * @param channel
     *            연락 경로
     * @param method
     *            요청한 확인 방법(200자. 받은 서류의 사본·번호나 연락처를 적지 않는다)
     */
    public record VerificationEntry(@Nullable LocalDate requestedOn, PrivacyRequest.@Nullable ContactChannel channel,
            @Nullable String method) {
    }

    /**
     * 본인(대리인) 확인이 되지 않아 닫기의 입력.
     *
     * @param verificationRequests
     *            확인을 요청한 기록(하나 이상, {@link #VERIFICATION_REQUESTS_MAX}개까지). 요청한 날은 받은 날과 오늘 사이
     * @param reason
     *            확인되지 않은 까닭
     * @param objectionMethod
     *            이의제기 방법(500자, 통지에 넣는다)
     * @param closingNote
     *            지금 닫는 까닭(500자). 기다리는 기간이 법에 없어 관리자가 정한 판단을 남긴다
     * @param acknowledged
     *            "수집 때 받지 않은 서류를 내지 않았다는 이유로는 닫을 수 없다"는 안내를 읽었는지
     * @param notifiedOn
     *            결과를 알린 날(마지막 확인 요청과 오늘 사이)
     * @param noticeMethod
     *            알린 방법(200자)
     */
    public record UnverifiedClosing(@Nullable List<VerificationEntry> verificationRequests,
            PrivacyRequest.@Nullable UnverifiedReason reason, @Nullable String objectionMethod,
            @Nullable String closingNote, @Nullable Boolean acknowledged, @Nullable LocalDate notifiedOn,
            @Nullable String noticeMethod) {
    }

    /**
     * 기한 알림의 요약.
     *
     * @param soon
     *            기한이 다가온 수
     * @param overdue
     *            기한이 지난 수
     * @param earliest
     *            가장 이른 기한
     * @param longOpen
     *            1년 넘게 열린 수
     * @param holdOnly
     *            알릴 것이 모두 지금 보류가 묶는 요구인지(최고관리자가 처리한다)
     */
    public record Due(int soon, int overdue, @Nullable LocalDate earliest, int longOpen, boolean holdOnly) {
    }

    /**
     * 홈페이지 요구 화면의 입력.
     *
     * @param kinds
     *            요구 종류(하나 이상)
     * @param relation
     *            요구한 사람
     * @param requestDetail
     *            요구 내용(1,000자)
     * @param requesterName
     *            결과를 받을 이름(100자)
     * @param requesterContact
     *            결과를 받을 연락처(200자, 이메일 주소나 전화번호)
     * @param website
     *            사람에게 보이지 않는 칸. 값이 있으면 저장하지 않는다
     */
    public record OnlineForm(@Nullable List<Kind> kinds, @Nullable Relation relation, @Nullable String requestDetail,
            @Nullable String requesterName, @Nullable String requesterContact, @Nullable String website) {
    }

    /**
     * 홈페이지 요구의 접수 확인.
     *
     * @param id
     *            접수 번호. 보이지 않는 칸을 채운 자동 등록이면 {@code null}
     * @param receivedOn
     *            받은 날
     * @param dueOn
     *            답할 기한
     */
    public record OnlineReceipt(@Nullable Long id, LocalDate receivedOn, LocalDate dueOn) {
    }
}
