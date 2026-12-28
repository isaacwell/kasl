package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;

class KaslI18nAutoConfigurationTest {

    private static ApplicationContextRunner createRunner() {
        return new ApplicationContextRunner()
                .withConfiguration(
                        AutoConfigurations.of(KaslCoreAutoConfiguration.class, KaslI18nAutoConfiguration.class))
                .withPropertyValues("kasl.site.code=demo");
    }

    /** 이용약관 초안의 문장을 사이트 사전({@code messages/site.properties})에서 바꾼 사이트의 클래스패스. */
    private static ClassLoader createTermsClassLoader() throws Exception {
        URL fixture = new ClassPathResource("fixtures/site-messages/terms/").getURL();
        return new URLClassLoader(new URL[]{fixture}, withoutSiteMessages());
    }

    /** 이용약관의 초안. 회원도 게시물도 없이 용역을 정기 결제로 파는 사이트이거나, 회원만 있고 팔지 않는 사이트다. */
    private static String draftTerms(MessageSource messages, boolean selling) {
        Map<String, String> facts = selling
                ? Map.of("sales.kinds", "service", "sales.buyers", "anyone", "sales.recurring", "prorated-refund",
                        "sales.contact", "02-0000-0000")
                : Map.of("module.member", "enabled", "member.signup-mode", "open", "member.under-14", "block",
                        "member.termination-opinion-days", "30");
        return new PolicyTemplates(messages).draft(PolicyKind.TERMS, facts, "데모재단");
    }

    /** 사이트 사전과 기능 사전 넷(알파와 영어, 베타, 기본 파일이 없는 감마의 영어)이 든 테스트용 클래스패스. */
    private static ClassLoader createSiteClassLoader() throws Exception {
        URL fixture = new ClassPathResource("fixtures/site-messages/features/").getURL();
        return new URLClassLoader(new URL[]{fixture}, withoutSiteMessages());
    }

    /**
     * 테스트 클래스패스에서 사이트 사전·기능 사전({@code messages/site*})만 감춘 클래스 로더. 테스트 앱이 사이트 기능의 문구를
     * {@code messages/site/test-site.properties}에 두므로, 사전을 세는 테스트는 그것을 빼고 픽스처만 본다.
     */
    private static ClassLoader withoutSiteMessages() {
        return new ClassLoader(KaslI18nAutoConfigurationTest.class.getClassLoader()) {
            @Override
            public @Nullable URL getResource(String name) {
                return name.startsWith("messages/site") ? null : super.getResource(name);
            }

            @Override
            public Enumeration<URL> getResources(String name) throws IOException {
                return name.startsWith("messages/site") ? Collections.emptyEnumeration() : super.getResources(name);
            }
        };
    }

    @Nested
    @DisplayName("messageSource 테스트")
    class MessageSourceTest {

        @Test
        @DisplayName("사이트 사전(messages/site.properties)이 없어도 앱이 뜨고 코어 문구를 찾는다(첫 기능 전의 새 사이트)")
        void messageSource_noSiteBundle_startsWithCoreMessages() {
            // Given
            assertThat(new ClassPathResource("messages/site.properties").exists()).isFalse();
            ApplicationContextRunner runner = createRunner();

            // When & Then
            runner.run(context -> assertThat(context.getBean(MessageSource.class)
                    .getMessage("kasl.error.forbidden", null, Locale.KOREAN)).isNotBlank()
                    .isNotEqualTo("kasl.error.forbidden"));
        }

        @Test
        @DisplayName("설정에 적은 사이트 사전 이름의 파일이 없어도 시작한다")
        void messageSource_missingConfiguredBundle_starts() {
            // Given
            ApplicationContextRunner runner = createRunner()
                    .withPropertyValues("kasl.i18n.message-basenames=messages/absent");

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
        }

        @Test
        @DisplayName("사이트 사전에 이용약관 초안의 문장과 같은 키를 두면 초안이 그 문장으로 만들어지고, {0} 자리에는 조의 번호가 들어간다")
        void messageSource_siteTermsSentences_replaceDraftSentences() throws Exception {
            // Given
            ApplicationContextRunner runner = createRunner().withClassLoader(createTermsClassLoader());

            // When & Then
            runner.run(context -> {
                String html = draftTerms(context.getBean(MessageSource.class), true);
                assertThat(html).contains("<p>③ 구매자는 &quot;마이페이지&quot;의 &quot;주문·배송&quot;에서",
                        "<p>② <strong>구매자는 &quot;마이페이지&quot;에서, 또는 제14조의 연락처로 언제든지 정기 결제를 해지할 수 있습니다.</strong></p>",
                        "<p>③ 구매자가 해지하면 다음 결제일부터 결제하지 않고, 이미 결제한 기간이 끝날 때까지 이용합니다.</p>",
                        "제14조(불만의 처리와 분쟁의 해결)")
                        .doesNotContain("위약금을 받지 않습니다", "이용이 바로 끝나고");
            });
        }

