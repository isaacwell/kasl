package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.compliance.PublicHolidays;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.AuditCheckViews.HolidayList;
import dev.isaacwell.kasl.review.AuditCheckViews.HolidayView;
import dev.isaacwell.kasl.review.AuditCheckViews.HolidayYearCheck;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.review.internal.ReviewAuditAction;
import dev.isaacwell.kasl.review.internal.Reviewer;
import dev.isaacwell.kasl.review.internal.SiteHolidayRepository.Row;
import dev.isaacwell.kasl.review.internal.SiteHolidayRepository;
import dev.isaacwell.kasl.review.internal.WorkHours;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 근무 시간 외 판정의 달력.
 *
 * <p>
 * 요일별 근무 시간과 판정에서 뺀 계정은 근무 시간의 이력({@link WorkHours})에서, 휴일은 DB의 휴일 표({@code kasl.site_holiday})에서 읽는다. 표에는 KASL이 「관공서의
 * 공휴일에 관한 규정」의 규칙으로 계산해 넣는 공휴일·대체공휴일·선거일과 최고관리자가 화면에서 더한 자체 휴무일·임시공휴일·선거일이 있다. 접속기록 점검의 이상 징후와 감사 로그 조회의 "근무 시간 외만"이 같은
 * 기준을 쓴다.
 *
 * <p>
 * 오늘(한국 시간) 이전 날짜의 휴일은 관리자가 더한 그날에만 지울 수 있다: 잘못 더한 것은 바로잡되, 지난 기록의 근무 시간 외 판정을 뒤에 바꿔 이상 징후를 숨길 수 없게 한다. 예약
 * 작업({@link #syncPublicHolidays()})도 오늘 이후의 날짜만 넣고 고친다. 넣고 고치고 지운 일은 모두 감사 로그에 남는다.
 */
@ModuleApi
public class WorkCalendar {

    /** 휴일로 더할 수 있는 날의 범위: 오늘부터 앞뒤로 이만큼(해). 잘못 적은 연도를 막는다. */
    static final int HOLIDAY_RANGE_YEARS = 3;

    /** 공휴일을 규칙으로 넣는 예약 작업의 감사 로그 행위자 이름({@code kasl.audit.system.holiday-rules}). */
    public static final String SYNC_ACTOR = "holiday-rules";

    /** 해마다의 공휴일 확인 알림이 끝나는 달: 다음 해 1월까지 보인다. 12월 1일부터 보인다. */
    private static final Month CHECK_LAST_MONTH = Month.JANUARY;

    /** 겹친 날의 이름 키를 잇는 표시({@code children+buddha}). */
    private static final Pattern KEY_SEPARATOR = Pattern.compile("\\+");

    private static final Logger log = LoggerFactory.getLogger(WorkCalendar.class);

    private final WorkHours workHours;

    private final SiteHolidayRepository repository;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final Clock clock;

    /**
     * @param workHours
     *            근무 시간의 이력과 판정에서 뺀 계정
     * @param repository
     *            휴일 표
     * @param auditLog
     *            감사 로그
     * @param messages
     *            공휴일의 이름
     * @param clock
     *            현재 시각의 출처
     */
    public WorkCalendar(WorkHours workHours, SiteHolidayRepository repository, AuditLog auditLog,
            MessageSource messages, Clock clock) {
        this.workHours = workHours;
        this.repository = repository;
        this.auditLog = auditLog;
        this.messages = messages;
        this.clock = clock;
    }

    /**
     * 근무 시간 외 기준: 근무 시간의 이력(기록마다 그때의 기준), 휴일 표, 판정에서 뺀 계정. 어느 기준도 휴일을 근무 시간 외로 보지 않으면 휴일 목록이 비어 있다.
     */
    @Transactional(readOnly = true)
    public AuditLogQuery.OffHours offHours() {
        List<AuditLogQuery.Rule> rules = workHours.rules();
        boolean anyHolidays = rules.stream()
                .anyMatch(rule -> rule.enabled() && rule.holidaysOff());
        List<LocalDate> holidays = anyHolidays ? repository.days() : List.of();
        return new AuditLogQuery.OffHours(rules, holidays, workHours.exemptions());
    }

    /**
     * 휴일 목록: KASL이 규칙으로 넣은 공휴일과 최고관리자가 더한 날, 해마다의 공휴일 확인.
     */
    @Transactional(readOnly = true)
    public HolidayList holidays() {
        LocalDate today = KstTime.today(clock);
        List<HolidayView> views = new ArrayList<>();
        for (Row row : repository.all()) {
            views.add(view(row, today));
        }
        return new HolidayList(workHours.current()
                .holidaysOff(), today, ComplianceDefaults.LUNAR_HOLIDAY_DATES.lastKey(),
                views, yearCheck(today));
    }

    /**
     * 휴일(자체 휴무일, 임시공휴일, 선거일)을 더한다. 이미 휴일인 날이면 거부한다.
     *
     * @throws InvalidInputException
     *             이름이나 종류가 틀렸거나, 날짜가 범위 밖이거나, 이미 휴일인 날일 때
     */
    @Transactional
    public HolidayView add(AdminPrincipal admin, SiteHolidayRequest request) {
        String name = request.name()
                .strip();
        if (name.isEmpty()) {
            throw InvalidInputException.of("name", "kasl.review.error.required");
        }
        if (!TextInputs.isSingleLine(name)) {
            throw InvalidInputException.of("name", "kasl.review.error.single-line");
        }
        if (!request.kind()
                .addableByAdmin()) {
            throw InvalidInputException.of("kind", "kasl.review.error.holiday-kind");
        }
        LocalDate date = request.date();
        LocalDate today = KstTime.today(clock);
        if (date.isBefore(today.minusYears(HOLIDAY_RANGE_YEARS)) || date.isAfter(today.plusYears(
                HOLIDAY_RANGE_YEARS))) {
            throw InvalidInputException.of("date", "kasl.review.error.holiday-range", HOLIDAY_RANGE_YEARS);
        }
        Optional<Row> existing = repository.findByDate(date);
        if (existing.isPresent()) {
            throw InvalidInputException.of("date", existing.get()
                    .source() == HolidaySource.KASL
                            ? "kasl.review.error.holiday-public"
                            : "kasl.review.error.holiday-duplicate");
        }
        long id = repository.insertByAdmin(date, request.kind(), name, Reviewer.of(admin), clock.instant())
                .orElseThrow(() -> InvalidInputException.of("date", "kasl.review.error.holiday-duplicate"));
        Row row = repository.find(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 휴일이 없습니다: " + id));
        auditLog.record(entry(ReviewAuditAction.HOLIDAY_ADD, row).build());
        return view(row, today);
    }

    /**
     * 최고관리자가 더한 휴일을 지운다. 오늘 이후의 날이거나, 지난 날이면 오늘(한국 시간) 더한 것이어야 한다.
     *
     * @throws NotFoundException
     *             그런 휴일이 없을 때
     * @throws ConflictException
     *             KASL이 규칙으로 넣은 공휴일이거나, 오늘 전의 날인데 더한 날이 지났을 때
     */
    @Transactional
    public void remove(long id) {
        Row row = repository.find(id)
                .orElseThrow(NotFoundException::new);
        if (row.source() == HolidaySource.KASL) {
            throw new ConflictException("kasl.review.error.holiday-statutory");
        }
        if (!removable(row, KstTime.today(clock))) {
            throw new ConflictException("kasl.review.error.holiday-past");
        }
        repository.delete(id);
        auditLog.record(entry(ReviewAuditAction.HOLIDAY_REMOVE, row).build());
    }

    /**
     * 그 해의 공휴일(선거일·임시공휴일)을 확인했다고 적는다. 점검 알림 "공휴일 확인"이 사라진다. 이미 확인한 해면 아무것도 하지 않는다.
     *
     * @throws InvalidInputException
     *             올해나 내년이 아닐 때
     */
    @Transactional
    public HolidayList confirmYear(AdminPrincipal admin, int year) {
        int thisYear = KstTime.today(clock)
                .getYear();
        if (year != thisYear && year != thisYear + 1) {
            throw InvalidInputException.of("year", "kasl.review.error.holiday-check-year");
        }
        if (repository.insertCheck(year, Reviewer.of(admin))) {
            auditLog.record(AuditEntry.builder(ReviewAuditAction.HOLIDAY_CHECK)
                    .target("site-holiday-check", year)
                    .detail("year", year)
                    .build());
        }
        return holidays();
    }

    /**
     * 그날이 기간의 말일을 다음 날로 미루는 날인지 (민법 제161조: 기간의 말일이 토요일 또는 공휴일이면 그 다음 날로 끝난다). 토요일·일요일과 휴일 표의 공휴일·대체공휴일·선거일·임시공휴일이 그렇다.
     * 자체 휴무일은 공휴일이 아니라서 넣지 않는다. 근무 시간 외 판정의 설정(주말·공휴일을 근무 시간 외로 볼지)과 관계없다. 기관 등의 요청 기한에 쓴다.
     */
    @Transactional(readOnly = true)
    public boolean isStatutoryHoliday(LocalDate day) {
        if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return true;
        }
        return repository.findByDate(day)
                .map(row -> row.kind() != HolidayKind.ORGANIZATION)
                .orElse(false);
    }

    /**
     * 그 해의 공휴일 가운데 규칙으로 계산할 수 없어 최고관리자가 등록한 날(임시공휴일, 선거일). 자체 휴무일은 공휴일이 아니라서 넣지 않는다.
     */
    @Transactional(readOnly = true)
    public List<LocalDate> declaredPublicHolidays(int year) {
        return repository.between(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
                .stream()
                .filter(row -> row.source() == HolidaySource.ADMIN && row.kind() != HolidayKind.ORGANIZATION)
                .map(Row::date)
                .toList();
    }

    /**
     * 점검 알림 "공휴일 확인": 12월 1일부터 다음 해 1월 31일까지(한국 시간), 그 해(12월이면 다음 해)를 확인하지 않았으면 알린다.
     */
    @Transactional(readOnly = true)
    public List<ReviewAlert> alerts() {
        HolidayYearCheck check = yearCheck(KstTime.today(clock));
        if (check == null || check.checkedAt() != null) {
            return List.of();
        }
        return List.of(new ReviewAlert(CoreReviewAlertType.HOLIDAYS_CHECK_DUE, "next-year", null, null, List.of(
                String.valueOf(check.year()))));
    }

    /**
     * 올해와 내년의 법정 공휴일을 규칙으로 계산해 휴일 표에 맞춘다. 매일 예약 작업과 앱 시작 때 돈다.
     *
     * <ul>
     * <li>오늘 이후의 빠진 날을 넣는다. 그날 최고관리자가 더한 날이 있으면 그대로 둔다.
     * <li>KASL 업데이트로 규칙이 바뀌어 오늘 이후의 KASL 행이 계산과 다르면 종류·이름을 고치고, 계산에 없으면 지운다.
     * <li>오늘 전의 행은 넣지도 고치지도 지우지도 않는다.
     * </ul>
     *
     * 넣고 고치고 지운 일은 행위자 {@value #SYNC_ACTOR}로 감사 로그에 남는다. 음력 날짜 표에 없는 해는 건너뛴다.
     *
     * @return 바꾼 행 수(넣기, 고치기, 지우기)
     */
    @Transactional
    public int syncPublicHolidays() {
        LocalDate today = KstTime.today(clock);
        int changed = 0;
        for (int year = today.getYear(); year <= today.getYear() + 1; year++) {
            if (!PublicHolidays.covers(year)) {
                log.warn("{}년의 음력 공휴일 날짜가 없어 공휴일을 넣지 않았습니다. KASL을 업데이트해야 합니다", year);
                continue;
            }
            LocalDate from = year == today.getYear() ? today : LocalDate.of(year, 1, 1);
            LocalDate to = LocalDate.of(year, 12, 31);
            List<Row> existing = repository.between(LocalDate.of(year, 1, 1), to);
            List<LocalDate> others = new ArrayList<>();
            for (Row row : existing) {
                if (row.source() == HolidaySource.ADMIN && (row.kind() == HolidayKind.ELECTION
                        || row.kind() == HolidayKind.TEMPORARY)) {
                    others.add(row.date());
                }
            }
            Map<LocalDate, PublicHolidays.Holiday> wanted = new HashMap<>();
            for (PublicHolidays.Holiday holiday : PublicHolidays.of(year, others)) {
                if (!holiday.date()
                        .isBefore(from)) {
                    wanted.put(holiday.date(), holiday);
                }
            }
            Map<LocalDate, Row> byDate = new HashMap<>();
            for (Row row : existing) {
                byDate.put(row.date(), row);
            }
            for (Row row : existing) {
                if (row.source() != HolidaySource.KASL || row.date()
                        .isBefore(from)) {
                    continue;
                }
                PublicHolidays.Holiday holiday = wanted.get(row.date());
                if (holiday == null) {
                    repository.delete(row.id());
                    auditLog.record(entry(ReviewAuditAction.HOLIDAY_REMOVE, row).actor(AuditActor.system(SYNC_ACTOR))
                            .channel(AuditChannel.SYSTEM)
                            .build());
                    changed++;
                    continue;
                }
                HolidayKind kind = HolidayKind.valueOf(holiday.kind()
                        .name());
                if (kind != row.kind() || !holiday.key()
                        .equals(row.ruleKey())) {
                    repository.updateKasl(row.id(), kind, holiday.key());
                    auditLog.record(AuditEntry.builder(ReviewAuditAction.HOLIDAY_CHANGE)
                            .actor(AuditActor.system(SYNC_ACTOR))
                            .channel(AuditChannel.SYSTEM)
                            .target("site-holiday", row.id())
                            .detail("date", row.date()
                                    .toString())
                            .detail("before", name(row))
                            .detail("after", ruleName(holiday.key(), kind))
                            .detail("holidayKind", kind.name())
                            .build());
                    changed++;
                }
            }
            for (PublicHolidays.Holiday holiday : wanted.values()
                    .stream()
                    .sorted((a, b) -> a.date()
                            .compareTo(b.date()))
                    .toList()) {
                if (byDate.containsKey(holiday.date())) {
                    continue;
                }
                HolidayKind kind = HolidayKind.valueOf(holiday.kind()
                        .name());
                Optional<Long> id = repository.insertByKasl(holiday.date(), kind, holiday.key());
                if (id.isEmpty()) {
                    continue;
                }
                Row row = repository.find(id.get())
                        .orElseThrow();
                auditLog.record(entry(ReviewAuditAction.HOLIDAY_ADD, row).actor(AuditActor.system(SYNC_ACTOR))
                        .channel(AuditChannel.SYSTEM)
                        .build());
                changed++;
            }
        }
        return changed;
    }

    /** 12월~1월이면 확인할 해와 그 확인 기록. 그 밖의 때는 {@code null}. */
    private @Nullable HolidayYearCheck yearCheck(LocalDate today) {
        int year;
        if (today.getMonth() == Month.DECEMBER) {
            year = today.getYear() + 1;
        } else if (today.getMonth()
                .compareTo(CHECK_LAST_MONTH) <= 0) {
            year = today.getYear();
        } else {
            return null;
        }
        return repository.findCheck(year)
                .map(check -> new HolidayYearCheck(year, check.checkedAt(), check.checkedByName()))
                .orElse(new HolidayYearCheck(year, null, null));
    }

    private AuditEntry.Builder entry(ReviewAuditAction action, Row row) {
        return AuditEntry.builder(action)
                .target("site-holiday", row.id())
                .detail("date", row.date()
                        .toString())
                .detail("holidayKind", row.kind()
                        .name())
                .detail("holidaySource", row.source()
                        .name())
                .detail("name", name(row));
    }

    /** 지울 수 있는지: 관리자가 더한 날이고, 오늘 이후이거나 오늘(한국 시간) 더한 것이다. */
    private static boolean removable(Row row, LocalDate today) {
        return row.source() == HolidaySource.ADMIN && (!row.date()
                .isBefore(today)
                || KstTime.toDate(row.createdAt())
                        .equals(today));
    }

    private HolidayView view(Row row, LocalDate today) {
        return new HolidayView(row.id(), row.date(), name(row), row.kind(), row.source(), row.createdAt(), row
                .createdByName(), removable(row, today));
    }

    /** 행의 이름: 관리자가 적은 이름, KASL이 넣은 행이면 규정의 이름. */
    private String name(Row row) {
        if (row.name() != null) {
            return row.name();
        }
        return ruleName(Objects.requireNonNull(row.ruleKey()), row.kind());
    }

    /** 규정의 이름. 겹친 날은 "추석 연휴·개천절", 대체공휴일은 "대체공휴일(설날 연휴)"이다. */
    private String ruleName(String key, HolidayKind kind) {
        List<String> names = new ArrayList<>();
        for (String part : KEY_SEPARATOR.splitAsStream(key)
                .toList()) {
            names.add(message("kasl.review.holiday." + part));
        }
        String joined = String.join("·", names);
        if (kind != HolidayKind.SUBSTITUTE) {
            return joined;
        }
        String substitute = messages.getMessage("kasl.review.holiday.substitute", new Object[]{joined}, joined,
                KaslLocales.ADMIN_LOCALE);
        return substitute == null ? joined : substitute;
    }

    private String message(String key) {
        String found = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return found == null ? key : found;
    }
}
