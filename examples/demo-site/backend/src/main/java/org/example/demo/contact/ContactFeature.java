package org.example.demo.contact;

import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.FormField.FormOption;
import dev.isaacwell.kasl.forms.PublicForm;
import java.time.Period;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 문의 폼을 코어에 알리는 등록. 항목과 개인정보 안내(목적, 보유 기간, 다른 연락 방법)만 정한다. 국외 이전 안내와 동의는 여기에 적지 않는다: 시행한 처리방침의 답이 정한다.
 *
 * <p>
 * 화면은 이 정의를 {@code GET /api/public/forms/contact}로 받아 그린다. 프론트의 문의하기 화면({@code frontend/src/pages/contact})과 가짜 서버의 견본
 * 폼이 같은 항목 (이름·이메일·전화번호·문의 종류·제목·문의 내용)을 가정한다. 여기를 고치면 그쪽의 화면 구조 스냅샷도 함께 고친다.
 *
 * <p>
 * 관리자의 접수 목록에는 문의 종류와 제목만 보인다({@code asListColumn()}). 이름·연락처·문의 내용은 상세에서만 본다. 제목에 전화번호·이메일 같은 개인정보 형식이 있으면 목록에서 자동으로
 * 가리고, 관리자도 접수마다 목록에서 가릴 수 있다. 제목 칸에는 개인정보를 적지 말라는 도움말({@code withHelp})을 붙여 방문자가 쓰기 전에 알게 한다.
 *
 * <p>
 * 답변하는 폼(1:1 문의)의 견본이다: 관리자가 접수 상세에서 답변을 쓰면 문의자에게 알림 메일이 간다. 로그인한 회원의 문의는 내 정보의 "내 문의"에서, 비회원의 문의는 메일의 기한 있는
 * 링크({@code /form-reply#<토큰>})로 본다. 답변을 알릴 주소는 필수 이메일 항목({@code email})이다.
 */
@Configuration(proxyBeanMethods = false)
public class ContactFeature {

    /** 폼 이름. 공개 API의 주소와 관리자 메뉴 키({@code form-contact})에 쓴다. */
    public static final String FORM = "contact";

    @Bean
    PublicForm contactForm() {
        return PublicForm.builder(FORM, "site.form.contact.label")
                .field(FormField.text("name", "site.form.contact.name")
                        .asRequired()
                        .asPersonalData()
                        .withMaxLength(50))
                .field(FormField.email("email", "site.form.contact.email")
                        .asRequired()
                        .withMaxLength(254))
                // 선택인 개인정보는 왜 묻는지와 언제 비워 두면 되는지를 함께 알린다(최소 수집). 적은 것이 곧 전화로도 답을 받겠다는 뜻이라 따로 묻지 않는다
                .field(FormField.phone("phone", "site.form.contact.phone")
                        .withMaxLength(20)
                        .withHelp("site.form.contact.phone.help"))
                .field(FormField.select("topic", "site.form.contact.topic",
                        List.of(new FormOption("product", "site.form.contact.topic.product"),
                                new FormOption("partnership", "site.form.contact.topic.partnership"),
                                new FormOption("recruit", "site.form.contact.topic.recruit"),
                                new FormOption("etc", "site.form.contact.topic.etc")))
                        .asRequired()
                        .asListColumn())
                .field(FormField.text("title", "site.form.contact.title")
                        .asRequired()
                        .withMaxLength(100)
                        .asListColumn()
                        .withHelp("site.form.contact.title.help"))
                .field(FormField.multiline("message", "site.form.contact.message")
                        .asRequired())
                .purpose("site.form.contact.purpose")
                .retention(Period.ofYears(1))
                .alternativeContact("site.form.contact.alternative")
                .replyable()
                // 답변 보기 화면의 "다시 문의하기" 링크가 이 화면으로 간다. 공개 페이지(ContactPublicPages)와 같은 경로다
                .page(ContactPublicPages.PATH)
                .build();
    }
}
