package dev.isaacwell.kasl.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.internal.ProcessingRow.Subject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;

/**
 * 모듈 조합마다 초안이 법정 기재사항을 빠짐없이 담는지 본다. 기재사항과 근거 조문은 {@link #PRIVACY_REQUIREMENTS}에 적는다.
 *
 * <p>
 * 처리방침: 「개인정보 보호법」 제30조 ① 각 호, 같은 법 시행령 제31조 ① 각 호, 표준 개인정보 보호지침 제18조 ②·제19조 각 호. 내부 관리계획: 개인정보의 안전성 확보조치 기준 제4조 ①의 18개
 * 호. 아동용 개인정보 안내: 처리방침 작성지침(2026.4.) 부록 2의 권장 항목.
 */
class PolicyDraftCoverageTest {

    /** 초안에 넣는 개인정보처리자의 이름. */
    private static final String PROCESSOR = "데모재단";

    /**
     * 법정 기재사항 하나.
     *
     * @param basis
     *            근거 조문(실패 메시지에 보인다)
     * @param applies
     *            이 조합의 사실에서 이 기재사항이 필요한지
     * @param markers
     *            초안에 있어야 하는 글
     */
    record Requirement(String basis, Predicate<Map<String, String>> applies, List<String> markers) {
    }

    /** 모든 사이트의 기재사항. */
    private static boolean always(Map<String, String> facts) {
        return true;
    }

    private static boolean on(Map<String, String> facts, String key) {
        return PolicyTemplates.enabled(facts, key);
    }

