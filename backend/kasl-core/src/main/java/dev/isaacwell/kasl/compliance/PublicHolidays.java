package dev.isaacwell.kasl.compliance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * R-HOLIDAY 「관공서의 공휴일에 관한 규정」 제2조(공휴일)·제3조(대체공휴일)를 규칙으로 계산한다.
 *
 * <p>
 * 공휴일의 목록과 대체공휴일 대상({@link ComplianceDefaults#PUBLIC_HOLIDAY_RULES}), 음력 공휴일의 양력 날짜
 * 표({@link ComplianceDefaults#LUNAR_HOLIDAY_DATES}), 이미 정해진 선거일({@link ComplianceDefaults#ELECTION_DAYS})은
 * {@link ComplianceDefaults}에 있고, 여기는 그 값으로 한 해의 공휴일을 만드는 계산만 한다. 일요일(제2조 제1호)은 주말 설정이 따로 다루므로 목록에 넣지 않는다. 정부가 수시로 정하는
 * 임시공휴일(제11호)과 아직 정해지지 않은 선거일은 규칙으로 만들 수 없어 사이트가 화면에서 더한다.
 *
 * <p>
 * 대체공휴일(제3조)은 다음과 같다. 비공휴일은 제2조의 공휴일이 아닌 날이다.
 * <ul>
 * <li>① 아래의 어느 하나면 그 다음의 첫 번째 비공휴일이 대체공휴일이다. 1호: 국경일·부처님오신날·노동절·어린이날·기독탄신일이 토요일이나 일요일과 겹친다. 2호: 설·추석 연휴가 일요일과 겹친다. 3호:
 * 그 공휴일들이 토·일요일이 아닌 날에 제2호~제10호의 다른 공휴일과 겹친다.
 * <li>② 대체공휴일이 같은 날에 겹치면 그 다음의 첫 번째 비공휴일까지 대체공휴일이다.
 * <li>③ 대체공휴일이 토요일이면 그 다음의 첫 번째 비공휴일이다.
 * </ul>
 *
 * <p>
 * 1월 1일과 현충일은 대체공휴일이 없다. 한 날에 공휴일이 여럿 겹쳐도 그날 하루를 잃은 것이므로 대체공휴일은 하나다(2025년 5월 5일 어린이날·부처님오신날의 대체공휴일이 5월 6일 하루였다).
 */
public final class PublicHolidays {

    /** 공휴일의 종류. */
    public enum Kind {
        /** 제2조 제2호~제10호의 공휴일. */
        PUBLIC,
        /** 제3조의 대체공휴일. */
        SUBSTITUTE,
        /** 제2조 제10호의2의 선거일. */
        ELECTION
    }

    /** 제3조 ①의 대체공휴일 대상. */
    public enum Substitute {
        /** 대체공휴일이 없다(1월 1일, 현충일). */
        NONE,
        /** 토요일·일요일과 겹치거나 평일에 다른 공휴일과 겹치면(1호, 3호). */
        SATURDAY_OR_SUNDAY,
        /** 일요일과 겹치거나 평일에 다른 공휴일과 겹치면(2호, 3호: 설·추석 연휴). */
        SUNDAY
    }

    /** 음력 날짜로 정해진 공휴일. 양력 날짜는 {@link LunarDates}의 표에서 찾는다. */
    public enum LunarDay {
        /** 음력 1월 1일. */
        SEOLLAL,
        /** 음력 4월 8일. */
        BUDDHAS_BIRTHDAY,
        /** 음력 8월 15일. */
        CHUSEOK
    }

    /**
     * 공휴일 하나의 규칙.
     *
     * @param key
     *            이름의 키(화면의 이름은 {@code kasl.review.holiday.<key>})
     * @param solar
     *            양력 날짜. 음력이면 {@code null}
     * @param lunar
     *            음력 날짜. 양력이면 {@code null}
     * @param withEveAndNextDay
     *            전날과 다음 날도 공휴일인지(설날, 추석)
     * @param substitute
     *            대체공휴일 대상
     */
    public record Rule(String key, @Nullable MonthDay solar, @Nullable LunarDay lunar, boolean withEveAndNextDay,
            Substitute substitute) {

        /** 양력 날짜의 공휴일. */
        public static Rule solar(String key, int month, int day, Substitute substitute) {
            return new Rule(key, MonthDay.of(month, day), null, false, substitute);
        }

        /** 음력 날짜의 공휴일. */
        public static Rule lunar(String key, LunarDay lunar, boolean withEveAndNextDay, Substitute substitute) {
            return new Rule(key, null, lunar, withEveAndNextDay, substitute);
        }
    }

    /**
     * 한 해의 음력 공휴일의 양력 날짜.
     *
     * @param seollal
     *            설날(음력 1월 1일)
     * @param buddhasBirthday
     *            부처님오신날(음력 4월 8일)
     * @param chuseok
     *            추석(음력 8월 15일)
     */
    public record LunarDates(LocalDate seollal, LocalDate buddhasBirthday, LocalDate chuseok) {

        /** 그 음력 날짜의 양력 날짜. */
        public LocalDate get(LunarDay day) {
            return switch (day) {
                case SEOLLAL -> seollal;
                case BUDDHAS_BIRTHDAY -> buddhasBirthday;
                case CHUSEOK -> chuseok;
            };
        }
    }

    /**
     * 계산한 공휴일 하나.
     *
     * @param date
     *            날짜
     * @param kind
     *            종류
     * @param key
     *            이름의 키. 대체공휴일은 원래 공휴일의 키를 {@code +}로 이은 것이다(예: {@code children+buddha})
     */
    public record Holiday(LocalDate date, Kind kind, String key) {
    }

    private PublicHolidays() {
    }

    /** 그 해를 계산할 수 있는지: 음력 날짜 표에 그 해가 있어야 한다. 표에 없는 해는 KASL 업데이트로 더한다. */
    public static boolean covers(int year) {
        return ComplianceDefaults.LUNAR_HOLIDAY_DATES.containsKey(year);
    }

    /**
     * 한 해의 공휴일과 대체공휴일(날짜순).
     *
     * @param year
     *            해
     * @param otherHolidays
     *            규칙 밖의 공휴일(사이트가 더한 선거일·임시공휴일). 대체공휴일이 이 날에 오지 않게 건너뛴다
     * @throws IllegalArgumentException
     *             음력 날짜 표에 없는 해일 때({@link #covers(int)})
     */
    public static List<Holiday> of(int year, Collection<LocalDate> otherHolidays) {
        LunarDates lunar = ComplianceDefaults.LUNAR_HOLIDAY_DATES.get(year);
        if (lunar == null) {
            throw new IllegalArgumentException("음력 공휴일 날짜 표에 없는 해: " + year);
        }
        // 날짜 → 그날의 공휴일 규칙들(겹치는 날을 알아보려고 모은다)
        SortedMap<LocalDate, List<Rule>> days = new TreeMap<>();
        for (Rule rule : ComplianceDefaults.PUBLIC_HOLIDAY_RULES) {
            LocalDate day = rule.solar() != null
                    ? rule.solar()
                            .atYear(year)
                    : lunar.get(Objects.requireNonNull(rule.lunar()));
            List<LocalDate> span = rule.withEveAndNextDay()
                    ? List.of(day.minusDays(1), day, day.plusDays(1))
                    : List.of(day);
            for (LocalDate each : span) {
                days.computeIfAbsent(each, ignored -> new ArrayList<>())
                        .add(rule);
            }
        }
        Set<LocalDate> blocked = new HashSet<>(days.keySet());
        blocked.addAll(otherHolidays);
        List<Holiday> result = new ArrayList<>();
        for (Map.Entry<LocalDate, String> election : ComplianceDefaults.ELECTION_DAYS.entrySet()) {
            if (election.getKey()
                    .getYear() == year) {
                blocked.add(election.getKey());
                if (!days.containsKey(election.getKey())) {
                    result.add(new Holiday(election.getKey(), Kind.ELECTION, election.getValue()));
                }
            }
        }
        for (Map.Entry<LocalDate, List<Rule>> entry : days.entrySet()) {
            LocalDate day = entry.getKey();
            List<Rule> rules = entry.getValue();
            String key = String.join("+", rules.stream()
                    .map(Rule::key)
                    .distinct()
                    .toList());
            result.add(new Holiday(day, Kind.PUBLIC, key));
            List<Rule> owing = owing(day, rules);
            if (owing.isEmpty()) {
                continue;
            }
            LocalDate substitute = day.plusDays(1);
            while (isWeekend(substitute) || blocked.contains(substitute)) {
                substitute = substitute.plusDays(1);
            }
            blocked.add(substitute);
            result.add(new Holiday(substitute, Kind.SUBSTITUTE, String.join("+", owing.stream()
                    .map(Rule::key)
                    .distinct()
                    .toList())));
        }
        result.sort((a, b) -> a.date()
                .compareTo(b.date()));
        return List.copyOf(result);
    }

    /** 그날의 공휴일 가운데 대체공휴일이 생기는 것(제3조 ①). 없으면 빈 목록. */
    private static List<Rule> owing(LocalDate day, List<Rule> rules) {
        DayOfWeek dayOfWeek = day.getDayOfWeek();
        List<Rule> owing = new ArrayList<>();
        for (Rule rule : rules) {
            boolean owes = switch (rule.substitute()) {
                case NONE -> false;
                // 1호: 토·일요일과 겹침
                case SATURDAY_OR_SUNDAY -> isWeekend(day);
                // 2호: 일요일과 겹침
                case SUNDAY -> dayOfWeek == DayOfWeek.SUNDAY;
            };
            // 3호: 토·일요일이 아닌 날에 다른 공휴일과 겹침
            boolean overlaps = rule.substitute() != Substitute.NONE && !isWeekend(day) && rules.size() > 1;
            if (owes || overlaps) {
                owing.add(rule);
            }
        }
        return owing;
    }

    private static boolean isWeekend(LocalDate day) {
        DayOfWeek dayOfWeek = day.getDayOfWeek();
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }
}
