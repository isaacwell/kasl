package org.example.demo.clubgrade;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.security.PermissionAction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 동호회 등급을 코어에 알리는 등록: 권한에 쓰는 메뉴, 테이블의 보관 성격, 처리방침에 적을 처리 내용.
 */
@Configuration(proxyBeanMethods = false)
public class ClubGradeFeature {

    /** 메뉴 키. 프론트의 {@code memberDetailSections}의 {@code menu}와 같은 글자다. */
    public static final String MENU = "club-grade";

    /**
     * 역할에 권한을 주는 단위. 화면은 회원 상세의 구역 하나라 왼쪽 메뉴에는 나오지 않는다. 회원의 정보를 내주므로 개인정보를 다루는 메뉴로 등록한다: 조회 API의 응답이
     * {@code PersonalDataView}가 아니면 앱이 시작하지 않고, 조회할 때마다 열람 기록이 남는다.
     */
    @Bean
    AdminMenu clubGradeMenu() {
        return AdminMenu.site(MENU, "site.club-grade.menu", AdminMenuGroup.ENGAGEMENT, PermissionAction.VIEW,
                PermissionAction.UPDATE)
                .withPersonalData();
    }

    @Bean
    RetentionTables clubGradeRetentionTables() {
        return RetentionTables.notHeld("관리자가 정한 회원의 동호회 등급: 지금 값만 있고 회원과 함께 지운다", ClubGradeService.TABLE);
    }

    /** 처리방침에 적을 처리 내용. 등급은 관리자에게만 보인다. */
    @Bean
    PersonalDataProcessing clubGradeProcessing() {
        return PersonalDataProcessing
                .of(MENU, ProcessingBasis.CONTRACT, ProcessingSubjects.SITE_USERS, MemberNickname.NOT_SHOWN,
                        "site.club-grade.policy")
                .withTables(ClubGradeService.TABLE);
    }
}
