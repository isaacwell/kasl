package org.example.demo.exampleordered;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.security.PermissionAction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 견본 정렬 항목을 코어에 알리는 등록: 관리자 메뉴, 콘텐츠 종류(휴지통이 이 정보로 테이블을 다룬다), 파일 소유자 종류.
 */
@Configuration(proxyBeanMethods = false)
public class ExampleOrderedFeature {

    /** 기능 이름. 메뉴 키, 콘텐츠 종류, 파일 소유자 종류에 함께 쓴다. */
    public static final String TYPE = "example-ordered";

    /** 항목의 이미지가 연결되는 자리. */
    public static final String IMAGE_ROLE = "image";

    /**
     * 관리자 메뉴. 셋째 인자는 메뉴가 들어갈 업무 묶음이다(왼쪽 메뉴와 역할 권한 표가 함께 쓴다): 글·콘텐츠는 CONTENT, 방문자의 신청·접수는 ENGAGEMENT, 설정은 SETTINGS.
     */
    @Bean
    AdminMenu exampleOrderedMenu() {
        return AdminMenu.site(TYPE, "site.example-ordered.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                PermissionAction.CREATE, PermissionAction.UPDATE, PermissionAction.DELETE)
                // 메뉴의 순서. 정하지 않은 메뉴는 0이고 같은 값끼리는 키의 글자 순이다
                .withOrder(20);
    }

    @Bean
    ContentType<ExampleOrdered> exampleOrderedContent() {
        return ContentType
                .of(TYPE, ExampleOrdered.class, TYPE, "site.example-ordered.label", ExampleOrdered::getName)
                // 공개 범위는 반드시 고른다. 누구나 보는 목록이다
                .publicContent()
                .withTitleColumn("name");
    }

    @Bean
    FileOwnerType exampleOrderedFiles() {
        return FileOwnerType.of(TYPE, TYPE);
    }
}
