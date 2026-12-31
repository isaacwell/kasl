package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import dev.isaacwell.kasl.files.internal.FileSettings;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.internal.KoreanJosa;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyNotice;
import dev.isaacwell.kasl.policy.PolicyRecipient;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.policy.TermsAudience;
import dev.isaacwell.kasl.policy.TermsPurpose;
import dev.isaacwell.kasl.policy.internal.ProcessingRow.Subject;
import dev.isaacwell.kasl.review.internal.ReviewSettings;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Period;
import java.time.format.DateTimeParseException;
import dev.isaacwell.kasl.mail.MailOutbox;
import java.util.stream.Collectors;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.web.util.HtmlUtils;

/**
 * 초안 템플릿: 사이트 구성에서 나온 사실({@code PolicyFacts})로 채운 처리방침, 내부 관리계획, 아동용 개인정보 안내, 이용약관(조항은 {@link TermsTemplates}).
 *
 * <p>
 * 처리방침은 개인정보 처리방침 작성지침(2026.4.)의 표준 제목과 순서를 따르고, 처리 목적·항목·근거·보유 기간을 한 표로 적는 통합형이다. 항목마다 붙는 조건은
 * {@link #PRIVACY_SECTIONS}에 있다: 늘 들어가는 항목과, 선택 모듈이 낸 사실이 있을 때만 들어가는 항목(만 14세 미만 아동, 민감정보의 공개 가능성, 생성형 AI 부록)이 있다. 항목
 * 안의 문단과 표의 행도 사실에 따라 더해진다(회원과 가입 승인·본인확인, 공개 폼, 댓글, 신고, 로그인 유지 쿠키, 방문 통계, 불법촬영물 신고인 정보와 방송미디어통신심의위원회 제공, 권리침해 신고인
 * 이메일). 내부 관리계획은 안전성 확보조치 기준 제4조 ①의 18개 호다. 아동용 개인정보 안내는 작성지침 부록 2의 권장 항목을 쉬운 말 제목으로 두고({@link #CHILD_SECTIONS}), 같은
 * 사실로 문장을 고른다(「개인정보 보호법」 제22조의2제3항: 이해하기 쉬운 양식과 알기 쉬운 언어).
 *
 * <p>
 * 채울 수 없는 칸은 {@code [작성 필요: …]}으로 남긴다. 이 표시가 남아 있으면 시행할 수 없다({@code PolicyDocuments}). 문구는 모두 문구 사전의
 * {@code kasl.policy.template.*}에 있다.
 */
public class PolicyTemplates {

    /** 회원 모듈을 켰다는 사실. */
    static final String MODULE_MEMBER = "module.member";

    /** 만 14세 미만 가입 방식(회원 모듈). {@code guardian-consent}이면 아동 항목이 들어간다. */
    public static final String MEMBER_UNDER_14 = "member.under-14";

    /** 로그인 유지 쿠키의 유지 기간(회원 모듈). 꺼져 있으면 {@code off}. */
    static final String MEMBER_KEEP_LOGIN = "member.keep-login";

    /** 장기 미이용 회원의 파기 기간(회원 모듈). 꺼져 있으면 {@code off}. */
    public static final String MEMBER_DORMANT_PURGE = "member.dormant-purge";

    /**
     * 14세 미만 가입의 법정대리인 동의(회원 모듈). 값은 {@code <확인 방법>;<동의를 기다리는 정보의 파기 기한>}(예: {@code phone-identity;PT120H}).
     */
    static final String MEMBER_UNDER_14_GUARDIAN = "member.under-14.guardian";

    /**
     * 불법촬영물 정식 신고의 신고인 정보(성명·전화번호·이메일·생년월일)를 받는지(신고 모듈). 값은 {@code <처리 완료일부터의 보유 기간>;consent-<동의서 버전>}(예:
     * {@code P3Y;consent-1}). 받지 않으면 없다.
     */
    static final String MEMBER_ILLEGAL_FILMING_REPORTER = "report.illegal-filming-reporter";

    /** 불법촬영물 심의 요청 때 신고서 정보를 제공하는 곳(신고 모듈). {@code kcsc}면 방송미디어통신심의위원회다. 부가통신사업자인 사이트만 낸다. */
    static final String MEMBER_REVIEW_PROVISION = "report.review-provision";

    /** 조치에 대한 게시자의 의견을 화면에서 받는지(신고 모듈). 값은 신고 기록의 보관 기간이다(예: {@code P3Y}). 문의처로 안내하는 사이트에는 없다. */
    static final String REPORT_OBJECTIONS = "report.objections";

    /**
     * 권리침해 신고에서 비회원 신고인의 이메일을 받는지(신고 모듈). 값은 {@code <처리 완료 뒤의 보유 기간>;consent-<동의서 버전>}(예: {@code PT120H;consent-1}). 받지
     * 않으면 없다.
     */
    static final String MEMBER_RIGHTS_EMAIL = "report.rights-email";

    /**
     * 기관 요청·저작권 게시중단의 요청자 연락처와 요청서 사본을 받는지(신고 모듈). 값은 사이트가 고른 보관 기간(처리가 끝난 때부터, ISO 8601)이거나, 고르지 않았으면 {@code UNSET}.
     * 신고를 받는 콘텐츠가 없으면 없다.
     */
    static final String LEGAL_REQUEST_DOCUMENTS = "legal-request.documents";

    /** 가입 방식(회원 모듈): {@code open}, {@code approval}, {@code invite}, {@code closed}. */
    public static final String MEMBER_SIGNUP_MODE = "member.signup-mode";

    /** 가입 방식의 값: 새 가입을 받지 않는다. */
    private static final String SIGNUP_CLOSED = "closed";

    /** 승인을 기다리는 가입 신청을 처리하지 않으면 파기하기까지의 기간(회원 모듈). 가입 방식이 {@code approval}일 때만 있다. */
    public static final String MEMBER_APPROVAL_RETENTION = "member.approval-retention";

    /** 새 기기 로그인 알림용 로그인 접속 정보(IP 해시)를 쓰지 않으면 지우기까지의 기간(회원 모듈). */
    static final String MEMBER_LOGIN_IP_RETENTION = "member.login-ip-retention";

    /** 회원 업로드를 켰는지(회원 모듈). 켰으면 {@code on}. */
    public static final String MEMBER_UPLOAD = "member.upload";

    /**
     * 회원의 문서 업로드를 활성화했는지(회원 모듈). 활성화했으면 {@code on}이고, {@link #MEMBER_UPLOAD}도 함께 있다. 처리방침의 업로드 항목은 이미지와 문서에 공통이라 이용약관만
     * 읽는다.
     */
    public static final String MEMBER_UPLOAD_DOCUMENTS = "member.upload-documents";

    /** 초대 가입의 초대 기한(회원 모듈). 가입 방식이 {@code invite}일 때만 있다. 초대받는 사람의 이메일은 가입하거나 기한이 지나면 지운다. */
    static final String MEMBER_INVITE_RETENTION = "member.invite-retention";

    /** 연결한 본인확인 업체(회원 모듈). 쉼표로 잇는다. 업체 연동이 없으면 없다. */
    static final String MEMBER_IDENTITY_PROVIDERS = "member.identity.providers";

    /** 사이트가 회원 가입에 더한 일반 항목: {@code <이름의 문구 키>:required|optional}을 쉼표로 잇는다. 더한 것이 없으면 사실도 없다. */
    static final String MEMBER_EXTENSION_ITEMS = "member.extension.items";

    /** 사이트가 회원 가입에 더한 민감정보 항목(이름의 문구 키를 쉼표로 잇는다). 별도로 동의한 회원만 입력한다. */
    static final String MEMBER_EXTENSION_SENSITIVE_ITEMS = "member.extension.sensitive-items";

    /**
     * 사이트가 회원에게 따로 받는 선택 동의: {@code <이름의 문구 키>:<처리하는 항목의 문구 키>}를 쉼표로 잇는다. 등록한 것이 없으면 사실도 없다. 모듈이 만드는 동의(민감정보, 제3자 제공)는
     * 다른 사실로 적으므로 넣지 않는다.
     */
    static final String MEMBER_CONSENT_ITEMS = "member.consent.items";

    /** 본인확인 결과에서 보관하는 항목({@code DI}, {@code ADULT}, {@code NAME}, {@code CI}, 쉼표로 잇는다). */
    static final String MEMBER_IDENTITY_STORE = "member.identity.store";

    /** 연결한 소셜 로그인 제공자(회원 모듈). 쉼표로 잇는다. 없으면 없다. */
    static final String MEMBER_SOCIAL_PROVIDERS = "member.social.providers";

    /** 비회원 댓글을 받는 곳이 있음(댓글 모듈 {@code kasl-comment}). 값은 받는 항목 */
    public static final String COMMENT_GUEST = "comment.guest";

    /**
     * 신고·임시조치를 하는 콘텐츠의 종류(신고 모듈). 종류 이름을 정렬해 쉼표로 잇는다(예: {@code comment}). 없으면 없다. 정보통신망법 제44조의2 ⑤가 조치의 내용과 절차를 미리 약관에
     * 밝히게 하므로, 있으면 이용약관을 만들 수 있고 그 게시물을 받고 있으면 시행해 두어야 한다.
     */
    public static final String REPORT_TARGETS = "report.targets";

    /** {@link #REPORT_TARGETS}에 들어 있는 댓글의 종류 이름(댓글 모듈). */
    static final String REPORT_TARGET_COMMENT = "comment";

    /** 회원 댓글을 받는 곳이 있음(댓글 모듈). 회원 댓글에도 작성자 IP 해시를 둔다. */
    public static final String COMMENT_MEMBER = "comment.member";

    /** 관리자가 댓글 작성을 막은 방문자의 접속 정보(IP 해시)를 두는 최대 기간(댓글 모듈). */
    static final String COMMENT_BLOCK_MAX = "comment.block-max";

    /**
     * 신고 기록(신고 모듈): {@code <처리 완료일부터의 신고 기록 보관 기간>;<처리 완료 뒤 신고인 IP 해시의 보관 기간>}(예: {@code P3Y;PT120H}). 신고를 받는 콘텐츠가 없으면
     * 없다.
     */
    static final String REPORT_RECORDS = "report.records";

    /**
     * Cloudflare Web Analytics를 켰는지({@code true}·{@code false}, 설정 {@code kasl.analytics.cloudflare-web-analytics}).
     */
    static final String ANALYTICS_CLOUDFLARE = "analytics.cloudflare-web-analytics";

    /** 댓글 작성자 IP 해시의 보관 기간(ISO 8601) */
    static final String COMMENT_IP_HASH_RETENTION = "comment.ip-hash-retention";

    /** AI 공급자(AI 모듈을 켰을 때만 있다). */
    public static final String AI_PROVIDER = "ai.provider";

    /** 방문자 AI를 켰는지. */
    static final String AI_VISITOR = "ai.visitor-assistant";

    /** 관리자 챗봇을 켰는지. */
    static final String AI_ADMIN = "ai.admin-assistant";

    /** 켠 AI 작업(쉼표로 이음). */
    static final String AI_TASKS = "ai.tasks";

    /** 대체 텍스트 제안이 이미지를 공급자에게 보내는지. */
    static final String AI_ALT_TEXT_IMAGES = "ai.alt-text-images";

    /** AI 공급자의 위탁·국외 이전 칸: 이전받는 자(수탁자)의 이름. 사이트 설정 {@code kasl.ai.transfer.*}에서 온다. */
    public static final String AI_TRANSFER_RECIPIENT = "ai.transfer.recipient";

    /** 이전받는 자의 연락처. */
    static final String AI_TRANSFER_CONTACT = "ai.transfer.contact";

    /** 이전되는 국가. */
    public static final String AI_TRANSFER_COUNTRY = "ai.transfer.country";

    /** 이전되는 항목(사이트가 바꿔 적을 때만). */
    static final String AI_TRANSFER_ITEMS = "ai.transfer.items";

    /** 이전 시기와 방법(사이트가 바꿔 적을 때만). */
    static final String AI_TRANSFER_METHOD = "ai.transfer.method";

    /** 이전받는 자의 보유·이용 기간. */
    public static final String AI_TRANSFER_RETENTION = "ai.transfer.retention";

    /** 이전받는 자가 입력을 학습에 쓰는지: {@code not-used} 또는 {@code used}. */
    public static final String AI_TRANSFER_TRAINING = "ai.transfer.training";

    /** 학습 사용에 덧붙인 설명(거부 방법 등). */
    static final String AI_TRANSFER_TRAINING_NOTE = "ai.transfer.training-note";

    /** 국외 이전의 법적 근거. */
    static final String AI_TRANSFER_BASIS = "ai.transfer.basis";

    /** 방문자 웹 접속 로그의 보관 기간. */
    static final String RETENTION_VISITOR_ACCESS_LOG = "retention.visitor-access-log";

    /** 사실: 복원 뒤 다시 적용 기록을 서버와 서버 밖에 두는 날수({@code kasl.replay.keep-days}). 백업 날수와 다를 수 있다. */
    public static final String RETENTION_REPLAY_DAYS = "retention.replay-days";

    /**
     * 사실: 개인정보 이용·제공 내역 통지 화면의 가장 최근 답에서 개인정보 이용·제공 내역 통지(보호법 제20조의2)의 대상이라고 답했음({@code target}). 대상이 아니거나 답하지 않았으면 없다.
     * 있으면 처리방침의 권리 항목에 통지와 그 거부 방법을 적는다.
     */
    public static final String PRIVACY_USAGE_NOTICE = "privacy.usage-notice";

    /** 사실: 열람 요구에 답변할 때 넣는 안내 문구를 어떻게 표시할지({@code UNDECIDED}, {@code INCLUDE}, {@code OMIT}). */
    public static final String RETENTION_ACCESS_RESPONSE_NOTICE = "retention.access-response-notice";

    /** 사실: 열람 요구에 답변할 때 넣는 안내 문구의 글. */
    public static final String RETENTION_ACCESS_RESPONSE_NOTICE_TEXT = "retention.access-response-notice-text";

    /** 사실: 정기 권한 점검의 최대 간격(설정값, 내부 관리계획 4호). */
    static final String REVIEW_ACCOUNT_MAX_INTERVAL = "review.account-max-interval";

    /** 사실: 장기 미사용 계정으로 안내하는 기간(설정값, 내부 관리계획 4호). */
    static final String REVIEW_DORMANT_ACCOUNT_NOTICE = "review.dormant-account-notice";

    /** 사실: 관리자 세션의 비활동 만료(설정값, 내부 관리계획 6호). */
    public static final String AUTH_ADMIN_IDLE_TIMEOUT = "auth.admin-session-idle-timeout";

    /**
     * "만 14세 미만 확인됨" 계정(나이를 속이고 가입)의 보호자 동의 기한을 사실이 주지 않을 때의 값: 5일. 회원 모듈의 기본이자 상한이고 표준 개인정보 보호지침 제13조 ②에 맞춘 값이다.
     */
    private static final String DEFAULT_GUARDIAN_REQUIRED = "P5D";

    /** 불법촬영물 신고인 정보의 기본 보유 기간: 처리 완료일부터 3년(별지 서식 동의서, 유통방지 고시 제5조 ④). */
    static final Period ILLEGAL_FILMING_REPORTER_RETENTION = Period.ofYears(3);

    /** 문구 사전에서 개인정보처리자의 이름이 들어갈 자리. */
    static final String PROCESSOR_TOKEN = "@처리자@";

    /**
     * 초안 작성 도우미의 답이 템플릿에 들어오는 이름의 앞부분({@code answer.<질문>}, {@code answer.<질문>.text}). 답에 따라 문장 구조가 달라지는 자리(AI 학습 활용,
     * 수탁자 없음, 운영 위탁)에만 쓰고 버전의 사실에는 넣지 않는다. 답이 없으면 그 자리는 작성할 자리로 남는다.
     */
    public static final String ANSWER_PREFIX = "answer.";

    private static final String ANSWER_AI_ROLE = ANSWER_PREFIX + "ai-training-role";

    private static final String ANSWER_AI_ROLE_BASIS = ANSWER_AI_ROLE + ".basis";

    private static final String ANSWER_TRUSTEES = ANSWER_PREFIX + "trustees";

    /** 내부 관리계획 도우미의 답: 보호책임자의 지정 근거. {@code small-business}면 따로 지정하지 않는다. */
    private static final String ANSWER_PLAN_OFFICER = ANSWER_PREFIX + "plan-2.basis";

    /** 내부 관리계획 도우미의 답: 홈페이지 운영을 업체에 맡겼는지. */
    private static final String ANSWER_PLAN_AGENCY = ANSWER_PREFIX + "plan-agency";

    /** 답한 국외 이전이 닿는 공개 폼: {@code all}(개인정보를 받는 모든 폼), {@code replyable}(답변하는 폼만). 없으면 닿는 폼이 없다. */
    public static final String ANSWER_OVERSEAS_FORMS = ANSWER_PREFIX + "overseas.forms";

    /** 답한 처리위탁·보관(제28조의8 ① 3호)의 이전이 회원 정보에 닿으면 {@code true}. */
    public static final String ANSWER_OVERSEAS_MEMBERS = ANSWER_PREFIX + "overseas.members";

    /**
     * 답한 처리위탁·보관(제28조의8 ① 3호)의 이전이 비회원 댓글, 신고 기록, 주문, 스스로 요청한 사람이 낸 정보에 닿는 범위: {@code all}(적은 정보 전체),
     * {@code email}(이메일로 보내는 것만). 없으면 닿지 않는다.
     */
    public static final String ANSWER_OVERSEAS_POSTS = ANSWER_PREFIX + "overseas.posts";

    /** 답한 처리위탁·보관(제28조의8 ① 3호)의 이전이 방문자의 접속 정보에 닿으면 {@code true}. */
    public static final String ANSWER_OVERSEAS_VISITORS = ANSWER_PREFIX + "overseas.visitors";

    /** 답한 국외 이전이 사이트를 이용하지 않은 사람의 정보에 닿는 범위: {@code all}(저장한 정보 전체), {@code email}(이메일로 보내는 것만). */
    public static final String ANSWER_OVERSEAS_OTHERS = ANSWER_PREFIX + "overseas.others";

    /** 그 밖의 이전 가운데 관리자가 계약의 이행이 아닌 근거를 고른 것이 있으면 {@code true}. */
    public static final String ANSWER_OVERSEAS_OTHER_BASIS = ANSWER_PREFIX + "overseas.other-basis";

    /** 국외 이전 질문의 선택마다의 답(표의 차례). 이름은 {@code privacy.overseas.} 뒤의 자리, 값은 답의 이름이다. */
    private static final Map<String, String> ANSWER_OVERSEAS = overseasAnswers();

    private static final String ANSWER_IDENTITY_TRUSTEE = ANSWER_PREFIX + "identity-trustee";

    private static final String ENTRUSTMENT = "entrustment";

    private static final String THIRD_PARTY = "third-party";

    private static final String PREFIX = "kasl.policy.template.";

    private static final String PRIVACY = PREFIX + "privacy.";

    /** 처리 목적·항목 표의 마지막 행: 표에 없는 처리. */
    public static final String OTHER_PROCESSING = "privacy.processing.other";

    /** 위탁 표의 마지막 행: 그 밖의 수탁자. */
    public static final String OTHER_TRUSTEES = "privacy.entrustment.other.trustee";

    /** 국외 이전 표의 자리들의 앞부분. */
    private static final String OVERSEAS = "privacy.overseas.";

    /** 사이트를 이용하지 않은 사람마다의 문단({@code <이름>})과 표에서 부르는 말({@code <이름>.name}). */
    static final String OTHER_PEOPLE = "kasl.policy.template.privacy.overseas.others.";

    private static final String PLAN = PREFIX + "plan.";

    private static final String CHILD = PREFIX + "child.";

    private static final String FORM_PREFIX = "form.";

    private static final String FORM_PERSONAL_DATA = ".personal-data";

    /** 폼의 국외 이전 근거({@code consent}·{@code contract}). 수집·이용의 근거도 같다. */
    private static final String FORM_TRANSFER_BASIS = ".transfer-basis";

    /** 관리자가 답변하는 폼인지. 이메일 발송의 국외 이전은 이런 폼에만 닿는다. */
    private static final String FORM_REPLYABLE = ".replyable";

    /** 근거가 계약인 폼의 분류({@code ContractCategory}의 이름). */
    private static final String FORM_CONTRACT_CATEGORY = ".contract-category";

    /** 폼 이름의 메시지 키. */
    private static final String FORM_LABEL_KEY = ".label-key";

    /** 폼의 처리 목적의 메시지 키. */
    private static final String FORM_PURPOSE_KEY = ".purpose-key";

    /** 폼이 받는 개인정보 항목: {@code <이름의 메시지 키>:<required|optional>}을 쉼표로 잇는다. */
    private static final String FORM_ITEMS = ".items";

    private static final Set<String> OFF = Set.of("off", "false");

    /**
     * 처리방침의 항목(작성지침 15쪽 표의 순서). 메시지 키의 가운데 이름과, 그 항목이 들어갈 조건이다.
     */
    static final List<Section> PRIVACY_SECTIONS = List.of(new Section("intro", facts -> true),
            new Section("processing", facts -> true), new Section("children", PolicyTemplates::childrenAllowed),
            new Section("destruction", facts -> true), new Section("third-party", facts -> true),
            new Section("additional-use", facts -> true), new Section("entrustment", facts -> true),
            new Section("overseas", facts -> true), new Section("safety", facts -> true),
            // 회원이라는 사실이 민감정보인 사이트(질문 3)에서 회원 글·댓글의 닉네임이 공개된다: 법 제30조 ① 3의3호, 제23조 ③
            new Section("sensitive-disclosure", PolicyTemplates::sensitiveMembership),
            new Section("pseudonymized", facts -> true), new Section("auto-collection", facts -> true),
            new Section("rights", facts -> true), new Section("officer", facts -> true),
            new Section("remedy", facts -> true), new Section("ai", facts -> facts.containsKey(AI_PROVIDER)),
            new Section("changes", facts -> true));

    /**
     * 아동용 개인정보 안내의 항목(메시지 키의 가운데 이름). 작성지침(2026.4.) 부록 2의 권장 항목 순서다: 목적, 항목, 보유 기간, 파기, 제3자 제공과 위탁, 국외 이전, 안전조치, 자동 수집
     * 장치와 거부, 권리와 행사 방법, 권익침해 구제(도움받는 곳). 앞에 머리말이 있다.
     */
    static final List<String> CHILD_SECTIONS = List.of("intro", "purpose", "items", "retention", "destruction",
            "sharing", "overseas", "safety", "auto-collection", "rights", "help");

