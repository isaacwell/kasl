package dev.isaacwell.kasl.legal;

/**
 * 아동·청소년의 성보호에 관한 법률 제34조 ②의 기관·시설·단체 (질문 2). 이 기관의 장과 종사자는 직무상 아동·청소년대상 성범죄의 발생 사실을 알게 되면 즉시 수사기관에 신고해야 한다(어기면 제67조 ④
 * 1호의 과태료). 항목은 호 순서가 아니라 관리자 화면에 보이는 순서(교육·보육·체육, 의료·복지, 청소년, 피해자 지원)이고, 호 번호는 항목마다 적는다(법률 제21790호, 2026-12-10 시행 기준).
 */
public enum ChildProtectionFacility {

    /**
     * 해당하는 기관·시설이 없다. 설정 파일에 {@code [none]}으로 적는 값이다: 스프링은 빈 목록({@code []})과 값을 비운 키를 구분하지 못해, 적지 않은 답이 "해당 없음"으로 읽히지
     * 않게 따로 적는다. {@link SiteLegalProfile}에서는 빈 목록이 된다.
     */
    NONE,

    /** 1호: 유아교육법의 유치원. */
    KINDERGARTEN,

    /** 6호: 영유아보육법의 어린이집, 육아종합지원센터, 시간제보육서비스지정기관. */
    CHILDCARE,

    /** 2호·2의3호: 초·중등교육법과 고등교육법의 학교, 위탁 교육기관, 제주특별자치도의 국제학교. */
    SCHOOL,

    /** 2의2호: 교육청·교육지원청이 설치·운영하거나 위탁한 학생상담지원시설, 위탁 교육시설. */
    EDUCATION_OFFICE_FACILITY,

    /** 7호: 학원, 교습소. */
    ACADEMY,

    /** 15호: 국민체육진흥법 제2조 9호 가목·나목의 체육단체. */
    SPORTS_ORGANIZATION,

    /** 3호: 의료법의 의료기관. */
    MEDICAL,

    /** 4호: 아동복지시설, 통합서비스 수행기관. */
    CHILD_WELFARE,

    /** 5호: 장애인복지시설. */
    DISABILITY_WELFARE,

    /** 9호: 한부모가족복지시설. */
    SINGLE_PARENT_WELFARE,

    /** 12호: 청소년활동시설. */
    YOUTH_ACTIVITY,

    /** 13호: 청소년상담복지센터, 청소년쉼터. */
    YOUTH_COUNSELING,

    /** 13의2호: 학교 밖 청소년 지원센터. */
    OUT_OF_SCHOOL_YOUTH,

    /** 14호: 청소년 보호·재활센터. */
    YOUTH_REHABILITATION,

    /** 8호: 성매매피해자등을 위한 지원시설, 성매매피해상담소. */
    PROSTITUTION_VICTIM_SUPPORT,

    /** 10호: 가정폭력 관련 상담소, 가정폭력피해자 보호시설. */
    DOMESTIC_VIOLENCE_SUPPORT,

    /** 11호: 성폭력피해상담소, 성폭력피해자보호시설, 성폭력피해자통합지원센터. */
    SEXUAL_VIOLENCE_SUPPORT,

    /** 16호: 대중문화예술기획업소. */
    ENTERTAINMENT_AGENCY
}
