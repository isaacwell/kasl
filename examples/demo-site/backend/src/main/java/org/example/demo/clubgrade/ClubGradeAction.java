package org.example.demo.clubgrade;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 동호회 등급의 감사 기록 종류. 열람은 코어가 자기 종류({@code personal-data.view})로 남긴다.
 */
public enum ClubGradeAction implements AuditActionType {

    UPDATE("club-grade.update");

    private final String code;

    ClubGradeAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "site.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.PERSONAL_DATA;
    }
}