    /** 내부 관리계획의 호 수: 이행 점검의 체크리스트와 같은 정의를 쓴다. */
    static final int PLAN_SECTIONS = InternalPlanItem.values().length;

    /**
     * 문서 종류마다의 법 문구 개정 버전. 초안의 문장(이 클래스와 생성기가 쓰는 {@code policy.properties}의 {@code kasl.policy.template.*}, 이용약관은
     * {@code terms.properties}의 {@code kasl.terms.template.*})을 법령·고시 개정에 맞춰 고치면 그 문서 종류의 값을 1 올린다. 표현만 다듬은 것은 올리지 않는다.
     * 값은 사실 {@code wording.<종류>}로 버전에 저장되어, 오르면 그 종류의 시행 중인 문서와 초안에 "갱신 필요"가 뜨고 초안 작성 도우미로 다시 만들도록 안내한다. 올린 KASL 버전의
     * 업그레이드 안내에 advice 항목을 둔다. 시행할 때의 값은 {@code generated_from}의 {@code enforced.wording}에도 남는다.
     */
    public static final Map<PolicyKind, Integer> WORDING_REVISION = Map.of(PolicyKind.PRIVACY_POLICY, 1,
            PolicyKind.INTERNAL_PLAN, 1, PolicyKind.CHILD_PRIVACY, 1, PolicyKind.TERMS, 1);

    /** 문구 개정 버전의 사실 이름의 앞부분. */
    public static final String WORDING_FACT_PREFIX = "wording.";

