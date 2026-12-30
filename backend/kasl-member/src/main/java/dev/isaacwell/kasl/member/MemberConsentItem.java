package dev.isaacwell.kasl.member;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 선택 수집 항목 하나의 동의 ({@code docs/recipes/modules.md} "회원"). 사이트가 빈으로 등록하면 가입 화면과 내 정보에 항목별 동의로 나온다.
 *
 * <p>
 * 등록한 항목은 개인정보 처리방침의 초안(만 14세 미만의 가입을 받으면 아동용 안내에도)에 이름과 {@code dataKey}의 항목으로 저절로 들어간다. 동의를 철회하면 그 동의로만 받은 정보는 사이트가
 * 지운다 (개인정보 보호법 제37조 ⑤).
 *
 * <p>
 * 필수 항목(이메일, 비밀번호, 닉네임)은 계약 이행 근거로 처리하므로 동의 항목이 아니다. 광고성 정보 수신 동의는 여기서 받지 않는다. 문구가 바뀌면 {@code version}을 올린다: 동의 기록에 그때의
 * 버전이 남는다.
 *
 * @param key
 *            항목의 이름. 소문자, 숫자, 붙임표
 * @param nameKey
 *            항목의 짧은 이름의 메시지 키(명사형, 예: "생일 축하 이메일"). 내 정보와 관리자 화면의 "이름: 동의함", "이름 동의 철회" 버튼에 쓴다. 문장을 넣으면 "…동의합니다. 동의" 같은
 *            버튼이 된다. 동의 문구가 이미 짧은 명사형이면 같은 키를 준다
 * @param labelKey
 *            동의 문구의 메시지 키. 가입 화면의 체크 문구이고, 내 정보에서는 이름과 다르면 버튼 앞에 보인다. 필수·선택 표시는 화면이 붙이므로 적지 않는다
 * @param dataKey
 *            그 동의로 처리하는 개인정보 항목의 메시지 키(예: "생년월일, 이메일 주소"). 처리방침의 초안에 쓴다. 사이트가 빈으로 등록하는 항목에는 꼭 있어야 하고 없으면 앱이 시작하지 않는다.
 *            회원 모듈이 스스로 만드는 항목(민감정보, 제3자 제공)은 처리방침의 다른 곳에 적으므로 {@code null}이다
 * @param version
 *            문구의 버전
 */
public record MemberConsentItem(String key, String nameKey, String labelKey, @Nullable String dataKey,
        String version) {

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /**
     * 값을 검증한다.
     */
    public MemberConsentItem {
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException("동의 항목의 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + key);
        }
        if (version.isBlank() || version.length() > 30) {
            throw new IllegalArgumentException("동의 문구의 버전은 1~30자여야 합니다: " + key);
        }
    }
}
