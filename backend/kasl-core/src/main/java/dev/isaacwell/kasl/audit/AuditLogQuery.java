package dev.isaacwell.kasl.audit;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.db.SqlFragment;
import java.util.Collections;

/**
 * 감사 로그 조회 조건. 적은 조건을 모두 만족하는 행을 찾는다. {@link #builder()}로 만든다.
 *
 * @param from
 *            이 시각부터(포함)
 * @param to
 *            이 시각 전까지(제외)
 * @param actorType
 *            행위자 종류
 * @param actorId
 *            행위자 계정 id
 * @param channel
 *            경로
 * @param actions
 *            작업 종류 코드. 비어 있으면 모두
 * @param targetType
 *            대상의 종류
 * @param targetId
 *            대상의 id
 * @param subjectRef
 *            정보주체 참조. 목록 열람처럼 참조가 여럿인 행은 그중 하나와 같으면 찾는다
 * @param ip
 *            방문자 IP(같은 주소)
 * @param text
 *            행위자 이름이나 대상 이름에 들어 있는 글. {@code LIKE} 패턴이다({@code SearchPattern.contains}로 만든다)
 * @param actorName
 *            행위자를 이름으로 찾는 조건. 없으면 {@code null}
 * @param targetName
 *            대상을 이름·제목·번호로 찾는 조건. 없으면 {@code null}
 * @param subjectRefs
 *            정보주체 참조들 가운데 하나라도 든 행(이름·이메일로 찾은 참조). 조건이 없으면 {@code null}, 빈 목록이면 찾는 행이 없다
 * @param offHours
 *            근무 시간 외(한국 시간)의 기록만 찾는 조건. 없으면 {@code null}
 * @param checked
 *            확인 결과가 있는 기록만({@code true}), 없는 기록만({@code false}). 조건이 없으면 {@code null}
 * @param verdict
 *            가장 최근 확인 결과의 판단이 이것인 기록만. 조건이 없으면 {@code null}
 */