    /** 그 종류의 문구 개정 버전의 사실 이름(예: {@code wording.internal-plan}). */
    public static String wordingFact(PolicyKind kind) {
        return WORDING_FACT_PREFIX + kind.name()
                .toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    /**
     * 이용약관의 내용과 이어지는 사실. 바뀌면 이용약관에 "갱신 필요"가 뜬다. 그 밖의 사실(폼, 기록 보관, 관리자 설정 등)은 약관과 상관없다.
     */
    public static final Set<String> TERMS_FACTS = Set.of(MEMBER_SIGNUP_MODE, MEMBER_UNDER_14,
            MEMBER_APPROVAL_RETENTION, MEMBER_DORMANT_PURGE, MEMBER_UPLOAD, MEMBER_UPLOAD_DOCUMENTS, COMMENT_MEMBER,
            RetentionChoices.FACT_BACKUP_DAYS, PolicyContacts.FACT_PROCESSOR_NAME, PolicyContacts.FACT_SITE_NAME,
            PolicyContacts.FACT_OFFICER, PolicyContacts.FACT_OFFICER_CONTACT, PolicyContacts.FACT_OFFICER_DEPARTMENT,
            wordingFact(PolicyKind.TERMS), REPORT_TARGETS, COMMENT_GUEST,
            TermsTemplates.MEMBER_TERMINATION_OPINION_DAYS, TermsTemplates.MEMBER_DORMANT_NOTICE, SalesFacts.KINDS,
            SalesFacts.BUYERS, SalesFacts.RECURRING, SalesFacts.ESCROW,
            SalesFacts.BUYER_CONTACT);

    /** 이용약관에만 적는 사실. 바뀌어도 다른 문서에 "갱신 필요"를 띄우지 않는다. */
    public static final Set<String> TERMS_ONLY_FACTS = Set.of(PolicyContacts.FACT_SITE_NAME, REPORT_TARGETS,
            TermsTemplates.MEMBER_TERMINATION_OPINION_DAYS, TermsTemplates.MEMBER_DORMANT_NOTICE,
            SalesFacts.RECURRING, SalesFacts.ESCROW,
            SalesFacts.BUYER_CONTACT);

    /** 작성할 자리의 표시: 여는 글자, 키와 글 사이, 닫는 글자. */
    private static final char MARK_OPEN = '\uE000';

    private static final char MARK_MID = '\uE001';

    private static final char MARK_CLOSE = '\uE002';

    /** 안에 다른 자리가 없는 표시 하나: 키와 글. */
    private static final Pattern MARKED = Pattern
            .compile("\uE000([^\uE000\uE001\uE002]*)\uE001([^\uE000\uE002]*)\uE002");

    private static final char SENTINEL_DROP = '\uE003';

    private static final char SENTINEL_DROP_ROW = '\uE004';

    private static final char SENTINEL_DROP_PARAGRAPH = '\uE005';

    private static final char SENTINEL_ROWS = '\uE006';

    private static final char SENTINEL_ROWS_END = '\uE007';

    /** 채우지 못해 글로 남는 자리의 표시: 키를 함께 남겨 어느 자리가 남았는지 센다. 본문을 내기 전에 걷어 낸다. */
    private static final char KEPT_OPEN = '\uE008';

    private static final char KEPT_MID = '\uE009';

    private static final char KEPT_CLOSE = '\uE00A';

    private static final Pattern KEPT = Pattern.compile("\uE008([^\uE009]*)\uE009");

    private static final Pattern ROWS_ROW = Pattern.compile("<tr>(?:(?!<tr>).)*?\uE006(\\d+)\uE007.*?</tr>",
            Pattern.DOTALL);

    private static final Pattern DROP_ROW = Pattern.compile("<tr>(?:(?!<tr>).)*?\uE004.*?</tr>", Pattern.DOTALL);

    private static final Pattern DROP_ITEM = Pattern.compile("<li><p>(?:(?!<p>).)*?\uE005.*?</p></li>",
            Pattern.DOTALL);

    private static final Pattern DROP_PARAGRAPH = Pattern.compile("<p>(?:(?!<p>).)*?\uE005.*?</p>", Pattern.DOTALL);

    private static final Pattern DROP = Pattern.compile("(?:[;,]\\s*)?\uE003");

    private static final Pattern EMPTY_ITEM = Pattern.compile("<li><p>\\s*</p></li>");

    private static final Pattern EMPTY_PARAGRAPH = Pattern.compile("<p>\\s*</p>");

    private static final Pattern RENAME_TAG = Pattern.compile("<[^>]*>");

    private final MessageSource messages;

    /**
     * 처리방침의 항목 하나와 그 항목이 들어갈 조건.
     *
     * @param key
     *            메시지 키의 가운데 이름
     * @param applies
     *            사실을 받아 이 항목을 넣을지
     */
    record Section(String key, Predicate<Map<String, String>> applies) {
    }

    /**
     * @param messages
     *            문구 사전
     */
    public PolicyTemplates(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * 그 종류의 초안(HTML). 운영 주체의 이름은 작성할 자리로 남긴다.
     *
     * @param facts
     *            지금의 사실(이름과 값)
     */
    public String draft(PolicyKind kind, Map<String, String> facts) {
        return draft(kind, facts, null);
    }

    /**
     * 그 종류의 초안(HTML). 저장하기 전에 정화기를 거친다.
     *
     * <p>
     * 본문은 개인정보처리자를 "처리자"로 줄여 부르지 않고 운영 주체의 이름으로 부른다. 문구 사전에는 {@value #PROCESSOR_TOKEN}으로 적고 다 만든 뒤 이름으로 바꾸며, 바로 뒤의
     * 조사({@code 은(는)} 등)를 이름에 맞춘다. 이름이 정해지지 않았으면 그 자리마다 작성할 자리다.
     *
     * @param facts
     *            지금의 사실(이름과 값)
     * @param processorName
     *            개인정보처리자의 이름({@code PolicyContacts#processorName()}). 없으면 {@code null}
     */
    public String draft(PolicyKind kind, Map<String, String> facts, @Nullable String processorName) {
        return draft(kind, facts, processorName, Map.of());
    }

    /**
     * 그 종류의 초안(HTML). 초안 작성 도우미의 답({@code PolicyQuestions})으로 작성할 자리를 채운다.
     *
     * @param facts
     *            지금의 사실(이름과 값)
     * @param processorName
     *            개인정보처리자의 이름. 없으면 {@code null}
     * @param fills
     *            작성할 자리의 메시지 키({@code kasl.policy.template.} 뒤)마다 채울 것. 없는 자리는 {@code [작성 필요: …]}로 남는다
     */
    public String draft(PolicyKind kind, Map<String, String> facts, @Nullable String processorName,
            Map<String, Fill> fills) {
        String body = fill(body(kind, facts), fills);
        if (processorName == null || processorName.isBlank()) {
            String blank = HtmlUtils.htmlEscape(unmark(placeholder(processorNameKey(facts))),
                    StandardCharsets.UTF_8.name());
            return KoreanJosa.substitute(body, PROCESSOR_TOKEN, blank, blank);
        }
        String name = processorName.strip();
        return KoreanJosa.substitute(body, PROCESSOR_TOKEN, name, HtmlUtils.htmlEscape(name,
                StandardCharsets.UTF_8.name()));
    }

    /**
     * 본문에 적힌 옛 처리자 이름을 새 이름으로 바꾼다 ("이름만 바꾼 새 버전" 도우미). 바로 뒤의 조사(은·는, 이·가, 을·를, 과·와, 으로·로)는 새 이름에 맞춘다. 태그 안(속성)은 건드리지
     * 않고, 이미 새 이름으로 적은 자리도 그대로 둔다.
     *
     * @param html
     *            본문(저장본)
     * @param from
     *            옛 이름
     * @param to
     *            새 이름
     * @return 바꾼 본문과 바꾼 곳의 수
     */
    public static Renamed renameProcessor(String html, String from, String to) {
        String escapedFrom = HtmlUtils.htmlEscape(from.strip(), StandardCharsets.UTF_8.name());
        String escapedTo = HtmlUtils.htmlEscape(to.strip(), StandardCharsets.UTF_8.name());
        // 새 이름이 옛 이름을 품고 있으면("데모상사" → "주식회사 데모상사") 이미 새 이름인 자리를 먼저 찾아 그대로 둔다: 바꾸면 "주식회사 주식회사 데모상사"가 된다
        String renamed = escapedTo.contains(escapedFrom) ? "(?<renamed>" + Pattern.quote(escapedTo) + ")|" : "";
        Pattern name = Pattern.compile(renamed + Pattern.quote(escapedFrom)
                + "(?<josa>(?:으로|로|[은는이가을를과와])(?![가-힣]))?");
        StringBuilder out = new StringBuilder(html.length());
        Matcher tags = RENAME_TAG.matcher(html);
        int copied = 0;
        int count = 0;
        while (true) {
            boolean found = tags.find();
            int end = found ? tags.start() : html.length();
            String segment = html.substring(copied, end);
            Matcher matcher = name.matcher(segment);
            StringBuilder marked = new StringBuilder();
            while (matcher.find()) {
                if (!renamed.isEmpty() && matcher.group("renamed") != null) {
                    matcher.appendReplacement(marked, Matcher.quoteReplacement(matcher.group()));
                    continue;
                }
                count++;
                String josa = matcher.group("josa");
                matcher.appendReplacement(marked, Matcher.quoteReplacement(PROCESSOR_TOKEN + josaMarker(josa)));
            }
            matcher.appendTail(marked);
            out.append(KoreanJosa.substitute(marked.toString(), PROCESSOR_TOKEN, to.strip(), escapedTo));
            if (!found) {
                break;
            }
            out.append(tags.group());
            copied = tags.end();
        }
        return new Renamed(out.toString(), count);
    }

    /** 조사를 짝 표기로(조사를 새 이름에 맞춰 고르게). 없으면 빈 글자. */
    private static String josaMarker(@Nullable String josa) {
        if (josa == null) {
            return "";
        }
        return switch (josa) {
            case "은", "는" -> "은(는)";
            case "이", "가" -> "이(가)";
            case "을", "를" -> "을(를)";
            case "과", "와" -> "과(와)";
            default -> "(으)로";
        };
    }

    /**
     * 처리자 이름을 바꾼 본문.
     *
     * @param html
     *            바꾼 본문
     * @param count
     *            바꾼 곳의 수
     */
    public record Renamed(String html, int count) {
    }

    /**
     * 그 종류의 초안에 남는 작성할 자리의 메시지 키({@code kasl.policy.template.} 뒤). 초안 작성 도우미가 이 사이트의 이 문서에 해당하는 질문만 고르는 데 쓴다.
     *
     * @param facts
     *            지금의 사실
     */
    public Set<String> placeholderKeys(PolicyKind kind, Map<String, String> facts) {
        Set<String> keys = new LinkedHashSet<>();
        Matcher matcher = MARKED.matcher(body(kind, facts));
        while (matcher.find()) {
            keys.add(matcher.group(1));
        }
        return keys;
    }

    /**
     * 답으로 채운 뒤에도 초안에 남는 작성할 자리의 메시지 키({@code kasl.policy.template.} 뒤). 답이 지운 행이나 문단에 있던 자리는 빠진다.
     *
     * @param facts
     *            지금의 사실(이름과 값)
     * @param processorName
     *            개인정보처리자의 이름. 없으면 {@code null}
     * @param fills
     *            작성할 자리의 메시지 키마다 채울 것
     */
    public Set<String> remainingKeys(PolicyKind kind, Map<String, String> facts, @Nullable String processorName,
            Map<String, Fill> fills) {
        String body = resolve(body(kind, facts), fills);
        Set<String> keys = new LinkedHashSet<>();
        if ((processorName == null || processorName.isBlank()) && body.contains(PROCESSOR_TOKEN)) {
            keys.add(processorNameKey(facts).substring(PREFIX.length()));
        }
        Matcher matcher = KEPT.matcher(body);
        while (matcher.find()) {
            keys.add(matcher.group(1));
        }
        return keys;
    }

    /**
     * 이용약관의 AI·자동 프로그램 조(제10조)를 제목부터 한 줄씩. 초안 작성 도우미가 답을 고르면 초안에 들어갈 조항을 미리 보인다.
     *
     * @param facts
     *            지금의 사실과 고른 답({@code answer.terms-automated-signup})
     */
    public List<String> termsAutomatedLines(Map<String, String> facts) {
        return new TermsTemplates(messages, this, facts).automatedLines();
    }

    /**
     * 이용약관 초안의 청약철회 기간의 항(번호 없이). 도우미가 답이 어떤 문장이 되는지 미리 보인다.
     *
     * @param facts
     *            지금의 사실과 초안 작성 도우미의 답
     */
    public List<String> termsWithdrawalLines(Map<String, String> facts) {
        return new TermsTemplates(messages, this, facts).withdrawalLines();
    }

    /**
     * 이용약관 초안 작성 도우미의 미리보기: 처음 배송비의 답이 들어간 항.
     *
     * @param facts
     *            지금의 사실과 초안 작성 도우미의 답
     */
    public List<String> termsShippingLines(Map<String, String> facts) {
        return new TermsTemplates(messages, this, facts).shippingLines();
    }

    /** 처리자 이름이 없을 때의 자리. 칸 이름은 운영 주체의 종류를 따른다(사이트 설정·생성기 질문과 같다). */
    private static String processorNameKey(Map<String, String> facts) {
        return PRIVACY + "intro.name." + ("commercial".equals(facts.get(SiteLegalProfiles.FACT_ORGANIZATION_TYPE))
                ? "commercial"
                : "nonprofit");
    }

    /**
     * 작성할 자리를 채우는 것. 글로 바꾸기, 자리만 지우기(앞의 구분 기호와 빈 문단도), 자리가 있는 표의 행이나 문단을 지우기, 자리가 있는 표의 행을 여러 행으로 바꾸기가 있다.
     */
    public sealed interface Fill {

        /** 자리를 이 글로 바꾼다. */
        static Fill text(String text) {
            return new Text(text);
        }

        /** 자리만 지운다. 바로 앞의 구분 기호({@code ;}, {@code ,})와 비게 된 문단·목록 항목도 지운다. */
        static Fill drop() {
            return new Drop();
        }

        /** 자리가 있는 표의 행을 지운다. */
        static Fill dropRow() {
            return new DropRow();
        }

        /** 자리가 있는 문단(목록 항목이면 그 항목)을 지운다. */
        static Fill dropParagraph() {
            return new DropParagraph();
        }

        /** 자리가 있는 문단을 이 문단들로 바꾼다(자리가 문단 전체일 때, 생성기의 문장). */
        static Fill paragraphs(List<String> paragraphs) {
            return new Paragraphs(List.copyOf(paragraphs));
        }

        /** 자리가 있는 표의 행을 이 행들로 바꾼다. */
        static Fill rows(List<List<String>> rows) {
            return new Rows(rows.stream()
                    .map(List::copyOf)
                    .toList());
        }

        /** 자리가 있는 문단을 이 문장과 표로 바꾼다(자리가 문단의 끝일 때). */
        static Fill table(String lead, String caption, List<String> headers, List<List<String>> rows) {
            return linkedTable(lead, caption, headers, rows.stream()
                    .map(row -> row.stream()
                            .map(Cell::text)
                            .toList())
                    .toList());
        }

        /** {@link #table}과 같되 링크인 칸을 둘 수 있다. */
        static Fill linkedTable(String lead, String caption, List<String> headers, List<List<Cell>> rows) {
            return new Table(lead, caption, List.copyOf(headers), rows.stream()
                    .map(List::copyOf)
                    .toList());
        }

        /** 자리가 있는 문단을 이 문장과 목록으로 바꾼다(자리가 문단의 끝일 때). */
        static Fill list(String lead, List<String> items) {
            return new Listing(lead, List.copyOf(items));
        }

        /** 자리가 있는 목록 항목을 이 항목들로 바꾼다(자리가 항목 전체일 때). */
        static Fill items(List<String> items) {
            return new Items(List.copyOf(items));
        }

        /**
         * 글로 바꾸기.
         *
         * @param text
         *            바꿀 글
         */
        record Text(String text) implements Fill {
        }

        /**
         * 문단 여럿으로 바꾸기.
         *
         * @param paragraphs
         *            문단들(차례대로)
         */
        record Paragraphs(List<String> paragraphs) implements Fill {
        }

        /** 자리만 지운다. */
        record Drop() implements Fill {
        }

        /** 행을 지운다. */
        record DropRow() implements Fill {
        }

        /** 문단을 지운다. */
        record DropParagraph() implements Fill {
        }

        /**
         * 여러 행으로 바꾸기.
         *
         * @param rows
         *            칸 글의 행들
         */
        record Rows(List<List<String>> rows) implements Fill {
        }

        /**
         * 문장과 표로 바꾸기.
         *
         * @param lead
         *            표 앞의 문장
         * @param caption
         *            표 제목
         * @param headers
         *            열 제목
         * @param rows
         *            칸 글의 행들
         */
        record Table(String lead, String caption, List<String> headers, List<List<Cell>> rows) implements Fill {
        }

        /**
         * 표의 칸.
         *
         * @param text
         *            칸의 글
         * @param href
         *            글을 링크로 만들 주소. 글만 두면 {@code null}
         */
        record Cell(String text, @Nullable String href) {

            /** 글만 있는 칸. */
            public static Cell text(String text) {
                return new Cell(text, null);
            }
        }

        /**
         * 문장과 목록으로 바꾸기.
         *
         * @param lead
         *            목록 앞의 문장
         * @param items
         *            항목들
         */
        record Listing(String lead, List<String> items) implements Fill {
        }

        /**
         * 목록 항목 여럿으로 바꾸기.
         *
         * @param items
         *            항목들
         */
        record Items(List<String> items) implements Fill {
        }
    }

    /**
     * 표시해 둔 자리를 답으로 채우고 남은 표시를 걷어 낸다. 자리는 {@link #placeholder}가 {@code MARK_OPEN 키 MARK_MID 글 MARK_CLOSE}로 감싸 두었다(겹친
     * 자리는 안쪽부터 푼다).
     */
    static String fill(String html, Map<String, Fill> fills) {
        return KEPT.matcher(resolve(html, fills))
                .replaceAll("")
                .replace(String.valueOf(KEPT_CLOSE), "");
    }

    /** 자리를 채우되, 채우지 못한 자리는 키의 표시를 남긴다. */
    private static String resolve(String html, Map<String, Fill> fills) {
        List<List<List<String>>> rowSets = new ArrayList<>();
        String out = html;
        Matcher matcher = MARKED.matcher(out);
        while (matcher.find()) {
            StringBuilder replaced = new StringBuilder();
            matcher.reset();
            while (matcher.find()) {
                Fill fill = fills.get(matcher.group(1));
                String replacement = switch (fill) {
                    case null -> KEPT_OPEN + matcher.group(1) + KEPT_MID + matcher.group(2) + KEPT_CLOSE;
                    case Fill.Text text -> HtmlUtils.htmlEscape(text.text(), StandardCharsets.UTF_8.name());
                    case Fill.Paragraphs list -> String.join("</p><p>", list.paragraphs()
                            .stream()
                            .map(paragraph -> HtmlUtils.htmlEscape(paragraph, StandardCharsets.UTF_8.name()))
                            .toList());
                    // 표와 목록은 문단 안에 둘 수 없다: 문장에서 문단을 닫고, 뒤에 남는 빈 문단은 아래에서 지운다
                    case Fill.Table table ->
                        Html.escape(table.lead()) + "</p>" + new Html().linkedTable(table.caption(),
                                table.headers(), table.rows()) + "<p>";
                    case Fill.Listing list -> Html.escape(list.lead()) + "</p>" + new Html().list(list.items()
                            .toArray(String[]::new)) + "<p>";
                    case Fill.Items items -> String.join("</p></li><li><p>", items.items()
                            .stream()
                            .map(Html::escape)
                            .toList());
                    case Fill.Drop drop -> String.valueOf(SENTINEL_DROP);
                    case Fill.DropRow row -> String.valueOf(SENTINEL_DROP_ROW);
                    case Fill.DropParagraph paragraph -> String.valueOf(SENTINEL_DROP_PARAGRAPH);
                    case Fill.Rows rows -> {
                        rowSets.add(rows.rows());
                        yield SENTINEL_ROWS + Integer.toString(rowSets.size() - 1) + SENTINEL_ROWS_END;
                    }
                };
                matcher.appendReplacement(replaced, Matcher.quoteReplacement(replacement));
            }
            matcher.appendTail(replaced);
            out = replaced.toString();
            matcher = MARKED.matcher(out);
        }
        Matcher rows = ROWS_ROW.matcher(out);
        StringBuilder withRows = new StringBuilder();
        while (rows.find()) {
            Html built = new Html();
            for (List<String> row : rowSets.get(Integer.parseInt(rows.group(1)))) {
                built.row(row);
            }
            rows.appendReplacement(withRows, Matcher.quoteReplacement(built.toString()));
        }
        rows.appendTail(withRows);
        out = withRows.toString();
        out = DROP_ROW.matcher(out)
                .replaceAll("");
        out = DROP_ITEM.matcher(out)
                .replaceAll("");
        out = DROP_PARAGRAPH.matcher(out)
                .replaceAll("");
        out = DROP.matcher(out)
                .replaceAll("");
        out = EMPTY_ITEM.matcher(out)
                .replaceAll("");
        return EMPTY_PARAGRAPH.matcher(out)
                .replaceAll("");
    }

    /** 표시를 걷어 낸 글(자리의 글만 남긴다). */
    private static String unmark(String text) {
        return fill(text, Map.of());
    }

    private String body(PolicyKind kind, Map<String, String> facts) {
        Html html = new Html();
        switch (kind) {
            case PRIVACY_POLICY -> {
                for (Section section : PRIVACY_SECTIONS) {
                    if (section.applies()
                            .test(facts)) {
                        privacySection(html, section.key(), facts);
                    }
                }
            }
            case INTERNAL_PLAN -> plan(html, facts);
            case CHILD_PRIVACY -> {
                for (String section : CHILD_SECTIONS) {
                    childSection(html, section, facts);
                }
            }
            case TERMS -> {
                return new TermsTemplates(messages, this, facts).body();
            }
        }
        return html.toString();
    }

    /**
     * 그 종류의 문서를 만들 수 있는 사이트인지.
     *
     * @param kind
     *            문서의 종류
     * @param facts
     *            지금의 사실
     */
    public static boolean available(PolicyKind kind, Map<String, String> facts) {
        return switch (kind) {
            case PRIVACY_POLICY, INTERNAL_PLAN -> true;
            case CHILD_PRIVACY -> childPrivacyAvailable(facts);
            // 회원 모듈이 내는 사실이 있으면 회원 모듈이 있는 사이트다
            case TERMS -> facts.containsKey(MEMBER_SIGNUP_MODE) || facts.containsKey(REPORT_TARGETS)
                    || SalesFacts.sells(facts);
        };
    }

    /**
     * 이용약관을 시행해 두어야 하는 까닭: 회원 모듈이 있고 가입 방식이 닫힘이 아니거나, 신고·임시조치를 하는 게시물을 받고 있다. 가입은 약관에 동의하는 계약이고, 조치의 내용과 절차는 미리 약관에 밝혀야
     * 한다(정보통신망법 제44조의2 ⑤). 물건이나 유료 서비스를 팔면 이용약관이 초기 화면의 표시 사항이다(전자상거래법 제10조 ① 5호). 어느 것도 아니면 빈 값이다.
     *
     * @param facts
     *            지금의 사실
     */
    public static Optional<TermsPurpose> termsPurpose(Map<String, String> facts) {
        String mode = facts.get(MEMBER_SIGNUP_MODE);
        boolean signup = mode != null && !mode.equals(SIGNUP_CLOSED);
        boolean targets = receivesPosts(facts);
        if (targets && enabled(facts, COMMENT_GUEST)) {
            return Optional.of(signup ? TermsPurpose.BOTH : TermsPurpose.GUEST);
        }
        if (signup) {
            return Optional.of(TermsPurpose.SIGNUP);
        }
        if (SalesFacts.sells(facts)) {
            return Optional.of(TermsPurpose.SALES);
        }
        return targets ? Optional.of(TermsPurpose.TARGETS) : Optional.empty();
    }

    /**
     * 신고·임시조치를 하는 게시물을 받고 있는지. 댓글은 신고 대상으로 등록되어 있어도 받는 곳이 하나도 없으면 세지 않는다: 보이는 게시물이 없는 사이트에 정보통신망법 제44조의2 ⑤를 들어 약관을 요구하면
     * 근거가 없는 요구다. 댓글이 아닌 종류는 받고 있는지 알 수 없으므로 등록되어 있으면 받는 것으로 본다.
     */
    private static boolean receivesPosts(Map<String, String> facts) {
        String targets = facts.get(REPORT_TARGETS);
        if (targets == null) {
            return false;
        }
        return guestCommentsEnabled(facts) || enabled(facts, COMMENT_MEMBER) || Stream.of(targets.split(","))
                .anyMatch(type -> !type.isBlank() && !type.equals(REPORT_TARGET_COMMENT));
    }

    /** 비회원 댓글을 받는 곳이 있는지. */
    public static boolean guestCommentsEnabled(Map<String, String> facts) {
        return enabled(facts, COMMENT_GUEST);
    }

    /** 방문자 AI를 켰는지. 방문자의 질문이 외부 AI 서비스로 전송된다. */
    public static boolean visitorAiEnabled(Map<String, String> facts) {
        return facts.containsKey(AI_PROVIDER) && enabled(facts, AI_VISITOR);
    }

    /**
     * 이용약관이 누구에게 적용되는지. 약관을 만들 수 없는 사이트는 물을 일이 없지만, 회원 모듈을 뺀 사이트에 남은 약관처럼 부르면 {@code GUESTS}다.
     *
     * @param facts
     *            지금의 사실
     */
    public static TermsAudience termsAudience(Map<String, String> facts) {
        if (!facts.containsKey(MEMBER_SIGNUP_MODE)) {
            return SalesFacts.sells(facts) && !facts.containsKey(REPORT_TARGETS)
                    ? TermsAudience.BUYERS
                    : TermsAudience.GUESTS;
        }
        return enabled(facts, COMMENT_GUEST) ? TermsAudience.BOTH : TermsAudience.MEMBERS;
    }

    /**
     * 아동용 개인정보 안내를 쓸 수 있는 사이트인지: 회원 모듈이 만 14세 미만 가입을 법정대리인 동의로 켰다는 사실({@code member.under-14} =
     * {@code guardian-consent})이 있을 때다. 코어는 회원 모듈을 직접 알지 않고 사실로만 판별한다.
     *
     * @param facts
     *            지금의 사실
     */
    public static boolean childPrivacyAvailable(Map<String, String> facts) {
        return childrenAllowed(facts);
    }

    // ---- 처리방침 ----

    private void privacySection(Html html, String key, Map<String, String> facts) {
        switch (key) {
            case "intro" -> html.p(text(PRIVACY + "intro.text"));
            case "processing" -> processing(html, facts);
            case "children" -> children(html, facts);
            case "destruction" -> {
                heading(html, key);
                // 백업은 사이트의 인프라가 정한다(권장 인프라는 선택). 날수는 설정 파일의 backup-retention-days에서 오고, 없으면
                // 작성할 자리로 남긴다. 0이면 백업이 없어 그 문장을 넣지 않는다
                String backup = facts.get(RetentionChoices.FACT_BACKUP_DAYS);
                html.p(text(PRIVACY + "destruction.1"))
                        .p(text(PRIVACY + "destruction.2"));
                SalesPrivacy sales = sales(facts);
                if (sales != null) {
                    html.p(sales.destruction());
                }
                String procedure = "0".equals(backup)
                        ? text(PRIVACY + "destruction.3-no-backup")
                        : text(PRIVACY + "destruction.3", backup == null
                                ? placeholder(PRIVACY + "destruction.backup")
                                : text(PRIVACY + "destruction.backup-days", backupPeriod(backup)));
                // 다시 적용 기록은 백업 날수가 0이어도 남으므로 늘 밝힌다
                html.p(sentences(procedure, text(PRIVACY + "destruction.3-replay", replayPeriod(facts))));
                html.p(text(PRIVACY + "destruction.4"));
            }
            case "third-party" -> thirdParty(html, facts);
            case "additional-use" -> additionalUse(html, facts);
            case "entrustment" -> entrustment(html, facts);
            case "overseas" -> overseas(html, facts);
            case "safety" -> {
                heading(html, key);
                // 코어가 하는 조치만 적는다(작성지침 49쪽 "실제 수행하고 있는 조치"). 운영 주체가 더 하는 조치는 편집기에서 적는다.
                // 내부 관리계획은 적지 않는다: 처리방침을 먼저 시행하고 계획을 나중에 세우거나 생략하면 문장이 사실과 달라진다
                html.p(text(PRIVACY + "safety.lead"))
                        .list(text(PRIVACY + "safety.administrative"), text(PRIVACY + "safety.technical"),
                                text(PRIVACY + "safety.physical"));
            }
            case "sensitive-disclosure" -> {
                heading(html, key);
                // 드러나는 민감정보의 종류는 운영 주체가 적는다(작성지침 50쪽). 닉네임이 보이는 곳은 회원 댓글과, 사이트 기능이 선언한 것이다
                html.p(text(PRIVACY + "sensitive-disclosure.1", placeholder(PRIVACY + "processing.sensitive.items")));
                if (enabled(facts, COMMENT_MEMBER)) {
                    html.p(text(PRIVACY + "sensitive-disclosure.comment"));
                }
                nicknameFeatures(html, facts);
                html.p(text(PRIVACY + "sensitive-disclosure.2"));
            }
            case "pseudonymized" -> {
                heading(html, key);
                html.p(text(PRIVACY + "pseudonymized.none"));
            }
            case "auto-collection" -> autoCollection(html, facts);
            case "rights" -> rights(html, facts);
            case "officer" -> officer(html, facts);
            case "remedy" -> {
                heading(html, key);
                // 기관 연락처는 작성지침(2026.4.) 75쪽 기준. 연 2회 법령 점검 때 함께 본다
                html.p(text(PRIVACY + "remedy.lead"))
                        .list(text(PRIVACY + "remedy.kopico"), text(PRIVACY + "remedy.kisa"),
                                text(PRIVACY + "remedy.police"));
            }
            case "ai" -> ai(html, facts);
            case "changes" -> {
                heading(html, key);
                html.p(text(PRIVACY + "changes.1"))
                        .p(text(PRIVACY + "changes.2"))
                        .p(text(PRIVACY + "changes.3", period(PolicyNotice.RECOMMENDED_MAJOR_CHANGE.toString()),
                                period(PolicyNotice.RECOMMENDED_CHANGE.toString())));
            }
            default -> throw new IllegalStateException("모르는 처리방침 항목: " + key);
        }
    }

    /** 물건이나 유료 서비스를 파는 사이트에 더하는 문장. 팔지 않으면 {@code null}. */
    private @Nullable SalesPrivacy sales(Map<String, String> facts) {
        return SalesFacts.sells(facts) ? new SalesPrivacy(this, facts) : null;
    }

    private void processing(Html html, Map<String, String> facts) {
        heading(html, "processing");
        // 처리하는 개인정보가 목적에 필요한 최소한이라는 점을 밝힌다(표준 개인정보 보호지침 제18조 ②)
        html.p(text(PRIVACY + "processing.lead"))
                .p(text(PRIVACY + "processing.minimum"))
                .p(text(PRIVACY + "processing.retention-lead"));
        SalesPrivacy sales = sales(facts);
        String reports = facts.get(REPORT_RECORDS);
        html.table(rowsCaption(OTHER_PROCESSING), rowsHeaders(OTHER_PROCESSING), processingRows(facts).stream()
                .map(ProcessingRow::cells)
                .toList());
        if (sales != null) {
            // 다른 법령에 따라 보존하는 것은 근거 법령, 항목, 기간을 함께 적는다(작성지침 32쪽)
            html.p(sales.recordsLead())
                    .list(sales.records())
                    .p(sales.recordsData());
            String recipient = sales.recipient();
            if (recipient != null) {
                html.p(recipient);
            }
        }
        // 자동 삭제 보류의 기타 근거(제15조 ① 6호): 진행 중인 수사·조사와 분쟁에만, 관련 정보만, 1년 안에 다시 확인
        html.p(text(PRIVACY + "processing.hold.lead"))
                .list(text(PRIVACY + "processing.hold.investigation"), text(PRIVACY + "processing.hold.dispute"))
                .p(text(PRIVACY + "processing.hold.scope"));
        if (reports != null) {
            // 처리 중인 신고가 있는 글은 작성자가 지워도 처리가 끝날 때까지 잠가 둔다. 위의 보류와 다른 장치라 따로 적는다
            html.p(reportHold(facts));
        }
        html.p(text(PRIVACY + "processing.mail-outbox", period(MailOutbox.RETRY_LIMIT.toString()),
                period("P" + MailOutbox.BATCH_RETRY_LIMIT.toDays() + "D"),
                period("P" + MailOutbox.RETENTION.toDays() + "D")))
                .p(text(PRIVACY + "processing.auto-items"));
    }

    /** 처리 목적·항목 표의 행. */
    private List<ProcessingRow> processingRows(Map<String, String> facts) {
        List<ProcessingRow> rows = new ArrayList<>();
        boolean member = enabled(facts, MODULE_MEMBER);
        if (member) {
            memberRows(rows, facts);
        }
        for (String form : personalDataForms(facts)) {
            rows.add(new ProcessingRow(Set.of(Subject.FORM_SUBMITTER), formRow(form, facts)));
        }
        for (String processing : siteProcessings(facts)) {
            rows.add(new ProcessingRow(Set.of(ofSiteUsers(processing, facts)
                    ? Subject.FEATURE_USER
                    : Subject.FEATURE_OTHER_PERSON), processingRow(processing, facts)));
        }
        SalesPrivacy sales = sales(facts);
        if (sales != null) {
            rows.add(new ProcessingRow(deliversGoods(facts)
                    ? Set.of(Subject.BUYER, Subject.RECIPIENT)
                    : Set.of(Subject.BUYER), sales.orderRow()));
        }
        if (enabled(facts, MEMBER_ILLEGAL_FILMING_REPORTER)) {
            String retention = retentionOf(facts.get(MEMBER_ILLEGAL_FILMING_REPORTER));
            rows.add(ProcessingRow.of(Subject.REPORTER, text(PRIVACY + "processing.illegal-filming.basis"),
                    text(PRIVACY + "processing.illegal-filming.purpose"),
                    text(PRIVACY + "processing.illegal-filming.items"),
                    text(PRIVACY + "processing.after-handled", retention == null
                            ? period(ILLEGAL_FILMING_REPORTER_RETENTION.toString())
                            : retention)));
        }
        if (enabled(facts, MEMBER_RIGHTS_EMAIL)) {
            String retention = retentionOf(facts.get(MEMBER_RIGHTS_EMAIL));
            rows.add(ProcessingRow.of(Subject.REPORTER, text(PRIVACY + "processing.rights-report.basis"),
                    text(PRIVACY + "processing.rights-report.purpose"),
                    text(PRIVACY + "processing.rights-report.items"), retention == null
                            ? placeholder(PRIVACY + "processing.rights-report.retention")
                            : text(PRIVACY + "processing.after-handled", retention)));
        }
        if (enabled(facts, LEGAL_REQUEST_DOCUMENTS)) {
            // 보관 기간은 법에 없어 사이트가 설정 파일에서 고른 값과 이유다. 사실이 기간으로 읽히지 않으면 작성할 자리로 둔다
            String retention = retentionOf(facts.get(LEGAL_REQUEST_DOCUMENTS));
            // 대상 글을 쓴 회원의 번호는 회원 모듈이 있는 사이트에서만 남는다
            rows.add(new ProcessingRow(Set.of(Subject.REQUESTER, Subject.AGENCY_DOCUMENT),
                    List.of(text(PRIVACY + "processing.legal-request.basis"),
                            text(PRIVACY + "processing.legal-request.purpose"),
                            text(PRIVACY + "processing.legal-request.items") + "; " + text(PRIVACY + (member
                                    ? "processing.legal-request.items-records-member"
                                    : "processing.legal-request.items-records")),
                            retention == null
                                    ? placeholder(PRIVACY + "processing.legal-request.retention")
                                    : sentences(text(PRIVACY + (member
                                            ? "processing.legal-request.retention-documents-member"
                                            : "processing.legal-request.retention-documents"), retention),
                                            chosenReason(facts.get(RetentionChoices.FACT_REQUEST_DOCUMENTS_REASON)),
                                            text(PRIVACY + "processing.legal-request.retention-records",
                                                    recordsPeriod(facts)),
                                            chosenReason(facts.get(RetentionChoices.FACT_PRIVACY_RECORDS_REASON))))));
        }
        String ipHash = retentionOf(facts.get(COMMENT_IP_HASH_RETENTION));
        String blockMax = retentionOf(facts.get(COMMENT_BLOCK_MAX));
        String block = blockMax == null ? "" : text(PRIVACY + "processing.comment.block", blockMax);
        if (enabled(facts, COMMENT_GUEST)) {
            rows.add(ProcessingRow.of(Subject.GUEST_COMMENTER, text(PRIVACY + "processing.comment-guest.basis"),
                    text(PRIVACY + "processing.comment-guest.purpose"),
                    text(PRIVACY + "processing.comment-guest.items"), sentences(ipHash == null
                            ? placeholder(PRIVACY + "processing.comment.ip-retention-blank")
                            : text(PRIVACY + "processing.comment-guest.retention", ipHash), block)));
        }
        if (enabled(facts, COMMENT_MEMBER)) {
            // 회원 댓글에도 작성자 IP 해시를 둔다. 근거는 비회원 댓글의 접속 정보와 같다
            rows.add(ProcessingRow.of(Subject.MEMBER, text(PRIVACY + "processing.comment-member.basis"),
                    text(PRIVACY + "processing.comment-member.purpose"),
                    text(PRIVACY + "processing.comment-member.items"), sentences(ipHash == null
                            ? placeholder(PRIVACY + "processing.comment.ip-retention-blank")
                            : text(PRIVACY + "processing.comment-member.retention", ipHash),
                            enabled(facts, COMMENT_GUEST) ? "" : block)));
        }
        String reports = facts.get(REPORT_RECORDS);
        if (reports != null) {
            // 신고 기록과 신고인 IP 해시. 보관 기간은 신고 모듈의 사실에서 읽는다. 근거는 정당한 이익(6호)이다: 신고 양식은 이 항목에 동의를 받지 않고(1호 아님),
            // 거듭 신고했는지 확인하고 분쟁에 대응하는 것은 이용계약의 이행(4호)이 아니며, 사이트가 이를 바꾸는 설정이 없다. 사전조치의무사업자는 불법촬영물등 신고서와
            // 처리결과를 보관할 의무(유통방지 고시 제5조 ④)가 있어 법령상 의무(2호)를 더한다
            rows.add(new ProcessingRow(member
                    ? Set.of(Subject.REPORTER, Subject.MEMBER, Subject.VISITOR)
                    : Set.of(Subject.REPORTER, Subject.VISITOR),
                    List.of(text(PRIVACY + (preventiveMeasureOperator(facts)
                            ? "processing.report.basis-preventive"
                            : "processing.report.basis")),
                            text(PRIVACY + "processing.report.purpose"), text(PRIVACY + "processing.report.items"),
                            reportRetention(reports, facts))));
        }
        if (enabled(facts, REPORT_OBJECTIONS)) {
            // 화면에서 받은 의견. 의견을 받는 절차는 이용약관에 따른 것이고, 신고 기록에 연결되어 함께 지워진다
            Set<Subject> authors = EnumSet.noneOf(Subject.class);
            if (member) {
                authors.add(Subject.MEMBER);
            }
            if (enabled(facts, COMMENT_GUEST)) {
                authors.add(Subject.GUEST_COMMENTER);
            }
            String retention = retentionOf(facts.get(REPORT_OBJECTIONS));
            rows.add(new ProcessingRow(authors.isEmpty() ? Set.of(Subject.VISITOR) : authors,
                    List.of(text(PRIVACY + "processing.objection.basis"),
                            text(PRIVACY + "processing.objection.purpose"), text(PRIVACY + (member
                                    ? "processing.objection.items-member"
                                    : "processing.objection.items")),
                            retention == null
                                    ? placeholder(PRIVACY + "processing.report.retention-blank")
                                    : text(PRIVACY + "processing.objection.retention", retention))));
        }
        rows.add(ProcessingRow.of(Subject.PRIVACY_REQUESTER, text(PRIVACY + "processing.privacy-records.basis"),
                text(PRIVACY + "processing.privacy-records.purpose"),
                text(PRIVACY + "processing.privacy-records.items"),
                privacyRecordsRetention(facts)));
        rows.add(ProcessingRow.of(Subject.VISITOR, accessLogBasis(facts),
                text(PRIVACY + "processing.access-log.purpose"),
                text(PRIVACY + "processing.access-log.items"), accessLogRetention(facts)));
        // 관리자가 넣는 차단 목록(kasl.ip_access_rule), IP를 남기는 감사 로그(차단된 접속, 의심스러운 요청, 관리자 로그인 시도),
        // 횟수 제한이 세는 IP(kasl.rate_limit, 창은 길어도 하루이고 끝난 창은 매시 지운다)
        rows.add(ProcessingRow.of(Subject.VISITOR, text(PRIVACY + "processing.ip-block.basis"),
                text(PRIVACY + "processing.ip-block.purpose"),
                text(PRIVACY + "processing.ip-block.items"), text(PRIVACY + "processing.ip-block.retention",
                        period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString()))));
        // 표에 없는 처리: 답한 행들이 이 행을 대신하고, 없음이면 이 행을 지운다
        rows.add(ProcessingRow.of(Subject.WRITTEN_BY_ADMIN, placeholder(PRIVACY + "processing.other"),
                placeholder(PRIVACY + "processing.other.purpose"),
                placeholder(PRIVACY + "processing.other.items"),
                placeholder(PRIVACY + "processing.other.retention")));
        return rows;
    }

    /** 처리방침이 처리한다고 적는 정보의 주인. 국외 이전 항목이 이 사람마다 근거를 적는다. */
    Set<Subject> processedSubjects(Map<String, String> facts) {
        Set<Subject> subjects = EnumSet.noneOf(Subject.class);
        processingRows(facts).forEach(row -> subjects.addAll(row.subjects()));
        return subjects;
    }

    /** 신고 처리 중에 작성자가 지운 글을 보관한다는 문단. 작성자 정보는 그 사이트가 받는 글에 실제로 남는 것만 적는다. */
    private String reportHold(Map<String, String> facts) {
        List<String> author = new ArrayList<>();
        if (enabled(facts, MODULE_MEMBER)) {
            author.add(text(PRIVACY + "processing.hold.report-author-member"));
        }
        if (enabled(facts, COMMENT_GUEST)) {
            author.add(text(PRIVACY + "processing.hold.report-author-guest"));
        }
        if (enabled(facts, COMMENT_GUEST) || enabled(facts, COMMENT_MEMBER)) {
            author.add(text(PRIVACY + "processing.hold.report-author-ip"));
        }
        return text(PRIVACY + "processing.hold.report", author.isEmpty()
                ? text(PRIVACY + "processing.hold.report-content")
                : text(PRIVACY + "processing.hold.report-content-author", String.join(", ", author)),
                // 불법촬영물등의 유통방지 조치 의무는 부가통신사업자에게만 있다
                text(PRIVACY + (communicationsSecrecy(facts)
                        ? "processing.hold.report-law-telecom"
                        : "processing.hold.report-law")));
    }

    /**
     * 신고 행의 보유 기간. 기간을 읽을 수 없으면 작성할 자리, 신고인 접속 정보의 기간이 없으면 그 괄호를 뺀다. 사전조치의무사업자(질문 7이 예)이고 고른 기간이 3년보다 짧으면 불법촬영물등 신고의 3년
     * 보관 의무(유통방지 고시 제5조 ④)를 적고, 뒤에 사이트가 처리 기록의 기간을 고른 이유를 붙인다.
     */
    private String reportRetention(String reports, Map<String, String> facts) {
        String[] periods = reports.split(";", 2);
        String records = retentionOf(periods[0]);
        if (records == null) {
            return placeholder(PRIVACY + "processing.report.retention-blank");
        }
        String reporterIp = periods.length > 1 ? retentionOf(periods[1]) : null;
        String retention = reporterIp == null
                ? text(PRIVACY + "processing.report.retention-no-ip", records)
                : text(PRIVACY + "processing.report.retention", records, reporterIp);
        // 사전조치의무사업자이고 고른 기간이 3년보다 짧을 때만 불법촬영물등 신고의 3년(유통방지 고시 제5조 ④)을 붙인다
        String preventive = preventiveMeasureOperator(facts)
                && shorterThanPreventive(periods[0])
                        ? text(PRIVACY + "processing.report.retention-preventive")
                        : "";
        // 신고 기록은 처리 기록의 한 값이라 이유도 정보주체 행과 같은 글이다
        return sentences(retention,
                // 신고한 회원을 가리키는 값은 회원이 탈퇴하면 기록보다 먼저 비운다(report.reporter_member_id의 ON DELETE SET NULL)
                enabled(facts, MODULE_MEMBER) ? text(PRIVACY + "processing.report.retention-member") : "", preventive,
                chosenReason(facts.get(RetentionChoices.FACT_PRIVACY_RECORDS_REASON)));
    }

    /** 사전조치의무사업자인지(운영 주체의 법적 성격, 전기통신사업법 제22조의5 ②). */
    private static boolean preventiveMeasureOperator(Map<String, String> facts) {
        return "yes".equals(facts.get(SiteLegalProfiles.FACT_PREVENTIVE_MEASURE));
    }

    /** 신고 기록의 고른 기간(사실의 글자)이 불법촬영물등 신고의 법정 하한(3년)보다 짧은지. 읽을 수 없으면 짧다고 본다(안내를 빼지 않는다). */
    private static boolean shorterThanPreventive(String records) {
        try {
            return Period.parse(records.strip())
                    .toTotalMonths() < Period.ofYears(ComplianceDefaults.PREVENTIVE_REPORT_RECORDS_YEARS)
                            .toTotalMonths();
        } catch (DateTimeParseException e) {
            return true;
        }
    }

    /**
     * 정보주체 요구·유출 통지·제공 기록의 보유 기간: 사이트가 고른 기간과 고른 이유. 이유를 적지 않은 개발 구성에서는 이유가 작성할 자리다.
     */
    private String privacyRecordsRetention(Map<String, String> facts) {
        return sentences(text(PRIVACY + "processing.privacy-records.retention", recordsPeriod(facts)),
                chosenReason(facts
                        .get(RetentionChoices.FACT_PRIVACY_RECORDS_REASON)));
    }

    /** 사이트가 고른 처리 기록의 기간. 사실이 없으면 권장 값이다. */
    private String recordsPeriod(Map<String, String> facts) {
        String retention = retentionOf(facts.get(RetentionChoices.FACT_PRIVACY_RECORDS));
        return retention == null
                ? period(Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS)
                        .toString())
                : retention;
    }

