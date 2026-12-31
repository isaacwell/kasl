package org.example.demo.examplepage;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.publishing.InitialContent;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.List;
import java.util.Locale;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 단일 페이지형 기능의 처음 내용 견본({@code docs/recipes/page.md} "처음 내용 등록하기"). 사이트에서는 아래 {@code ExamplePageInitialContent}를 기능 패키지에
 * {@code @Component}로 둔다. 데모 사이트는 저장하지 않은 페이지의 404도 보여 주므로 테스트에서만 등록한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
@Import(ExamplePageInitialContentTest.Registration.class)
class ExamplePageInitialContentTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Registration {

        @Bean
        InitialContent examplePageInitialContent(ExamplePageRepository repository) {
            return new ExamplePageInitialContent(repository);
        }
    }

    static class ExamplePageInitialContent implements InitialContent {

        private final ExamplePageRepository repository;

        ExamplePageInitialContent(ExamplePageRepository repository) {
            this.repository = repository;
        }

        @Override
        public String type() {
            return ExamplePageFeature.TYPE;
        }

        @Override
        public List<Page> pages() {
            return List.of(new Page(Locale.KOREAN, "이용 안내", "<h2>이용 시간</h2><p>내용을 준비하고 있습니다.</p>"));
        }

        @Override
        public boolean exists(Locale locale) {
            return repository.findByLocale(locale.toLanguageTag())
                    .isPresent();
        }

        @Override
        public long create(Page page, SavedBody body) {
            ExamplePage saved = new ExamplePage(page.locale(), page.title());
            saved.changeBody(body.html(), body.sanitizerVersion());
            Long id = repository.save(saved)
                    .getId();
            if (id == null) {
                throw new IllegalStateException("저장한 페이지에 id가 없습니다");
            }
            return id;
        }
    }

    /** 앱이 시작할 때 처음 내용을 등록하는 코어의 작업. 다른 테스트가 같은 DB를 쓰므로 빈 DB에서 직접 실행한다. */
    @Autowired
    @Qualifier("initialContents")
    private ApplicationRunner initialContents;

    @Autowired
    private ExamplePageRepository repository;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Test
    @DisplayName("빈 DB로 시작하면 처음 내용이 저장되고, 관리자가 수정한 뒤에는 다시 시작해도 그대로다")
    void run_editedAfterFirstStart_keepsEdited() throws Exception {
        // Given
        initialContents.run(new DefaultApplicationArguments());
        ExamplePage page = repository.findByLocale("ko")
                .orElseThrow();
        page.changeTitle("관리자가 수정한 제목");
        repository.save(page);

        // When
        initialContents.run(new DefaultApplicationArguments());

        // Then
        assertThat(repository.findAll()).singleElement()
                .extracting(ExamplePage::getTitle)
                .isEqualTo("관리자가 수정한 제목");
    }
}
