package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.files.FileOwnerType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 테스트용 사이트가 등록하는 파일 소유자 종류.
 */
@Configuration(proxyBeanMethods = false)
public class TestFileFeatures {

    /** 콘텐츠 메뉴({@link TestAdminFeatures#MENU})의 글. */
    public static final String POST = "test-post";

    /** 개인정보 메뉴({@link TestAdminFeatures#PERSONAL_MENU})의 글. */
    public static final String ARCHIVE = "test-archive-post";

    /** 메뉴가 없는 소유자. 연결된 파일은 최고관리자만 본다. */
    public static final String SYSTEM = "test-system";

    /** 콘텐츠 메뉴 글의 대표 이미지 자리. 이 자리의 이미지로 공유 이미지(og) 사본을 만든다. */
    public static final String COVER = "cover";

    @Bean
    FileOwnerType testPostFiles() {
        return FileOwnerType.of(POST, TestAdminFeatures.MENU)
                .withRepresentativeRole(COVER);
    }

    @Bean
    FileOwnerType testArchiveFiles() {
        return FileOwnerType.of(ARCHIVE, TestAdminFeatures.PERSONAL_MENU);
    }

    @Bean
    FileOwnerType testSystemFiles() {
        return FileOwnerType.superAdminOnly(SYSTEM);
    }
}