    /** 보유 기간 칸의 문장들을 잇는다. 마침표 없이 끝나는 앞의 말("작성일부터 5일")에는 마침표를 붙인다. 빈 글은 뺀다. */
    private static String sentences(String... parts) {
        StringBuilder joined = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!joined.isEmpty()) {
                joined.append(joined.charAt(joined.length() - 1) == '.' ? " " : ". ");
            }
            joined.append(part);
        }
        return joined.toString();
    }

    /** 사이트가 기간을 고른 이유의 문장. 없으면 작성할 자리다. */
    private String chosenReason(@Nullable String reason) {
        return reason == null || reason.isBlank()
                ? placeholder(PRIVACY + "processing.retention-reason-blank")
                : text(PRIVACY + "processing.retention-reason", reason.strip());
    }

    /** 방문자 접속 로그의 보관 날수: 사이트가 고른 값(질문 4가 예면 93일 고정). 사실이 없으면 법정 하한의 날수다. */
    static int accessLogDays(Map<String, String> facts) {
        String days = facts.get(RetentionChoices.FACT_ACCESS_LOG_DAYS);
        if (days != null) {
            try {
                return Integer.parseInt(days.strip());
            } catch (NumberFormatException e) {
                // 사실이 틀렸으면 법정 하한으로 적는다
            }
        }
        return ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS;
    }

    /**
     * 방문자 접속 로그의 보유 기간. 부가통신사업자면 "93일(약 3개월). 통신비밀보호법에 따라", 아니면 사이트가 고른 날수와 목적에 맞춘 보관 사유다.
     */
    private String accessLogRetention(Map<String, String> facts) {
        if (communicationsSecrecy(facts)) {
            String accessLog = facts.getOrDefault(RETENTION_VISITOR_ACCESS_LOG,
                    ComplianceDefaults.VISITOR_ACCESS_LOG_RETENTION.toString());
            return text(PRIVACY + "processing.access-log.retention-telecom", period(accessLog),
                    ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS);
        }
        return text(PRIVACY + "processing.access-log.retention", accessLogDays(facts));
    }

    /**
     * 방문자 접속 로그의 처리 근거. 부가통신사업자(전기통신사업자)면 통신비밀보호법의 보관 의무, 그 밖은 정당한 이익(6호)이다.
     */
    private String accessLogBasis(Map<String, String> facts) {
        if (communicationsSecrecy(facts)) {
            return text(PRIVACY + "processing.access-log.basis-telecom");
        }
        return text(PRIVACY + "processing.access-log.basis");
    }

    /**
     * 회원 모듈의 행: 회원(필수 항목은 회원 모듈이 받는 것으로 채우고 사이트가 더한 항목만 작성할 자리), 민감정보 별도 동의, 가입 승인 신청, 본인확인 결과.
     */
    private void memberRows(List<ProcessingRow> rows, Map<String, String> facts) {
        List<String> items = new ArrayList<>();
        items.add(text(PRIVACY + "processing.member.items-required"));
        items.add(text(PRIVACY + "processing.member.items-generated"));
        items.add(text(PRIVACY + "processing.member.items-passkey"));
        String keepLogin = facts.get(MEMBER_KEEP_LOGIN);
        if (keepLogin != null && !OFF.contains(keepLogin)) {
            items.add(text(PRIVACY + "processing.member.items-keep-login"));
        }
        String social = facts.get(MEMBER_SOCIAL_PROVIDERS);
        if (social != null && !social.isBlank()) {
            items.add(text(PRIVACY + "processing.member.items-social", social.replace(",", ", ")));
        }
        boolean upload = enabled(facts, MEMBER_UPLOAD);
        if (upload) {
            // 회원이 올린 파일도 처리하는 항목이다(시행령 제31조 ① 1호). 언제 지우는지는 파일의 공통 동작이라 묻지 않는다
            items.add(text(PRIVACY + "processing.member.items-upload"));
        }
        List<String> extra = extensionItems(facts, MEMBER_EXTENSION_ITEMS);
        if (!extra.isEmpty()) {
            items.add(text(PRIVACY + "processing.member.items-extension", String.join(", ", extra)));
        }
        String dormant = facts.get(MEMBER_DORMANT_PURGE);
        String retention = dormant == null || OFF.contains(dormant)
                ? text(PRIVACY + "processing.member.retention")
                : text(PRIVACY + "processing.member.retention-dormant", period(dormant));
        String loginIp = retentionOf(facts.get(MEMBER_LOGIN_IP_RETENTION));
        if (loginIp != null) {
            retention = sentences(retention, text(PRIVACY + "processing.member.retention-login-ip", loginIp));
        }
        if (keepLogin != null && !OFF.contains(keepLogin)) {
            retention = sentences(retention, text(PRIVACY + "processing.member.retention-keep-login",
                    keepLoginPeriod(keepLogin)));
        }
        String signupMode = facts.getOrDefault(MEMBER_SIGNUP_MODE, "");
        if (signupMode.equals("open") || signupMode.equals("approval")) {
            // 이메일 인증 코드로 시작하는 가입: 마치지 않은 사람의 주소는 회원 정보가 아니다
            retention = sentences(retention, text(PRIVACY + "processing.member.retention-signup-code"));
        }
        if (upload) {
            retention = sentences(retention, text(PRIVACY + "processing.member.retention-upload",
                    period(FileSettings.TEMPORARY_RETENTION.toString())));
        }
        // 회원이 한 일의 감사 기록: 회원 번호만 남기고 IP 주소와 브라우저 정보는 남기지 않는다
        retention = sentences(retention, text(PRIVACY + "processing.member.retention-history",
                period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString())));
        rows.add(ProcessingRow.of(Subject.MEMBER, text(PRIVACY + "processing.member.basis"),
                text(PRIVACY + "processing.member.purpose"),
                String.join("; ", items), retention));
        for (MemberConsent consent : memberConsents(facts)) {
            // 사이트가 따로 받는 선택 동의: 계약이 아니라 동의(제15조 ① 1호)로 처리하므로 항목마다 행을 둔다
            rows.add(ProcessingRow.of(Subject.MEMBER, text(PRIVACY + "processing.member-consent.basis"),
                    text(PRIVACY + "processing.member-consent.purpose", consent.name()), consent.data(),
                    text(PRIVACY + "processing.member-consent.retention")));
        }
        if (enabled(facts, SiteLegalProfiles.FACT_SENSITIVE)) {
            // 회원이라는 사실만으로 민감정보가 드러나는 사이트: 다른 처리와 따로 받은 동의(보호법 제23조 ① 1호)
            rows.add(ProcessingRow.of(Subject.MEMBER, text(PRIVACY + "processing.sensitive.basis"),
                    text(PRIVACY + "processing.sensitive.purpose"), placeholder(PRIVACY + "processing.sensitive.items"),
                    text(PRIVACY + "processing.sensitive.retention")));
        }
        List<String> sensitive = extensionItems(facts, MEMBER_EXTENSION_SENSITIVE_ITEMS);
        if (!sensitive.isEmpty()) {
            // 민감정보로 분류한 가입 항목: 회원 행의 근거(계약)로 처리할 수 없고, 별도 동의로만 받는다(보호법 제23조 ① 1호)
            rows.add(ProcessingRow.of(Subject.MEMBER, text(PRIVACY + "processing.sensitive.basis"),
                    text(PRIVACY + "processing.member-sensitive.purpose"), String.join(", ", sensitive),
                    text(PRIVACY + "processing.member-sensitive.retention")));
        }
        String approval = retentionOf(facts.get(MEMBER_APPROVAL_RETENTION));
        if ("approval".equals(facts.get(MEMBER_SIGNUP_MODE)) && approval != null) {
            rows.add(ProcessingRow.of(Subject.MEMBER, text(PRIVACY + "processing.approval.basis"),
                    text(PRIVACY + "processing.approval.purpose"), text(PRIVACY + "processing.approval.items"),
                    text(PRIVACY + "processing.approval.retention", approval)));
        }
        String invite = retentionOf(facts.get(MEMBER_INVITE_RETENTION));
        if (invites(facts) && invite != null) {
            // 초대받는 사람은 아직 회원이 아니다. 받는 근거는 운영 주체가 초대하는 이유에 달려 칸으로 둔다
            rows.add(ProcessingRow.of(Subject.INVITEE, placeholder(PRIVACY + "processing.invite.basis"),
                    text(PRIVACY + "processing.invite.purpose"), text(PRIVACY + "processing.invite.items"),
                    text(PRIVACY + "processing.invite.retention", invite)));
        }
        identityRow(rows, facts);
    }

    /** 사이트가 회원에게 따로 받는 선택 동의({@link #MEMBER_CONSENT_ITEMS}). */
    private List<MemberConsent> memberConsents(Map<String, String> facts) {
        List<MemberConsent> consents = new ArrayList<>();
        for (String item : facts.getOrDefault(MEMBER_CONSENT_ITEMS, "")
                .split(",", -1)) {
            String[] parts = item.strip()
                    .split(":", 2);
            if (parts.length == 2) {
                consents.add(new MemberConsent(Objects.requireNonNullElse(optionalText(parts[0]), parts[0]), Objects
                        .requireNonNullElse(optionalText(parts[1]), parts[1])));
            }
        }
        return consents;
    }

    /**
     * 선택 동의 하나.
     *
     * @param name
     *            동의의 이름(내 정보에 보이는 이름)
     * @param data
     *            그 동의로 처리하는 개인정보 항목
     */
    private record MemberConsent(String name, String data) {
    }

    /** 사이트가 회원 가입에 더한 항목의 이름. 필수·선택이 있으면 붙인다. 이름의 문구가 없으면 가입 화면처럼 키를 그대로 쓴다. */
    private List<String> extensionItems(Map<String, String> facts, String fact) {
        List<String> items = new ArrayList<>();
        for (String item : facts.getOrDefault(fact, "")
                .split(",", -1)) {
            if (item.isBlank()) {
                continue;
            }
            String[] parts = item.strip()
                    .split(":", 2);
            String label = Objects.requireNonNullElse(optionalText(parts[0]), parts[0]);
            if (parts.length == 1) {
                items.add(label);
            } else {
                items.add(text("required".equals(parts[1])
                        ? PRIVACY + "processing.form.item-required"
                        : PRIVACY + "processing.form.item-optional", label));
            }
        }
        return items;
    }

    /** 아동용 안내의 회원 가입 줄에 더하는 문장: 사이트가 더 받는 항목을 필수, 선택, 별도 동의로 나눈다. 이름은 아동이 가입 화면에서 보는 말 그대로다. */
    private String childExtensionItems(Map<String, String> facts) {
        List<String> required = new ArrayList<>();
        List<String> optional = new ArrayList<>();
        for (String item : facts.getOrDefault(MEMBER_EXTENSION_ITEMS, "")
                .split(",", -1)) {
            String[] parts = item.strip()
                    .split(":", 2);
            if (parts.length == 2) {
                (parts[1].equals("required") ? required : optional).add(
                        Objects.requireNonNullElse(optionalText(parts[0]), parts[0]));
            }
        }
        List<String> sentences = new ArrayList<>();
        if (!required.isEmpty()) {
            sentences.add(text(CHILD + "items.member-extra-required", String.join(", ", required)));
        }
        if (!optional.isEmpty()) {
            sentences.add(text(CHILD + "items.member-extra-optional", String.join(", ", optional)));
        }
        List<String> sensitive = extensionItems(facts, MEMBER_EXTENSION_SENSITIVE_ITEMS);
        if (!sensitive.isEmpty()) {
            sentences.add(text(CHILD + "items.member-extra-sensitive", String.join(", ", sensitive)));
        }
        return String.join(" ", sentences);
    }

    /**
     * 본인확인 결과의 행(업체 연동이 있을 때). 보관 항목은 설정에서 오고, 처리 근거는 사이트가 본인확인을 왜 하는지(가입 조건, 법령의 요구 등)에 달려 있어 작성할 자리로 둔다.
     */
    private void identityRow(List<ProcessingRow> rows, Map<String, String> facts) {
        String providers = facts.get(MEMBER_IDENTITY_PROVIDERS);
        if (providers == null || providers.isBlank()) {
            return;
        }
        List<String> purposes = new ArrayList<>();
        List<String> items = new ArrayList<>();
        for (String item : facts.getOrDefault(MEMBER_IDENTITY_STORE, "")
                .split(",", -1)) {
            String name = item.strip();
            if (name.isEmpty()) {
                continue;
            }
            String purpose = optionalText(PRIVACY + "processing.identity.purpose." + name);
            if (purpose != null) {
                purposes.add(purpose);
            } else if ("CI".equals(name)) {
                // 연계정보는 사이트가 왜 두는지(다른 서비스와의 연계 등)를 KASL이 모른다
                purposes.add(placeholder(PRIVACY + "processing.identity.purpose-ci"));
            }
            String label = optionalText(PRIVACY + "processing.identity.items." + name);
            items.add(label == null ? placeholder(PRIVACY + "processing.identity.items-blank", name) : label);
        }
        if (items.isEmpty()) {
            return;
        }
        rows.add(ProcessingRow.of(Subject.MEMBER, placeholder(PRIVACY + "processing.identity.basis"),
                text(PRIVACY + "processing.identity.purpose", purposes.isEmpty()
                        ? placeholder(PRIVACY + "processing.identity.purpose-blank")
                        : String.join(", ", purposes)),
                String.join(", ", items), text(PRIVACY + "processing.identity.retention")));
    }

    /**
     * 공개 폼의 행. 근거·목적·항목은 폼 정의에서 온다: 국외 이전 근거가 동의면 수집·이용도 동의(제15조 ① 1호), 계약이면 계약의 체결·이행(4호)과 그 분류. 정의의 메시지를 찾을 수 없는 칸만
     * 작성할 자리로 둔다.
     */
    private List<String> formRow(String form, Map<String, String> facts) {
        String name = formName(form, facts);
        String prefix = FORM_PREFIX + form;
        String basis = facts.get(prefix + FORM_TRANSFER_BASIS);
        String basisText;
        if ("consent".equals(basis)) {
            basisText = text(PRIVACY + "processing.form.basis.consent");
        } else if ("contract".equals(basis)) {
            String category = optionalText(
                    PRIVACY + "processing.form.category." + facts.getOrDefault(prefix + FORM_CONTRACT_CATEGORY, ""));
            basisText = category == null
                    ? placeholder(PRIVACY + "processing.form.basis", name)
                    : text(PRIVACY + "processing.form.basis.contract", category);
        } else {
            basisText = placeholder(PRIVACY + "processing.form.basis", name);
        }
        String purposeKey = facts.get(prefix + FORM_PURPOSE_KEY);
        String purpose = purposeKey == null ? null : optionalText(purposeKey);
        if (purpose == null) {
            purpose = placeholder(PRIVACY + "processing.form.purpose", name);
        }
        if (enabled(facts, prefix + ".breach-notice")) {
            // 이메일 항목이 있는 폼은 유출 통지를 수집 목적에 늘 넣는다
            purpose = purpose + " " + text(PRIVACY + "processing.form.breach-notice");
        }
        List<String> items = new ArrayList<>();
        for (String item : facts.getOrDefault(prefix + FORM_ITEMS, "")
                .split(",", -1)) {
            String[] parts = item.strip()
                    .split(":", 2);
            String label = parts[0].isEmpty() ? null : optionalText(parts[0]);
            if (label == null) {
                items.clear();
                break;
            }
            items.add(text(parts.length > 1 && "required".equals(parts[1])
                    ? PRIVACY + "processing.form.item-required"
                    : PRIVACY + "processing.form.item-optional", label));
        }
        String retention = facts.get(prefix + ".retention");
        return List.of(basisText, purpose,
                items.isEmpty() ? placeholder(PRIVACY + "processing.form.items", name) : String.join(", ", items),
                retention == null
                        ? placeholder(PRIVACY + "processing.form.retention", name)
                        : text(PRIVACY + "processing.form.retention-period", period(retention)));
    }

    /** 사이트 기능이 선언한 처리의 행({@link SiteProcessingFacts}). 글은 선언의 글 그대로다. */
    private List<String> processingRow(String processing, Map<String, String> facts) {
        String prefix = SiteProcessingFacts.PREFIX + processing;
        return List.of(text(PREFIX + "answer.basis." + facts.get(prefix + SiteProcessingFacts.BASIS),
                facts.getOrDefault(prefix + SiteProcessingFacts.LAW, "")),
                facts.getOrDefault(prefix + SiteProcessingFacts.PURPOSE, ""),
                facts.getOrDefault(prefix + SiteProcessingFacts.ITEMS, ""),
                facts.getOrDefault(prefix + SiteProcessingFacts.RETENTION, ""));
    }

    /** 사이트 기능이 선언한 처리의 이름(이름 순). */
    private static List<String> siteProcessings(Map<String, String> facts) {
        return facts.keySet()
                .stream()
                .filter(key -> key.startsWith(SiteProcessingFacts.PREFIX) && key.endsWith(SiteProcessingFacts.BASIS))
                .map(key -> key.substring(SiteProcessingFacts.PREFIX.length(), key.length()
                        - SiteProcessingFacts.BASIS.length()))
                .sorted()
                .toList();
    }

    /** 사이트를 이용하면서 자기 정보를 낸 사람의 처리로 선언했는지. */
    private static boolean ofSiteUsers(String processing, Map<String, String> facts) {
        return ProcessingSubjects.SITE_USERS.code()
                .equals(facts.get(SiteProcessingFacts.PREFIX + processing + SiteProcessingFacts.SUBJECTS));
    }

    /**
     * 국외 이전이 닿는 처리.
     *
     * @param all
     *            사이트에 저장한 정보가 이전되는지. 거짓이면 정보주체에게 이메일을 보내는 처리만이다
     */
    private static List<String> transferredProcessings(Map<String, String> facts, boolean all) {
        return siteProcessings(facts).stream()
                .filter(processing -> all || "true".equals(facts.get(SiteProcessingFacts.PREFIX + processing
                        + SiteProcessingFacts.EMAILS)))
                .toList();
    }

    /** 자기 정보를 직접 내지 않은 사람의 정보가 국외로 이전되는 처리의 화면 이름. {@link #otherPeople}처럼 근거를 적지 않는다. */
    static List<String> otherPeopleFeatures(Map<String, String> facts, boolean all) {
        return transferredProcessings(facts, all).stream()
                .filter(processing -> !ofSiteUsers(processing, facts))
                .map(processing -> processingName(processing, facts))
                .toList();
    }

    /** 선언한 처리의 화면 이름. 문구가 없으면 선언의 이름이다. */
    private static String processingName(String processing, Map<String, String> facts) {
        return facts.getOrDefault(SiteProcessingFacts.PREFIX + processing + SiteProcessingFacts.NAME, processing);
    }

    /** 아동용 안내에 적을 처리마다의 글. 쉬운 말이 없는 선언(그때의 사실에 없던 값)도 빠뜨리지 않고 어른용 글을 적는다. */
    private static List<String> childProcessings(Map<String, String> facts, String childPart, String part) {
        List<String> texts = new ArrayList<>();
        for (String processing : siteProcessings(facts)) {
            String prefix = SiteProcessingFacts.PREFIX + processing;
            String plain = facts.get(prefix + childPart);
            texts.add(plain == null
                    ? processingName(processing, facts) + ": " + facts.getOrDefault(prefix + part, "")
                    : plain);
        }
        return texts;
    }

    /** 회원의 닉네임을 다른 사람에게 보이는 사이트 기능의 표(기능, 볼 수 있는 사람, 함께 보이는 정보). 없으면 적지 않는다. */
    private void nicknameFeatures(Html html, Map<String, String> facts) {
        List<List<String>> rows = new ArrayList<>();
        for (String processing : siteProcessings(facts)) {
            String prefix = SiteProcessingFacts.PREFIX + processing;
            String shown = facts.get(prefix + SiteProcessingFacts.NICKNAME_SHOWN);
            if (shown != null) {
                rows.add(List.of(processingName(processing, facts),
                        facts.getOrDefault(prefix + SiteProcessingFacts.NICKNAME_AUDIENCE, ""), shown));
            }
        }
        if (rows.isEmpty()) {
            return;
        }
        String key = PRIVACY + "sensitive-disclosure.features";
        html.p(text(enabled(facts, COMMENT_MEMBER) ? key + ".also" : key))
                .table(text(key + ".caption"), List.of(text(key + ".feature"), text(key + ".audience"),
                        text(key + ".shown")), rows);
    }

    /** 폼의 화면 이름(메시지가 없으면 폼 키). */
    private String formName(String form, Map<String, String> facts) {
        String labelKey = facts.get(FORM_PREFIX + form + FORM_LABEL_KEY);
        String label = labelKey == null ? null : optionalText(labelKey);
        return label == null ? form : label;
    }

    private void children(Html html, Map<String, String> facts) {
        heading(html, "children");
        // 사실의 값: <확인 방법(쉼표로 이음)>;<"만 14세 미만 확인됨" 계정의 보호자 동의 기한>
        String[] guardian = facts.getOrDefault(MEMBER_UNDER_14_GUARDIAN, "")
                .split(";", 2);
        List<String> methods = new ArrayList<>();
        for (String method : guardian[0].split(",", -1)) {
            String name = messages.getMessage(PRIVACY + "children.method." + method.strip(), null, null,
                    KaslLocales.ADMIN_LOCALE);
            if (name == null) {
                methods.clear();
                break;
            }
            methods.add(name);
        }
        String deadline = guardian.length > 1 ? retentionOf(guardian[1]) : null;
        html.p(text(PRIVACY + "children.1"))
                .p(text(PRIVACY + "children.2"))
                .p(text(PRIVACY + "children.3", methods.isEmpty()
                        ? placeholder(PRIVACY + "children.methods")
                        : String.join(", ", methods)))
                .p(text(PRIVACY + "children.4"))
                .p(text(PRIVACY + "children.5", deadline == null ? period(DEFAULT_GUARDIAN_REQUIRED) : deadline))
                .p(text(PRIVACY + "children.6"))
                .p(text(PRIVACY + "children.7"))
                // 아동용 안내는 별도 문서다: 그 공개 주소로 가는 한 줄만 둔다.
                .link(text(PRIVACY + "children.guide"), ChildPrivacyPublicPages.PATH,
                        text(PRIVACY + "children.guide-link"));
    }

    /**
     * 제3자 제공 (작성지침 37쪽: 근거, 제공받는 자, 목적, 항목). 방송미디어통신심의위원회에 신고서를 보낼 수 있는 사이트(부가통신사업자라고 답한 사이트만)는 그 제공을 표로 적고, 근거 조문은 시행령
     * 제30조의5 ③(주어는 조치의무사업자)이다. AI 업체가 입력을 학습에 쓰면 위탁이 아닐 수 있어(보호법 제26조 ① 1호) "제공하지 않습니다"를 단정하지 않는다.
     */
    private void thirdParty(Html html, Map<String, String> facts) {
        heading(html, "third-party");
        // 수탁자가 아닌 결제대행 업체에 넘기는 정보: 제공받는 자 목록에 있으면 그 표에 들어가고, 없으면 작성할 자리로 남는다
        SalesPrivacy sales = sales(facts);
        String payment = sales == null ? null : sales.paymentAgentBlank(PolicyRecipient.fromDraftValues(facts));
        thirdParties(html, facts, payment != null);
        if (payment != null) {
            html.p(payment);
        }
    }

    /**
     * @param more
     *            뒤에 적을 제공이 더 있는지. 있으면 "제공하지 않습니다"로 단정하지 않는다
     */
    private void thirdParties(Html html, Map<String, String> facts, boolean more) {
        boolean kcsc = "kcsc".equals(facts.get(MEMBER_REVIEW_PROVISION));
        String provider = facts.get(AI_PROVIDER);
        String training = provider != null && aiTrainingUsed(facts) ? provider : null;
        // AI 학습 활용이 위탁인지 제3자 제공인지는 도우미의 공유 질문으로 정한다. 답하지 않았으면 작성할 자리로 남는다
        String role = training == null ? null : facts.get(ANSWER_AI_ROLE);
        boolean provided = THIRD_PARTY.equals(role);
        // 제공받는 자 목록이 이 절의 원천이다. 동의 제공과 동의 없는 제공을 작성지침 37쪽의 두 표로 나눈다
        List<PolicyRecipient> recipients = PolicyRecipient.fromDraftValues(facts);
        if (!recipients.isEmpty()) {
            html.p(text(PRIVACY + "third-party.none-except"));
            recipientTables(html, recipients);
            if (!kcsc) {
                if (training != null && role == null) {
                    html.p(placeholder(PRIVACY + "third-party.ai-training-table", aiCompany(facts)));
                } else if (provided) {
                    aiProvision(html, facts);
                }
                return;
            }
        }
        if (kcsc) {
            if (recipients.isEmpty()) {
                html.p(text(PRIVACY + "third-party.none-except"));
            }
            html.table(text(PRIVACY + "third-party.table.caption"),
                    List.of(text(PRIVACY + "third-party.table.recipient"),
                            text(PRIVACY + "third-party.table.purpose"),
                            text(PRIVACY + "third-party.table.items"),
                            text(PRIVACY + "third-party.table.basis")),
                    List.of(List.of(text(PRIVACY + "third-party.kcsc.recipient"),
                            text(PRIVACY + "third-party.kcsc.purpose"),
                            text(PRIVACY + "third-party.kcsc.items"),
                            text(PRIVACY + "third-party.kcsc.basis"))));
            if (training != null && role == null) {
                html.p(placeholder(PRIVACY + "third-party.ai-training-table", aiCompany(facts)));
            } else if (provided) {
                aiProvision(html, facts);
            }
        } else if (training != null && role == null) {
            html.p(placeholder(PRIVACY + "third-party.ai-training", aiCompany(facts)));
        } else if (provided) {
            html.p(text(PRIVACY + "third-party.none-except"));
            aiProvision(html, facts);
        } else {
            html.p(text(PRIVACY + (more ? "third-party.none-except" : "third-party.none")));
        }
    }

    /**
     * 제공받는 자 목록의 두 표 (작성지침 37~39쪽). 동의를 받아 주는 곳은 받는 자, 목적, 항목, 보유·이용 기간, 근거(권장)를, 동의 없이 주는 곳은 근거, 받는 자, 목적, 항목과 보유·이용
     * 기간(정했으면)을 적는다. 받는 자는 줄이지 않고 하나씩 적는다(38쪽). 국외 제공이면 국외 이전 절을 가리킨다.
     */
    private void recipientTables(Html html, List<PolicyRecipient> recipients) {
        List<List<String>> consented = new ArrayList<>();
        List<List<String>> withoutConsent = new ArrayList<>();
        for (PolicyRecipient recipient : recipients) {
            String retention = recipient.retention() == null
                    ? recipient.consent()
                            ? placeholder(PRIVACY + "third-party.recipient.retention-blank", recipient.name())
                            : text(PRIVACY + "third-party.recipient.retention-none")
                    : recipient.retention();
            if (recipient.consent()) {
                consented.add(List.of(recipient.name(), recipient.purpose(), recipient.items(), retention,
                        recipientBasis(recipient)));
            } else {
                withoutConsent.add(List.of(recipientBasis(recipient), recipient.name(), recipient.purpose(),
                        recipient.items(), retention));
            }
        }
        if (!consented.isEmpty()) {
            html.p(text(PRIVACY + "third-party.consent.lead"))
                    .table(text(PRIVACY + "third-party.consent.caption"),
                            List.of(text(PRIVACY + "third-party.table.recipient"),
                                    text(PRIVACY + "third-party.table.purpose"),
                                    text(PRIVACY + "third-party.table.items"),
                                    text(PRIVACY + "third-party.table.retention"),
                                    text(PRIVACY + "third-party.table.basis")),
                            consented);
        }
        if (!withoutConsent.isEmpty()) {
            html.p(text(PRIVACY + "third-party.without-consent.lead"))
                    .table(text(PRIVACY + "third-party.without-consent.caption"),
                            List.of(text(PRIVACY + "third-party.table.basis"),
                                    text(PRIVACY + "third-party.table.recipient"),
                                    text(PRIVACY + "third-party.table.purpose"),
                                    text(PRIVACY + "third-party.table.items"),
                                    text(PRIVACY + "third-party.table.retention")),
                            withoutConsent);
        }
        if (recipients.stream()
                .anyMatch(PolicyRecipient::overseas)) {
            html.p(text(PRIVACY + "third-party.overseas"));
        }
    }

    /** 제공받는 자 목록 항목의 근거 조문(원문 표기, 작성지침 38쪽 예시처럼 덧붙인 근거 법령을 잇는다). */
    private String recipientBasis(PolicyRecipient recipient) {
        Integer item = recipient.item();
        String basis = text(PRIVACY + "third-party.basis." + recipient.article(), item == null ? "" : item);
        String note = recipient.note();
        return note == null || note.isBlank() ? basis : text(PRIVACY + "third-party.basis.with-note", basis, note);
    }

    /**
     * 추가적인 이용·제공이 지속적으로 발생 시 판단 기준 (시행령 제14조의2 ②, 작성지침 40~41쪽). 제공받는 자 목록에서 제17조 ④로 계속 주는 곳의 표와 네 고려 사항의 판단을 적고, 보호책임자가
     * 그 기준대로 하는지 점검한다고 적는다. 그런 곳이 없으면 하지 않는다는 문장이다. 제15조 ③(추가적인 이용)은 목록 밖이라 다루지 않는다.
     */
    private void additionalUse(Html html, Map<String, String> facts) {
        heading(html, "additional-use");
        List<PolicyRecipient> continuous = PolicyRecipient.fromDraftValues(facts)
                .stream()
                .filter(recipient -> "A17_4".equals(recipient.article()) && recipient.continuous())
                .toList();
        if (continuous.isEmpty()) {
            html.p(text(PRIVACY + "additional-use.none"));
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (PolicyRecipient recipient : continuous) {
            String retention = recipient.retention();
            rows.add(List.of(recipient.name(), recipient.items(), recipient.purpose(), retention == null
                    ? placeholder(PRIVACY + "third-party.recipient.retention-blank", recipient.name())
                    : retention));
        }
        html.p(text(PRIVACY + "additional-use.1"))
                .table(text(PRIVACY + "additional-use.table.caption"),
                        List.of(text(PRIVACY + "third-party.table.recipient"),
                                text(PRIVACY + "third-party.table.items"),
                                text(PRIVACY + "additional-use.table.purpose"),
                                text(PRIVACY + "third-party.table.retention")),
                        rows)
                .p(text(PRIVACY + "additional-use.2"));
        for (PolicyRecipient recipient : continuous) {
            List<String> lines = new ArrayList<>();
            for (String factor : ComplianceDefaults.ADDITIONAL_PROVISION_FACTORS) {
                String judgement = recipient.judgement()
                        .get(factor);
                lines.add(text(PRIVACY + "additional-use.factor." + factor, judgement == null
                        ? placeholder(PRIVACY + "additional-use.factor-blank")
                        : judgement));
            }
            html.p(recipient.name())
                    .list(lines.toArray(String[]::new));
        }
        html.p(text(PRIVACY + "additional-use.3"));
    }

    /** AI 서비스 제공 업체에 대한 제3자 제공(작성지침 37쪽: 제공받는 자, 목적, 항목, 보유 기간, 근거). 근거는 도우미에서 고르거나 적은 것이다. */
    private void aiProvision(Html html, Map<String, String> facts) {
        String basis = "consent".equals(facts.get(ANSWER_AI_ROLE_BASIS))
                ? text("answer.ai-training-role.basis.consent")
                : facts.get(ANSWER_AI_ROLE_BASIS + "-other");
        html.p(text(PRIVACY + "third-party.ai-provided.lead"))
                .list(text(PRIVACY + "third-party.ai-provided.recipient", aiRecipient(facts)),
                        text(PRIVACY + "third-party.ai-provided.purpose"),
                        text(PRIVACY + "third-party.ai-provided.items"),
                        text(PRIVACY + "third-party.ai-provided.retention", factOrPlaceholder(facts,
                                AI_TRANSFER_RETENTION, PRIVACY + "overseas.ai.retention")),
                        text(PRIVACY + "third-party.ai-provided.basis",
                                basis == null ? placeholder(PRIVACY + "third-party.ai-provided.basis-blank") : basis));
    }

    /**
     * 사실로 아는 수탁자(AI 서비스 제공 업체, 본인확인 업체)가 있는지. 처리방침 위탁 항목과 같은 판단이다: AI 업체는 학습 활용을 제3자 제공으로 적지 않았으면, 본인확인 업체는 수탁자가 아니라고
     * 답하지 않았으면 수탁자다. 내부 관리계획 16호가 "수탁자 없음"을 정할 때 쓴다.
     *
     * @param facts
     *            지금의 사실
     * @param aiRole
     *            AI 학습 활용의 답({@code entrustment}·{@code third-party}). 없으면 {@code null}
     * @param identityTrustee
     *            본인확인 업체가 수탁자인지의 답({@code trustee}·{@code not-trustee}). 없으면 {@code null}
     * @param paymentAgent
     *            결제대행 업체가 수탁자인지의 답({@code trustee}·{@code not-trustee}·{@code not-used}). 없으면 {@code null}
     */
    public static boolean factTrustees(Map<String, String> facts, @Nullable String aiRole,
            @Nullable String identityTrustee, @Nullable String paymentAgent) {
        boolean ai = facts.containsKey(AI_PROVIDER) && !(aiTrainingUsed(facts) && THIRD_PARTY.equals(aiRole));
        String identity = facts.get(MEMBER_IDENTITY_PROVIDERS);
        return ai || SalesPrivacy.paymentAgentTrustee(facts, paymentAgent)
                || (identity != null && !identity.isBlank() && !"not-trustee".equals(identityTrustee));
    }

    /** AI 업체가 입력을 학습에 쓴다고 사이트가 적었는지. */
    public static boolean aiTrainingUsed(Map<String, String> facts) {
        return "used".equals(facts.get(AI_TRANSFER_TRAINING));
    }

    /** AI 서비스 제공 업체의 이름: 사이트가 적은 법인 이름, 없으면 "AI 서비스 제공 업체". AI 기능이 없으면 {@code null}. */
    public static @Nullable String aiTrusteeName(Map<String, String> facts, MessageSource messages) {
        if (!facts.containsKey(AI_PROVIDER)) {
            return null;
        }
        String recipient = facts.get(AI_TRANSFER_RECIPIENT);
        return recipient != null
                ? recipient
                : messages.getMessage(PRIVACY + "entrustment.ai.company", null, KaslLocales.ADMIN_LOCALE);
    }

    /** 본인확인 업체들의 이름. 없으면 빈 목록. */
    public static List<String> identityProviders(Map<String, String> facts) {
        String identity = facts.get(MEMBER_IDENTITY_PROVIDERS);
        return identity == null || identity.isBlank()
                ? List.of()
                : Arrays.stream(identity.split(",", -1))
                        .map(String::strip)
                        .toList();
    }

    private void entrustment(Html html, Map<String, String> facts) {
        heading(html, ENTRUSTMENT);
        List<List<String>> rows = new ArrayList<>();
        String provider = facts.get(AI_PROVIDER);
        boolean aiTrustee = false;
        if (provider != null) {
            // 학습에 쓰는 업체는 위탁인지 제3자 제공인지 운영 주체가 확인해 고른다 (도우미의 공유 질문)
            String role = aiTrainingUsed(facts) ? facts.get(ANSWER_AI_ROLE) : ENTRUSTMENT;
            if (role == null) {
                rows.add(List.of(placeholder(PRIVACY + "entrustment.ai.trustee-training",
                        facts.getOrDefault(AI_TRANSFER_RECIPIENT, text(PRIVACY + "entrustment.ai.trustee"))),
                        text(PRIVACY + "entrustment.ai.task")));
                aiTrustee = true;
            } else if (ENTRUSTMENT.equals(role)) {
                rows.add(List.of(aiRecipient(facts), text(PRIVACY + "entrustment.ai.task")));
                aiTrustee = true;
            }
        }
        String identity = facts.get(MEMBER_IDENTITY_PROVIDERS);
        boolean identityTrustee = false;
        if (identity != null && !identity.isBlank()) {
            // 본인확인 업체가 수탁자인지는 계약에 달려 있어 사이트가 확인해 적거나 행을 지운다
            identityTrustee = !"not-trustee".equals(facts.get(ANSWER_IDENTITY_TRUSTEE));
            for (String name : identity.split(",", -1)) {
                rows.add(List.of(placeholder(PRIVACY + "entrustment.identity.trustee", name.strip()),
                        text(PRIVACY + "entrustment.identity.task")));
            }
        }
        SalesPrivacy sales = sales(facts);
        String paymentDirect = null;
        if (sales != null) {
            rows.add(sales.paymentAgentRow());
            paymentDirect = sales.paymentAgentDirect();
        }
        if ("none".equals(facts.get(ANSWER_TRUSTEES)) && !aiTrustee && !identityTrustee
                && !SalesPrivacy.paymentAgentTrustee(facts, facts.get(SalesPrivacy.ANSWER_PAYMENT_AGENT))) {
            // "수탁자 없음"을 골랐고 다른 수탁자(AI, 본인확인, 결제대행)도 없다: 위탁하지 않는다
            html.p(text(PRIVACY + "entrustment.none"));
            if (paymentDirect != null) {
                html.p(paymentDirect);
            }
            return;
        }
        html.p(text(PRIVACY + "entrustment.1"));
        rows.add(List.of(placeholder(PRIVACY + "entrustment.other.trustee"),
                placeholder(PRIVACY + "entrustment.other.task")));
        html.table(rowsCaption(OTHER_TRUSTEES), rowsHeaders(OTHER_TRUSTEES), rows);
        if (paymentDirect != null) {
            html.p(paymentDirect);
        }
        html.p(text(PRIVACY + "entrustment.2"))
                // 재위탁의 동의(보호법 제26조 ⑥, 작성지침 43쪽 예시 ③)
                .p(text(PRIVACY + "entrustment.3"))
                .p(text(PRIVACY + "entrustment.4"));
        boolean abroad = provider != null || !overseasNone(facts);
        if (abroad) {
            // 국외 위탁이 없다고 답한 사이트에는 적지 않는다. 답하지 않은 선택이 남았으면 아직 모르므로 둔다
            html.p(text(PRIVACY + "entrustment.overseas"));
        }
        // 재수탁자의 내역. 재위탁이 없으면 문단째 빠지므로 마지막에 두어 앞의 번호가 이어지게 한다
        html.p(text(PRIVACY + "entrustment." + (abroad ? "subcontract-6" : "subcontract-5"), placeholder(PRIVACY
                + "entrustment.subcontract")));
    }

    private static Map<String, String> overseasAnswers() {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("backup", ANSWER_PREFIX + "overseas-backup");
        answers.put("records", ANSWER_PREFIX + "overseas-backup.records");
        answers.put("hosting", ANSWER_PREFIX + "overseas-hosting");
        answers.put("relay", ANSWER_PREFIX + "overseas-relay");
        answers.put("mail", ANSWER_PREFIX + "overseas-mail");
        answers.put("other", ANSWER_PREFIX + "overseas-other");
        return answers;
    }

    /** 국외 이전 질문의 모든 선택에 "아니요"로 답했는지. */
    private static boolean overseasNone(Map<String, String> facts) {
        return ANSWER_OVERSEAS.values()
                .stream()
                .allMatch(answer -> "none".equals(facts.get(answer)));
    }

    private void overseas(Html html, Map<String, String> facts) {
        heading(html, "overseas");
        String provider = facts.get(AI_PROVIDER);
        List<List<String>> transfers = new ArrayList<>();
        if (provider != null) {
            String items = facts.get(AI_TRANSFER_ITEMS);
            if (items == null) {
                items = enabled(facts, AI_ALT_TEXT_IMAGES)
                        ? text(PRIVACY + "overseas.ai.items-with-images")
                        : text(PRIVACY + "overseas.ai.items");
            }
            String recipient = facts.get(AI_TRANSFER_RECIPIENT);
            String recipientCell = recipient == null
                    ? placeholder(PRIVACY + "overseas.ai.recipient")
                    : text(PRIVACY + "overseas.ai.recipient-value", recipient, factOrPlaceholder(facts,
                            AI_TRANSFER_CONTACT, PRIVACY + "overseas.ai.contact"));
            String method = facts.get(AI_TRANSFER_METHOD);
            String where = text(PRIVACY + "overseas.ai.where-value", factOrPlaceholder(facts, AI_TRANSFER_COUNTRY,
                    PRIVACY + "overseas.ai.country"), method == null ? text(PRIVACY + "overseas.ai.method") : method);
            transfers.add(List.of(recipientCell, where, items, aiTransferPurpose(facts),
                    factOrPlaceholder(facts, AI_TRANSFER_BASIS, PRIVACY + "overseas.ai.basis"),
                    text(PRIVACY + "overseas.ai.refusal")));
        }
        // 용도마다 한 자리: 답한 행들이 그 자리를 대신한다. "아니요"이면 행을 두지 않는다
        Map<String, String> places = new LinkedHashMap<>();
        places.put("backup", placeholder(PRIVACY + "overseas.backup"));
        places.put("records", placeholder(PRIVACY + "overseas.records"));
        places.put("hosting", placeholder(PRIVACY + "overseas.hosting"));
        places.put("relay", placeholder(PRIVACY + "overseas.relay"));
        places.put("mail", placeholder(PRIVACY + "overseas.mail"));
        places.put("other", placeholder(PRIVACY + "overseas.other"));
        places.forEach((use, place) -> {
            if (!"none".equals(facts.get(ANSWER_OVERSEAS.get(use)))) {
                transfers.add(List.of(place, "", "", "", "", ""));
            }
        });
        boolean transferred = ANSWER_OVERSEAS.values()
                .stream()
                .anyMatch(answer -> "rows".equals(facts.get(answer)));
        if (provider != null || transferred) {
            // 답하지 않았고 AI도 없으면 국외로 이전하는지 모른다: 이전한다고 적지 않고 표의 자리만 둔다
            html.p(text(PRIVACY + "overseas.lead"));
        }
        if (!transfers.isEmpty()) {
            html.table(rowsCaption(OVERSEAS), rowsHeaders(OVERSEAS), transfers);
        }
        if ("rows".equals(facts.get(ANSWER_OVERSEAS.get("hosting")))) {
            html.p(placeholder(PRIVACY + "overseas.hosting-countries"));
        }
        // 정보별 국외 이전 근거: 처리 목적·항목 표에 적은 사람마다, 이전이 닿는 것만 적는다. 사이트를 이용한 사람은 제28조의8 ① 3호다(사이트에 접속한 때부터 이용계약이 있다)
        Set<Subject> subjects = processedSubjects(facts);
        List<String> forms = new ArrayList<>();
        subjects.forEach(subject -> transferBasis(forms, subject, facts));
        if (!forms.isEmpty()) {
            html.p(text(PRIVACY + "overseas.form.lead"))
                    .list(forms.toArray(String[]::new));
            if (facts.containsKey(ANSWER_OVERSEAS_OTHER_BASIS)) {
                html.p(text(PRIVACY + "overseas.form.other-basis"));
            }
        }
        // 사이트를 이용하지 않은 사람의 정보는 계약도 동의도 없다. 없는 근거를 적지 않고 사실만 적는다
        String others = facts.get(ANSWER_OVERSEAS_OTHERS);
        if (others != null) {
            otherPeople(facts, "all".equals(others)).forEach(person -> html.p(text(OTHER_PEOPLE + person)));
            otherPeopleFeatures(facts, "all".equals(others)).forEach(name -> html.p(text(OTHER_PEOPLE + "feature."
                    + others, name)));
        }
        // 제공받는 자 목록의 국외 제공: 제3자 제공임을 밝히고 함께 적는다(작성지침 39쪽). 국가·시기·방법과 거부 방법은 목록에 없어 작성할 자리로 남긴다
        List<PolicyRecipient> abroad = PolicyRecipient.fromDraftValues(facts)
                .stream()
                .filter(PolicyRecipient::overseas)
                .toList();
        if (!abroad.isEmpty()) {
            List<List<String>> rows = new ArrayList<>();
            for (PolicyRecipient recipient : abroad) {
                String contact = recipient.contact();
                String retention = recipient.retention();
                rows.add(List.of(contact == null
                        ? recipient.name()
                        : text(PRIVACY + "overseas.ai.recipient-value", recipient.name(), contact),
                        placeholder(PRIVACY + "overseas.recipient.where", recipient.name()), recipient.items(),
                        retention == null
                                ? recipient.purpose()
                                : text(PRIVACY + "overseas.recipient.purpose", recipient.purpose(), retention),
                        recipientBasis(recipient),
                        placeholder(PRIVACY + "overseas.recipient.refusal", recipient.name())));
            }
            html.p(text(PRIVACY + "overseas.recipient.lead"))
                    .table(text(PRIVACY + "overseas.recipient.caption"), rowsHeaders(OVERSEAS), rows);
        }
        if (overseasNone(facts)) {
            // AI나 국외 제공도 없으면 이전하지 않는다고, 있으면 위에 적은 것 말고는 이전하지 않는다고 적는다
            html.p(text(PRIVACY + (provider == null && abroad.isEmpty() ? "s.overseas-nothing" : "s.overseas-none")));
        }
    }

    /**
     * 답한 행이 들어가는 표의 제목.
     *
     * @param key
     *            그 표의 자리({@link #OTHER_PROCESSING}, {@link #OTHER_TRUSTEES}, 국외 이전의 자리)
     */
    private String rowsCaption(String key) {
        return text(tableOf(key) + "caption");
    }

    /** 답한 행이 들어가는 표의 열 제목(차례대로). */
    private List<String> rowsHeaders(String key) {
        String table = tableOf(key);
        List<String> columns;
        if (key.startsWith(OVERSEAS)) {
            columns = List.of("recipient", "where", "items", "purpose", "basis", "refusal");
        } else {
            columns = switch (key) {
                case OTHER_PROCESSING -> List.of("basis", "purpose", "items", "retention");
                case OTHER_TRUSTEES -> List.of("trustee", "task");
                default -> throw new IllegalArgumentException("표의 행이 아닌 자리입니다: " + key);
            };
        }
        return columns.stream()
                .map(column -> text(table + column))
                .toList();
    }

    private static String tableOf(String key) {
        return PREFIX + (key.startsWith(OVERSEAS) ? OVERSEAS : key.substring(0, key.indexOf("other"))) + "table.";
    }

    /** 국외 이전 표의 이용 목적과 보유 기간. 업체가 입력을 학습에 쓰면 그 목적을 운영 주체가 더 적는다. */
    private String aiTransferPurpose(Map<String, String> facts) {
        String purpose = text(PRIVACY + "overseas.ai.purpose",
                factOrPlaceholder(facts, AI_TRANSFER_RETENTION, PRIVACY + "overseas.ai.retention"));
        if (!aiTrainingUsed(facts)) {
            return purpose;
        }
        String role = facts.get(ANSWER_AI_ROLE);
        if (role == null) {
            return purpose + " " + placeholder(PRIVACY + "overseas.ai.training-purpose");
        }
        return purpose + " " + text(PRIVACY + "overseas.ai.training-purpose." + (THIRD_PARTY.equals(role)
                ? THIRD_PARTY
                : ENTRUSTMENT));
    }

    /** 세션 쿠키의 문구: 이메일 인증 코드(회원 가입, 비회원 댓글)를 쓰는 사이트는 코드를 요청한 브라우저를 확인하는 쓰임도 적는다. */
    private static String sessionCookieKey(Map<String, String> facts) {
        return facts.containsKey(MEMBER_SIGNUP_MODE) || enabled(facts, COMMENT_GUEST)
                ? "auto-collection.session-code"
                : "auto-collection.session";
    }

    private void autoCollection(Html html, Map<String, String> facts) {
        heading(html, "auto-collection");
        List<String> cookies = new ArrayList<>();
        cookies.add(text(PRIVACY + sessionCookieKey(facts)));
        String keepLogin = facts.get(MEMBER_KEEP_LOGIN);
        if (keepLogin != null && !OFF.contains(keepLogin)) {
            cookies.add(text(PRIVACY + "auto-collection.keep-login", keepLoginPeriod(keepLogin)));
        }
        // 방문 통계는 켠 사이트에만 적는다(기본은 꺼짐): 쓰지 않는 도구를 적지 않는다
        if (enabled(facts, ANALYTICS_CLOUDFLARE)) {
            cookies.add(text(PRIVACY + "auto-collection.analytics"));
        }
        html.p(text(PRIVACY + "auto-collection.1"))
                .list(cookies.toArray(String[]::new))
                .p(text(PRIVACY + "auto-collection.2"));
    }

    private void rights(Html html, Map<String, String> facts) {
        rightsParagraphs(html, facts);
        // 열람 요구에 답변할 때 넣는 안내 문구: 넣기로 했으면 그 글을, 정하지 않았으면 작성할 자리를 둔다
        String notice = facts.getOrDefault(RETENTION_ACCESS_RESPONSE_NOTICE, "UNDECIDED");
        if ("INCLUDE".equals(notice)) {
            String text = facts.get(RETENTION_ACCESS_RESPONSE_NOTICE_TEXT);
            // 답변에 넣는 글은 "이 응답"처럼 답변을 가리킨다: 처리방침에는 처리방침용 문장을 쓰고, 운영 주체가 고친 글은 답변에 넣는 안내라고 밝혀 옮긴다
            html.p(text == null || text.isBlank()
                    ? text(PRIVACY + "rights.restricted")
                    : text(PRIVACY + "rights.restricted-custom", text));
        } else if (!"OMIT".equals(notice)) {
            html.p(placeholder(PRIVACY + "rights.restricted-undecided"));
        }
        usageNotice(html, facts);
    }

    /**
     * 이용·제공 내역 통지와 그 거부 방법: 통지 대상인 사이트만. 거부는 시행령 제15조의3 ② 1호의 제외 사유이고 방법은 법에 정해져 있지 않으므로 받는 길을 모두 적는다. 회원 모듈이 있으면 내 정보와
     * 통지 메일의 링크를, 언제나 전화·서면 등으로 처리자에게 요청하는 길을 적는다.
     */
    private void usageNotice(Html html, Map<String, String> facts) {
        if (!"target".equals(facts.get(PRIVACY_USAGE_NOTICE))) {
            return;
        }
        html.p(text(PRIVACY + "rights.usage-notice", period(ComplianceDefaults.USAGE_NOTICE_INTERVAL.toString())));
        List<String> ways = new ArrayList<>();
        if (enabled(facts, MODULE_MEMBER)) {
            ways.add(text(PRIVACY + "rights.usage-notice.me"));
            ways.add(text(PRIVACY + "rights.usage-notice.link"));
        }
        ways.add(text(PRIVACY + "rights.usage-notice.request"));
        html.list(ways.toArray(String[]::new));
    }

    /**
     * 권리와 행사 방법(작성지침 66~67쪽 예시): 만 14세 미만의 권리 행사, 행사 방법(시행령 제41조 ②), 대리인, 제한(법 제35조 ④·제36조 ① 단서·제37조 ②), 본인 확인, 접수 부서와
     * 10일의 기한(시행령 제41조 ④·⑤, 제43조 ③, 제44조 ②), 이의 제기(법 제38조 ⑤).
     */
    private void rightsParagraphs(Html html, Map<String, String> facts) {
        heading(html, "rights");
        // 홈페이지 요구 화면은 코어가 모든 사이트에 둔다(시행령 제41조 ② 2호·3호)
        String ways = text(PRIVACY + "rights.2") + " " + text(PRIVACY + "rights.online");
        if (enabled(facts, MODULE_MEMBER)) {
            ways = ways + " " + text(PRIVACY + "rights.member");
        }
        html.p(text(PRIVACY + "rights.1"))
                .p(text(PRIVACY + "rights.under-14"))
                .p(ways)
                .p(text(PRIVACY + "rights.3"))
                .p(text(PRIVACY + "rights.4"));
        SalesPrivacy sales = sales(facts);
        if (sales != null) {
            html.p(sales.rights());
        }
        html.p(text(PRIVACY + "rights.5"))
                .p(accessRequestParagraph(facts))
                .p(text(PRIVACY + "rights.7"));
    }

    private void ai(Html html, Map<String, String> facts) {
        heading(html, "ai");
        html.p(text(PRIVACY + "ai.lead"));
        List<String> uses = new ArrayList<>();
        if (enabled(facts, AI_VISITOR)) {
            uses.add(text(PRIVACY + "ai.visitor"));
        }
        List<String> adminWork = adminAiWork(facts);
        if (!adminWork.isEmpty()) {
            uses.add(text(PRIVACY + "ai.admin", String.join(", ", adminWork)));
        }
        if (enabled(facts, AI_ALT_TEXT_IMAGES)) {
            uses.add(text(PRIVACY + "ai.images"));
        }
        if (!uses.isEmpty()) {
            html.list(uses.toArray(String[]::new));
        }
        html.p(text(PRIVACY + "ai.storage"))
                .p(text(PRIVACY + "ai.caution"));
        aiTraining(html, facts);
        String role = aiTrainingUsed(facts) ? facts.getOrDefault(ANSWER_AI_ROLE, "") : ENTRUSTMENT;
        html.p(text(switch (role) {
            case ENTRUSTMENT -> PRIVACY + "ai.transfer";
            case THIRD_PARTY -> PRIVACY + "ai.transfer-third-party";
            default -> PRIVACY + "ai.transfer-training";
        }));
    }

    /** 관리자가 AI를 쓰는 일: 켠 관리자 챗봇과 작업의 이름. 사전에 없는 작업(사이트가 더한 것)은 한 번만 묶어 적는다. */
    private List<String> adminAiWork(Map<String, String> facts) {
        List<String> work = new ArrayList<>();
        if (enabled(facts, AI_ADMIN)) {
            work.add(text(PRIVACY + "ai.task.assistant"));
        }
        boolean other = false;
        for (String task : facts.getOrDefault(AI_TASKS, "")
                .split(",", -1)) {
            String name = task.strip();
            if (name.isEmpty()) {
                continue;
            }
            String label = optionalText(PRIVACY + "ai.task." + name);
            if (label == null || "other".equals(name) || "assistant".equals(name)) {
                other = true;
            } else {
                work.add(label);
            }
        }
        if (other) {
            work.add(text(PRIVACY + "ai.task.other"));
        }
        return work;
    }

    /**
     * 학습 활용과 입력 보존 기간(작성지침 부록 1의 기재 고려사항). 사이트가 적은 사실로 문장을 고르고, 없으면 작성할 자리를 남긴다.
     */
    private void aiTraining(Html html, Map<String, String> facts) {
        String training = facts.get(AI_TRANSFER_TRAINING);
        if (training == null) {
            html.p(text(PRIVACY + "ai.training", placeholder(PRIVACY + "ai.provider-terms")));
            return;
        }
        html.p(text("used".equals(training) ? PRIVACY + "ai.training.used" : PRIVACY + "ai.training.not-used"));
        String note = facts.get(AI_TRANSFER_TRAINING_NOTE);
        if (note != null) {
            html.p(text(PRIVACY + "ai.training.note", note));
        }
        html.p(text(PRIVACY + "ai.retention", factOrPlaceholder(facts, AI_TRANSFER_RETENTION,
                PRIVACY + "overseas.ai.retention")));
    }

    /**
     * 작성할 자리의 설명에서 AI 업체를 가리키는 말. 사이트가 적은 법인 이름이 있으면 괄호로 붙인다. 설정의 공급자 이름({@code anthropic} 등)은 읽는 사람이 모르는 값이라 적지 않는다.
     */
    private String aiCompany(Map<String, String> facts) {
        String recipient = facts.get(AI_TRANSFER_RECIPIENT);
        return recipient == null
                ? text(PRIVACY + "entrustment.ai.company")
                : text(PRIVACY + "entrustment.ai.company-named", recipient);
    }

    /** 위탁·국외 이전 표의 AI 공급자 이름: 사이트가 적은 값, 없으면 작성할 자리. */
    private String aiRecipient(Map<String, String> facts) {
        String recipient = facts.get(AI_TRANSFER_RECIPIENT);
        return recipient == null ? placeholder(PRIVACY + "entrustment.ai.trustee") : recipient;
    }

    /** 사실이 있으면 그 값, 없으면 작성할 자리. */
    private String factOrPlaceholder(Map<String, String> facts, String fact, String placeholderKey) {
        String value = facts.get(fact);
        return value == null ? placeholder(placeholderKey) : value;
    }

    // ---- 아동용 개인정보 안내 ----

    private void childSection(Html html, String key, Map<String, String> facts) {
        if (!key.equals("intro")) {
            html.h2(text(CHILD + key + ".title"));
        }
        switch (key) {
            case "intro" -> html.p(text(CHILD + "intro.1"))
                    .p(text(CHILD + "intro.2"))
                    .link(text(CHILD + "intro.3"), PolicyPublicPages.PATH, text(CHILD + "intro.privacy-link"));
            case "purpose" -> childPurpose(html, facts);
            case "items" -> childItems(html, facts);
            case "retention" -> childRetention(html, facts);
            case "destruction" -> {
                String backup = facts.get(RetentionChoices.FACT_BACKUP_DAYS);
                html.p(text(CHILD + "destruction.1"));
                // 백업이 없으면(0) 그 문장을 넣지 않는다
                if (!"0".equals(backup)) {
                    html.p(text(CHILD + "destruction.2", backup == null
                            ? placeholder(CHILD + "destruction.backup",
                                    period(ComplianceDefaults.BACKUP_RETENTION_MAX.toString()))
                            : text(CHILD + "destruction.backup-days", backupPeriod(backup))));
                }
                html.p(text(CHILD + "destruction.2-replay", replayPeriod(facts)))
                        .p(text(CHILD + "destruction.3"))
                        .p(text(CHILD + "destruction.4"));
            }
            case "sharing" -> childSharing(html, facts);
            case "overseas" -> childOverseas(html, facts);
            case "safety" -> html.p(text(CHILD + "safety.lead"))
                    .list(text(CHILD + "safety.people"), text(CHILD + "safety.encryption"),
                            text(CHILD + "safety.records"), text(CHILD + "safety.physical"));
            case "auto-collection" -> {
                List<String> cookies = new ArrayList<>();
                cookies.add(text(CHILD + sessionCookieKey(facts)));
                String keepLogin = facts.get(MEMBER_KEEP_LOGIN);
                if (keepLogin != null && !OFF.contains(keepLogin)) {
                    cookies.add(text(CHILD + "auto-collection.keep-login", keepLoginPeriod(keepLogin)));
                }
                if (enabled(facts, ANALYTICS_CLOUDFLARE)) {
                    cookies.add(text(CHILD + "auto-collection.analytics"));
                }
                html.p(text(CHILD + "auto-collection.1"))
                        .list(cookies.toArray(String[]::new))
                        .p(text(CHILD + "auto-collection.2"));
            }
            case "rights" -> {
                html.p(text(CHILD + "rights.1"))
                        .p(text(CHILD + "rights.2"));
                if (enabled(facts, MODULE_MEMBER)) {
                    html.p(text(CHILD + "rights.member"));
                }
                if (childrenAllowed(facts)) {
                    // 만 14세 뒤 본인의 권리 행사
                    html.p(text(CHILD + "rights.turned-14"));
                }
                html.p(text(CHILD + "rights.online"));
                html.p(text(CHILD + "rights.3", childRequestPlace(facts)));
            }
            case "help" -> html.p(text(CHILD + "help.1", childHelpContact(facts)))
                    .p(text(CHILD + "help.2"))
                    // 기관 연락처는 처리방침의 권익침해 구제방법과 같은 글이다(연 2회 점검 때 한곳만 본다)
                    .list(text(PRIVACY + "remedy.kopico"), text(PRIVACY + "remedy.kisa"),
                            text(PRIVACY + "remedy.police"));
            default -> throw new IllegalStateException("모르는 아동용 안내 항목: " + key);
        }
    }

    private void childPurpose(Html html, Map<String, String> facts) {
        List<String> uses = new ArrayList<>();
        if (enabled(facts, MODULE_MEMBER)) {
            uses.add(text(CHILD + "purpose.member"));
            uses.add(text(CHILD + "purpose.member-history"));
            List<MemberConsent> consents = memberConsents(facts);
            if (!consents.isEmpty()) {
                uses.add(text(CHILD + "purpose.member-consent", consents.stream()
                        .map(MemberConsent::name)
                        .collect(Collectors.joining(", "))));
            }
        }
        if (childrenAllowed(facts)) {
            uses.add(text(CHILD + "purpose.guardian"));
        }
        if (!personalDataForms(facts).isEmpty()) {
            uses.add(text(CHILD + "purpose.form"));
        }
        uses.addAll(childProcessings(facts, SiteProcessingFacts.CHILD_PURPOSE, SiteProcessingFacts.PURPOSE));
        if (enabled(facts, MEMBER_ILLEGAL_FILMING_REPORTER)) {
            uses.add(text(CHILD + "purpose.illegal-filming"));
        }
        if (enabled(facts, MEMBER_RIGHTS_EMAIL)) {
            uses.add(text(CHILD + "purpose.rights-report"));
        }
        if (enabled(facts, COMMENT_GUEST) || enabled(facts, COMMENT_MEMBER)) {
            uses.add(text(CHILD + "purpose.comment"));
        }
        if (facts.containsKey(REPORT_RECORDS)) {
            uses.add(text(CHILD + "purpose.report"));
        }
        if (enabled(facts, AI_VISITOR)) {
            // 아동이 대화형 서비스에 자기 정보를 쓰지 않게 알린다(아동·청소년 개인정보 보호 안내서(2024.12.) 3-3)
            uses.add(text(CHILD + "purpose.ai") + " " + text(CHILD + "purpose.ai-caution"));
        }
        uses.add(text(CHILD + "purpose.access-log"));
        html.p(text(CHILD + "purpose.lead"))
                .list(uses.toArray(String[]::new))
                .p(placeholder(CHILD + "purpose.other"));
    }

    private void childItems(Html html, Map<String, String> facts) {
        List<String> items = new ArrayList<>();
        if (enabled(facts, MODULE_MEMBER)) {
            String member = text(CHILD + "items.member", text(CHILD + "items.member-required"));
            String extra = childExtensionItems(facts);
            items.add(extra.isEmpty() ? member : member + ". " + extra);
            // 처리방침의 회원 행과 같은 항목을 쉬운 말로: 로그인 접속 정보, 로그인 유지 기기, 올린 파일
            items.add(text(CHILD + "items.login"));
            items.add(text(CHILD + "items.member-history"));
            memberConsents(facts).forEach(consent -> items.add(text(CHILD + "items.member-consent", consent.name(),
                    consent.data())));
            String keepLogin = facts.get(MEMBER_KEEP_LOGIN);
            if (keepLogin != null && !OFF.contains(keepLogin)) {
                items.add(text(CHILD + "items.keep-login"));
            }
            if (enabled(facts, MEMBER_UPLOAD)) {
                items.add(text(CHILD + "items.upload"));
            }
        }
        if (childrenAllowed(facts)) {
            items.add(text(CHILD + "items.guardian"));
        }
        if (!personalDataForms(facts).isEmpty()) {
            items.add(text(CHILD + "items.form"));
        }
        items.addAll(childProcessings(facts, SiteProcessingFacts.CHILD_ITEMS, SiteProcessingFacts.ITEMS));
        if (enabled(facts, MEMBER_ILLEGAL_FILMING_REPORTER)) {
            items.add(text(CHILD + "items.illegal-filming"));
        }
        if (enabled(facts, MEMBER_RIGHTS_EMAIL)) {
            items.add(text(CHILD + "items.rights-report"));
        }
        if (enabled(facts, COMMENT_GUEST)) {
            items.add(text(CHILD + "items.comment-guest"));
        }
        if (enabled(facts, COMMENT_GUEST) || enabled(facts, COMMENT_MEMBER)) {
            items.add(text(CHILD + "items.comment"));
        }
        if (facts.containsKey(REPORT_RECORDS)) {
            items.add(text(CHILD + "items.report"));
        }
        items.add(text(CHILD + "items.access-log"));
        items.add(text(CHILD + "items.ip-block"));
        html.p(text(CHILD + "items.lead"))
                .list(items.toArray(String[]::new));
    }

    private void childRetention(Html html, Map<String, String> facts) {
        List<String> periods = new ArrayList<>();
        if (enabled(facts, MODULE_MEMBER)) {
            String dormant = facts.get(MEMBER_DORMANT_PURGE);
            periods.add(dormant == null || OFF.contains(dormant)
                    ? text(CHILD + "retention.member")
                    : text(CHILD + "retention.member-dormant", period(dormant)));
            String loginIp = retentionOf(facts.get(MEMBER_LOGIN_IP_RETENTION));
            if (loginIp != null) {
                periods.add(text(CHILD + "retention.login", loginIp));
            }
            periods.add(text(CHILD + "retention.member-history",
                    period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString())));
            if (!memberConsents(facts).isEmpty()) {
                periods.add(text(CHILD + "retention.member-consent"));
            }
            String keepLogin = facts.get(MEMBER_KEEP_LOGIN);
            if (keepLogin != null && !OFF.contains(keepLogin)) {
                periods.add(text(CHILD + "retention.keep-login", keepLoginPeriod(keepLogin)));
            }
            if (enabled(facts, MEMBER_UPLOAD)) {
                periods.add(text(CHILD + "retention.upload",
                        period(FileSettings.TEMPORARY_RETENTION.toString())));
            }
        }
        if (childrenAllowed(facts)) {
            String[] guardian = facts.getOrDefault(MEMBER_UNDER_14_GUARDIAN, "")
                    .split(";", 2);
            String deadline = guardian.length > 1 ? retentionOf(guardian[1]) : null;
            periods.add(
                    text(CHILD + "retention.guardian",
                            deadline == null ? period(DEFAULT_GUARDIAN_REQUIRED) : deadline));
        }
        for (String form : personalDataForms(facts)) {
            String retention = facts.get(FORM_PREFIX + form + ".retention");
            String name = formName(form, facts);
            periods.add(text(CHILD + "retention.form", name,
                    retention == null
                            ? placeholder(PRIVACY + "processing.form.retention", name)
                            : text(CHILD + "retention.form-period", period(retention))));
        }
        periods.addAll(childProcessings(facts, SiteProcessingFacts.CHILD_RETENTION, SiteProcessingFacts.RETENTION));
        if (enabled(facts, MEMBER_ILLEGAL_FILMING_REPORTER)) {
            String retention = retentionOf(facts.get(MEMBER_ILLEGAL_FILMING_REPORTER));
            periods.add(text(CHILD + "retention.illegal-filming",
                    retention == null ? period(ILLEGAL_FILMING_REPORTER_RETENTION.toString()) : retention));
        }
        if (enabled(facts, MEMBER_RIGHTS_EMAIL)) {
            String retention = retentionOf(facts.get(MEMBER_RIGHTS_EMAIL));
            periods.add(text(CHILD + "retention.rights-report", retention == null
                    ? placeholder(PRIVACY + "processing.rights-report.retention")
                    : retention));
        }
        if (enabled(facts, COMMENT_GUEST)) {
            periods.add(text(CHILD + "retention.comment-guest"));
        }
        String ipHash = retentionOf(facts.get(COMMENT_IP_HASH_RETENTION));
        // 기간을 읽을 수 없으면 줄을 빼지 않고 처리방침처럼 작성할 자리로 둔다("어떤 정보를 받나요?"와 짝이 맞게)
        if (enabled(facts, COMMENT_GUEST) || enabled(facts, COMMENT_MEMBER)) {
            periods.add(ipHash == null
                    ? placeholder(CHILD + "retention.comment-blank")
                    : text(CHILD + "retention.comment", ipHash));
        }
        String reports = facts.get(REPORT_RECORDS);
        if (reports != null) {
            String[] parts = reports.split(";", 2);
            String records = retentionOf(parts[0]);
            String reporterIp = parts.length > 1 ? retentionOf(parts[1]) : null;
            periods.add(records == null || reporterIp == null
                    ? placeholder(CHILD + "retention.report-blank")
                    : text(CHILD + "retention.report", records, reporterIp));
        }
        periods.add(text(CHILD + "retention.access-log", accessLogDays(facts)));
        periods.add(text(CHILD + "retention.ip-block", period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString())));
        html.p(text(CHILD + "retention.lead"))
                .list(periods.toArray(String[]::new));
    }

    /** 주기와 맡기기. 처리방침의 제3자 제공·위탁과 같은 사실로 고른다(심의 요청 제공, AI 업체의 학습). AI 도우미 줄은 아동이 쓰는 방문자 AI가 있을 때만 둔다. */
    private void childSharing(Html html, Map<String, String> facts) {
        boolean kcsc = "kcsc".equals(facts.get(MEMBER_REVIEW_PROVISION));
        List<PolicyRecipient> recipients = PolicyRecipient.fromDraftValues(facts);
        html.p(text(kcsc || !recipients.isEmpty() ? CHILD + "sharing.none-except" : CHILD + "sharing.none"));
        if (kcsc) {
            html.p(text(CHILD + "sharing.illegal-filming"));
        }
        // 제공받는 자 목록을 쉬운 말 초안으로 미리 채운다. 쉬운 말은 관리자가 고친다
        if (!recipients.isEmpty()) {
            html.list(recipients.stream()
                    .map(recipient -> text(CHILD + "sharing.recipient", recipient.name(), recipient.purpose()))
                    .toArray(String[]::new));
        }
        List<String> trustees = new ArrayList<>();
        String provider = facts.get(AI_PROVIDER);
        boolean visitorAi = provider != null && enabled(facts, AI_VISITOR);
        if (visitorAi) {
            // AI 학습 활용이 제3자 제공이면 그 사실을 쉬운 말로 알린다. 처리방침과 같은 공유 질문의 답이다
            if (aiTrainingUsed(facts)) {
                String role = facts.get(ANSWER_AI_ROLE);
                if (role == null) {
                    html.p(placeholder(CHILD + "sharing.ai-training"));
                } else if (THIRD_PARTY.equals(role)) {
                    html.p(text(CHILD + "sharing.ai-provided", aiRecipient(facts)));
                }
            }
            trustees.add(text(CHILD + "sharing.ai", aiRecipient(facts)));
        }
        trustees.add(placeholder(CHILD + "sharing.trustees"));
        html.p(text(CHILD + "sharing.entrustment"))
                .list(trustees.toArray(String[]::new));
    }

    /**
     * 다른 나라로 가는 정보. 방문자 AI가 있으면 아동이 입력한 글이 간다고 적고, 관리자만 AI를 쓰면 아동의 정보가 가는지는 운영 주체가 확인해 적는다(관리자가 무엇을 넣는지 KASL이 모른다).
     */
    private void childOverseas(Html html, Map<String, String> facts) {
        String provider = facts.get(AI_PROVIDER);
        if (provider == null) {
            html.p(placeholder(CHILD + "overseas.other"));
            return;
        }
        if (!enabled(facts, AI_VISITOR)) {
            html.p(placeholder(CHILD + "overseas.admin-ai"))
                    .p(placeholder(CHILD + "overseas.other"));
            return;
        }
        String recipient = facts.get(AI_TRANSFER_RECIPIENT);
        String country = facts.get(AI_TRANSFER_COUNTRY);
        String where = recipient == null || country == null
                ? placeholder(CHILD + "overseas.ai-where")
                : text(CHILD + "overseas.ai-where-value", country, recipient);
        html.p(text(CHILD + "overseas.ai", where))
                .p(placeholder(CHILD + "overseas.other-ai"));
    }

    // ---- 내부 관리계획 ----

    /**
     * 그 호의 KASL 문장(사이트가 답하지 않아도 늘 있는 문장). 도우미의 미리보기가 그 호 전체를 읽게 함께 보인다. 작성할 자리는 글({@code [작성 필요: …]})로 남는다.
     *
     * @param number
     *            호(1~18)
     * @param facts
     *            지금의 사실과 사이트 설정의 값
     */
    public List<String> planFixedLines(int number, Map<String, String> facts) {
        if (number < 1 || number > PLAN_SECTIONS) {
            return List.of();
        }
        return planLines(number, facts.containsKey(AI_PROVIDER), facts).stream()
                .map(PolicyTemplates::unmark)
                .toList();
    }

    private void plan(Html html, Map<String, String> facts) {
        html.p(text(PLAN + "intro.1"))
                .p(text(PLAN + "intro.2"))
                .p(text(PLAN + "intro.3"))
                .p(text(PLAN + "intro.4"));
        boolean ai = facts.containsKey(AI_PROVIDER);
        SalesPrivacy sales = sales(facts);
        for (int number = 1; number <= PLAN_SECTIONS; number++) {
            String key = PLAN + number + ".";
            html.h2(text(PLAN + "heading", number, text(key + "title")));
            boolean trusteesListed = number == 16 && !planWithoutTrustees(facts);
            if (number != 16 || trusteesListed) {
                for (String line : planLines(number, ai, facts)) {
                    html.p(line);
                }
            }
            if (sales != null && number != 16) {
                for (String line : sales.planLines(number)) {
                    html.p(line);
                }
            }
            for (String blank : planBlanks(number, facts)) {
                html.p(blank);
            }
            if (number == 16) {
                if (trusteesListed) {
                    planTrustees(html, facts);
                }
                if (sales != null) {
                    for (String line : sales.planLines(number)) {
                        html.p(line);
                    }
                }
            }
            // 운영을 맡긴 사이트의 문장(1·3·6·7·8·14·16호)은 그 호의 생성기가 도우미의 칸으로 만든다
        }
    }

    /**
     * 수탁자가 하나도 없다고 답했는지(그 밖의 수탁자 없음, 운영을 맡기지 않음, 시스템이 아는 수탁자 없음). 16호는 도우미의 "해당 없음" 문장만 쓰고, 수탁자 목록과 재위탁 문장을 두지 않는다. 답하지
     * 않은 질문이 있으면 아니다.
     */
    private static boolean planWithoutTrustees(Map<String, String> facts) {
        return "none".equals(facts.get(ANSWER_TRUSTEES)) && "none".equals(facts.get(ANSWER_PLAN_AGENCY))
                && !factTrustees(facts, facts.get(ANSWER_AI_ROLE), facts.get(ANSWER_IDENTITY_TRUSTEE), facts.get(
                        SalesPrivacy.ANSWER_PAYMENT_AGENT));
    }

    /**
     * 내부 관리계획 16호의 관리·감독 대상: 처리방침의 위탁 항목과 같은 수탁자(공유 질문). 그 밖의 수탁자와 재수탁자는 도우미의 답으로 채우고, AI 서비스 제공 업체는 AI 학습 활용의 답에 따라 감독
     * 대상인지를 적는다(제3자 제공이면 수탁자가 아니다).
     */
    private void planTrustees(Html html, Map<String, String> facts) {
        String key = PLAN + "16.";
        // 시스템이 아는 수탁자(본인확인, AI, 결제대행)는 아래에 따로 적는다. 그런 업체가 있을 때만 도우미에 적은 업체를 "그 밖의 수탁자"라고 한다
        boolean others = factTrustees(facts, facts.get(ANSWER_AI_ROLE), facts.get(ANSWER_IDENTITY_TRUSTEE), facts.get(
                SalesPrivacy.ANSWER_PAYMENT_AGENT));
        html.p(text(key + (others ? "trustees-line-others" : "trustees-line"), placeholder(key + "trustees")))
                .p(text(key + "subcontract-rule"))
                .p(text(key + "subcontract-line", placeholder(key + "subcontract")));
        planIdentityTrustee(html, key, facts);
        String provider = facts.get(AI_PROVIDER);
        if (provider == null) {
            return;
        }
        String recipient = aiRecipient(facts);
        String role = aiTrainingUsed(facts) ? facts.get(ANSWER_AI_ROLE) : ENTRUSTMENT;
        if (role == null) {
            html.p(placeholder(key + "ai-training", aiCompany(facts)));
        } else {
            html.p(text(key + "ai-" + (THIRD_PARTY.equals(role) ? THIRD_PARTY : ENTRUSTMENT), recipient));
        }
    }

    /** 16호의 본인확인 업체: 처리방침의 위탁 표에 적는다고 답했으면 그 법인 이름을 적는다. 답하지 않았으면(처리방침의 도우미가 묻는다) 처리방침에 적었을 때를 말하는 문장이다. */
    private void planIdentityTrustee(Html html, String key, Map<String, String> facts) {
        String role = facts.get(ANSWER_IDENTITY_TRUSTEE);
        if (identityProviders(facts).isEmpty() || "not-trustee".equals(role)) {
            return;
        }
        String name = facts.get(ANSWER_IDENTITY_TRUSTEE + ".text");
        html.p(role == null || name == null
                ? text(key + "identity-undecided")
                : text(key + "identity", name));
    }

    /**
     * 호마다 KASL이 채우는 문장. 사이트가 바꿀 수 있는 값(장기 미사용 안내, 권한 점검 간격, 관리자 비활동 만료)은 사실에 실린 실제 설정값을 쓰고, 사실이 없으면 기본값을 쓴다. 바꿀 수 없는 값은
     * {@link ComplianceDefaults}에서 온다.
     */
    private List<String> planLines(int number, boolean ai, Map<String, String> facts) {
        String key = PLAN + number + ".";
        // 서버·배포의 일(서버 백신, 백업, 배포 때의 취약점 검사, 서버가 있는 곳)은 권장 인프라를 쓰는지에 달려 있고 앱은 그것을 모른다.
        // 그래서 앱이 강제하는 것만 KASL 문장으로 두고 나머지는 칸으로 둔다
        return switch (number) {
            case 2 -> planOfficer(key, facts);
            case 13 -> planDestruction(key, facts);
            case 3, 7, 9, 12, 16 -> List.of(text(key + "kasl"));
            case 4 -> List.of(text(key + "kasl",
                    period(facts.getOrDefault(REVIEW_DORMANT_ACCOUNT_NOTICE,
                            Period.ofDays(ReviewSettings.DORMANT_DAYS_RECOMMENDED)
                                    .toString())),
                    period(facts.getOrDefault(REVIEW_ACCOUNT_MAX_INTERVAL,
                            ReviewSettings.ACCOUNT_REVIEW_MAX_INTERVAL_RECOMMENDED.toString()))));
            case 5 -> List.of(text(key + "kasl", period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString()),
                    SecurityBaseline.LOGIN_FAILURE_LIMIT, period(SecurityBaseline.LOGIN_LOCK_DURATION.toString())));
            case 6 -> List.of(text(key + "kasl", period(facts.getOrDefault(AUTH_ADMIN_IDLE_TIMEOUT,
                    SecurityBaseline.SESSION_IDLE_TIMEOUT.toString()))));
            case 8 -> List.of(text(key + "kasl", period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString()),
                    period(ComplianceDefaults.ACCESS_REVIEW_INTERVAL.toString())), text(key + "kasl-review"));
            case 10 -> ai ? List.of(text(key + "kasl-ai")) : List.of();
            case 14 -> List.of(text(key + "kasl",
                    period(ComplianceDefaults.PERSONAL_DATA_BREACH_NOTICE_DEADLINE.toString()),
                    period(ComplianceDefaults.PERSONAL_DATA_BREACH_REPORT_DEADLINE.toString())));
            case 15 -> ai ? List.of(text(key + "kasl-ai")) : List.of();
            case 17 -> List.of(text(key + "kasl", period(ComplianceDefaults.INTERNAL_PLAN_REVIEW_INTERVAL.toString())));
            default -> List.of();
        };
    }

    /**
     * 호마다 고객사가 쓰는 칸. 4호의 교육은 고시 제4조 ②의 세 요소로 나눈다.
     */
    private List<String> planBlanks(int number, Map<String, String> facts) {
        String key = PLAN + number + ".";
        String backup = facts.get(RetentionChoices.FACT_BACKUP_DAYS);
        return switch (number) {
            // 보호책임자의 성명을 사이트 설정에서 채웠으면 지정 근거만 남긴다
            case 2 -> List.of(placeholder(facts.containsKey(PolicyContacts.DRAFT_OFFICER_NAME)
                    ? key + "blank-designation"
                    : key + "blank"));
            case 13 -> backup == null
                    ? List.of(placeholder(key + "blank"))
                    : List.of(placeholder(key + "blank-media"));
            case 4 -> List.of(placeholder(key + "blank-purpose"), placeholder(key + "blank-content"),
                    placeholder(key + "blank-schedule"));
            case 17 -> List.of();
            default -> List.of(placeholder(key + "blank"));
        };
    }

    // ---- 사이트 설정의 공용 값 ----

    /**
     * 처리방침의 보호책임자 항목. 적은 값만 잇는다: 성명이 있으면 보호책임자 줄, 부서 이름이 있으면 담당부서 줄. 둘 다 없으면 법정 최소(법 제30조 ① 6호)가 빠진 것이라 한 칸의 작성할 자리로
     * 남긴다. 성명이나 부서는 있는데 전화번호와 이메일이 모두 없으면 연락처 자리를 남긴다. 권장 값(직위, 성명과 부서 둘 다, 전화번호와 이메일 둘 다)이 비면 작성할 자리 없이 그 값만 빠진다.
     */
    private void officer(Html html, Map<String, String> facts) {
        heading(html, "officer");
        String name = facts.get(PolicyContacts.DRAFT_OFFICER_NAME);
        String departmentName = facts.get(PolicyContacts.DRAFT_OFFICER_DEPARTMENT);
        boolean named = name != null;
        boolean department = departmentName != null;
        String contacts = officerContacts(facts);
        List<String> lines = new ArrayList<>();
        if (name != null) {
            String title = facts.get(PolicyContacts.DRAFT_OFFICER_TITLE);
            String person = title == null ? name : text(PRIVACY + "officer.name-title", name, title);
            lines.add(text(PRIVACY + "officer.officer", person + ", " + contacts));
        }
        if (departmentName != null) {
            lines.add(text(PRIVACY + "officer.department", departmentName + ", " + contacts));
        }
        if (lines.isEmpty()) {
            lines.add(text(PRIVACY + "officer.officer", placeholder(PRIVACY + "officer.officer-blank")));
        }
        String who;
        if (named && department) {
            who = text(PRIVACY + "officer.2.both");
        } else if (department) {
            who = text(PRIVACY + "officer.2.department");
        } else if (named) {
            who = text(PRIVACY + "officer.2.officer");
        } else {
            who = text(PRIVACY + "officer.2.both");
        }
        html.p(text(!named && department ? PRIVACY + "officer.1-department" : PRIVACY + "officer.1"))
                .list(lines.toArray(String[]::new))
                .p(text(PRIVACY + "officer.2", who));
    }

    /** 보호책임자의 연락처: 적은 것만 "전화번호 …, 이메일 …"로. 둘 다 없으면 법정 최소가 빠진 것이라 작성할 자리. */
    private String officerContacts(Map<String, String> facts) {
        List<String> parts = new ArrayList<>();
        String phone = facts.get(PolicyContacts.DRAFT_OFFICER_PHONE);
        String email = facts.get(PolicyContacts.DRAFT_OFFICER_EMAIL);
        if (phone != null) {
            parts.add(text(PRIVACY + "contact.phone-value", phone));
        }
        if (email != null) {
            parts.add(text(PRIVACY + "contact.email-value", email));
        }
        return parts.isEmpty() ? placeholder(PRIVACY + "contact.officer-contact") : String.join(", ", parts);
    }

    /**
     * 처리방침의 권리 행사 ⑥: 열람 청구 접수 부서를 적었으면 그 부서(연락처를 적었으면 함께), 없으면 보호책임자 항목의 연락처에서 받는다는 문장. 어느 쪽이든 표준 개인정보 보호지침 제19조 16호의
     * 기재 사항이 들어간다 (작성지침 65쪽).
     */
    private String accessRequestParagraph(Map<String, String> facts) {
        String department = accessDepartment(facts);
        return department == null ? text(PRIVACY + "rights.6-officer") : text(PRIVACY + "rights.6", department);
    }

    /** 열람 청구 접수 부서: 부서 이름(연락처를 적었으면 "이름(연락처)"). 부서 이름이 없으면 {@code null}. */
    private @Nullable String accessDepartment(Map<String, String> facts) {
        String department = facts.get(PolicyContacts.DRAFT_ACCESS_DEPARTMENT);
        if (department == null) {
            return null;
        }
        String contact = facts.get(PolicyContacts.DRAFT_ACCESS_CONTACT);
        return contact == null ? department : text(PRIVACY + "rights.department-value", department, contact);
    }

    /** 아동용 안내의 요청하는 곳: 열람 청구 접수 부서, 없으면 보호책임자의 연락처. */
    private String childRequestPlace(Map<String, String> facts) {
        String department = accessDepartment(facts);
        return department == null ? childHelpContact(facts) : department;
    }

    /** 아동용 안내의 물어볼 곳: 보호책임자의 전화번호와 이메일 가운데 적은 것. 둘 다 없으면 한 칸으로 남긴다. */
    private String childHelpContact(Map<String, String> facts) {
        List<String> parts = new ArrayList<>();
        String phone = facts.get(PolicyContacts.DRAFT_OFFICER_PHONE);
        String email = facts.get(PolicyContacts.DRAFT_OFFICER_EMAIL);
        if (phone != null) {
            parts.add(text(CHILD + "help.phone", phone));
        }
        if (email != null) {
            parts.add(text(CHILD + "help.email", email));
        }
        return parts.isEmpty() ? placeholder(CHILD + "help.contact") : String.join(", ", parts);
    }

    /** 내부 관리계획 2호: 지정 근거와, 사이트 설정에 성명이 있으면 그 사람. 직위는 적었을 때만 붙인다. */
    private List<String> planOfficer(String key, Map<String, String> facts) {
        List<String> lines = new ArrayList<>();
        // 소상공인이라 따로 지정하지 않는다고 답했으면 "지정한다"고 쓰지 않는다. 대표자가 보호책임자가 된다는 문장은 도우미의 답이 넣는다
        lines.add(text(key + ("small-business".equals(facts.get(ANSWER_PLAN_OFFICER)) ? "kasl-undesignated" : "kasl")));
        String name = facts.get(PolicyContacts.DRAFT_OFFICER_NAME);
        if (name != null) {
            String title = facts.get(PolicyContacts.DRAFT_OFFICER_TITLE);
            lines.add(text(key + "officer", title == null ? name : text(key + "officer-value", name, title)));
        }
        return List.copyOf(lines);
    }

    /** 내부 관리계획 13호: 자동 파기와, 설정 파일에 날수가 있으면 백업의 보관 기간, 다시 적용 기록의 보관 기간. */
    private List<String> planDestruction(String key, Map<String, String> facts) {
        String backup = facts.get(RetentionChoices.FACT_BACKUP_DAYS);
        // 백업을 두지 않으면(0) 백업에 남은 것을 말하지 않는다
        List<String> lines = new ArrayList<>(List.of(text(key + ("0".equals(backup) ? "kasl" : "kasl-backup"))));
        lines.addAll(planReviewRecords(key, facts));
        if (backup != null) {
            lines.add("0".equals(backup)
                    ? text(key + "no-backup")
                    : text(key + "backup", backupPeriod(backup)));
        }
        lines.add(text(key + "replay", replayPeriod(facts)));
        return lines;
    }

    /**
     * 13호의 점검·이행 기록 문장: 사이트가 고른 기간과 이유, 감사 로그를 따르는 두 기록의 3년. 고른 기간이 3년보다 짧으면 정기 권한 점검의 3년(안전성 확보조치 기준 제5조 ③)을 붙인다. 이유를
     * 적지 않은 개발 구성에서는 이유가 작성할 자리다.
     */
    private List<String> planReviewRecords(String key, Map<String, String> facts) {
        String chosen = facts.getOrDefault(RetentionChoices.FACT_REVIEW_RECORDS,
                Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS)
                        .toString());
        String reason = facts.get(RetentionChoices.FACT_REVIEW_RECORDS_REASON);
        String auditLog = period(ComplianceDefaults.AUDIT_LOG_RETENTION.toString());
        List<String> lines = new ArrayList<>(List.of(text(key + "review-records", period(chosen),
                reason == null || reason.isBlank()
                        ? placeholder(key + "review-records-reason-blank")
                        : reason.strip(),
                auditLog)));
        if (Period.parse(chosen)
                .toTotalMonths() < ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION.toTotalMonths()) {
            lines.add(
                    text(key + "account-review", period(ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION.toString())));
        }
        return lines;
    }

    /** 백업 보관 날수(사실의 글자)를 "60일"로. */
    private String backupPeriod(String days) {
        return period("P" + days + "D");
    }

    /** 다시 적용 기록의 보관 날수를 "60일"로. 사실이 없으면 설정의 기본값이다. */
    private String replayPeriod(Map<String, String> facts) {
        return backupPeriod(facts.getOrDefault(RETENTION_REPLAY_DAYS, Integer.toString(
                ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS)));
    }

    // ---- 사실 읽기 ----

    /** 방문자 접속 로그의 근거를 통신비밀보호법으로 적는 사이트인지(부가통신사업 신고 "예"). */
    static boolean communicationsSecrecy(Map<String, String> facts) {
        return "yes".equals(facts.get(SiteLegalProfiles.FACT_TELECOM));
    }

    /**
     * 로그인 유지 기간의 글. 설정은 시간({@code PT720H})으로 오지만 화면은 날로 안내하므로 날 단위로 떨어지면 날로 적는다. 법정 값(유출 통지 72시간 등)은 이 길을 쓰지 않는다.
     */
    private String keepLoginPeriod(String value) {
        String days = retentionOf(value);
        return days == null ? period(value) : days;
    }

    /** 회원 모듈이 있고 회원이라는 사실이 민감정보인 사이트인지(질문 3이 예). */
    private static boolean sensitiveMembership(Map<String, String> facts) {
        return enabled(facts, MODULE_MEMBER) && enabled(facts, SiteLegalProfiles.FACT_SENSITIVE);
    }

    private static boolean childrenAllowed(Map<String, String> facts) {
        return "guardian-consent".equals(facts.get(MEMBER_UNDER_14));
    }

    /**
     * 그 사람의 정보를 국외로 이전하는 근거를 더한다. 이전이 닿지 않으면 더하지 않는다. 행을 더하면 여기에도 적어야 컴파일된다.
     *
     * @param lines
     *            지금까지의 줄. 첫 줄만 법 이름을 온전히 적는다
     */
    private void transferBasis(List<String> lines, Subject subject, Map<String, String> facts) {
        String key = PRIVACY + "overseas.form.";
        String posts = facts.get(ANSWER_OVERSEAS_POSTS);
        boolean all = "all".equals(posts);
        boolean reports = facts.containsKey(REPORT_RECORDS);
        switch (subject) {
            case MEMBER -> {
                if (facts.containsKey(ANSWER_OVERSEAS_MEMBERS)) {
                    lines.add(text(key + (reports && all ? "member-reports" : "member")));
                }
            }
            case GUEST_COMMENTER -> {
                if (posts != null) {
                    lines.add(text(key + "comment-guest", text(key + "comment-guest." + posts), contractCitation(
                            lines)));
                }
            }
            case REPORTER -> {
                String items = posts == null ? "" : reporterItems(facts, all);
                if (!items.isEmpty()) {
                    lines.add(text(key + "reporter", text(key + (enabled(facts, MODULE_MEMBER)
                            ? "reporter.who-member"
                            : "reporter.who")), items, contractCitation(lines)));
                }
            }
            case REQUESTER -> {
                if (posts != null) {
                    lines.add(text(key + "requester", text(key + "requester." + posts), contractCitation(lines)));
                }
            }
            case BUYER -> {
                if (posts != null) {
                    lines.add(text(key + "buyer", text(key + "buyer." + (all && deliversGoods(facts)
                            ? "all-goods"
                            : posts)), contractCitation(lines)));
                }
            }
            case PRIVACY_REQUESTER -> {
                // 요구의 결과는 담당자가 알린 방법을 기록하고, 사이트가 이메일로 보내지 않는다
                if (all) {
                    lines.add(text(key + "privacy-request", contractCitation(lines)));
                }
            }
            case VISITOR -> {
                if (facts.containsKey(ANSWER_OVERSEAS_VISITORS)) {
                    lines.add(text(key + (reports ? "visitor-reports" : "visitor"), contractCitation(lines)));
                }
            }
            case FORM_SUBMITTER -> formTransferBasis(lines, facts);
            case FEATURE_USER -> {
                if (posts != null) {
                    transferredProcessings(facts, all).stream()
                            .filter(processing -> ofSiteUsers(processing, facts))
                            .forEach(processing -> lines.add(text(key + "site-feature." + posts, processingName(
                                    processing, facts), contractCitation(lines))));
                }
            }
            case INVITEE, RECIPIENT, AGENCY_DOCUMENT, FEATURE_OTHER_PERSON, WRITTEN_BY_ADMIN -> {
                // 앞의 넷은 근거 대신 사실을 목록 아래에 적는다(otherPeople, otherPeopleFeatures)
            }
        }
    }

    /** 공개 양식마다의 근거: 정의의 1호 동의 또는 3호 계약. */
    private void formTransferBasis(List<String> lines, Map<String, String> facts) {
        String reach = facts.get(ANSWER_OVERSEAS_FORMS);
        for (String form : reach == null ? List.<String>of() : personalDataForms(facts)) {
            String basis = facts.get(FORM_PREFIX + form + FORM_TRANSFER_BASIS);
            boolean reached = "all".equals(reach) || "true".equals(facts.get(FORM_PREFIX + form + FORM_REPLYABLE));
            if (reached && ("consent".equals(basis) || "contract".equals(basis))) {
                lines.add(text(PRIVACY + "overseas.form." + basis, formName(form, facts), contractCitation(lines)));
            }
        }
    }

    /**
     * 사이트를 이용하지 않았는데 국외로 이전되는 정보의 주인. 계약도 동의도 없어 근거를 적지 않는다. 이름은 {@link #OTHER_PEOPLE} 뒤의 자리다.
     *
     * @param all
     *            사이트에 저장한 정보가 이전되는지. 거짓이면 이메일로 보내는 것만이다
     */
    static List<String> otherPeople(Map<String, String> facts, boolean all) {
        List<String> people = new ArrayList<>();
        if (invites(facts)) {
            people.add("invitee");
        }
        if (all && deliversGoods(facts)) {
            people.add("recipient");
        }
        if (all && enabled(facts, LEGAL_REQUEST_DOCUMENTS)) {
            people.add("agency-documents");
        }
        return people;
    }

    /**
     * 회원 모듈이 있지만 방문자가 스스로 가입할 수 없는 사이트인지: 가입을 닫았거나 초대로만 받는다. 공개 화면이 회원 가입 링크를 뺄지 정하는 데 쓴다.
     *
     * @param facts
     *            지금의 사실
     */
    public static boolean signupClosedToVisitors(Map<String, String> facts) {
        return SIGNUP_CLOSED.equals(facts.get(MEMBER_SIGNUP_MODE)) || invites(facts);
    }

    /** 초대로만 가입을 받는지. */
    private static boolean invites(Map<String, String> facts) {
        return "invite".equals(facts.get(MEMBER_SIGNUP_MODE));
    }

    /** 배송하는 물건을 파는지. 구매자가 받는 사람을 따로 적을 수 있다. */
    private static boolean deliversGoods(Map<String, String> facts) {
        return SalesFacts.sells(facts, SalesFacts.GOODS);
    }

    /**
     * 신고한 사람이 적은 정보 가운데 국외로 이전하는 것. 그 정보를 받는 구성일 때만 적고, 없으면 빈 글이다.
     *
     * @param all
     *            적은 정보 전체가 이전되는지. 거짓이면 결과를 알릴 이메일 주소만이다
     */
    private String reporterItems(Map<String, String> facts, boolean all) {
        List<String> items = new ArrayList<>();
        if (all && facts.containsKey(REPORT_RECORDS)) {
            items.add(text(PRIVACY + "overseas.form.reporter.report"));
        }
        if (enabled(facts, MEMBER_RIGHTS_EMAIL)) {
            items.add(text(PRIVACY + "overseas.form.reporter.rights"));
        }
        if (enabled(facts, MEMBER_ILLEGAL_FILMING_REPORTER)) {
            items.add(text(PRIVACY + (all ? "overseas.form.reporter.formal" : "overseas.form.reporter.formal-email")));
        }
        return String.join(", ", items);
    }

    /** 정보별 국외 이전 근거의 제3호 인용. 첫 줄만 법 이름을 적고 다음 줄부터는 "같은 항"이다. */
    private String contractCitation(List<String> before) {
        return text(PRIVACY + (before.isEmpty() ? "overseas.form.citation" : "overseas.form.citation.same"));
    }

    /** 사실이 있고 꺼짐 값이 아니면 켠 것으로 본다. */
    static boolean enabled(Map<String, String> facts, String key) {
        String value = facts.get(key);
        return value != null && !OFF.contains(value);
    }

    /** 개인정보를 받는 공개 폼의 이름(이름 순). */
    public static List<String> personalDataForms(Map<String, String> facts) {
        List<String> forms = new ArrayList<>();
        for (Map.Entry<String, String> fact : facts.entrySet()) {
            String key = fact.getKey();
            if (key.startsWith(FORM_PREFIX) && key.endsWith(FORM_PERSONAL_DATA) && "true".equals(fact.getValue())) {
                forms.add(key.substring(FORM_PREFIX.length(), key.length() - FORM_PERSONAL_DATA.length()));
            }
        }
        forms.sort(null);
        return forms;
    }

    /**
     * 사실 값의 앞부분({@code ;} 앞)이 기간이면 보유 기간의 글로 바꾼 것, 기간이 아니면({@code on} 등) {@code null}. 날 단위로 떨어지는 시간(예:
     * {@code PT120H})은 날로 적는다.
     */
    private @Nullable String retentionOf(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String head = value.split(";", 2)[0].strip();
        if (!head.startsWith("P")) {
            return null;
        }
        try {
            if (head.startsWith("PT")) {
                Duration duration = Duration.parse(head);
                if (!duration.isZero() && duration.toDaysPart() > 0 && duration.toHoursPart() == 0
                        && duration.toMinutesPart() == 0 && duration.toSecondsPart() == 0) {
                    return text(PREFIX + "unit.days", duration.toDays());
                }
            }
        } catch (DateTimeParseException e) {
            return null;
        }
        String text = period(head);
        return text.equals(head) ? null : text;
    }

    /**
     * ISO-8601 기간(예: {@code P3Y}, {@code P90D}, {@code PT15M})을 한국어로 적는다. 읽을 수 없으면 받은 그대로 둔다.
     */
    // 기간의 각 부분(년, 개월, 일)을 따로 적는다: 부분만 읽는 것이 뜻이다
    @SuppressWarnings("JavaPeriodGetDays")
    public String period(String iso) {
        try {
            if (iso.startsWith("PT")) {
                Duration duration = Duration.parse(iso);
                if (duration.toMinutesPart() == 0 && duration.toSecondsPart() == 0) {
                    return text(PREFIX + "unit.hours", duration.toHours());
                }
                return text(PREFIX + "unit.minutes", duration.toMinutes());
            }
            Period period = Period.parse(iso);
            List<String> parts = new ArrayList<>();
            if (period.getYears() != 0) {
                parts.add(text(PREFIX + "unit.years", period.getYears()));
            }
            if (period.getMonths() != 0) {
                parts.add(text(PREFIX + "unit.months", period.getMonths()));
            }
            if (period.getDays() != 0 || parts.isEmpty()) {
                parts.add(text(PREFIX + "unit.days", period.getDays()));
            }
            return String.join(" ", parts);
        } catch (DateTimeParseException e) {
            return iso;
        }
    }

    // ---- 문구 ----

    private void heading(Html html, String section) {
        html.h2(text(PRIVACY + section + ".title"));
    }

    /**
     * 공개 화면의 자동 목차의 이름({@link PolicyContents}). 문서는 한국어뿐이지만 목차의 이름은 둘레의 문구라 화면의 언어로 적는다.
     *
     * @param locale
     *            화면의 언어
     */
    public String contentsLabel(Locale locale) {
        return messages.getMessage("kasl.policy.public.contents", null, locale);
    }

    /**
     * 처리방침 초안이 그 항목에 쓰는 제목(예: {@code processing}, {@code third-party}). 시행 중인 처리방침에서 항목의 본문을 찾을 때 쓴다.
     */
    public String privacyHeading(String section) {
        return text(PRIVACY + section + ".title");
    }

    /**
     * 그 종류의 초안이 그 항목에 쓰는 제목. 시행할 때 필수 항목의 증거를 본문에서 찾는 데 쓴다.
     *
     * @param kind
     *            문서의 종류
     * @param section
     *            항목의 이름: 처리방침은 {@link #PRIVACY_SECTIONS}의 이름, 내부 관리계획은 호의 번호, 이용약관은 문구 사전의 조 이름
     */
    public String sectionHeading(PolicyKind kind, String section) {
        return switch (kind) {
            case PRIVACY_POLICY -> privacyHeading(section);
            case INTERNAL_PLAN -> text(PLAN + "heading", Integer.valueOf(section), text(PLAN + section + ".title"));
            case TERMS -> messages.getMessage(TermsTemplates.PREFIX + section + ".title", null,
                    KaslLocales.ADMIN_LOCALE);
            case CHILD_PRIVACY -> throw new IllegalArgumentException("필수 항목이 없는 문서입니다");
        };
    }

    /**
     * 처리방침의 처리 목적·항목·보유 기간 표에서 그 열의 제목.
     *
     * @param column
     *            {@code purpose}, {@code items}, {@code retention}
     */
    public String processingColumn(String column) {
        return text(tableOf(OTHER_PROCESSING) + column);
    }

    /** 법이 "해당되는 경우에만" 적게 한 항목에 사이트가 해당하는지. */
    public enum Applicability {

        /** 해당한다. */
        APPLIES,

        /** 해당하지 않는다. */
        NOT_APPLICABLE,

        /** 사이트 설정과 도우미의 답으로는 모른다. */
        UNKNOWN
    }

    /**
     * 처리방침의 조건부 항목에 사이트가 해당하는지. 그 항목의 문단을 고르는 조건({@link #thirdParty}, {@link #entrustment}, {@link #PRIVACY_SECTIONS})과
     * 같은 판단이라 그 문단을 바꾸면 여기도 함께 바꾼다. 여기서 정하지 못하는 항목은 {@link Applicability#UNKNOWN}이다.
     *
     * @param item
     *            항목 이름({@link PolicyChecklist})
     * @param facts
     *            지금의 사실과 사이트 설정의 값, 초안 작성 도우미의 답, 제공받는 자 목록
     */
    static Applicability applicability(String item, Map<String, String> facts) {
        return switch (item) {
            case PolicyChecklist.Item.THIRD_PARTY -> {
                if (!PolicyRecipient.fromDraftValues(facts)
                        .isEmpty() || "kcsc".equals(facts.get(MEMBER_REVIEW_PROVISION))
                        || SalesPrivacy.paymentAgentProvided(facts)) {
                    yield Applicability.APPLIES;
                }
                if (!facts.containsKey(AI_PROVIDER) || !aiTrainingUsed(facts)) {
                    yield Applicability.NOT_APPLICABLE;
                }
                String role = facts.get(ANSWER_AI_ROLE);
                yield role == null
                        ? Applicability.UNKNOWN
                        : THIRD_PARTY.equals(role) ? Applicability.APPLIES : Applicability.NOT_APPLICABLE;
            }
            case PolicyChecklist.Item.SENSITIVE -> sensitiveMembership(facts)
                    ? Applicability.APPLIES
                    : Applicability.NOT_APPLICABLE;
            case PolicyChecklist.Item.ENTRUSTMENT -> {
                String trustees = facts.get(ANSWER_TRUSTEES);
                if (factTrustees(facts, facts.get(ANSWER_AI_ROLE), facts.get(ANSWER_IDENTITY_TRUSTEE),
                        facts.get(SalesPrivacy.ANSWER_PAYMENT_AGENT))) {
                    yield Applicability.APPLIES;
                }
                yield trustees == null
                        ? Applicability.UNKNOWN
                        : "none".equals(trustees) ? Applicability.NOT_APPLICABLE : Applicability.APPLIES;
            }
            // 로그인 상태를 유지하는 쿠키를 늘 쓴다
            case PolicyChecklist.Item.AUTO_COLLECTION -> Applicability.APPLIES;
            default -> Applicability.UNKNOWN;
        };
    }

    /** 국외로 이전하는 개인정보가 없는 것이 분명한지: 국외 이전 질문 모두에 없다고 답했고, AI 기능도 국외의 제공받는 자도 없다. */
    public static boolean noOverseasTransfer(Map<String, String> facts) {
        return overseasNone(facts) && !facts.containsKey(AI_PROVIDER) && PolicyRecipient.fromDraftValues(facts)
                .stream()
                .noneMatch(PolicyRecipient::overseas);
    }

    /**
     * 회원이 있는 사이트의 이용약관 초안이 비회원 댓글을 받을 때 더하는 조가 몇 번째 조인지(0부터). 이용약관이 아니거나 그 조를 더하지 않는 사이트면 {@code null}.
     *
     * @param kind
     *            문서의 종류
     * @param facts
     *            지금의 사실
     */
    public @Nullable Integer guestArticle(PolicyKind kind, Map<String, String> facts) {
        return kind == PolicyKind.TERMS ? new TermsTemplates(messages, this, facts).guestArticle() : null;
    }

    /**
     * 작성할 자리 {@code [작성 필요: …]}. 초안 작성 도우미의 답으로 채울 수 있게 메시지 키를 보이지 않는 표시로 감싸 둔다({@link #fill}이 채우거나 걷어 낸다). 표시는 유니코드
     * 사용자 영역 글자라 문구 사전·HTML 이스케이프와 겹치지 않는다.
     */
    String placeholder(String key, Object... arguments) {
        return mark(key.substring(PREFIX.length()), text(key, arguments));
    }

    /**
     * 이름을 붙인 작성할 자리 {@code [작성 필요: …]}.
     *
     * @param key
     *            자리의 이름(답으로 채울 때 찾는 키)
     * @param name
     *            무엇을 적을 자리인지(사람이 읽는 말)
     */
    String mark(String key, String name) {
        return MARK_OPEN + key + MARK_MID + text(PREFIX + "placeholder", name) + MARK_CLOSE;
    }

    /** 메시지가 있으면 그 글, 없으면 {@code null}(사이트의 폼 이름처럼 사전에 없을 수 있는 키). */
    @Nullable
    String optionalText(String key) {
        return messages.getMessage(key, null, null, KaslLocales.ADMIN_LOCALE);
    }

    String text(String key, Object... arguments) {
        // 문서는 한국어로 쓴다(관리자 화면의 언어).
        return messages.getMessage(key, arguments, KaslLocales.ADMIN_LOCALE);
    }

    /** 글자를 이스케이프해 쌓는 작은 HTML 작성기. 태그는 정화기가 받는 것만 쓴다. */
    private static final class Html {

        private final StringBuilder out = new StringBuilder();

        Html h2(String text) {
            return element("h2", text);
        }

        Html p(String text) {
            return element("p", text);
        }

        /** 글 뒤에 같은 사이트의 주소로 가는 링크 하나를 둔 문단. */
        Html link(String text, String href, String label) {
            out.append("<p>")
                    .append(escape(text))
                    .append(' ');
            anchor(href, label);
            out.append("</p>");
            return this;
        }

        private void anchor(String href, String label) {
            out.append("<a href=\"")
                    .append(escape(href))
                    .append("\">")
                    .append(escape(label))
                    .append("</a>");
        }

        /** 표의 행 하나(칸은 모두 {@code td}). */
        Html row(List<String> cells) {
            out.append("<tr>");
            for (String cell : cells) {
                element("td", cell);
            }
            out.append("</tr>");
            return this;
        }

        Html list(String... items) {
            out.append("<ul>");
            for (String item : items) {
                out.append("<li><p>")
                        .append(escape(item))
                        .append("</p></li>");
            }
            out.append("</ul>");
            return this;
        }

        /** 표 제목과 제목 행이 있는 표(KWCAG 5.3.1, 정화기가 둘 다 요구한다). */
        Html table(String caption, List<String> headers, List<List<String>> rows) {
            return linkedTable(caption, headers, rows.stream()
                    .map(row -> row.stream()
                            .map(Fill.Cell::text)
                            .toList())
                    .toList());
        }

        /** 링크인 칸을 둘 수 있는 표. */
        Html linkedTable(String caption, List<String> headers, List<List<Fill.Cell>> rows) {
            out.append("<table><caption>")
                    .append(escape(caption))
                    .append("</caption><tr>");
            for (String header : headers) {
                element("th", header);
            }
            out.append("</tr>");
            for (List<Fill.Cell> row : rows) {
                out.append("<tr>");
                for (Fill.Cell cell : row) {
                    if (cell.href() == null) {
                        element("td", cell.text());
                        continue;
                    }
                    out.append("<td>");
                    anchor(cell.href(), cell.text());
                    out.append("</td>");
                }
                out.append("</tr>");
            }
            out.append("</table>");
            return this;
        }

        private Html element(String tag, String text) {
            out.append('<')
                    .append(tag)
                    .append('>')
                    .append(escape(text))
                    .append("</")
                    .append(tag)
                    .append('>');
            return this;
        }

        /** 꼭 필요한 글자(꺾쇠, 앰퍼샌드, 따옴표)만 바꾼다. 가운뎃점 같은 글자는 그대로 둔다. */
        private static String escape(String text) {
            return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
        }

        @Override
        public String toString() {
            return out.toString();
        }
    }
}
