package dev.isaacwell.kasl.settings;

import java.util.regex.Pattern;

/**
 * 사이트 설정 화면의 탭 하나가 되는 설정 묶음. 키 정의에 {@link SettingKey.Builder#group(SettingGroup)}으로 붙인다.
 *
 * <p>
 * 코어가 기본 묶음을 상수로 준다. 사이트는 기본 묶음에 넣거나 자기 묶음을 만들어 탭을 하나 더한다:
 *
 * <pre>
 * public static final SettingGroup WORSHIP = new SettingGroup("worship", "site.settings.group.worship", 600);
 *
 * public static final SettingKey&lt;String&gt; SERVICE_TIMES = SettingKey
 *         .builder("worship.service-times", SettingTypes.STRING, "")
 *         .group(WORSHIP)
 *         .build();
 * </pre>
 *
 * <p>
 * 묶음을 붙이지 않은 키는 {@link #OTHER}("기타")에 들어간다. 같은 id에 다른 제목 키나 순서가 오면 앱이 시작하지 않는다.
 *
 * @param id
 *            묶음의 이름. 화면 주소의 {@code ?tab=}에 쓰인다(소문자·숫자·붙임표)
 * @param titleKey
 *            탭 제목의 메시지 키(문구 사전에 둔다. 없으면 id가 보인다)
 * @param order
 *            탭의 순서(작을수록 앞). 사이트 묶음은 코어의 기본 묶음 사이나 뒤(600 이상)에 둔다
 */
public record SettingGroup(String id, String titleKey, int order) {

    /** 묶음 이름으로 쓸 수 있는 모양. */
    public static final Pattern ID_PATTERN = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)*");

    /** 기본 정보: 사이트 이름, 로고, 관리자 화면 모양 등. */
    public static final SettingGroup BASIC = new SettingGroup("basic", "kasl.settings.group.basic", 100);

    /**
     * 개인정보 처리방침: 처리방침에 적는 정보(처리자·보호책임자·부서), 초안 작성 도우미의 답, 열람 요구에 답변할 때 넣는 안내 문구. 기본 정보 바로 뒤다.
     */
    public static final SettingGroup PRIVACY = new SettingGroup("privacy", "kasl.settings.group.privacy", 150);

    /** 검색·AI 수집: 검색엔진 소유 확인 값, AI 크롤러. */
    public static final SettingGroup SEARCH = new SettingGroup("search", "kasl.settings.group.search", 200);

    /** 보안·접근: 관리자 접속 허용 범위 등. */
    public static final SettingGroup SECURITY = new SettingGroup("security", "kasl.settings.group.security", 300);

    /** 정기 점검: 권한 점검 날짜 등. */
    public static final SettingGroup REVIEW = new SettingGroup("review", "kasl.settings.group.review", 400);

    /** AI: AI 모듈({@code kasl-ai})의 설정. */
    public static final SettingGroup AI = new SettingGroup("ai", "kasl.settings.group.ai", 500);

    /** 기타: 묶음을 붙이지 않은 키. 언제나 맨 뒤다. */
    public static final SettingGroup OTHER = new SettingGroup("other", "kasl.settings.group.other", Integer.MAX_VALUE);

    /**
     * 모양을 검사한다.
     *
     * @throws IllegalArgumentException
     *             id가 {@link #ID_PATTERN}에 맞지 않거나 제목 키가 비었을 때
     */
    public SettingGroup {
        if (!ID_PATTERN.matcher(id)
                .matches()) {
            throw new IllegalArgumentException("설정 묶음 이름은 소문자·숫자와 붙임표만 사용할 수 있습니다: " + id);
        }
        if (titleKey.isBlank()) {
            throw new IllegalArgumentException("설정 묶음의 제목 키가 비었습니다: " + id);
        }
    }
}
