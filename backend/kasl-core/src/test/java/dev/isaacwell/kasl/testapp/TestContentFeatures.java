package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.TestArticle;
import dev.isaacwell.kasl.retention.RetentionTables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 테스트용 사이트의 콘텐츠 종류: 공개 상태와 휴지통이 있는 글({@code test-article}). 메뉴는 {@link TestAdminFeatures#MENU}다.
 */
@Configuration(proxyBeanMethods = false)
public class TestContentFeatures {

    /** 테스트용 글의 종류 이름. */
    public static final String ARTICLE = "test-article";

    @Bean
    ContentType<TestArticle> testArticleContent() {
        return ContentType.of(ARTICLE, TestArticle.class, TestAdminFeatures.MENU, "test.article.label",
                TestArticle::getTitle)
                .publicContent()
                .withHtmlColumns("body")
                .withSlugColumn("slug");
    }

    /** 테스트용 메모 테이블의 보관 성격. 테스트용 글의 테이블은 콘텐츠 종류라 자동으로 선언된다. */
    @Bean
    RetentionTables testNoteTables() {
        return RetentionTables.notHeld("시험용 테이블", "site.test_note");
    }

    @Bean
    TestPurgeEvents testPurgeEvents() {
        return new TestPurgeEvents();
    }

    @Bean
    FileOwnerType testArticleFiles() {
        return FileOwnerType.of(ARTICLE, TestAdminFeatures.MENU)
                .withRepresentativeRole("cover");
    }
}