public record AuditLogQuery(@Nullable Instant from, @Nullable Instant to, @Nullable AuditActorType actorType,
        @Nullable Long actorId, @Nullable AuditChannel channel, List<String> actions, @Nullable String targetType,
        @Nullable String targetId, @Nullable String subjectRef, @Nullable String ip, @Nullable String text,
        @Nullable ActorName actorName, @Nullable TargetName targetName, @Nullable List<String> subjectRefs,
        @Nullable OffHours offHours, @Nullable Boolean checked, @Nullable AuditCheckVerdict verdict) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public AuditLogQuery {
        actions = List.copyOf(actions);
        subjectRefs = subjectRefs == null ? null : List.copyOf(subjectRefs);
    }

    /**
     * 행위자를 이름으로 찾는 조건. 셋 가운데 하나라도 맞으면 찾는다.
     *
     * @param pattern
     *            기록 시점의 행위자 이름(관리자의 로그인 아이디, 자동 처리의 이름)에 든 글({@code LIKE} 패턴)
     * @param systemNames
     *            표시 이름이 검색어와 맞은 자동 처리의 이름들("신고"로 찾으면 {@code report})
     * @param memberIds
     *            지금 이름·이메일이 맞은 회원의 번호들(회원의 이름은 기록에 없다)
     */
    public record ActorName(String pattern, List<String> systemNames, List<Long> memberIds) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public ActorName {
            systemNames = List.copyOf(systemNames);
            memberIds = List.copyOf(memberIds);
        }
    }

    /**
     * 대상을 이름·제목·번호로 찾는 조건. 셋 가운데 하나라도 맞으면 찾는다.
     *
     * @param pattern
     *            기록 시점의 대상 이름(글 제목, 계정 이름)에 든 글({@code LIKE} 패턴)
     * @param exactId
     *            검색어가 숫자면 그 번호의 대상. 아니면 {@code null}
     * @param idsByType
     *            지금 이름이 맞은 대상의 번호들(종류별, 회원처럼 이름이 기록에 없는 대상)
     */
    public record TargetName(String pattern, @Nullable String exactId, Map<String, List<String>> idsByType) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public TargetName {
            Map<String, List<String>> copied = new LinkedHashMap<>();
            idsByType.forEach((type, ids) -> copied.put(type, List.copyOf(ids)));
            idsByType = Collections.unmodifiableMap(copied);
        }
    }

    /** 한국 시간대. */
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 기록 시각의 한국 시간(SQL). */
    private static final String KST = "(l.occurred_at AT TIME ZONE 'Asia/Seoul')";

    /** 기록 시각의 한국 시간으로 0시부터의 분(SQL). */
    private static final String MINUTE = "(EXTRACT(HOUR FROM " + KST + ") * 60 + EXTRACT(MINUTE FROM " + KST + "))";

    /** 하루의 분. */
    private static final int MINUTES_PER_DAY = 24 * 60;

    /**
     * 근무 시간 외의 조건. 기록의 시각(한국 시간)에 적용되던 근무 시간으로 판정한다.
     *
     * <p>
     * 그 요일의 근무 시간 밖이거나 쉬는 요일이면 근무 시간 외다. 휴일을 근무 시간 외로 보는 기준이면 휴일 표의 날도 그렇다. 모든 계정의 판정을 끈 기간의 기록과, 그때 판정에서 뺀 계정의 기록은 근무
     * 시간 외가 아니다.
     *
     * <p>
     * 접속기록 점검의 이상 징후(근무 시간 외 로그인·개인정보 열람)와 감사 로그 조회의 "근무 시간 외만"이 같은 식을 쓴다({@link #sql(String)}).
     *
     * @param rules
     *            기준의 이력(적용 시작 순). 앞 기준은 다음 기준의 시작에서 끝난다. 처음 기준은 그 앞의 모든 기록에도 적용한다
     * @param holidays
     *            휴일 표의 날(공휴일과 사이트가 더한 휴무일)
     * @param exemptions
     *            판정에서 뺀 계정과 그 기간
     */
    public record OffHours(List<Rule> rules, List<LocalDate> holidays, List<Exemption> exemptions) {

        /**
         * 목록을 고칠 수 없게 복사하고 기준을 시작 순으로 놓는다.
         */
        public OffHours {
            rules = rules.stream()
                    .sorted(Comparator.comparing(Rule::from))
                    .toList();
            holidays = List.copyOf(holidays);
            exemptions = List.copyOf(exemptions);
        }

        /**
         * 감사 기록 {@code l}이 근무 시간 외인지의 SQL 조건. 인자 이름은 모두 {@code prefix}로 시작하고({@code <prefix>R<n>From},
         * {@code <prefix>Holidays}, {@code <prefix>X<n>Id} 등), 값은 {@link #params(String)}가 준다. 요일별 시각은 검증한 정수라 식에 바로
         * 넣는다.
         *
         * @param prefix
         *            인자 이름의 접두어(다른 인자와 겹치지 않게)
         */
        public SqlFragment sql(@CompileTimeConstant String prefix) {
            List<SqlFragment> periods = new ArrayList<>();
            for (int i = 0; i < rules.size(); i++) {
                Rule rule = rules.get(i);
                if (!rule.enabled()) {
                    continue;
                }
                List<SqlFragment> parts = new ArrayList<>();
                if (i > 0) {
                    parts.add(SqlFragment.of("l.occurred_at >= ")
                            .append(SqlFragment.parameter(prefix + "R" + i + "From")));
                }
                if (i + 1 < rules.size()) {
                    parts.add(SqlFragment.of("l.occurred_at < ")
                            .append(SqlFragment.parameter(prefix + "R" + (i + 1) + "From")));
                }
                parts.add(rule.offSql(prefix, !holidays.isEmpty()));
                periods.add(SqlFragment.of("(")
                        .append(SqlFragment.join(" AND ", parts))
                        .append(")"));
            }
            if (periods.isEmpty()) {
                return SqlFragment.of("FALSE");
            }
            SqlFragment condition = SqlFragment.of("(")
                    .append(SqlFragment.join(" OR ", periods))
                    .append(")");
            if (exemptions.isEmpty()) {
                return condition;
            }
            List<SqlFragment> exempt = new ArrayList<>();
            for (int i = 0; i < exemptions.size(); i++) {
                String name = prefix + "X" + i;
                SqlFragment part = SqlFragment.of("(l.actor_type = 'ADMIN' AND l.actor_id = ")
                        .append(SqlFragment.parameter(name + "Id"))
                        .append(" AND l.occurred_at >= ")
                        .append(SqlFragment.parameter(name + "From"));
                if (exemptions.get(i)
                        .until() != null) {
                    part = part.append(" AND l.occurred_at < ")
                            .append(SqlFragment.parameter(name + "Until"));
                }
                exempt.add(part.append(")"));
            }
            return SqlFragment.of("(")
                    .append(condition)
                    .append(" AND NOT (")
                    .append(SqlFragment.join(" OR ", exempt))
                    .append("))");
        }

        /**
         * {@link #sql(String)}의 인자 값.
         */
        public Map<String, Object> params(String prefix) {
            Map<String, Object> params = new LinkedHashMap<>();
            for (int i = 1; i < rules.size(); i++) {
                params.put(prefix + "R" + i + "From", Timestamp.from(rules.get(i)
                        .from()));
            }
            if (!holidays.isEmpty()) {
                // 배열 글자({2026-01-01,...})로 넘긴다: 배열 값을 그대로 넘기면 묶음 인자로 펼쳐질 수 있다
                params.put(prefix + "Holidays", holidays.stream()
                        .map(LocalDate::toString)
                        .collect(Collectors.joining(",", "{", "}")));
            }
            for (int i = 0; i < exemptions.size(); i++) {
                Exemption exemption = exemptions.get(i);
                params.put(prefix + "X" + i + "Id", exemption.adminId());
                params.put(prefix + "X" + i + "From", Timestamp.from(exemption.from()));
                Instant until = exemption.until();
                if (until != null) {
                    params.put(prefix + "X" + i + "Until", Timestamp.from(until));
                }
            }
            return params;
        }

        /**
         * 그 시각에 그 관리자(관리자가 아니면 {@code null})가 남긴 기록이 근무 시간 외인지. {@link #sql(String)}과 같은 판정이다.
         */
        public boolean contains(Instant at, @Nullable Long adminId) {
            Rule rule = rules.isEmpty() ? null : rules.get(0);
            for (Rule candidate : rules) {
                if (!candidate.from()
                        .isAfter(at)) {
                    rule = candidate;
                }
            }
            if (rule == null || !rule.enabled()) {
                return false;
            }
            if (adminId != null) {
                for (Exemption exemption : exemptions) {
                    Instant until = exemption.until();
                    if (exemption.adminId() == adminId && !at.isBefore(exemption.from()) && (until == null || at
                            .isBefore(until))) {
                        return false;
                    }
                }
            }
            LocalDateTime kst = LocalDateTime.ofInstant(at, SEOUL);
            if (rule.holidaysOff() && holidays.contains(kst.toLocalDate())) {
                return true;
            }
            WorkTime time = rule.days()
                    .get(kst.getDayOfWeek());
            if (time == null) {
                return true;
            }
            int minute = kst.getHour() * 60 + kst.getMinute();
            return minute < time.startMinute() || minute >= time.endMinute();
        }
    }

    /**
     * 근무 시간 외 판정의 기준 하나.
     *
     * @param from
     *            적용 시작
     * @param enabled
     *            판정을 하는지. 거짓이면 이 기준이 적용되는 동안 근무 시간 외인 기록이 없다(모든 계정의 판정 끄기)
     * @param holidaysOff
     *            휴일 표의 날을 종일 근무 시간 외로 보는지
     * @param days
     *            요일별 근무 시간. 없는 요일은 쉬는 요일이다
     */
    public record Rule(Instant from, boolean enabled, boolean holidaysOff, Map<DayOfWeek, WorkTime> days) {

        /**
         * 표를 고칠 수 없게 복사한다.
         */
        public Rule {
            EnumMap<DayOfWeek, WorkTime> copy = new EnumMap<>(DayOfWeek.class);
            copy.putAll(days);
            days = Collections.unmodifiableMap(copy);
        }

        /** 이 기준이 적용되는 기록이 근무 시간 외인지의 SQL 조건(기간 조건은 뺀 것). */
        SqlFragment offSql(String prefix, boolean hasHolidays) {
            SqlFragment cases = SqlFragment.of("CASE CAST(EXTRACT(ISODOW FROM " + KST + ") AS integer)");
            for (DayOfWeek day : DayOfWeek.values()) {
                WorkTime time = days.get(day);
                cases = cases.append(" WHEN ")
                        .append(SqlFragment.number(day.getValue()))
                        .append(" THEN ");
                if (time == null) {
                    cases = cases.append("TRUE");
                } else {
                    cases = cases.append("(" + MINUTE + " < ")
                            .append(SqlFragment.number(time.startMinute()))
                            .append(" OR " + MINUTE + " >= ")
                            .append(SqlFragment.number(time.endMinute()))
                            .append(")");
                }
            }
            cases = cases.append(" END");
            if (holidaysOff && hasHolidays) {
                return SqlFragment.of("(")
                        .append(cases)
                        .append(" OR CAST(" + KST + " AS date) = ANY(CAST(")
                        .append(SqlFragment.parameter(prefix + "Holidays"))
                        .append(" AS date[])))");
            }
            return SqlFragment.of("(")
                    .append(cases)
                    .append(")");
        }
    }

    /**
     * 하루의 근무 시간(한국 시간, 0시부터의 분). 끝은 포함하지 않는다.
     *
     * @param startMinute
     *            시작(0~1439)
     * @param endMinute
     *            끝(1~1440, 시작보다 뒤)
     */
    public record WorkTime(int startMinute, int endMinute) {

        /**
         * @throws IllegalArgumentException
         *             범위 밖이거나 시작이 끝보다 늦을 때
         */
        public WorkTime {
            if (startMinute < 0 || endMinute > MINUTES_PER_DAY || startMinute >= endMinute) {
                throw new IllegalArgumentException("근무 시간의 시작과 끝(분)이 잘못됐습니다: " + startMinute + "~" + endMinute);
            }
        }
    }

    /**
     * 근무 시간 외 판정에서 뺀 계정 하나의 기간.
     *
     * @param adminId
     *            관리자 계정 id
     * @param from
     *            시작(포함)
     * @param until
     *            끝(제외). 끝나지 않았으면 {@code null}
     */
    public record Exemption(long adminId, Instant from, @Nullable Instant until) {
    }

    /**
     * 조건 없이 모든 행.
     */
    public static AuditLogQuery all() {
        return builder().build();
    }

    /**
     * 조건을 만들기 시작한다.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * {@link AuditLogQuery}를 만든다.
     */
    public static final class Builder {

        private @Nullable Instant from;

        private @Nullable Instant to;

        private @Nullable AuditActorType actorType;

        private @Nullable Long actorId;

        private @Nullable AuditChannel channel;

        private final List<String> actions = new ArrayList<>();

        private @Nullable String targetType;

        private @Nullable String targetId;

        private @Nullable String subjectRef;

        private @Nullable String ip;

        private @Nullable String text;

        private @Nullable ActorName actorName;

        private @Nullable TargetName targetName;

        private @Nullable List<String> subjectRefs;

        private @Nullable OffHours offHours;

        private @Nullable Boolean checked;

        private @Nullable AuditCheckVerdict verdict;

        private Builder() {
        }

        /**
         * 기간: {@code from}부터(포함) {@code to} 전까지(제외). 한쪽만 줄 수 있다.
         */
        public Builder between(@Nullable Instant from, @Nullable Instant to) {
            this.from = from;
            this.to = to;
            return this;
        }

        /**
         * 행위자.
         */
        public Builder actor(AuditActorType type, @Nullable Long id) {
            this.actorType = type;
            this.actorId = id;
            return this;
        }

        /**
         * 경로.
         */
        public Builder channel(AuditChannel channel) {
            this.channel = channel;
            return this;
        }

        /**
         * 작업 종류. 여러 번 부르면 그중 하나에 해당하는 행을 찾는다.
         */
        public Builder action(AuditActionType action) {
            this.actions.add(action.code());
            return this;
        }

        /**
         * 대상.
         */
        public Builder target(String type, @Nullable Object id) {
            this.targetType = type;
            this.targetId = id == null ? null : id.toString();
            return this;
        }

        /**
         * 정보주체 참조.
         */
        public Builder subjectRef(String subjectRef) {
            this.subjectRef = subjectRef;
            return this;
        }

        /**
         * 방문자 IP.
         */
        public Builder ip(String ip) {
            this.ip = ip;
            return this;
        }

        /**
         * 작업 종류를 코드로 정한다(조회 화면이 고른 값).
         */
        public Builder actionCode(String code) {
            this.actions.add(code);
            return this;
        }

        /**
         * 행위자 이름이나 대상 이름에 들어 있는 글({@code LIKE} 패턴).
         */
        public Builder text(@Nullable String pattern) {
            this.text = pattern;
            return this;
        }

        /**
         * 행위자를 이름으로 찾는다.
         */
        public Builder actorName(@Nullable ActorName match) {
            this.actorName = match;
            return this;
        }

        /**
         * 대상을 이름·제목·번호로 찾는다.
         */
        public Builder targetName(@Nullable TargetName match) {
            this.targetName = match;
            return this;
        }

        /**
         * 정보주체 참조들 가운데 하나라도 든 행을 찾는다. 빈 목록이면 찾는 행이 없다.
         */
        public Builder anySubjectRef(List<String> refs) {
            this.subjectRefs = List.copyOf(refs);
            return this;
        }

        /**
         * 근무 시간 외의 기록만 찾는다.
         */
        public Builder offHours(@Nullable OffHours rule) {
            this.offHours = rule;
            return this;
        }

        /**
         * 확인 결과가 있는({@code true}) 또는 없는({@code false}) 기록만 찾는다.
         */
        public Builder checked(@Nullable Boolean value) {
            this.checked = value;
            return this;
        }

        /**
         * 가장 최근 확인 결과의 판단이 이것인 기록만 찾는다.
         */
        public Builder verdict(@Nullable AuditCheckVerdict value) {
            this.verdict = value;
            return this;
        }

        /**
         * 조건을 만든다.
         */
        public AuditLogQuery build() {
            return new AuditLogQuery(from, to, actorType, actorId, channel, actions, targetType, targetId, subjectRef,
                    ip, text, actorName, targetName, subjectRefs, offHours, checked, verdict);
        }
    }
}