        @Test
        @DisplayName("판매를 선언하지 않은 사이트의 약관은 사이트 사전에 판매의 문장을 두어도 달라지지 않는다")
        void messageSource_siteTermsSentencesWithoutSales_changeNothing() throws Exception {
            // Given
            ApplicationContextRunner runner = createRunner();
            ApplicationContextRunner customized = createRunner().withClassLoader(createTermsClassLoader());
            List<String> drafts = new ArrayList<>();

            // When
            runner.run(context -> drafts.add(draftTerms(context.getBean(MessageSource.class), false)));
            customized.run(context -> drafts.add(draftTerms(context.getBean(MessageSource.class), false)));

            // Then
            assertThat(drafts).hasSize(2);
            assertThat(drafts.getLast()).isEqualTo(drafts.getFirst());
        }

        @Test
        @DisplayName("사전은 사이트 사전 → 기능 사전(이름 순) → 코어 사전 순서로 찾는다")
        void messageSource_siteFeatureBundles_areBetweenSiteAndCore() throws Exception {
            // Given
            ApplicationContextRunner runner = createRunner().withClassLoader(createSiteClassLoader());
            List<String> expected = new ArrayList<>(
                    List.of("messages/site", "messages/site/alpha", "messages/site/beta"));
            expected.addAll(CoreMessages.BASENAMES);

            // When & Then
            runner.run(context -> assertThat(((ResourceBundleMessageSource) context.getBean(MessageSource.class))
                    .getBasenameSet()).containsExactlyElementsOf(expected));
        }

        @Test
        @DisplayName("기능 사전의 문구를 언어별로 찾고, 그 언어의 파일이 없으면 기본 파일(한국어)의 문구를 쓴다")
        void messageSource_siteFeatureBundles_resolvePerLocale() throws Exception {
            // Given
            ApplicationContextRunner runner = createRunner().withClassLoader(createSiteClassLoader());

            // When & Then
            runner.run(context -> {
                MessageSource messages = context.getBean(MessageSource.class);
                assertThat(messages.getMessage("site.alpha.title", null, Locale.KOREAN)).isEqualTo("알파");
                assertThat(messages.getMessage("site.alpha.title", null, Locale.ENGLISH)).isEqualTo("Alpha");
                assertThat(messages.getMessage("site.beta.title", null, Locale.ENGLISH)).isEqualTo("베타");
            });
        }

        @Test
        @DisplayName("같은 키가 있으면 사이트 사전이 기능 사전보다, 기능 사전이 코어 사전보다 앞선다")
        void messageSource_sameKey_siteThenFeatureThenCore() throws Exception {
            // Given
            ApplicationContextRunner runner = createRunner().withClassLoader(createSiteClassLoader());

            // When & Then
            runner.run(context -> {
                MessageSource messages = context.getBean(MessageSource.class);
                assertThat(messages.getMessage("site.order", null, Locale.KOREAN)).isEqualTo("사이트 사전");
                assertThat(messages.getMessage("kasl.error.forbidden", null, Locale.KOREAN))
                        .isEqualTo("사이트가 바꾼 문구");
                assertThat(messages.getMessage("kasl.error.not-found", null, Locale.KOREAN))
                        .isEqualTo("기능 사전이 바꾼 문구");
            });
        }
    }

    @Nested
    @DisplayName("siteFeatureBasenames 테스트")
    class SiteFeatureBasenamesTest {

        @Test
        @DisplayName("언어 변형과 기본 파일이 없는 언어 변형은 기본 이름으로 세지 않는다")
        void siteFeatureBasenames_localeVariants_areNotBasenames() throws Exception {
            // Given
            DefaultResourceLoader resourceLoader = new DefaultResourceLoader(createSiteClassLoader());

            // When
            List<String> basenames = KaslI18nAutoConfiguration.siteFeatureBasenames(resourceLoader);

            // Then
            assertThat(basenames).containsExactly("messages/site/alpha", "messages/site/beta");
        }

        @Test
        @DisplayName("기능 사전이 없으면 빈 목록이다")
        void siteFeatureBasenames_noFeatureBundles_isEmpty() {
            // Given
            DefaultResourceLoader resourceLoader = new DefaultResourceLoader(withoutSiteMessages());

            // When
            List<String> basenames = KaslI18nAutoConfiguration.siteFeatureBasenames(resourceLoader);

            // Then
            assertThat(basenames).isEmpty();
        }
    }
}
