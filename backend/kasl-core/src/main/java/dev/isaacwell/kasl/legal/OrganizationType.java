package dev.isaacwell.kasl.legal;

import java.util.Locale;

/**
 * 사이트를 운영하는 기관의 종류 (질문 1). 설정 파일에는 소문자로 적는다(예: {@code nonprofit}). 기본값이 없다: 값이 없으면 앱이 시작하지 않는다.
 *
 * <p>
 * 공공기관(「공공기록물 관리에 관한 법률」 제3조 1호와 시행령 제3조의 기관: 국가기관·지자체, 공운법 공공기관, 지방공사·공단, 지자체 출자·출연기관, 특별법 설립 법인, 각급 학교)은 KASL의 지원 대상이
 * 아니어서 값이 없다. 설정 파일에 {@code public}을 적으면 앱이 그 근거를 알리고 시작하지 않는다({@link LegalProperties}).
 *
 * <p>
 * 영리(정보통신망법 제2조 ① 3호의 정보통신서비스 제공자)면 침해사고 신고(제48조의3)와 임시조치(제44조의2)를 의무로 표시한다.
 */
public enum OrganizationType {

    /** 민간 비영리 법인·단체(종교 단체 포함). */
    NONPROFIT(false),

    /** 영리 사업자. */
    COMMERCIAL(true);

    private final boolean commercial;

    OrganizationType(boolean commercial) {
        this.commercial = commercial;
    }

    /** 영리 목적의 정보통신서비스 제공자로 다루는지. */
    public boolean commercial() {
        return commercial;
    }

    /** 설정 파일과 처리방침 사실에 쓰는 이름(소문자). */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
