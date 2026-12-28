package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.forms.ContractCategory;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.FormField.FormOption;
import dev.isaacwell.kasl.forms.PublicForm;
import java.time.Period;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 테스트용 사이트가 등록하는 공개 폼 셋: 동의를 받는 문의 폼(문의 종류와 제목을 접수 목록에 보인다), 관리자가 답변하는 질문 폼, 근거가 계약인 "계약 체결 과정"의 상담 폼.
 */
@Configuration(proxyBeanMethods = false)
public class TestForms {

    /** 동의를 받는 폼. */
    public static final String INQUIRY = "test-inquiry";

    /** 근거가 계약이고 "계약 체결 과정"인 폼. */
    public static final String CONSULT = "test-consult";

    /** 관리자가 답변하는 폼(1:1 문의). */
    public static final String QUESTION = "test-question";

    /** 문의 폼의 알림을 받는 주소. */
    public static final String NOTIFY = "office@example.org";

    @Bean
    PublicForm testInquiryForm() {
        return PublicForm.builder(INQUIRY, "test.form.inquiry.label")
                .field(FormField.text("name", "test.form.name")
                        .asRequired()
                        .asPersonalData()
                        .withMaxLength(20))
                .field(FormField.email("email", "test.form.email")
                        .asRequired())
                .field(FormField.phone("phone", "test.form.phone"))
                .field(FormField.select("topic", "test.form.topic",
                        List.of(new FormOption("general", "test.form.topic.general"),
                                new FormOption("press", "test.form.topic.press")))
                        .asListColumn())
                .field(FormField.text("subject", "test.form.subject")
                        .withMaxLength(100)
                        .asListColumn()
                        .withHelp("test.form.subject.help"))
                .field(FormField.multiline("message", "test.form.message")
                        .asRequired())
                .field(FormField.checkbox("reply", "test.form.reply"))
                .purpose("test.form.inquiry.purpose")
                .retention(Period.ofYears(1))
                .alternativeContact("test.form.inquiry.alternative")
                .notify(NOTIFY)
                .build();
    }

    @Bean
    PublicForm testQuestionForm() {
        return PublicForm.builder(QUESTION, "test.form.question.label")
                .field(FormField.text("name", "test.form.name")
                        .asRequired()
                        .asPersonalData())
                .field(FormField.email("email", "test.form.email")
                        .asRequired())
                .field(FormField.multiline("message", "test.form.message")
                        .asRequired())
                .field(FormField.select("topic", "test.form.topic",
                        List.of(new FormOption("general", "test.form.topic.general"),
                                new FormOption("press", "test.form.topic.press"))))
                .field(FormField.checkbox("callback", "test.form.callback"))
                .purpose("test.form.question.purpose")
                .retention(Period.ofMonths(6))
                .alternativeContact("test.form.question.alternative")
                .replyable()
                .page("/question")
                .build();
    }

    @Bean
    PublicForm testConsultForm() {
        return PublicForm.builder(CONSULT, "test.form.consult.label")
                .field(FormField.text("name", "test.form.name")
                        .asRequired()
                        .asPersonalData())
                .field(FormField.multiline("request", "test.form.request")
                        .asRequired())
                .purpose("test.form.consult.purpose")
                .retention(Period.ofYears(1))
                .contractBasis(ContractCategory.CONSULTATION, "견적 상담은 계약 체결을 위한 절차다")
                .preContract()
                .build();
    }
}
