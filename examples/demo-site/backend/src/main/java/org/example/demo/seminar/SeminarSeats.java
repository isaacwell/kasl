package org.example.demo.seminar;

import dev.isaacwell.kasl.forms.PublicFormSubmission;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 세미나의 자리. 접수 처리기가 접수와 같은 트랜잭션에서 부르므로, 여기서 거절하면 접수도 저장되지 않는다.
 *
 * <p>
 * 이름과 이메일은 복사하지 않는다: 복사하면 코어가 보유 기간 뒤에 접수를 파기해도 여기에 남는다. 접수 번호와 정원을 세는 데 필요한 날짜, 인원만 저장한다. 접수를 파기해도 자리는 돌려주지 않는다(보유 기간이
 * 신청받는 기간보다 길어 이미 지난 날짜다).
 */
@Component
class SeminarSeats {

    static final String TABLE = "site.seminar_seat";

    /** 날마다의 정원. */
    static final int CAPACITY = 30;

    /** 오늘부터 며칠 뒤의 세미나까지 신청받는지. */
    static final int OPEN_DAYS = 60;

    private final JdbcClient jdbcClient;

    private final Clock clock;

    SeminarSeats(JdbcClient jdbcClient, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    /** 자리를 잡는다. 받는 기간이 아니거나 남은 자리가 모자라면 접수를 거절한다. */
    void reserve(PublicFormSubmission submission) {
        // 둘 다 필수 항목이라 값이 있다
        LocalDate attendOn = Objects.requireNonNull(submission.date(SeminarFeature.ATTEND_ON));
        long people = Objects.requireNonNull(submission.number(SeminarFeature.PEOPLE));
        LocalDate today = KstTime.today(clock);
        if (!attendOn.isAfter(today) || attendOn.isAfter(today.plusDays(OPEN_DAYS))) {
            throw submission.rejected(SeminarFeature.ATTEND_ON, "site.form.seminar.error.closed-date");
        }
        // 동시에 온 신청이 같은 남은 자리를 함께 잡지 않게, 세고 넣는 동안 다른 신청을 기다리게 한다
        jdbcClient.sql("LOCK TABLE site.seminar_seat IN SHARE ROW EXCLUSIVE MODE")
                .update();
        long taken = jdbcClient.sql("SELECT coalesce(sum(people), 0) FROM site.seminar_seat WHERE attend_on = :day")
                .param("day", attendOn)
                .query(Long.class)
                .single();
        long left = CAPACITY - taken;
        if (left <= 0) {
            throw submission.rejected(SeminarFeature.ATTEND_ON, "site.form.seminar.error.full");
        }
        if (people > left) {
            throw submission.rejected(SeminarFeature.PEOPLE, "site.form.seminar.error.not-enough", left);
        }
        jdbcClient.sql("INSERT INTO site.seminar_seat (submission_id, attend_on, people) VALUES (:id, :day, :people)")
                .param("id", submission.id())
                .param("day", attendOn)
                .param("people", people)
                .update();
    }
}
