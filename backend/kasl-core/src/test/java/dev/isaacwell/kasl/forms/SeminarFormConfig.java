package dev.isaacwell.kasl.forms;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 날짜·수 항목과 접수 처리기가 있는 테스트용 폼. 폼의 목록을 보는 다른 테스트에 영향이 없도록 테스트용 사이트에 등록하지 않고 필요한 테스트만 더한다.
 */
@Configuration(proxyBeanMethods = false)
class SeminarFormConfig {

    static final String SEMINAR = "test-seminar";

    /** 접수를 알릴 담당자의 주소. */
    static final String NOTIFY = "office@example.org";

    @Bean
    PublicForm testSeminarForm() {
        return PublicForm.builder(SEMINAR, "test.form.question.label")
                .field(FormField.email("email", "test.form.email")
                        .asRequired())
                .field(FormField.date("visitDate", "test.form.subject")
                        .asRequired()
                        .withMin(LocalDate.of(2027, 3, 1))
                        .withMax(LocalDate.of(2027, 3, 31))
                        .asListColumn())
                .field(FormField.number("people", "test.form.topic")
                        .asRequired()
                        .withMin(1)
                        .withMax(1200)
                        .asListColumn())
                .field(FormField.number("budget", "test.form.request"))
                .field(FormField.number("offset", "test.form.message")
                        .withMin(-10))
                .purpose("test.form.question.purpose")
                .retention(Period.ofMonths(6))
                .alternativeContact("test.form.question.alternative")
                .replyable()
                .page("/seminar")
                .notify(NOTIFY)
                .build();
    }

    @Bean
    Handled handled() {
        return new Handled();
    }

    @Bean
    PublicFormHandler testSeminarHandler(Handled handled) {
        return PublicFormHandler.of(SEMINAR, handled::accept);
    }

    /** 처리기가 받은 접수. {@code failure}를 정하면 받은 뒤에 그 예외를 던진다. */
    static final class Handled {

        final List<PublicFormSubmission> submissions = new ArrayList<>();

        @Nullable
        Function<PublicFormSubmission, RuntimeException> failure;

        private void accept(PublicFormSubmission submission) {
            submissions.add(submission);
            Function<PublicFormSubmission, RuntimeException> thrown = failure;
            if (thrown != null) {
                throw thrown.apply(submission);
            }
        }
    }
}
