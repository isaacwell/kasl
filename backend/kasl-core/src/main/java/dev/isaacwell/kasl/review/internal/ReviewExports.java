package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditCheckFollowUp;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.ExportPeriod;
import dev.isaacwell.kasl.audit.internal.AuditActionLabels;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.internal.KaslVersion;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailBatchResult;
import dev.isaacwell.kasl.review.AccessAnomalyKind;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckExportRow;
import dev.isaacwell.kasl.review.MalwareScanKind;
import dev.isaacwell.kasl.review.PlanItemStatus;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewItem;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AnomalyCount;
import dev.isaacwell.kasl.review.ReviewViews.DestructionEntry;
import dev.isaacwell.kasl.review.ReviewViews.DormantKeepRecord;
import dev.isaacwell.kasl.review.ReviewViews.MalwareScanRecord;
import dev.isaacwell.kasl.review.ReviewViews.PlanActionView;
import dev.isaacwell.kasl.review.ReviewViews.PlanFollowUp;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.ScaleDutyRecord;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeTargetAnswer;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingRecord;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.PlanItemRow;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.core.io.ByteArrayResource;

/**
 * 점검 기록 내보내기.
 *
 * <p>
 * 고객사가 개인정보 보호 노력을 설명할 자료와 운영자의 보고 자료로 쓰게, 점검의 <b>결과 기록</b>을 종류별 CSV(UTF-8 BOM) 한 파일씩 zip으로 묶어 내준다. 파일 머리에 사이트 이름, 기간,
 * 내려받은 일시, 기반 소프트웨어(KASL) 버전을 적는다.
 *
 * <p>
 * 담지 않는 것: IP 주소, 접속기록 원문, 정보주체 참조, 이메일·전화번호, 아이디, 탐지된 파일의 경로와 이름. 점검자와 계정은 표시 이름과 역할로만 적는다. 점검자 이름이 들어 있으므로 내려받기 자체를
 * 사유와 함께 감사 로그({@code review.export})에 남긴다.
 */
public class ReviewExports {

    /** 이행 점검 조치 기록의 파일 이름. */
    static final String PLAN_ACTION_FILE = "plan-review-action.csv";

    /** 감사 기록의 줄 수에 조치 기록을 적는 이름. */
    private static final String PLAN_ACTION_ROWS = "PLAN_REVIEW_ACTION";

    /** 이용·제공 내역을 알릴 의무가 있는지의 답의 파일 이름. */
    static final String USAGE_NOTICE_TARGET_FILE = "usage-notice-target.csv";

    /** 감사 기록의 줄 수에 그 답을 적는 이름. */
    private static final String USAGE_NOTICE_TARGET_ROWS = "USAGE_NOTICE_TARGET";

    /** 사유의 글자 수 상한. */
    public static final int MAX_REASON_LENGTH = 500;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReviewRecordRepository repository;

    private final AccessAnomalyQueries queries;

    private final AuditCheckRepository checks;

    private final Settings settingStore;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final String siteCode;

    private final Clock clock;

    /**
     * @param repository
     *            점검 기록 저장소
     * @param queries
     *            감사 로그 집계(격리한 파일 수)
     * @param checks
     *            감사 기록의 확인 결과
     * @param settingStore
     *            설정 저장소(사이트 이름)
     * @param auditLog
     *            감사 로그
     * @param messages
     *            문구 사전(열 제목, 값의 표시 이름)
     * @param siteCode
     *            사이트 코드. 사이트 이름을 정하지 않았을 때 대신 적는다
     * @param clock
     *            현재 시각의 출처
     */
    public ReviewExports(ReviewRecordRepository repository, AccessAnomalyQueries queries, AuditCheckRepository checks,
            Settings settingStore, AuditLog auditLog, MessageSource messages, String siteCode, Clock clock) {
        this.repository = repository;
        this.queries = queries;
        this.checks = checks;
        this.settingStore = settingStore;
        this.auditLog = auditLog;
        this.messages = messages;
        this.siteCode = siteCode;
        this.clock = clock;
    }

    /**
     * 내보낸 zip 파일.
     */
    public static final class ReviewExportFile extends ByteArrayResource {

        private final String filename;

        private final LocalDate from;

        private final LocalDate to;

        private final List<ReviewExportKind> kinds;

        ReviewExportFile(String filename, byte[] content, LocalDate from, LocalDate to, List<ReviewExportKind> kinds) {
            super(content, filename);
            this.filename = filename;
            this.from = from;
            this.to = to;
            this.kinds = List.copyOf(kinds);
        }

