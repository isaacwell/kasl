package org.example.demo.seminar;

import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.forms.PublicFormHandler;
import dev.isaacwell.kasl.retention.RetentionTables;
import java.time.Period;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 세미나 참가 신청 폼과 그 접수 처리기를 코어에 알리는 등록. 날짜와 인원은 개인정보가 아니어서 관리자의 접수 목록에도 보인다({@code asListColumn()}).
 *
 * <p>
 * 프론트의 가짜 서버(KASL 저장소의 {@code frontend/packages/kasl/styleguide/fake-features.ts})에 같은 항목의 견본 폼이 있다. 여기를 고치면 그쪽도 고친다.
 */
@Configuration(proxyBeanMethods = false)
public class SeminarFeature {

    /** 폼 이름. */
    public static final String FORM = "seminar";

    /** 참가할 날짜 항목. */
    static final String ATTEND_ON = "attendOn";

    /** 인원 항목. */
    static final String PEOPLE = "people";

    @Bean
    PublicForm seminarForm() {
        return PublicForm.builder(FORM, "site.form.seminar.label")
                .field(FormField.text("name", "site.form.seminar.name")
                        .asRequired()
                        .asPersonalData()
                        .withMaxLength(50))
                .field(FormField.email("email", "site.form.seminar.email")
                        .asRequired()
                        .withMaxLength(254))
                // 받는 기간이 날마다 달라지므로 withMin·withMax로 정하지 않고 도움말로 안내한 뒤 접수할 때 검사한다
                .field(FormField.date(ATTEND_ON, "site.form.seminar.attend-on")
                        .asRequired()
                        .asListColumn()
                        .withHelp("site.form.seminar.attend-on.help"))
                .field(FormField.number(PEOPLE, "site.form.seminar.people")
                        .asRequired()
                        .asListColumn()
                        .withMin(1)
                        .withMax(10))
                .purpose("site.form.seminar.purpose")
                .retention(Period.ofMonths(6))
                .alternativeContact("site.form.seminar.alternative")
                .page(SeminarPublicPages.PATH)
                .build();
    }

    @Bean
    PublicFormHandler seminarHandler(SeminarSeats seats) {
        return PublicFormHandler.of(FORM, seats::reserve);
    }

    @Bean
    RetentionTables seminarRetentionTables() {
        return RetentionTables.notHeld("정원을 세는 접수 번호, 날짜, 인원만 있다. 신청한 사람의 정보는 폼의 접수에 있다", SeminarSeats.TABLE);
    }
}
