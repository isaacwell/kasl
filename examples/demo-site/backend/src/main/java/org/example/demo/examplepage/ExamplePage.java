package org.example.demo.examplepage;

import dev.isaacwell.kasl.core.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Locale;

/**
 * 견본 페이지. 언어마다 행이 하나다({@code locale}이 고유하다).
 */
@Entity
@Table(name = "example_page")
public class ExamplePage extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private String locale;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body = "";

    @Column(nullable = false)
    private int htmlSanitizerVersion;

    /** JPA용. */
    protected ExamplePage() {
        this.locale = "";
        this.title = "";
    }

    public ExamplePage(Locale locale, String title) {
        this.locale = locale.toLanguageTag();
        this.title = title;
    }

    public String getLocale() {
        return locale;
    }

    public String getTitle() {
        return title;
    }

    /**
     * 본문의 저장본(정화된 HTML).
     */
    public String getBody() {
        return body;
    }

    public int getHtmlSanitizerVersion() {
        return htmlSanitizerVersion;
    }

    public void changeTitle(String newTitle) {
        this.title = newTitle;
    }

    /**
     * 본문을 바꾼다. 값은 {@code HtmlBodies.save}가 돌려준 저장본과 정화 규칙 버전이어야 한다.
     */
    public void changeBody(String sanitizedHtml, int sanitizerVersion) {
        this.body = sanitizedHtml;
        this.htmlSanitizerVersion = sanitizerVersion;
    }
}
