package org.example.site;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/** KASL의 빈과 이름이 같은 사이트의 빈. */
public final class SiteBeanNameClashes {

    private SiteBeanNameClashes() {
    }

    /** 클래스 이름에서 빈의 이름이 정해지는 것. */
    @Component("clashSample")
    public static class ClashSample {
    }

    /** {@code @Bean} 메소드 이름에서 빈의 이름이 정해지는 것. */
    @Configuration(proxyBeanMethods = false)
    public static class SiteConfiguration {

        @Bean
        String clashSample() {
            return "site";
        }
    }
}
