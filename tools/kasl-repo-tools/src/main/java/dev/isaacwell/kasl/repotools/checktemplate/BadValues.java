package dev.isaacwell.kasl.repotools.checktemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code test new-site} ③-2의 나쁜 값 표: 값과 오류에 있어야 하는 문구. 표시되지 않는 문자는 코드 포인트로 적는다. 검증의 정의는 kasl-new-site의
 * {@code SiteQuestions}다. 버전({@code kasl_version})은 묻지 않으므로 표에 없다(주면 사용법 오류 2). 값은 줄바꿈이 든 것만 {@code --set}, 나머지는 답변 파일로
 * 준다.
 */
final class BadValues {

    private BadValues() {
    }

    /** 나쁜 값 하나: {@code 이름=값}과 오류에 있어야 하는 문구. */
    record BadValue(String pair, String message) {
    }

    static List<BadValue> all() {
        List<BadValue> values = new ArrayList<>(List.of(
                bad("site_code=Bad-Code", "소문자로 시작하는"),
                bad("site_code=a", "소문자로 시작하는"),
                bad("site_code=abc\n", "소문자로 시작하는"),
                bad("site_code=no", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=on", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=off", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=yes", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=null", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=true", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=false", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=class", "특별한 뜻으로 사용하는 단어"),
                bad("site_code=int", "특별한 뜻으로 사용하는 단어"),
                bad("site_name=첫 줄\n둘째 줄", "제어 문자"),
                bad("site_name=탭\t이름", "제어 문자"),
                bad("site_name=역\\슬래시", "제어 문자"),
                bad("site_name=백`틱", "제어 문자"),
                bad("site_name=틀{{ 7 * 7 }}", "제어 문자"),
                bad("site_name=값$HOME", "제어 문자"),
                bad("site_name=<script>", "제어 문자"),
                bad("site_name= 앞 빈칸", "앞뒤의 공백"),
                bad("site_name=", "1~60자"),
                bad("site_name=aaaaaaaaaabbbbbbbbbbccccccccccddddddddddeeeeeeeeeeffffffffffg", "1~60자"),
                bad("site_name=다음\u0085줄", "표시되지 않는 문자"),
                bad("site_name=C1\u009b제어", "표시되지 않는 문자"),
                bad("site_name=줄\u2028구분", "표시되지 않는 문자"),
                bad("site_name=문단\u2029구분", "표시되지 않는 문자"),
                bad("site_name=폭\u200b없음", "표시되지 않는 문자"),
                bad("site_name=방향\u200f표시", "표시되지 않는 문자"),
                bad("site_name=뒤집\u202e기", "표시되지 않는 문자"),
                bad("site_name=격리\u2066문자", "표시되지 않는 문자"),
                bad("site_name=이음\u2060문자", "표시되지 않는 문자"),
                bad("site_name=아랍\u061c표시", "표시되지 않는 문자"),
                bad("site_name=머리\ufeff표시", "표시되지 않는 문자"),
                bad("site_domain=example.org\n", "도메인 형식"),
                bad("site_domain=EXAMPLE.org", "도메인 형식"),
                bad("site_domain=a b.org", "도메인 형식"),
                bad("media_domain=media.example.org\n", "도메인 형식"),
                // Java 패키지는 묻지 않고 도메인에서 만들지만 --set으로 준 값도 검증한다
                bad("package_name=single", "패키지 이름 형식"),
                bad("package_name=org.example.site\n", "패키지 이름 형식"),
                bad("package_name=org.example.class", "Java에서 특별한 뜻"),
                bad("package_name=org.new.site", "Java에서 특별한 뜻"),
                bad("package_name=org._.site", "Java에서 특별한 뜻"),
                bad("package_name=org.con.site", "Windows의 장치 이름"),
                bad("package_name=dev.isaacwell.kasl.site", "사용할 수 없습니다"),
                // 도메인에서 패키지를 만들 수 없으면 --set package_name을 안내한다
                bad("site_domain=192.0.2.1", "IP 주소 모양"),
                bad("admin_path=/ab", "/로 시작하는"),
                bad("admin_path=/mgr abc", "/로 시작하는"),
                bad("admin_path=/mgr-abc\n", "/로 시작하는"),
                bad("admin_path=/aaaaaaaaaabbbbbbbbbbccccccccccddddddddddeeeeeeeeeeffffffffffggggg", "/로 시작하는"),
                bad("admin_path=/api", "이미 사용하는 주소"),
                bad("admin_path=/API", "이미 사용하는 주소"),
                bad("admin_path=/assets", "이미 사용하는 주소"),
                bad("admin_path=/health", "이미 사용하는 주소"),
                bad("admin_path=/uploads", "이미 사용하는 주소"),
                bad("admin_path=/error", "이미 사용하는 주소"),
                bad("admin_path=/about", "이미 사용하는 주소"),
                bad("admin_path=/privacy", "이미 사용하는 주소"),
                bad("admin_username=ab", "3~32자"),
                bad("admin_username=Owner", "3~32자"),
                bad("admin_username=-owner", "3~32자"),
                bad("admin_username=own er", "3~32자"),
                bad("admin_username=owner\n", "3~32자"),
                bad("admin_username=aaaaaaaaaabbbbbbbbbbccccccccccddd", "3~32자"),
                bad("admin_username=admin", "흔한 관리자 아이디"),
                bad("admin_username=webmaster", "흔한 관리자 아이디"),
                bad("kasl_npm_dir=relative/path", "절대 경로"),
                bad("kasl_npm_dir=/a b", "절대 경로"),
                bad("kasl_npm_dir=/a\"b", "절대 경로"),
                bad("kasl_npm_dir=/a'b", "절대 경로"),
                bad("kasl_npm_dir=/a\n", "절대 경로"),
                bad("infra=bogus", "recommended(권장 인프라 사용) 또는 none"),
                bad("infra=Recommended", "recommended(권장 인프라 사용) 또는 none"),
                bad("infra=", "recommended(권장 인프라 사용) 또는 none"),
                bad("ci=gitlab", "github(GitHub Actions), forgejo(Forgejo Actions), none"),
                bad("ci=GitHub", "github(GitHub Actions), forgejo(Forgejo Actions), none"),
                bad("theme_dark=on", "system-with-toggle(지원함) 또는 off"),
                // 기기 설정만 따르는 system은 만든 뒤 설정 파일에 적는 값이라 답으로 받지 않는다
                bad("theme_dark=system", "kasl.theme.dark를 수정합니다"),
                bad("theme_dark=System", "system-with-toggle(지원함) 또는 off"),
                // 운영 주체의 종류에는 "모름"과 학교가 없다. 공공기관·학교(public)는 지원 대상이 아니라는 안내로 멈춘다
                bad("legal_organization_type=unknown", "다음 가운데 하나여야"),
                bad("legal_organization_type=school-private", "다음 가운데 하나여야"),
                bad("legal_organization_type=public", "지원 대상이 아니어서 사이트를 만들지 않고"),
                // 질문 2~7에도 "모름"이 없다
                bad("legal_child_protection=unknown", "none(해당 없음)이거나"),
                bad("legal_child_protection=none,school", "none(해당 없음)이거나"),
                bad("legal_sensitive_membership=unknown", "yes 또는 no여야"),
                bad("legal_telecom_business=unknown", "yes 또는 no여야"),
                bad("legal_damage_guarantee=unknown", "required(대상), exempt(면제), below(기준 미만)"),
                bad("legal_ciso=unknown", "report(지정하고 신고), designate(지정만)"),
                bad("legal_preventive_measure_operator=unknown", "yes 또는 no여야"),
                // 판매: 판매하지 않음과 판매하는 것을 함께 적지 않고, 판매하지 않으면 나머지 값을 받지 않는다
                bad("legal_sales_kinds=market", "none(판매하지 않음)이거나"),
                bad("legal_sales_kinds=none,goods", "none(판매하지 않음)이거나"),
                bad("legal_sales_buyers=guests", "members(회원만 주문)"),
                bad("legal_sales_buyers=anyone", "legal_sales_kinds에서 none이라고 답하면"),
                // 처리자 이름: 처리방침의 작성할 자리 표시와 헷갈리는 대괄호, YAML 큰따옴표 문자열을 깨는 글자
                bad("legal_processor_name=[하늘]", "자의 한 줄"),
                bad("legal_processor_name=하늘\"재단", "자의 한 줄"),
                bad("legal_processor_name=하늘\n재단", "자의 한 줄"),
                bad("legal_backup_retention_days=3651", "0~3650"),
                // 기록의 보관 기간: 처리 기록·점검 기록은 1~10해, 기관 요청 서류는 1~120달이나 later
                bad("legal_records_retention_years=0", "1~10의 정수"),
                bad("legal_review_records_retention_years=11", "1~10의 정수"),
                bad("legal_request_documents_retention_months=121", "1~120의 정수"),
                bad("legal_request_documents_retention_months=Later", "1~120의 정수")));
        // 길이 상한: 형식은 맞고 길이만 넘는 값
        String long60 = "a".repeat(60);
        String longDomain = long60 + "." + long60 + "." + long60 + "." + long60 + ".example.org";
        values.add(bad("site_domain=" + longDomain, "253자까지"));
        values.add(bad("media_domain=" + longDomain, "253자까지"));
        values.add(bad("package_name=org.example." + long60 + long60, "100자까지"));
        values.add(bad("site_domain=" + long60 + "." + long60 + ".kr", "--set package_name"));
        values.add(bad("kasl_npm_dir=/" + long60 + long60 + long60 + long60, "200자까지"));
        return values;
    }

    private static BadValue bad(String pair, String message) {
        return new BadValue(pair, message);
    }

    /** 실패를 알릴 때의 표기(표시되지 않는 문자를 {@code \n}, {@code \t}, {@code \}{@code uXXXX}로). */
    static String display(String pair) {
        StringBuilder out = new StringBuilder();
        pair.codePoints()
                .forEach(cp -> {
                    if (cp == '\n') {
                        out.append("\\n");
                    } else if (cp == '\t') {
                        out.append("\\t");
                    } else if (cp < 0x20 || (cp >= 0x7f && cp <= 0x9f) || Character.getType(cp) == Character.FORMAT
                            || cp == 0x2028 || cp == 0x2029) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", cp));
                    } else {
                        out.appendCodePoint(cp);
                    }
                });
        return out.toString();
    }
}