    /** 처리방침의 법정 기재사항과, 그 사항을 채우는 사실별 행·문단. */
    static final List<Requirement> PRIVACY_REQUIREMENTS = List.of(
            new Requirement("법 제30조 ① 1호·2호, 시행령 제31조 ① 1호, 표준지침 제19조 1~3호", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보의 처리 목적, 처리하는 개인정보의 항목, 처리 및 보유 기간</h2>", "<th>처리 목적</th>",
                            "<th>처리 항목</th>", "<th>보유 기간</th>")),
            new Requirement("표준지침 제18조 ②(필요한 최소한)", PolicyDraftCoverageTest::always, List.of("필요한 최소한의 개인정보만 처리합니다")),
            new Requirement("법 제30조 ① 1·2호: 방문자 접속 로그", PolicyDraftCoverageTest::always,
                    List.of("보안 사고의 원인 확인과 부정 이용 대응(홈페이지 접속 기록)")),
            new Requirement("법 제30조 ① 1·2호: 정보주체 요구·사고·제공 기록", PolicyDraftCoverageTest::always,
                    List.of("정보주체의 열람·정정·삭제·처리정지 요구 처리", "처리를 마친 뒤 ", "정한 이유")),
            new Requirement("법 제30조 ① 1·2호: 회원", facts -> on(facts, "module.member"),
                    List.of("회원 가입과 관리, 회원 식별", "필수: 이메일 주소, 비밀번호(일방향 암호화: 되돌릴 수 없게 바꿔 저장), 닉네임",
                            "로그인한 접속 정보는 마지막으로 사용한 날부터 180일이 지나면 파기합니다.", "서비스 이용 기록은 3년 동안 보관한 뒤 파기합니다.")),
            new Requirement("법 제30조 ① 1·2호: 사이트가 따로 받는 선택 동의", facts -> facts.containsKey("member.consent.items"),
                    List.of("회원이 선택하여 따로 동의한 ", "회원이 동의를 철회하거나 회원 정보를 파기할 때까지.")),
            new Requirement("법 제30조 ① 1·2호: 신고 처리 중에 작성자가 지운 글", facts -> facts.containsKey("report.records"),
                    List.of("그 신고의 처리를 마칠 때까지 그 내용과 작성자 정보(")),
            new Requirement("시행령 제31조 ① 1호: 회원이 올린 파일", facts -> on(facts, "member.upload"),
                    List.of("파일을 업로드한 경우: 업로드한 파일과 그 안에 담긴 정보",
                            "그 파일을 붙인 글이 모두 삭제되거나 글에서 파일을 제거하면 파기합니다.", "업로드한 지 24시간이 지나면 파기합니다.")),
            new Requirement("법 제30조 ① 1·2호: 초대받는 사람의 이메일", facts -> "invite".equals(facts.get("member.signup-mode")),
                    List.of("회원 가입 초대 이메일의 발송과 초대 확인", "가입하거나 초대 기한(2일)이 지나면 파기합니다.")),
            new Requirement("법 제23조 ① 1호, 법 제30조 ① 1·2호: 회원 사실이 민감정보",
                    facts -> on(facts, "module.member") && on(facts, "legal.sensitive-membership"),
                    List.of("「개인정보 보호법」 제23조제1항제1호(다른 개인정보의 처리와 별도로 받은 동의)")),
            new Requirement("법 제30조 ① 1·2호: 가입 승인 신청", facts -> "approval".equals(facts.get("member.signup-mode")),
                    List.of("회원 가입 신청의 승인 심사와 결과 안내", "30일 안에 처리하지 않으면 파기합니다")),
            new Requirement("법 제30조 ① 1·2호: 본인확인 결과", facts -> facts.containsKey("member.identity.providers"),
                    List.of("본인확인: ", "회원 탈퇴 시까지")),
            new Requirement("법 제30조 ① 1·2호: 공개 폼", facts -> "true".equals(facts.get("form.contact.personal-data")),
                    List.of("문의에 답변하기 위해", "이름(필수), 이메일 주소(필수), 전화번호(선택)", "「개인정보 보호법」 제15조제1항제1호(동의)")),
            new Requirement("법 제30조 ① 1·2호: 상품의 주문", facts -> facts.containsKey("sales.kinds"),
                    List.of("대금의 결제와 환급, 구매에 관한 문의와 불만의 처리", "이름(필수), 주소(필수)", "대금의 결제·환급이 끝날 때까지.")),
            new Requirement("전자상거래법 제6조, 시행령 제6조 ① 2호~4호, 작성지침 32쪽: 법령에 따라 보존하는 거래 기록",
                    facts -> facts.containsKey("sales.kinds"),
                    List.of("계약 또는 청약철회 등에 관한 기록: 5년", "대금결제 및 재화 등의 공급에 관한 기록: 5년", "소비자의 불만 또는 분쟁처리에 관한 기록: 3년")),
            new Requirement("법 제21조 ③, 전자상거래법 시행령 제6조 ② 3호: 탈퇴한 구매자의 기록을 따로 보관",
                    facts -> facts.containsKey("sales.kinds") && on(facts, "module.member"),
                    List.of("이 기록은 다른 개인정보와 분리하여 저장하고 홈페이지의 최고관리자만 열람할 수 있으며")),
            new Requirement("전자상거래법 제6조 ②: 삭제 요구와 보존", facts -> facts.containsKey("sales.kinds"),
                    List.of("요구한 구매자에게 알려 드립니다")),
            new Requirement("법 제30조 ① 1·2호: 비회원 댓글", facts -> facts.containsKey("comment.guest"),
                    List.of("비회원 댓글의 게시와 본인 수정·삭제", "댓글을 삭제할 때까지(접속 정보는 작성일부터 7일)",
                            "인증하지 않은 이메일 주소는 저장하지 않으며")),
            new Requirement("법 제30조 ① 1·2호: 회원 댓글", facts -> facts.containsKey("comment.member"),
                    List.of("회원 댓글의 도배 방지")),
            new Requirement("법 제30조 ① 1·2호: 신고", facts -> facts.containsKey("report.records"),
                    List.of("게시물·댓글 신고의 접수와 처리", "처리 완료일부터 3년(접속 정보는 처리 완료일부터 5일)")),
            new Requirement("법 제30조 ① 1·2호: 불법촬영물 정식 신고인",
                    facts -> facts.containsKey("report.illegal-filming-reporter"),
                    List.of("아동·청소년성착취물) 유통 신고·삭제요청의 접수와 처리")),
            new Requirement("법 제30조 ① 1·2호: 권리침해 비회원 신고인", facts -> facts.containsKey("report.rights-email"),
                    List.of("권리침해 정보의 삭제요청·임시조치(다른 사람이 볼 수 없게 임시로 막는 것) 처리 결과 통지")),
            new Requirement("법 제30조 ① 1·2호: 저작권 게시중단 요청자", facts -> facts.containsKey("legal-request.documents"),
                    List.of("저작권 침해 주장에 따른 게시물의 게시 중단(복제·전송의 중단)과 재개 요청의 처리와 통보", "성명(상호), 전화번호, 이메일 주소, 주소, 제출한 요청서와",
                            "기관의 요청이나 명령의 대상이 된 게시물의 작성자 등: 기관이 보낸 요청서·명령서에 적힌 정보",
                            "게시물의 삭제 등을 요청한 후보자", "그 밖의 처리 경과 기록은 요청·명령의 처리를 마친 날부터 ")),
            new Requirement("법 제22조의2, 표준지침 제13조: 만 14세 미만 아동",
                    facts -> "guardian-consent".equals(facts.get("member.under-14")),
                    List.of("<h2>14세 미만 아동의 개인정보 처리에 관한 사항</h2>", "/privacy/children")),
            new Requirement("법 제30조 ① 3의2호, 표준지침 제19조 7호(파기와 보존 근거)", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보의 파기 절차 및 방법에 관한 사항</h2>", "법령상 보존 의무", "파기방법")),
            new Requirement("법 제30조 ① 3호, 표준지침 제19조 4호", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보의 제3자 제공에 관한 사항</h2>")),
            new Requirement("전기통신사업법 시행령 제30조의5 ③: 심의 요청 때 제공",
                    facts -> "kcsc".equals(facts.get("report.review-provision")),
                    List.of("<td>방송미디어통신심의위원회</td>", "판단하기 어려워 심의를 요청하는 경우")),
            new Requirement("표준지침 제19조 5호, 시행령 제14조의2 ②", PolicyDraftCoverageTest::always,
                    List.of("<h2>추가적인 이용·제공이 지속적으로 발생 시 판단 기준</h2>")),
            new Requirement("법 제30조 ① 4호, 법 제26조 ②, 표준지침 제19조 9호", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보 처리업무의 위탁에 관한 사항</h2>", "<th>수탁자</th>", "<th>위탁 업무</th>")),
            new Requirement("법 제26조 ⑥, 작성지침 43쪽 예시 ③: 재위탁", PolicyDraftCoverageTest::always,
                    List.of("수탁자가 위탁받은 업무를 제3자에게 다시 위탁하려면 데모재단의 동의를 받아야 합니다(「개인정보 보호법」 제26조제6항)")),
            new Requirement("법 제26조 ②: AI 서비스 제공 업체 위탁", facts -> facts.containsKey("ai.provider"),
                    List.of("생성형 AI 기능의 답변·제안 생성")),
            new Requirement("법 제26조 ②: 본인확인 업체", facts -> facts.containsKey("member.identity.providers"),
                    List.of("휴대전화 등을 이용한 본인확인")),
            new Requirement("시행령 제31조 ① 2호, 법 제28조의8 ②", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보의 국외 수집 및 이전에 관한 사항</h2>")),
            new Requirement("법 제28조의8 ② 1~5호: AI 국외 이전", facts -> facts.containsKey("ai.provider"),
                    List.of("<th>이전받는 자(연락처)</th>", "<th>이전되는 국가, 시기와 방법</th>", "<th>이전되는 항목</th>",
                            "<th>이용 목적과 보유 기간</th>", "<th>법적 근거</th>", "<th>거부 방법, 절차와 효과</th>")),
            new Requirement("시행령 제31조 ① 2호: 공개 폼의 국외 이전 근거",
                    facts -> "true".equals(facts.get("form.contact.personal-data"))
                            && facts.containsKey(PolicyTemplates.ANSWER_OVERSEAS_FORMS),
                    List.of("&quot;문의&quot; 양식: 국외 이전에 관한 별도 동의(「개인정보 보호법」 제28조의8제1항제1호)")),
            new Requirement("시행령 제31조 ① 2호: 회원 정보의 국외 이전 근거",
                    facts -> on(facts, "module.member") && facts.containsKey(PolicyTemplates.ANSWER_OVERSEAS_MEMBERS),
                    List.of("회원 가입·관리", "정보주체와의 계약의 체결·이행을 위하여 필요한 처리위탁·보관으로서 이 처리방침에 공개한 경우")),
            new Requirement("시행령 제31조 ① 2호: 비회원 댓글의 국외 이전 근거",
                    facts -> facts.containsKey("comment.guest") && facts.containsKey(
                            PolicyTemplates.ANSWER_OVERSEAS_POSTS),
                    List.of("비회원 댓글(닉네임, 비밀번호, 접속 정보, 통지용 이메일 주소): 댓글을 쓰는 사람과 데모재단 사이의 이용계약(이용약관)의 이행을 위하여")),
            new Requirement("시행령 제31조 ① 2호: 방문자의 접속 정보의 국외 이전 근거",
                    facts -> facts.containsKey(PolicyTemplates.ANSWER_OVERSEAS_VISITORS),
                    List.of("사이트 이용계약의 이행(안전한 사이트 제공)을 위하여 필요한 처리위탁·보관으로서 이 처리방침에 공개한 경우")),
            new Requirement("시행령 제31조 ① 3호, 표준지침 제19조 11호", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보의 안전성 확보조치에 관한 사항</h2>")),
            new Requirement("법 제30조 ① 3의3호, 법 제23조 ③, 표준지침 제19조 8호",
                    facts -> on(facts, "module.member") && on(facts, "legal.sensitive-membership"),
                    List.of("<h2>민감정보의 공개 가능성 및 비공개를 선택하는 방법</h2>")),
            new Requirement("법 제30조 ① 4의2호, 표준지침 제19조 10호", PolicyDraftCoverageTest::always,
                    List.of("<h2>가명정보 처리에 관한 사항</h2>")),
            new Requirement("법 제30조 ① 7호, 표준지침 제19조 6호", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보 자동 수집 장치의 설치·운영 및 그 거부에 관한 사항</h2>", "세션 쿠키", "쿠키 저장을 거부")),
            new Requirement("법 제30조 ① 7호: 이메일 인증 코드에 쓰는 세션 쿠키",
                    facts -> on(facts, "module.member") || facts.containsKey("comment.guest"),
                    List.of("이메일 인증 코드를 요청한 브라우저의 확인")),
            new Requirement("법 제30조 ① 7호: 로그인 유지 쿠키", facts -> on(facts, "member.keep-login"),
                    List.of("로그인 유지 쿠키", "최대 30일 동안")),
            new Requirement("법 제30조 ① 7호: 방문 통계", facts -> on(facts, "analytics.cloudflare-web-analytics"),
                    List.of("Cloudflare Web Analytics")),
            new Requirement("법 제30조 ① 5호, 표준지침 제19조 15호", PolicyDraftCoverageTest::always,
                    List.of("<h2>정보주체와 법정대리인의 권리·의무 및 행사방법에 관한 사항</h2>", "열람·정정·삭제·처리정지 및 동의 철회")),
            new Requirement("작성지침 66쪽 예시 ①의 ※: 만 14세 미만의 권리 행사", PolicyDraftCoverageTest::always,
                    List.of("만 14세 미만 아동의 권리 행사는 법정대리인이 직접 해야 하며")),
            new Requirement("시행령 제41조 ②, 제43조 ①, 제44조 ①: 행사 방법", PolicyDraftCoverageTest::always,
                    List.of("서면, 전화, 이메일, 인터넷(홈페이지)으로 하실 수 있습니다")),
            new Requirement("시행령 제41조 ② 2호·3호, 법 제38조 ④: 홈페이지 요구 화면", PolicyDraftCoverageTest::always,
                    List.of("「개인정보 열람·정정·삭제·처리정지 요구」 화면(홈페이지 주소 뒤에 /privacy-request)에서 하실 수 있고")),
            new Requirement("법 제35조 ④, 제36조 ① 단서, 제37조 ②: 권리의 제한", PolicyDraftCoverageTest::always,
                    List.of("「개인정보 보호법」 제35조제4항, 제37조제2항에 따라 제한될 수 있고", "다른 법령이 수집 대상으로 정한 개인정보는 삭제를 요구할 수 없습니다")),
            new Requirement("작성지침 66쪽 예시 ③·⑥: 대리인과 본인 확인", PolicyDraftCoverageTest::always,
                    List.of("위임장을 제출하셔야 합니다", "본인이거나 정당한 대리인인지 확인합니다")),
            new Requirement("시행령 제41조 ④·⑤, 제43조 ③, 제44조 ②: 10일의 기한", PolicyDraftCoverageTest::always,
                    List.of("요구를 받은 날부터 10일 안에 조치하고")),
            new Requirement("법 제38조 ⑤: 이의 제기", PolicyDraftCoverageTest::always,
                    List.of("이의를 제기하실 수 있습니다(「개인정보 보호법」 제38조제5항)")),
            new Requirement("표준지침 제19조 16호", PolicyDraftCoverageTest::always, List.of("개인정보의 열람청구를 접수·처리하는 부서")),
            new Requirement("법 제30조 ① 6호, 표준지침 제19조 13호", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보 보호책임자의 성명 또는 개인정보 업무 담당부서 및 고충사항을 처리하는 부서에 관한 사항</h2>")),
            new Requirement("표준지침 제19조 17호", PolicyDraftCoverageTest::always,
                    List.of("<h2>정보주체의 권익침해에 대한 구제방법</h2>", "1833-6972", "118", "182")),
            new Requirement("작성지침 부록 1: 생성형 AI", facts -> facts.containsKey("ai.provider"),
                    List.of("<h2>생성형 AI 서비스의 개인정보 처리에 관한 사항</h2>")),
            new Requirement("표준지침 제19조 12호·제21조", PolicyDraftCoverageTest::always,
                    List.of("<h2>개인정보 처리방침의 변경에 관한 사항</h2>")));

    /** 처리방침과 아동용 안내에 다시 들어오면 안 되는 말: 읽는 사람이 자기 일인지 알 수 없는 말이다. */
    private static final List<String> NOT_FOR_READER = List.of("기관 담당자", "권리주장자", "재개 요청자", "쿼리 문자열", "다음 정리",
            "홈페이지가 더한 작업");

    /** 안전성 확보조치 기준 제4조 ①의 18개 호(제목은 호의 줄임말). */
    static final List<String> PLAN_TITLES = List.of("보호 조직 구성·운영", "보호책임자 자격·지정", "보호책임자·취급자의 역할·책임",
            "취급자 관리·감독·교육", "접근 권한 관리", "접근통제", "암호화", "접속기록 보관·점검", "악성프로그램 방지", "취약점 점검", "물리적 안전조치",
            "출력·복사 시 안전조치", "파기", "유출사고 대응 계획", "위험 분석·관리", "수탁자 관리·감독", "수립·변경·승인", "그 밖에 필요한 사항");

    /** 작성지침 부록 2의 권장 항목(쉬운 말 제목). */
    static final List<String> CHILD_TITLES = List.of("내 정보는 무엇에 이용되나요?", "어떤 정보를 받나요?", "내 정보를 언제까지 보관(저장)하나요?",
            "내 정보는 어떻게 지우나요?", "내 정보를 다른 곳에 주거나 맡기나요?", "내 정보가 다른 나라로 가나요?", "내 정보를 어떻게 지키나요?",
            "홈페이지가 자동으로 모으는 정보가 있나요?", "나는 어떤 권리가 있나요?", "도움이 필요하면 어디에 물어보나요?");

    private static PolicyTemplates createTemplates() {
        // 사이트의 폼 이름·목적·항목 문구는 사이트 사전에 있다: 코어 사전 위에 둔다
        StaticMessageSource site = new StaticMessageSource();
        site.addMessage("site.form.contact.label", KaslLocales.ADMIN_LOCALE, "문의");
        site.addMessage("site.form.contact.purpose", KaslLocales.ADMIN_LOCALE, "문의에 답변하기 위해");
        site.addMessage("site.form.contact.name", KaslLocales.ADMIN_LOCALE, "이름");
        site.addMessage("site.form.contact.email", KaslLocales.ADMIN_LOCALE, "이메일 주소");
        site.addMessage("site.form.contact.phone", KaslLocales.ADMIN_LOCALE, "전화번호");
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        messages.setParentMessageSource(site);
        return new PolicyTemplates(messages);
    }

    private static Map<String, String> createCoreFacts() {
        Map<String, String> facts = new HashMap<>();
        facts.put("retention.visitor-access-log", "P3M");
        facts.put("legal.sensitive-membership", "false");
        facts.put("legal.telecom-business", "no");
        facts.put("analytics.cloudflare-web-analytics", "false");
        return facts;
    }

    private static Map<String, String> createMemberFacts() {
        Map<String, String> facts = createCoreFacts();
        facts.put("module.member", "enabled");
        facts.put("member.signup-mode", "open");
        facts.put("member.under-14", "block");
        facts.put("member.keep-login", "PT720H");
        facts.put("member.dormant-purge", "P1Y");
        facts.put("member.login-ip-retention", "PT4320H");
        return facts;
    }

    private static Map<String, String> createIdentityFacts(Map<String, String> facts) {
        facts.put("member.identity.providers", "test-identity");
        facts.put("member.identity.store", "ADULT,DI");
        return facts;
    }

    private static Map<String, String> createCommentFacts(Map<String, String> facts) {
        facts.put("comment.ip-hash-retention", "P7D");
        facts.put("comment.block-max", "P30D");
        facts.put("comment.guest", "nickname,password-hash,ip-hash,email-optional,reply-notice-optional");
        facts.put("comment.member", "on");
        return facts;
    }

    private static Map<String, String> createReportFacts(Map<String, String> facts) {
        facts.put("report.illegal-filming-reporter", "P3Y;consent-1");
        facts.put("report.review-provision", "kcsc");
        facts.put("report.rights-email", "PT120H;consent-1");
        facts.put("legal-request.documents", "P6M");
        facts.put("member.consent.items", "site.member.consent.birthday.name:site.member.consent.birthday.data");
        facts.put("report.records", "P3Y;PT120H;P3Y");
        return facts;
    }

    private static Map<String, String> createFormFacts(Map<String, String> facts) {
        facts.put("form.contact.personal-data", "true");
        facts.put("form.contact.retention", "P1Y");
        facts.put("form.contact.transfer-basis", "consent");
        facts.put("form.contact.label-key", "site.form.contact.label");
        facts.put("form.contact.purpose-key", "site.form.contact.purpose");
        facts.put("form.contact.items",
                "site.form.contact.name:required,site.form.contact.email:required,site.form.contact.phone:optional");
        facts.put("form.contact.breach-notice", "true");
        return facts;
    }

    private static Map<String, String> createAiFacts(Map<String, String> facts) {
        facts.put("ai.provider", "anthropic");
        facts.put("ai.visitor-assistant", "true");
        facts.put("ai.admin-assistant", "true");
        facts.put("ai.tasks", "translate");
        facts.put("ai.alt-text-images", "false");
        return facts;
    }

    private static Map<String, String> createSalesFacts(Map<String, String> facts) {
        facts.put("sales.kinds", "goods,digital");
        facts.put("sales.buyers", facts.containsKey("module.member") ? "members" : "anyone");
        facts.put("sales.recurring", "none");
        facts.put("sales.records", "contract,payment-and-supply,complaint");
        facts.put("sales.items", "kasl.sales.record.field.name:required,kasl.sales.record.field.address:required");
        return facts;
    }

    /** 서버가 해외에 있고 나머지는 해외로 보내지 않는다는 답. 저장하는 모든 정보가 이전되므로 회원과 모든 양식, 비회원 댓글, 방문자의 접속 정보에 닿는다. */
    private static Map<String, String> createOverseasAnswers(Map<String, String> facts) {
        createNoOverseasAnswers(facts);
        facts.put("answer.overseas-hosting", "rows");
        facts.put(PolicyTemplates.ANSWER_OVERSEAS_FORMS, "all");
        facts.put(PolicyTemplates.ANSWER_OVERSEAS_MEMBERS, "true");
        facts.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "all");
        facts.put(PolicyTemplates.ANSWER_OVERSEAS_VISITORS, "true");
        facts.put(PolicyTemplates.ANSWER_OVERSEAS_OTHERS, "all");
        return facts;
    }

    /** 국외 이전이 하나도 없다는 답. */
    private static Map<String, String> createNoOverseasAnswers(Map<String, String> facts) {
        for (String choice : List.of("overseas-backup", "overseas-backup.records", "overseas-hosting",
                "overseas-relay", "overseas-mail", "overseas-other")) {
            facts.put("answer." + choice, "none");
        }
        return facts;
    }

    /** 모듈 조합: 코어만, 각 선택 모듈 하나씩, 법적 성격에 따른 구성, 모두 켬. */
    static Stream<Arguments> combinations() {
        Map<String, String> sensitive = createMemberFacts();
        sensitive.put("legal.sensitive-membership", "true");
        sensitive.put("legal.telecom-business", "yes");
        Map<String, String> approval = createIdentityFacts(createMemberFacts());
        approval.put("member.signup-mode", "approval");
        approval.put("member.approval-retention", "P30D");
        approval.put("member.social.providers", "kakao,naver");
        approval.put("member.keep-login", "off");
        Map<String, String> child = createIdentityFacts(createMemberFacts());
        child.put("member.under-14", "guardian-consent");
        child.put("member.under-14.guardian", "phone-identity;PT120H");
        Map<String, String> guestComments = createCommentFacts(createCoreFacts());
        guestComments.remove("comment.member");
        Map<String, String> invite = createMemberFacts();
        invite.put("member.signup-mode", "invite");
        invite.put("member.invite-retention", "PT48H");
        invite.put("member.upload", "on");
        Map<String, String> adminAi = createAiFacts(createCoreFacts());
        adminAi.put("ai.visitor-assistant", "false");
        adminAi.put("ai.transfer.training", "used");
        Map<String, String> preventive = createReportFacts(createMemberFacts());
        preventive.put("legal.telecom-business", "yes");
        preventive.put("legal.preventive-measure-operator", "yes");
        Map<String, String> all = createAiFacts(
                createFormFacts(createReportFacts(createCommentFacts(new HashMap<>(child)))));
        all.put("legal.sensitive-membership", "true");
        all.put("analytics.cloudflare-web-analytics", "true");
        createOverseasAnswers(all);
        return Stream.of(Arguments.of("코어만", createCoreFacts()), Arguments.of("회원", createMemberFacts()),
                Arguments.of("회원, 회원 사실이 민감정보, 부가통신사업자", sensitive),
                Arguments.of("회원, 가입 승인, 본인확인, 소셜 로그인", approval), Arguments.of("회원, 만 14세 미만 가입", child),
                Arguments.of("비회원 댓글만", guestComments),
                Arguments.of("회원과 댓글", createCommentFacts(createMemberFacts())),
                Arguments.of("회원과 신고", createReportFacts(createMemberFacts())),
                Arguments.of("회원과 신고, 사전조치의무사업자", preventive),
                Arguments.of("공개 폼", createFormFacts(createCoreFacts())),
                Arguments.of("회원, 서버가 해외에 있음", createOverseasAnswers(createMemberFacts())),
                Arguments.of("공개 폼, 서버가 해외에 있음", createOverseasAnswers(createFormFacts(createCoreFacts()))),
                Arguments.of("AI", createAiFacts(createCoreFacts())),
                Arguments.of("판매", createSalesFacts(createCoreFacts())),
                Arguments.of("회원과 판매", createSalesFacts(createMemberFacts())),
                Arguments.of("회원, 초대 가입, 회원 업로드", invite),
                Arguments.of("관리자 AI만, 업체가 입력을 학습에 씀", adminAi), Arguments.of("모두 켬", all));
    }

    /** 정보의 주인마다 국외 이전 항목에 나오는 글. */
    private static final Map<Subject, String> OVERSEAS_LINES = Map.ofEntries(
            Map.entry(Subject.MEMBER, "<p>회원 가입·관리"), Map.entry(Subject.GUEST_COMMENTER, "<p>비회원 댓글("),
            Map.entry(Subject.REPORTER, "신고한 사람과 데모재단 사이의 이용계약"),
            Map.entry(Subject.REQUESTER, "요청한 사람과 데모재단 사이의 이용계약"),
            Map.entry(Subject.BUYER, "구매자와 데모재단 사이의 구매계약"),
            Map.entry(Subject.PRIVACY_REQUESTER, "요구한 사람과 데모재단 사이의 사이트 이용계약"),
            Map.entry(Subject.VISITOR, "<p>방문자의 접속 정보"),
            Map.entry(Subject.FORM_SUBMITTER, "&quot;문의&quot; 양식: 국외 이전에 관한 별도 동의"),
            Map.entry(Subject.FEATURE_USER, "상담 신청: 이용하는 사람과 데모재단 사이의 이용계약"),
            Map.entry(Subject.FEATURE_OTHER_PERSON, "&quot;직원 명부&quot;에서 처리하는 개인정보도 위 표의"),
            Map.entry(Subject.INVITEE, "초대받은 사람의 동의를 이전의 근거로 적지 않습니다"),
            Map.entry(Subject.RECIPIENT, "받는 사람의 동의를 이전의 근거로 적지 않습니다"),
            Map.entry(Subject.AGENCY_DOCUMENT, "<p>기관이 보낸 요청서·명령서에 적힌 정보(담당자의"));

    private static Map<String, String> createInviteFacts() {
        Map<String, String> facts = createMemberFacts();
        facts.put("member.signup-mode", "invite");
        facts.put("member.invite-retention", "P7D");
        return facts;
    }

    /** 사이트 기능이 선언한 처리 둘: 이용하는 사람이 낸 정보, 관리자가 등록한 명부. */
    private static Map<String, String> createFeatureFacts() {
        Map<String, String> facts = createCoreFacts();
        Map.of("counsel", List.of("상담 신청", "site-users"), "staff", List.of("직원 명부", "other-people"))
                .forEach((key, values) -> {
                    facts.put("processing." + key + ".name", values.get(0));
                    facts.put("processing." + key + ".basis", "contract");
                    facts.put("processing." + key + ".subjects", values.get(1));
                    facts.put("processing." + key + ".emails", "false");
                    facts.put("processing." + key + ".purpose", "업무 처리");
                    facts.put("processing." + key + ".items", "이름");
                    facts.put("processing." + key + ".retention", "1년");
                });
        return facts;
    }

    /** 정보의 주인이 모두 나오게 고른 구성. */
    private static Map<String, Map<String, String>> createOverseasCases() {
        Map<String, String> digital = createSalesFacts(createCoreFacts());
        digital.put("sales.kinds", "digital");
        Map<String, Map<String, String>> cases = new LinkedHashMap<>();
        cases.put("코어만", createCoreFacts());
        cases.put("회원", createMemberFacts());
        cases.put("회원, 초대 가입", createInviteFacts());
        cases.put("사이트 기능이 선언한 처리", createFeatureFacts());
        cases.put("비회원 댓글과 신고", createReportFacts(createCommentFacts(createCoreFacts())));
        cases.put("회원과 신고", createReportFacts(createMemberFacts()));
        cases.put("공개 폼", createFormFacts(createCoreFacts()));
        cases.put("배송하지 않는 판매", digital);
        cases.put("배송하는 판매", createSalesFacts(createCoreFacts()));
        cases.put("모두", createSalesFacts(createFormFacts(createReportFacts(createCommentFacts(
                createInviteFacts())))));
        return cases;
    }

    static Stream<Arguments> overseasCombinations() {
        return createOverseasCases().entrySet()
                .stream()
                .map(entry -> Arguments.of(entry.getKey(), entry.getValue()));
    }

    @Nested
    @DisplayName("draft 테스트")
    class DraftTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#combinations")
        @DisplayName("모듈 조합마다 처리방침 초안은 그 조합에 해당하는 법정 기재사항을 빠짐없이 담는다")
        void draft_moduleCombination_containsEveryApplicableRequirement(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            List<String> missing = new ArrayList<>();
            for (Requirement requirement : PRIVACY_REQUIREMENTS) {
                if (!requirement.applies()
                        .test(facts)) {
                    continue;
                }
                for (String marker : requirement.markers()) {
                    if (!html.contains(marker)) {
                        missing.add(requirement.basis() + ": " + marker);
                    }
                }
            }
            assertThat(missing).as("빠진 기재사항").isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#combinations")
        @DisplayName("모듈 조합마다 처리방침 초안은 그 조합에 해당하지 않는 조건부 항목의 제목을 넣지 않는다")
        void draft_moduleCombination_omitsInapplicableSections(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            List<String> unexpected = new ArrayList<>();
            for (Requirement requirement : PRIVACY_REQUIREMENTS) {
                if (requirement.applies()
                        .test(facts)) {
                    continue;
                }
                for (String marker : requirement.markers()) {
                    if (marker.startsWith("<h2>") && html.contains(marker)) {
                        unexpected.add(requirement.basis() + ": " + marker);
                    }
                }
            }
            assertThat(unexpected).as("해당하지 않는데 들어간 항목").isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#combinations")
        @DisplayName("모듈 조합마다 내부 관리계획 초안은 안전성 확보조치 기준 제4조 ①의 18개 호를 차례대로 담는다")
        void draft_moduleCombination_internalPlanHasEighteenItems(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();
            List<String> headings = new ArrayList<>();
            for (int number = 1; number <= PLAN_TITLES.size(); number++) {
                headings.add("<h2>" + number + ". " + PLAN_TITLES.get(number - 1) + "</h2>");
            }

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence(headings);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#combinations")
        @DisplayName("만 14세 미만 가입을 켠 조합의 아동용 개인정보 안내 초안은 작성지침 부록 2의 권장 항목을 차례대로 담는다")
        void draft_moduleCombination_childPrivacyHasRecommendedItems(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();
            List<String> headings = new ArrayList<>();
            for (String title : CHILD_TITLES) {
                headings.add("<h2>" + title + "</h2>");
            }

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence(headings);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#combinations")
        @DisplayName("아동용 안내도 권리 항목에 홈페이지의 요구 화면 주소를 적는다")
        void draft_moduleCombination_childPrivacyNamesOnlineRequestPage(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("(홈페이지 주소 뒤에 /privacy-request)에서도 요청할 수 있어요");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#combinations")
        @DisplayName("정보주체가 읽는 초안에는 관계없는 사람의 설명, 내부 작업의 이름, 풀이 없는 법률·기술 용어를 넣지 않는다")
        void draft_moduleCombination_speaksToReader(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(privacy + child).doesNotContain(NOT_FOR_READER);
        }

        @Test
        @DisplayName("공개 폼의 행은 폼 정의의 근거, 목적, 개인정보 항목으로 채우고 작성할 자리를 남기지 않는다")
        void draft_formDefinition_fillsFormRow() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createFormFacts(createCoreFacts()), PROCESSOR);

            // Then
            assertThat(html).contains("<td>「개인정보 보호법」 제15조제1항제1호(동의)</td><td>문의에 답변하기 위해 ",
                    "<td>이름(필수), 이메일 주소(필수), 전화번호(선택)</td><td>제출한 날부터 1년</td>")
                    .doesNotContain("양식의 처리 근거", "양식의 처리 목적", "양식에서 받는 항목");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 제15조 ① 4호와 폼의 분류를 적는다")
        void draft_contractForm_writesContractBasisWithCategory() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createOverseasAnswers(createFormFacts(createCoreFacts()));
            facts.put("form.contact.transfer-basis", "contract");
            facts.put("form.contact.contract-category", "RESERVATION");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>「개인정보 보호법」 제15조제1항제4호(계약의 체결·이행: 예약·대관)</td>",
                    "&quot;문의&quot; 양식: 정보주체와의 계약의 체결·이행을 위하여 필요한 처리위탁·보관으로서 이 처리방침에 공개한 경우(같은 항 제3호)");
        }

        @Test
        @DisplayName("폼의 문구를 사전에서 찾지 못하면 그 칸은 작성할 자리로 남긴다")
        void draft_formMessagesMissing_leavesPlaceholders() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFormFacts(createCoreFacts());
            facts.put("form.contact.purpose-key", "site.form.contact.unknown");
            facts.put("form.contact.items", "site.form.contact.unknown:required");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("[작성 필요: &quot;문의&quot; 양식의 처리 목적]", "[작성 필요: &quot;문의&quot; 양식에서 받는 항목]");
        }

        @Test
        @DisplayName("방문 통계를 켜지 않은 사이트의 초안에는 Cloudflare Web Analytics를 적지 않는다")
        void draft_analyticsOff_omitsAnalytics() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, createMemberFacts(), PROCESSOR);

            // Then
            assertThat(privacy + child).doesNotContain("Cloudflare Web Analytics", "온 사람의 수를 세요");
        }

        @Test
        @DisplayName("회원 사실의 민감정보 동의는 회원 가입에 꼭 필요한 동의라서 보유 기간을 탈퇴 시까지로 적고, 동의 철회는 회원 탈퇴로 한다고 안내한다")
        void draft_sensitiveMembership_retentionUntilWithdrawal() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createMemberFacts();
            facts.put("legal.sensitive-membership", "true");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>회원 탈퇴 시까지. 이 동의는 회원 가입에 꼭 필요한 동의이며, 동의를 철회하려면 회원 탈퇴를 하시면 됩니다.</td>")
                    .doesNotContain("동의 철회 시까지");
        }

        @Test
        @DisplayName("본인확인 결과의 행은 설정한 보관 항목만 적고 처리 근거와 수탁자 여부는 작성할 자리로 남긴다")
        void draft_identityProviders_listsStoredItemsAndLeavesBasis() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createIdentityFacts(createMemberFacts()),
                    PROCESSOR);

            // Then
            assertThat(html).contains("<td>본인확인: 성인 여부 확인, 중복 가입 확인</td>",
                    "<td>성인 여부와 확인한 날짜, 중복가입확인정보(DI: 같은 사람이 두 번 가입했는지 확인하는 값)를 변환한 값(원래 값은 보관하지 않음)</td>",
                    "[작성 필요: 본인확인 정보의 처리 근거", "[작성 필요: 본인확인 업체의 법인 이름(시스템에 연결한 업체의 코드: test-identity)")
                    .doesNotContain("실명 확인");
        }

        @Test
        @DisplayName("AI 업체가 입력을 학습에 쓰면 위탁인지 제3자 제공인지 단정하지 않고, 제3자 제공 항목과 수탁자 행을 작성할 자리로 둔다")
        void draft_aiTrainingUsed_leavesThirdPartyChoiceToSite() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createCoreFacts());
            facts.put("ai.transfer.training", "used");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("[작성 필요: AI 서비스 제공 업체가 입력을 자기 목적(학습)에 사용하면 처리위탁이 아닐 수 있다.",
                    "AI 서비스 제공 업체의 학습 활용을 위탁으로 적는지 제3자 제공으로 적는지 정한다. 제3자 제공으로 적으면 이 행을 삭제한다]",
                    "[작성 필요: 업체가 입력을 학습에도 사용하면 그 목적을 함께 적는다]")
                    .doesNotContain("<p>데모재단은 정보주체의 개인정보를 제3자에게 제공하지 않습니다.");
        }

        @Test
        @DisplayName("AI 업체가 입력을 학습에 쓰지 않으면 제3자에게 제공하지 않는다고 적고 학습에 관한 작성할 자리를 두지 않는다")
        void draft_aiTrainingNotUsed_statesNoThirdParty() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createCoreFacts());
            facts.put("ai.transfer.training", "not-used");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<p>데모재단은 정보주체의 개인정보를 제3자에게 제공하지 않습니다.")
                    .doesNotContain("학습)에 사용하면", "학습에도 사용하면");
        }

        @Test
        @DisplayName("학습에 쓰는 AI 업체와 심의 요청 제공이 함께 있으면 제공 표 아래에 AI 업체 행을 더할지 고르는 칸을 둔다")
        void draft_aiTrainingUsedWithReviewProvision_addsRowChoiceUnderTable() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createReportFacts(createCoreFacts()));
            facts.put("ai.transfer.training", "used");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("데모재단은 아래의 경우 말고는", "<td>방송미디어통신심의위원회</td>",
                    "제3자 제공으로 적으면 위 표에 행(제공받는 자, 목적, 항목, 보유 기간, 근거)을 더하고");
        }

        @Test
        @DisplayName("부가통신사업자는 심의 요청 제공의 근거를 전기통신사업법 시행령 제30조의5 ③으로 적는다")
        void draft_reviewProvisionTelecom_writesDecreeBasis() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createReportFacts(createCoreFacts());
            facts.put("legal.telecom-business", "yes");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>「전기통신사업법 시행령」 제30조의5제3항(같은 시행령 별지 서식의 안내)</td>");
        }

        @Test
        @DisplayName("사전조치의무사업자가 처리 기록을 3년보다 짧게 고르면 신고 행의 보유 기간에 유통방지 고시 제5조 ④의 3년 보관을 적는다")
        void draft_preventiveMeasureOperator_writesReportRecordsBasis() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createReportFacts(createCoreFacts());
            facts.put("legal.telecom-business", "yes");
            facts.put("legal.preventive-measure-operator", "yes");
            facts.put("report.records", "P1Y;PT120H;P3Y");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains(
                    "불법촬영물등 신고(다른 사유로 접수됐다가 처리 중에 불법촬영물등으로 확인한 신고를 포함합니다)의 신고서와 처리결과는 「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제5조제4항에 따라 3년간 보관합니다.");
        }

        @Test
        @DisplayName("사전조치의무사업자가 아니거나 모르면 신고 행에 고시의 3년 보관을 적지 않는다")
        void draft_notPreventiveMeasureOperator_omitsReportRecordsBasis() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createReportFacts(createCoreFacts());
            facts.put("legal.preventive-measure-operator", "no");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).doesNotContain("제5조제4항에 따라 3년간 보관합니다");
        }

        @Test
        @DisplayName("국외 이전에 아직 답하지 않은 사이트는 이전한다거나 이전하지 않는다고 적지 않고, 용도마다 작성할 자리를 둔다")
        void draft_overseasUnanswered_leavesPlaceholderPerPurpose() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createFormFacts(createMemberFacts()), PROCESSOR);

            // Then
            assertThat(html)
                    .contains("<td>[작성 필요: 백업을 해외에 보관하는지]</td>", "<td>[작성 필요: 접속기록을 서버 밖의 해외 저장소에 보관하는지]</td>",
                            "<td>[작성 필요: 서버나 데이터베이스가 해외에 있는지]</td>", "<td>[작성 필요: 접속을 중계하는 서비스가 해외 업체의 것인지]</td>",
                            "<td>[작성 필요: 이메일을 해외 업체를 통해 보내는지]</td>", "<td>[작성 필요: 그 밖에 해외로 보내는 개인정보가 있는지]</td>")
                    .doesNotContain("데모재단은 다음과 같이 개인정보를 국외로 이전합니다.", "국외로 이전하지 않습니다", "국외로 이전하는 근거는");
        }

        @Test
        @DisplayName("국외 이전이 없다고 답했고 AI와 국외 제공도 없으면 이전하지 않는다고만 적고, 국외 이전 항목 밖에는 \"국외\"라는 말이 없다")
        void draft_noOverseas_mentionsOverseasOnlyInItsSection() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createNoOverseasAnswers(createFormFacts(createMemberFacts()));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            List<String> sections = Stream.of(html.split("(?=<h2)"))
                    .filter(section -> section.contains("국외"))
                    .toList();
            assertThat(sections).singleElement()
                    .asString()
                    .startsWith("<h2>개인정보의 국외 수집 및 이전에 관한 사항</h2><p>데모재단은 개인정보를 국외로 이전하지 않습니다.</p>")
                    .doesNotContain("<table>", "근거");
        }

        @Test
        @DisplayName("이메일만 해외로 보내면 답변하는 양식의 이전 근거만 적는다")
        void draft_mailOnly_listsReplyableFormsOnly() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createNoOverseasAnswers(createFormFacts(createCoreFacts()));
            facts.put("answer.overseas-mail", "rows");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_FORMS, "replyable");
            Map<String, String> replyable = new HashMap<>(facts);
            replyable.put("form.contact.replyable", "true");

            // When
            String notReplied = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String replied = templates.draft(PolicyKind.PRIVACY_POLICY, replyable, PROCESSOR);

            // Then
            assertThat(notReplied).doesNotContain("&quot;문의&quot; 양식: 국외 이전에 관한 별도 동의");
            assertThat(replied).contains("&quot;문의&quot; 양식: 국외 이전에 관한 별도 동의");
        }

        @Test
        @DisplayName("이메일만 해외로 보내면 비회원 댓글은 통지용 이메일 주소만 이전한다고 적고, 첫 줄이라 법 이름을 온전히 적는다")
        void draft_mailOnly_listsGuestEmailOnly() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createNoOverseasAnswers(createCoreFacts());
            facts.put("comment.guest", "nickname,password-hash,ip-hash,email-optional,reply-notice-optional");
            facts.put("answer.overseas-mail", "rows");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "email");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("비회원 댓글(통지용 이메일 주소): ", "공개한 경우(「개인정보 보호법」 제28조의8제1항제3호)")
                    .doesNotContain("방문자의 접속 정보: ", "비회원 댓글(닉네임");
        }

        @Test
        @DisplayName("신고를 받는 회원 사이트는 회원과 방문자의 줄에 신고 기록을 함께 적고, 회원이 아닌 신고인과 스스로 요청한 사람의 줄을 이용계약의 근거로 적는다")
        void draft_reports_includesReportersAndRequesters() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createOverseasAnswers(createReportFacts(createMemberFacts()));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("회원 가입·관리(회원이 한 게시물·댓글 신고의 기록 포함): ",
                    "회원이 아닌 신고인이 적은 정보(신고 사유와 설명, 권리침해 신고의 이메일 주소, 불법촬영물등 유통 신고·삭제요청서의 성명·전화번호·이메일 주소·생년월일): "
                            + "신고한 사람과 데모재단 사이의 이용계약(이용약관)에 정한 절차에 따라",
                    "본인 확인 자료에 적은 정보): 요청한 사람과 데모재단 사이의 이용계약(이용약관)에 정한 절차에 따라",
                    "방문자의 접속 정보(신고한 사람의 접속 정보 포함): ", "공개한 경우(같은 항 제3호)");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyDraftCoverageTest#overseasCombinations")
        @DisplayName("서버가 해외에 있으면 처리 목적·항목 표에 적은 사람마다 국외 이전의 근거나 사실을 적고, 표에 없는 사람은 적지 않는다")
        void draft_everyProcessedSubject_hasOverseasBasis(String name, Map<String, String> facts) {
            // Given
            PolicyTemplates templates = createTemplates();
            createOverseasAnswers(facts);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            Set<Subject> subjects = templates.processedSubjects(facts);

            // Then
            assertThat(OVERSEAS_LINES.keySet()).as("정보의 주인을 더하면 그 근거 줄도 이 목록에 적어야 합니다")
                    .containsExactlyInAnyOrderElementsOf(EnumSet.complementOf(EnumSet.of(Subject.WRITTEN_BY_ADMIN)));
            OVERSEAS_LINES.forEach((subject, line) -> assertThat(html.contains(line)).as("%s: %s", subject, line)
                    .isEqualTo(subjects.contains(subject)));
        }

        @Test
        @DisplayName("국외 이전의 근거를 보는 구성들은 정보의 주인을 하나도 빠뜨리지 않는다")
        void overseasCombinations_all_coverEverySubject() {
            // Given
            PolicyTemplates templates = createTemplates();
            Set<Subject> covered = EnumSet.noneOf(Subject.class);

            // When
            createOverseasCases().values()
                    .forEach(facts -> covered.addAll(templates.processedSubjects(facts)));

            // Then
            assertThat(covered).containsExactlyInAnyOrder(Subject.values());
        }

        @Test
        @DisplayName("이메일만 해외로 보내면 구매자와 초대받은 사람은 적고, 받는 사람과 열람 등을 요구한 사람은 적지 않는다")
        void draft_mailOnly_listsBuyerAndInvitee() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createNoOverseasAnswers(createSalesFacts(createInviteFacts()));
            facts.put("answer.overseas-mail", "rows");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "email");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_OTHERS, "email");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains(
                    "구매자의 주문 정보(이메일 주소와 구매자에게 보내는 이메일의 내용): 구매자와 데모재단 사이의 구매계약의 체결·이행(주문의 접수와 제공, 대금의 결제와 환급, 문의와 불만의 처리)을 위하여",
                    OVERSEAS_LINES.get(Subject.INVITEE))
                    .doesNotContain(OVERSEAS_LINES.get(Subject.RECIPIENT),
                            OVERSEAS_LINES.get(Subject.PRIVACY_REQUESTER));
        }

        @Test
        @DisplayName("이메일만 해외로 보내면 신고인은 이메일 주소만, 요청한 사람은 이메일로 보내는 것만 적고, 회원이 없으면 신고한 사람이라고 적는다")
        void draft_mailOnly_listsReporterEmailOnly() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createNoOverseasAnswers(createReportFacts(createCoreFacts()));
            facts.put("answer.overseas-mail", "rows");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "email");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html)
                    .contains("신고한 사람이 적은 정보(권리침해 신고의 이메일 주소, 불법촬영물등 유통 신고·삭제요청서의 이메일 주소): ",
                            "공개한 경우(「개인정보 보호법」 제28조의8제1항제3호)",
                            "낸 자신의 정보(이메일 주소, 통보하는 이메일에 붙이는 요청서 사본에 적은 정보): ")
                    .doesNotContain("신고 사유와 설명, 권리침해", "후보자(후보자가 되려는 사람 포함)가 낸 자신의", "기관이 보낸 요청서·명령서에 적힌 정보(담당자의");
        }

        @Test
        @DisplayName("기관이 보낸 서류는 국외에 보관된다는 사실과 보호조치만 따로 적고 계약이나 동의의 근거로 적지 않는다. 서류를 받아 두지 않는 구성에는 나오지 않는다")
        void draft_agencyDocuments_statesFactWithoutBasis() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createOverseasAnswers(createReportFacts(createCoreFacts()));
            Map<String, String> withoutReports = createOverseasAnswers(createMemberFacts());

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String none = templates.draft(PolicyKind.PRIVACY_POLICY, withoutReports, PROCESSOR);

            // Then
            assertThat(html).contains("<p>기관이 보낸 요청서·명령서에 적힌 정보(담당자의 이름과 연락처 등)도",
                    "정보주체와의 계약이나 정보주체의 동의를 이전의 근거로 적지 않습니다.");
            assertThat(none).doesNotContain("기관이 보낸 요청서·명령서에 적힌 정보(담당자의", "신고인이 적은 정보", "요청한 사람과 데모재단");
        }

        @Test
        @DisplayName("계약 양식의 근거가 문단의 첫 줄이면 법 이름을 온전히 적고, 그 뒤의 줄이면 같은 항이라고 적는다")
        void draft_contractFormFirst_citesFullLawName() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createNoOverseasAnswers(createFormFacts(createCoreFacts()));
            facts.put("form.contact.transfer-basis", "contract");
            facts.put("answer.overseas-other", "rows");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_FORMS, "all");
            Map<String, String> after = new HashMap<>(facts);
            after.put(PolicyTemplates.ANSWER_OVERSEAS_VISITORS, "true");

            // When
            String first = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String second = templates.draft(PolicyKind.PRIVACY_POLICY, after, PROCESSOR);

            // Then
            String line = "&quot;문의&quot; 양식: 정보주체와의 계약의 체결·이행을 위하여 필요한 처리위탁·보관으로서 이 처리방침에 공개한 경우(";
            assertThat(first).contains(line + "「개인정보 보호법」 제28조의8제1항제3호)");
            assertThat(second).contains(line + "같은 항 제3호)");
        }

        @Test
        @DisplayName("그 밖의 이전에 계약이 아닌 근거를 고른 것이 있으면 그 이전은 표에 적은 근거를 따른다고 적는다")
        void draft_otherBasis_followsTable() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createOverseasAnswers(createMemberFacts());
            Map<String, String> other = new HashMap<>(facts);
            other.put(PolicyTemplates.ANSWER_OVERSEAS_OTHER_BASIS, "true");

            // When
            String same = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String different = templates.draft(PolicyKind.PRIVACY_POLICY, other, PROCESSOR);

            // Then
            assertThat(same).doesNotContain("표에 적은 근거에 따릅니다");
            assertThat(different).contains("이와 다른 법적 근거를 적은 이전은 표에 적은 근거에 따릅니다.");
        }

        @Test
        @DisplayName("위탁하는 업체를 KASL이 모르는 사이트는 수탁자 칸에 위탁이 없을 때의 문장을 안내하고 AI 행을 두지 않는다")
        void draft_noKnownTrustee_guidesNoEntrustmentSentence() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("수탁자가 없으면 이 행을 삭제한다(다른 수탁자도 없으면 &quot;데모재단은 개인정보 처리업무를 위탁하지 않습니다.&quot;로 변경한다)")
                    .doesNotContain("생성형 AI 기능의 답변·제안 생성");
        }

        @Test
        @DisplayName("관리자 AI만 켠 사이트의 아동용 안내는 아동이 AI 도우미를 쓰는 것처럼 적지 않고 관리자의 AI 사용을 작성할 자리로 둔다")
        void draft_adminAiOnly_childGuideOmitsVisitorAi() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createCoreFacts());
            facts.put("ai.visitor-assistant", "false");
            facts.put("ai.alt-text-images", "true");

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("[작성 필요: 관리자만 AI 기능을 쓴다.")
                    .doesNotContain("AI 도우미를 쓰면", "AI 도우미의 답을 만들어요", "입력한 글과 사진");
        }

        @Test
        @DisplayName("관리자 AI 기능은 켠 관리자 챗봇과 작업만 적는다")
        void draft_adminAi_listsEnabledTasks() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createAiFacts(createCoreFacts()), PROCESSOR);

            // Then
            assertThat(html).contains("관리자 AI 기능: 관리자의 업무(관리자의 질문에 답하는 AI 도우미, 번역)를 돕습니다.")
                    .doesNotContain("대체 텍스트 작성");
        }

        @Test
        @DisplayName("아동용 안내의 폼 보관 기간은 폼의 내부 이름이 아니라 화면 이름으로 적는다")
        void draft_childFormRetention_usesFormLabel() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, createFormFacts(createCoreFacts()), PROCESSOR);

            // Then
            assertThat(html).contains("&quot;문의&quot; 문의·신청 정보: 보낸 날부터 1년")
                    .doesNotContain("&quot;contact&quot;");
        }

        @Test
        @DisplayName("신고인 접속 정보의 기간이 없으면 신고 행의 보유 기간에 빈 괄호를 남기지 않는다")
        void draft_reportWithoutReporterIp_omitsEmptyParenthesis() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createCoreFacts();
            facts.put("report.records", "P3Y");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>처리 완료일부터 3년. 아직 처리 중이거나")
                    .doesNotContain("처리 완료일부터 )");
        }

        @Test
        @DisplayName("내부 관리계획의 인프라에 달린 문장은 고정하지 않고 작성할 자리로 두고, 운영을 맡긴 경우 문장은 도우미의 생성기에 맡긴다")
        void draft_internalPlan_infraLinesArePlaceholdersAndAgencyLinesAreLeftToHelper() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("인증에 5번 실패하면 그 계정을 30분 동안 잠근다.", "전자 기록은 복구하거나 재생할 수 없게 삭제한다",
                    "전용 장비), 백업의 보관 기간]")
                    .doesNotContain("운영을 맡긴 경우:", "운영을 맡겼으면", "위탁 시설에 있다", "백업은 암호화한다", "6시간 안에",
                            "모든 구간은 HTTPS");
        }
    }

    @Nested
    @DisplayName("draft 테스트: 초안 작성 도우미의 답")
    class DraftAnswersTest {

        @Test
        @DisplayName("AI 학습 활용을 위탁으로 답하면 제3자에게 제공하지 않는다고 적고 AI 업체를 수탁자 행으로 둔다")
        void draft_aiTrainingEntrustment_keepsTrusteeRow() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createCoreFacts());
            facts.put("ai.transfer.training", "used");
            facts.put("answer.ai-training-role", "entrustment");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<p>데모재단은 정보주체의 개인정보를 제3자에게 제공하지 않습니다.",
                    "AI 서비스 제공 업체가 입력을 학습에 사용하는 경우에도 위탁받은 업무의 범위 안에서만 사용합니다.")
                    .doesNotContain("처리위탁이 아닐 수 있다", "위탁으로 적는지 제3자 제공으로 적는지 정한다");
        }

        @Test
        @DisplayName("AI 학습 활용을 제3자 제공으로 답하면 제공받는 자·목적·항목·보유 기간·근거를 적고 수탁자 표에서 AI 행을 뺀다")
        void draft_aiTrainingThirdParty_listsProvision() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createCoreFacts());
            facts.put("ai.transfer.training", "used");
            facts.put("answer.ai-training-role", "third-party");
            facts.put("answer.ai-training-role.basis-other", "「개인정보 보호법」 제17조제1항제1호(동의)");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("제공받는 자의 이용 목적: 제공받는 자의 AI 모델 학습",
                    "법적 근거: 「개인정보 보호법」 제17조제1항제1호(동의)",
                    "AI 서비스 제공 업체의 AI 모델 학습(제3자 제공).")
                    .doesNotContain("처리위탁이 아닐 수 있다", "생성형 AI 기능의 답변·제안 생성");
        }

        @Test
        @DisplayName("수탁자 없음을 고르고 AI·본인확인 수탁자도 없으면 위탁하지 않는다는 문장만 쓴다")
        void draft_noTrustees_statesNoEntrustment() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createCoreFacts();
            facts.put("answer.trustees", "none");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<p>데모재단은 개인정보 처리업무를 위탁하지 않습니다.</p>")
                    .doesNotContain("그 밖의 수탁자(서버, 전송망");
        }

        @Test
        @DisplayName("수탁자 없음을 골라도 AI 업체가 수탁자이면 위탁 표를 두고 그 밖의 수탁자 행만 비운다")
        void draft_noOtherTrusteesWithAi_keepsTable() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiFacts(createCoreFacts());
            facts.put("answer.trustees", "none");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("생성형 AI 기능의 답변·제안 생성")
                    .doesNotContain("개인정보 처리업무를 위탁하지 않습니다.</p>");
        }

        @Test
        @DisplayName("홈페이지 운영을 맡기지 않았다고 답하면 내부 관리계획에 운영자 칸을 두지 않는다")
        void draft_planWithoutAgency_omitsAgencyBlanks() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createCoreFacts();
            facts.put("answer.plan-agency", "none");

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(html).doesNotContain("운영을 맡겼으면", "운영 담당자가 유출을 확인했을 때");
        }

        @Test
        @DisplayName("소상공인이라 보호책임자를 따로 지정하지 않으면 내부 관리계획 2호에 지정한다고 쓰지 않는다")
        void draft_planSmallBusiness_doesNotSayDesignated() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createCoreFacts();
            facts.put("answer.plan-2.basis", "small-business");

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<p>보호책임자는 개인정보 처리에 관한 업무를 총괄한다.</p>")
                    .doesNotContain("시행령 제32조에 따라 지정한다");
        }

        @Test
        @DisplayName("수탁자가 하나도 없으면 내부 관리계획 16호에 수탁자 목록과 재위탁 문장을 두지 않고, 운영을 맡겼으면 둔다")
        void draft_planWithoutTrustees_omitsTrusteeLines() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createCoreFacts();
            facts.put("answer.trustees", "none");
            facts.put("answer.plan-agency", "none");
            Map<String, String> agency = new HashMap<>(facts);
            agency.put("answer.plan-agency", "agency");

            // When
            String none = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);
            String withAgency = templates.draft(PolicyKind.INTERNAL_PLAN, agency, PROCESSOR);

            // Then
            assertThat(none).doesNotContain("위탁 항목에 적은 수탁자", "위탁 항목과 같다", "다시 위탁하려면");
            assertThat(withAgency).contains("위탁 항목에 적은 수탁자", "위탁 항목과 같다", "다시 위탁하려면");
        }
    }

    @Nested
    @DisplayName("renameProcessor 테스트")
    class RenameProcessorTest {

        @Test
        @DisplayName("옛 이름을 새 이름으로 바꾸고 바로 뒤의 조사를 새 이름에 맞춘다")
        void renameProcessor_names_adjustsJosa() {
            // Given
            String html = "<p>데모재단은 데모재단을 위해 데모재단과 함께 데모재단으로 보낸다. 데모재단사업</p>";

            // When
            PolicyTemplates.Renamed renamed = PolicyTemplates.renameProcessor(html, "데모재단", "예시상사");

            // Then
            assertThat(List.of(renamed.html(), String.valueOf(renamed.count()))).containsExactly(
                    "<p>예시상사는 예시상사를 위해 예시상사와 함께 예시상사로 보낸다. 예시상사사업</p>", "5");
        }

        @Test
        @DisplayName("받침이 있는 새 이름에는 받침에 맞는 조사를 붙인다")
        void renameProcessor_nameWithFinalConsonant_usesMatchingJosa() {
            // Given
            String html = "<p>예시상사는 예시상사로 보낸다.</p>";

            // When
            PolicyTemplates.Renamed renamed = PolicyTemplates.renameProcessor(html, "예시상사", "데모협회 법인");

            // Then
            assertThat(renamed.html()).isEqualTo("<p>데모협회 법인은 데모협회 법인으로 보낸다.</p>");
        }

        @Test
        @DisplayName("새 이름이 옛 이름을 품으면 이미 새 이름으로 적은 자리는 두고 옛 이름만 바꾼다")
        void renameProcessor_newNameContainsOld_doesNotRepeat() {
            // Given
            String html = "<p>주식회사 데모상사는 처리합니다. 데모상사는 처리합니다.</p>";

            // When
            PolicyTemplates.Renamed renamed = PolicyTemplates.renameProcessor(html, "데모상사", "주식회사 데모상사");

            // Then
            assertThat(renamed.html() + " " + renamed.count()).isEqualTo(
                    "<p>주식회사 데모상사는 처리합니다. 주식회사 데모상사는 처리합니다.</p> 1");
        }

        @Test
        @DisplayName("새 이름이 옛 이름을 품을 때 두 번 바꿔도 이름이 되풀이되지 않는다")
        void renameProcessor_appliedTwice_isStable() {
            // Given
            String once = PolicyTemplates.renameProcessor("<p>데모상사는 데모상사를 위해</p>", "데모상사", "데모상사 재단")
                    .html();

            // When
            PolicyTemplates.Renamed twice = PolicyTemplates.renameProcessor(once, "데모상사", "데모상사 재단");

            // Then
            assertThat(twice.html() + " " + twice.count()).isEqualTo("<p>데모상사 재단은 데모상사 재단을 위해</p> 0");
        }

        @Test
        @DisplayName("태그의 속성은 바꾸지 않는다")
        void renameProcessor_attribute_isUntouched() {
            // Given
            String html = "<p><a href=\"https://example.org/데모재단\">데모재단</a></p>";

            // When
            PolicyTemplates.Renamed renamed = PolicyTemplates.renameProcessor(html, "데모재단", "예시상사");

            // Then
            assertThat(renamed.html()).isEqualTo("<p><a href=\"https://example.org/데모재단\">예시상사</a></p>");
        }
    }
}