        /**
         * 파일 이름({@code review-records-<시작>_<끝>.zip}).
         */
        @Override
        public String getFilename() {
            return filename;
        }

        /**
         * 기간의 첫날.
         */
        public LocalDate from() {
            return from;
        }

        /**
         * 기간의 끝날.
         */
        public LocalDate to() {
            return to;
        }

        /**
         * 담은 종류.
         */
        public List<ReviewExportKind> kinds() {
            return kinds;
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return this == other;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }

    /**
     * 점검 기록을 zip으로 만들고 내려받은 사실을 감사 로그에 남긴다(별도 트랜잭션. 기록하지 못하면 파일도 주지 않는다).
     *
     * @param from
     *            기간의 첫날(한국 시간, 포함). 없으면 끝날부터 1년
     * @param to
     *            기간의 끝날(포함). 없으면 오늘. 한 번에 1년까지다 ({@link ExportPeriod})
     * @param kinds
     *            내보낼 종류. 없거나 비어 있으면 전부
     * @param reason
     *            내려받는 사유. 꼭 있어야 한다
     * @throws InvalidInputException
     *             사유가 없거나, 기간이 뒤집혔거나, 1년보다 길거나, 오늘보다 뒤거나, 받는 범위(10년, {@link ReviewSettings#DATE_INPUT_MAX_AGE})보다 앞일 때
     */
    public ReviewExportFile export(@Nullable LocalDate from, @Nullable LocalDate to,
            @Nullable List<ReviewExportKind> kinds, @Nullable String reason) {
        String checkedReason = reason == null ? "" : reason.strip();
        if (checkedReason.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.review.error.reason-required");
        }
        if (checkedReason.length() > MAX_REASON_LENGTH) {
            throw InvalidInputException.of("reason", "kasl.review.error.too-long", MAX_REASON_LENGTH);
        }
        Instant now = clock.instant();
        LocalDate today = KstTime.toDate(now);
        LocalDate lastDay = to == null ? today : to;
        if (lastDay.isAfter(today)) {
            throw InvalidInputException.of("to", "kasl.review.error.date-future");
        }
        LocalDate firstDay = from == null
                ? lastDay.minus(ExportPeriod.MAX_LENGTH)
                        .plusDays(1)
                : from;
        if (firstDay.isAfter(lastDay)) {
            throw InvalidInputException.of("from", "kasl.review.error.period-order");
        }
        if (firstDay.isBefore(today.minus(ReviewSettings.DATE_INPUT_MAX_AGE))) {
            throw InvalidInputException.of("from", "kasl.review.error.period-too-old");
        }
        ExportPeriod.of(firstDay, lastDay);
        Set<ReviewExportKind> selected = kinds == null || kinds.isEmpty()
                ? EnumSet.allOf(ReviewExportKind.class)
                : EnumSet.copyOf(kinds);
        Span span = new Span(firstDay, lastDay, KstTime.startOfDay(firstDay), KstTime.startOfDay(lastDay.plusDays(1)),
                now);

        Map<String, Object> rowCounts = new LinkedHashMap<>();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (ReviewExportKind kind : selected) {
                Csv csv = header(kind, span);
                int before = csv.rows();
                switch (kind) {
                    case ACCESS_REVIEW -> accessReviews(csv, span);
                    case ACCOUNT_REVIEW -> accountReviews(csv, span);
                    case PLAN_REVIEW -> planReviews(csv, planExport(span));
                    case PRIVACY_TRAINING -> privacyTrainings(csv, span);
                    case USAGE_NOTICE -> usageNotices(csv, span);
                    case SCALE_DUTY -> scaleDuties(csv, span);
                    case DORMANT_KEEP -> dormantKeeps(csv, span);
                    case MALWARE_SCAN -> malwareScans(csv, span);
                    case DESTRUCTION_REGISTER -> destructionRegister(csv, span);
                    case AUDIT_CHECK -> auditChecks(csv, span);
                }
                // 열 제목 한 줄을 뺀 수. 악성프로그램 검사 요약은 합계 줄도 들어 있다.
                rowCounts.put(kind.name(), csv.rows() - before - 1);
                ZipEntry entry = new ZipEntry(kind.fileName());
                entry.setLastModifiedTime(FileTime.from(now));
                zip.putNextEntry(entry);
                zip.write(csv.bytes());
                zip.closeEntry();
                if (kind == ReviewExportKind.PLAN_REVIEW) {
                    // 이행 점검의 조치 기록은 같은 종류를 고르면 따로 파일로 함께 담는다
                    PlanExport plan = planExport(span);
                    rowCounts.put(PLAN_ACTION_ROWS, addExtraFile(zip, kind, span, PLAN_ACTION_FILE,
                            actions -> planReviewActions(actions, plan)));
                }
                if (kind == ReviewExportKind.USAGE_NOTICE) {
                    // 해마다의 답도 따로 파일로 함께 담는다
                    rowCounts.put(USAGE_NOTICE_TARGET_ROWS, addExtraFile(zip, kind, span, USAGE_NOTICE_TARGET_FILE,
                            answers -> usageNoticeTargets(answers, span)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("점검 기록 파일을 만들지 못했습니다", e);
        }
        List<ReviewExportKind> kindList = List.copyOf(selected);
        auditLog.recordInNewTransaction(AuditEntry.builder(ReviewAuditAction.EXPORT)
                .target("review-record", null)
                .detail("kinds", kindList.stream()
                        .map(Enum::name)
                        .toList())
                .detail("from", firstDay.toString())
                .detail("to", lastDay.toString())
                .detail("rows", rowCounts)
                .detail("reason", checkedReason)
                .build());
        return new ReviewExportFile("review-records-" + firstDay + "_" + lastDay + ".zip", bytes.toByteArray(),
                firstDay, lastDay, kindList);
    }

    /** 같은 종류를 고르면 함께 담는 파일 하나를 넣는다. 열 제목을 뺀 줄 수를 돌려준다. */
    private int addExtraFile(ZipOutputStream zip, ReviewExportKind kind, Span span, String fileName,
            Consumer<Csv> rows) throws IOException {
        Csv csv = header(kind, span);
        int before = csv.rows();
        rows.accept(csv);
        ZipEntry entry = new ZipEntry(fileName);
        entry.setLastModifiedTime(FileTime.from(span.now()));
        zip.putNextEntry(entry);
        zip.write(csv.bytes());
        zip.closeEntry();
        return csv.rows() - before - 1;
    }

    private Csv header(ReviewExportKind kind, Span span) {
        String siteName = settingStore.get(SiteSettings.SITE_NAME);
        String version = KaslVersion.current();
        Csv csv = new Csv();
        csv.row(text("kasl.review.export.header.site"), siteName.isBlank() ? siteCode : siteName);
        csv.row(text("kasl.review.export.header.kind"), text(kind.messageKey() + ".label"));
        csv.row(text("kasl.review.export.header.period"), span.firstDay() + " ~ " + span.lastDay());
        csv.row(text("kasl.review.export.header.exported-at"), dateTime(span.now()));
        csv.row(text("kasl.review.export.header.version"),
                version == null ? text("kasl.review.export.header.version-unknown") : version);
        csv.blank();
        return csv;
    }

    private void accessReviews(Csv csv, Span span) {
        List<Object> columns = new ArrayList<>(columns("kasl.review.export.access-review.columns"));
        for (AccessAnomalyKind kind : AccessAnomalyKind.values()) {
            columns.add(text("kasl.review.anomaly." + kind.name()));
        }
        columns.addAll(columns("kasl.review.export.access-review.action-columns"));
        csv.row(columns.toArray());
        for (AccessReviewRecord review : repository.accessReviewsBetween(span.from(), span.to())) {
            List<Object> cells = new ArrayList<>();
            cells.add(dateTime(review.reviewedAt()));
            cells.add(dateTime(review.periodFrom()));
            cells.add(dateTime(review.periodTo()));
            cells.add(review.reviewerName());
            cells.add(review.reviewerRole());
            cells.add(review.opinion());
            cells.add(yesNo(review.serverAccessChecked()));
            for (AnomalyCount count : review.anomalies()) {
                cells.add(count.count());
            }
            cells.add(review.actions()
                    .ipBlocks());
            cells.add(review.actions()
                    .roleChanges());
            cells.add(review.actions()
                    .suspensions());
            csv.row(cells.toArray());
        }
    }

    private void accountReviews(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.account-review.columns").toArray());
        for (AccountReviewRecord review : repository.accountReviewsBetween(span.from(), span.to())) {
            for (AccountReviewItem item : review.items()) {
                csv.row(dateTime(review.reviewedAt()), review.reviewerName(), review.reviewerRole(), review.opinion(),
                        item.displayName(), item.roleName(), text("kasl.review.decision." + item.decision()
                                .name()),
                        item.newRoleName(), item.reason());
            }
        }
    }

    /** 이행 점검: 항목마다 한 줄이고 점검 단위 값은 줄마다 되풀이한다. */
    private void planReviews(Csv csv, PlanExport plan) {
        csv.row(columns("kasl.review.export.plan-review.columns").toArray());
        for (PlanReviewRecord review : plan.reviews()) {
            for (PlanItemRow item : plan.items()
                    .getOrDefault(review.id(), List.of())) {
                PlanFollowUp followUp = plan.followUps()
                        .get(item.id());
                csv.row(review.reviewedOn()
                        .toString(), review.reviewerName(), review.reviewerRole(), review.planVersion(),
                        review.checklistRevision(), item.number(), item.title(), item.basis(),
                        text("kasl.review.plan.status." + item.status()
                                .name()),
                        item.memo(), item.action(), dateText(item.actionDueOn()),
                        followUp == null ? null : dateText(followUp.dueOn()),
                        followUp == null
                                ? null
                                : text("kasl.review.plan.follow-up." + followUp.state()
                                        .name()),
                        followUp == null ? null : dateText(followUp.doneOn()), review.summary(),
                        text("kasl.review.plan.group." + item.groupKey() + ".title"), item.checkText());
            }
        }
    }

    /** 이행 점검 미흡 항목의 조치 기록: 기록마다 한 줄. 같은 종류(PLAN_REVIEW)를 고르면 함께 담긴다. */
    private void planReviewActions(Csv csv, PlanExport plan) {
        csv.row(columns("kasl.review.export.plan-review-action.columns").toArray());
        for (PlanReviewRecord review : plan.reviews()) {
            for (PlanItemRow item : plan.items()
                    .getOrDefault(review.id(), List.of())) {
                PlanFollowUp followUp = plan.followUps()
                        .get(item.id());
                if (followUp == null) {
                    continue;
                }
                for (PlanActionView record : followUp.records()) {
                    csv.row(review.reviewedOn()
                            .toString(), item.number(), item.title(),
                            text("kasl.review.plan.action-kind." + record
                                    .kind()
                                    .name()),
                            dateTime(record.recordedAt()), record.recordedByName(), record.recordedByRole(),
                            dateText(record.doneOn()), dateText(record.newDueOn()), record.note(), record.doneBy(),
                            record.evidence());
                }
            }
        }
    }

    /** 기간 안의 이행 점검, 점검 id마다 항목, 항목 id마다 조치 상태. 두 파일이 함께 쓴다. */
    private record PlanExport(List<PlanReviewRecord> reviews, Map<Long, List<PlanItemRow>> items,
            Map<Long, PlanFollowUp> followUps) {
    }

    private PlanExport planExport(Span span) {
        Map<Long, List<PlanItemRow>> items = new HashMap<>();
        List<PlanItemRow> all = repository.planReviewItemsBetween(span.firstDay(), span.lastDay());
        for (PlanItemRow item : all) {
            items.computeIfAbsent(item.reviewId(), key -> new ArrayList<>())
                    .add(item);
        }
        long latestId = repository.lastPlanReview()
                .map(PlanReviewRecord::id)
                .orElse(0L);
        return new PlanExport(repository.planReviewsBetween(span.firstDay(), span.lastDay()), items,
                PlanFollowUps.of(all, repository.planActions(all.stream()
                        .filter(item -> item.status() == PlanItemStatus.INSUFFICIENT)
                        .map(PlanItemRow::id)
                        .toList()), latestId, KstTime.toDate(span.now())));
    }

    private static @Nullable String dateText(@Nullable LocalDate date) {
        return date == null ? null : date.toString();
    }

    /** 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 기록. */
    private void scaleDuties(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.scale-duty.columns").toArray());
        for (ScaleDutyRecord record : repository.scaleDutiesBetween(span.firstDay(), span.lastDay())) {
            String key = "kasl.review.export.scale-duty." + record.duty()
                    .key();
            csv.row(record.checkedOn()
                    .toString(), text(key),
                    text(key + "." + record.status()
                            .name()),
                    record.recordedByName(), record.recordedByRole());
        }
    }

    /** 해마다 이용·제공 내역을 알릴 의무가 있는지의 답. 통지 기록과 함께 담긴다. */
    private void usageNoticeTargets(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.usage-notice-target.columns").toArray());
        for (UsageNoticeTargetAnswer answer : repository.usageNoticeTargetsBetween(span.from(), span.to())) {
            csv.row(answer.forYear(), text("kasl.review.export.usage-notice-target." + answer.target()
                    .name()), answer.countedTotal(), dateTime(answer.recordedAt()), answer.recordedByName(),
                    answer.recordedByRole());
        }
    }

    /** 이용·제공 내역 통지 기록. 받은 사람의 목록은 담지 않는다(수만). */
    private void usageNotices(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.usage-notice.columns").toArray());
        for (UsageNoticeRecord notice : repository.usageNoticesBetween(span.firstDay(), span.lastDay())) {
            MailBatchResult mail = notice.mail();
            csv.row(notice.noticedOn()
                    .toString(),
                    text("kasl.review.export.usage-notice-method." + notice.method()
                            .name()),
                    notice.channel(), notice.recipientCount(), mail == null ? null : mail.sent(), mail == null
                            ? null
                            : mail.pending(),
                    mail == null ? null : mail.failed(), notice.summary(), notice
                            .recordedByName(),
                    notice.recordedByRole());
        }
    }

    private void privacyTrainings(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.privacy-training.columns").toArray());
        for (PrivacyTrainingRecord training : repository.privacyTrainingsBetween(span.firstDay(), span.lastDay())) {
            csv.row(training.trainedOn()
                    .toString(), String.join(", ", training.attendees()), training.otherAudience(), training.summary(),
                    training.recordedByName(), training.recordedByRole());
        }
    }

    private void dormantKeeps(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.dormant-account-keep.columns").toArray());
        for (DormantKeepRecord keep : repository.dormantKeepsBetween(span.from(), span.to())) {
            csv.row(dateTime(keep.decidedAt()), keep.displayName(), keep.roleName(), keep.reason(),
                    dateTime(keep.nextNoticeAt()), keep.decidedByName(), keep.decidedByRole());
        }
    }

    private void malwareScans(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.malware-scan.columns").toArray());
        List<MalwareScanRecord> scans = repository.malwareScansBetween(span.from(), span.to());
        long fullScans = 0;
        long signatureUpdates = 0;
        long detections = 0;
        Set<LocalDate> scannedDays = new HashSet<>();
        for (MalwareScanRecord scan : scans) {
            csv.row(dateTime(scan.finishedAt()), text("kasl.review.malware.kind." + scan.kind()
                    .name()), text("kasl.review.malware.result." + scan.result()), scan.signatureVersion(),
                    scan.scannedFiles(), scan.detections());
            if (scan.kind() == MalwareScanKind.FULL_SCAN) {
                fullScans++;
                detections += scan.detections() == null ? 0 : scan.detections();
                if (scan.result()
                        .equals("OK")) {
                    scannedDays.add(KstTime.toDate(scan.finishedAt()));
                }
            } else {
                signatureUpdates++;
            }
        }
        List<LocalDate> missed = missedDays(span, scannedDays);
        long quarantined = queries.countByAction("file.quarantine", span.from(), span.to());
        csv.blank();
        csv.row(text("kasl.review.export.malware-scan.total"));
        csv.row(text("kasl.review.export.malware-scan.total.full-scans"), fullScans);
        csv.row(text("kasl.review.export.malware-scan.total.signature-updates"), signatureUpdates);
        csv.row(text("kasl.review.export.malware-scan.total.detections"), detections);
        csv.row(text("kasl.review.export.malware-scan.total.quarantined"), quarantined);
        csv.row(text("kasl.review.export.malware-scan.total.missed-days"), missed.size());
        csv.row(text("kasl.review.export.malware-scan.total.missed-dates"), String.join(" ", missed.stream()
                .map(LocalDate::toString)
                .toList()));
    }

    /**
     * 파기 기록. 자동 삭제 작업이 시스템 이름으로 남긴 감사 기록({@code *purge})과 관리자가 직접 파기한 폼 제출을 한국 날짜·작업·근거별로 묶어 건수만 적는다. 무엇을 지웠는지의 식별자와
     * 개인정보는 담지 않는다.
     */
    private void destructionRegister(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.destruction-register.columns").toArray());
        long total = 0;
        for (DestructionEntry entry : queries.destructions(span.from(), span.to())) {
            String basis = entry.basis();
            csv.row(entry.day()
                    .toString(), actionLabel(entry.action()), entry.count(),
                    basis == null || basis.isBlank()
                            ? text("kasl.review.export.destruction-register.basis-default")
                            : basisLabel(basis));
            total += entry.count();
        }
        csv.blank();
        csv.row(text("kasl.review.export.destruction-register.total"), total);
        csv.row(text("kasl.review.export.destruction-register.note"));
    }

    /**
     * 감사 기록의 확인 결과: 적은 순서대로 확인 결과, 소명 요청, 소명을 한 줄씩. 감사 기록은 번호·시각·작업·행위자(관리자면 표시 이름)만 적고 접속지와 정보주체는 담지 않는다. 원문은 감사 로그에
     * 있다.
     */
    private void auditChecks(Csv csv, Span span) {
        csv.row(columns("kasl.review.export.audit-check.columns").toArray());
        for (AuditCheckExportRow row : checks.between(span.from(), span.to())) {
            AuditCheckVerdict verdict = row.verdict();
            String action = row.action();
            Instant occurredAt = row.occurredAt();
            List<String> followUps = new ArrayList<>();
            for (AuditCheckFollowUp followUp : row.followUps()) {
                followUps.add(text("kasl.audit.value.audit.followUps." + followUp.name()));
            }
            csv.row(dateTime(row.recordedAt()), text("kasl.review.export.audit-check.kind." + row.kind()
                    .name()), row.auditLogId(), occurredAt == null ? null : dateTime(occurredAt),
                    action == null ? null : AuditActionLabels.label(messages, action), actorLabel(row),
                    verdict == null ? null : text("kasl.audit.value.audit.verdict." + verdict.name()), row.note(),
                    String.join(", ", followUps), row.followUpOther(), row.subjectAdminName(), row.recordedByName(),
                    row.recordedByRole());
        }
    }

    /** 감사 기록의 행위자: 관리자는 지금 표시 이름, 그 밖은 행위자 종류의 이름. 파기된 기록은 빈 칸. */
    private @Nullable String actorLabel(AuditCheckExportRow row) {
        String actorType = row.actorType();
        if (actorType == null) {
            return null;
        }
        String displayName = row.actorDisplayName();
        if (displayName != null) {
            return displayName;
        }
        return label("kasl.review.export.audit-check.actor." + actorType, actorType);
    }

    private String label(String key, String fallback) {
        String value = messages.getMessage(key, null, fallback, KaslLocales.ADMIN_LOCALE);
        return value == null ? fallback : value;
    }

    /** 근거의 이름에 정해 둔 글이 있으면 그 글(관리자가 직접 파기한 까닭), 없으면 받은 이름 그대로. */
    private String basisLabel(String basis) {
        String value = messages.getMessage("kasl.review.export.destruction-register.basis." + basis, null, basis,
                KaslLocales.ADMIN_LOCALE);
        return value == null ? basis : value;
    }

    private String actionLabel(String action) {
        String key = "kasl.review.export.destruction-register.action." + action;
        String value = messages.getMessage(key, null, action, KaslLocales.ADMIN_LOCALE);
        return value == null ? action : value;
    }

    /**
     * 전체 검사가 성공한 기록이 없는 날. 요약을 쌓기 시작한 날부터 어제까지에서만 센다(쌓기 전의 날과 아직 검사 시각이 안 된 오늘은 빠진 날이 아니다).
     */
    private List<LocalDate> missedDays(Span span, Set<LocalDate> scannedDays) {
        Optional<LocalDate> firstLogged = repository.firstMalwareScanAt()
                .map(KstTime::toDate);
        if (firstLogged.isEmpty()) {
            return List.of();
        }
        LocalDate start = firstLogged.get()
                .isAfter(span.firstDay()) ? firstLogged.get() : span.firstDay();
        LocalDate yesterday = KstTime.toDate(span.now())
                .minusDays(1);
        LocalDate end = span.lastDay()
                .isBefore(yesterday) ? span.lastDay() : yesterday;
        List<LocalDate> missed = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            if (!scannedDays.contains(day)) {
                missed.add(day);
            }
        }
        return missed;
    }

    private List<Object> columns(String key) {
        List<Object> columns = new ArrayList<>();
        for (String column : text(key).split(",", -1)) {
            columns.add(column.strip());
        }
        return columns;
    }

    private String yesNo(boolean value) {
        return text(value ? "kasl.review.export.yes" : "kasl.review.export.no");
    }

    private String text(String key) {
        String value = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }

    private static String dateTime(Instant instant) {
        return KstTime.toDateTime(instant)
                .format(DATE_TIME);
    }

    private record Span(LocalDate firstDay, LocalDate lastDay, Instant from, Instant to, Instant now) {
    }
}
