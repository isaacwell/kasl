package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;

/**
 * 저작권 게시중단의 사이트 설정 (저작권법 제103조 ④, 시행령 제44조).
 *
 * <ul>
 * <li><b>수령인</b>: 복제·전송의 중단과 재개 요구를 받을 사람. 성명·소속 부서, 전화번호·팩스번호·이메일, 우편물을 받을 주소를 공개 페이지 "저작권 보호 안내"({@code /copyright})에
 * 보인다. 수령인을 지정·공지하지 않으면 제102조·제103조 ⑤의 책임 제한을 받지 못할 수 있다. 팩스는 "팩스번호 있음 / 팩스 없음"을 따로 고르고({@link #AGENT_FAX_STATUS}), 없으면
 * 그 이유를 적는다(시행령이 팩스를 표시 항목으로 들지만 팩스가 없는 기관을 정하지 않았다: 법의 빈틈). 빈 팩스번호 칸에 "없음"의 뜻을 싣지 않는다.
 * </ul>
 *
 * <p>
 * 모든 키는 최고관리자가 사이트 설정 "저작권" 탭의 수령인 폼에서 한 번에 바꾼다(전용 API {@code PUT /api/admin/copyright-agent}, 키마다 감사 기록). 범용 설정 API로는
 * 볼 수만 있다. 요청서 사본과 연락처의 보관 기간은 기관 등의 요청 전체의 설정 파일 값({@code kasl.legal.request-documents-retention-months})이다.
 */
public final class CopyrightSettings {

    /** 설정 화면의 그룹("저작권" 탭). */
    public static final SettingGroup GROUP = new SettingGroup("copyright", "kasl.settings.group.copyright", 350);

    /** 칸 하나의 최대 길이. */
    public static final int MAX_LENGTH = 200;

    /** 수령인의 성명. */
    public static final SettingKey<String> AGENT_NAME = text("kasl.copyright.agent.name");

    /** 수령인의 소속 부서명. */
    public static final SettingKey<String> AGENT_DEPARTMENT = text("kasl.copyright.agent.department");

    /**
     * 소속 부서가 없어 대표가 직접 받는다고 고른 것. 참이면 소속 부서 칸을 "대표"로 채운다. 시행령 제44조 제1호는 "성명 및 소속부서명"을 들지만 부서가 없는 곳을 정하지 않았다(법의 빈틈). 고른
     * 사람과 때는 설정 저장소의 감사 기록에 남는다.
     */
    public static final SettingKey<Boolean> AGENT_NO_DEPARTMENT = SettingKey
            .builder("kasl.copyright.agent.no-department", SettingTypes.BOOLEAN, false)
            .group(GROUP)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .build();

    /** 수령인의 전화번호. */
    public static final SettingKey<String> AGENT_PHONE = text("kasl.copyright.agent.phone");

    /** 팩스번호가 있는지, 없는지. 고르지 않았으면 {@link CopyrightFaxStatus#UNSET}이다. */
    public static final SettingKey<CopyrightFaxStatus> AGENT_FAX_STATUS = SettingKey
            .builder("kasl.copyright.agent.fax-status", SettingTypes.enumOf(CopyrightFaxStatus.class),
                    CopyrightFaxStatus.UNSET)
            .group(GROUP)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .build();

    /** 수령인의 팩스번호({@link CopyrightFaxStatus#NUMBER}일 때). */
    public static final SettingKey<String> AGENT_FAX = text("kasl.copyright.agent.fax");

    /** 팩스가 없는 사유({@link CopyrightFaxStatus#NONE}일 때). */
    public static final SettingKey<String> AGENT_FAX_NONE_REASON = text("kasl.copyright.agent.fax-none-reason");

    /** 수령인의 이메일. */
    public static final SettingKey<String> AGENT_EMAIL = text("kasl.copyright.agent.email");

    /** 우편물을 받을 주소. */
    public static final SettingKey<String> AGENT_ADDRESS = text("kasl.copyright.agent.address");

    private CopyrightSettings() {
    }

    /**
     * 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(AGENT_NAME, AGENT_DEPARTMENT, AGENT_NO_DEPARTMENT, AGENT_PHONE, AGENT_FAX_STATUS, AGENT_FAX,
                AGENT_FAX_NONE_REASON,
                AGENT_EMAIL, AGENT_ADDRESS);
    }

    private static SettingKey<String> text(String name) {
        return SettingKey.builder(name, SettingTypes.STRING, "")
                .group(GROUP)
                .access(SettingAccess.superAdmin())
                .readOnly()
                .validator(value -> value.length() > MAX_LENGTH ? "kasl.copyright.settings.error.too-long" : null)
                .build();
    }
}
