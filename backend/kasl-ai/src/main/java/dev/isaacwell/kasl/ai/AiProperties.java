package dev.isaacwell.kasl.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * AI 모듈의 설정({@code kasl.ai.*}). 기본은 모두 가장 안전한 쪽이다: 꺼짐, 켠 작업 없음.
 *
 * <pre>
 * kasl:
 *   ai:
 *     enabled: true
 *     provider: anthropic          # anthropic | openai (그 공급자 모듈을 의존성에 넣는다. 개발 환경만 fake)
 *     model: (모델 이름)            # 코드에 기본값이 없다
 *     tasks:                       # 적은 작업만 켜진다
 *       summarize: { enabled: true }
 * </pre>
 *
 * 금액 예산과 단가표는 없다: 금액 한도와 알림은 공급자 쪽(키별 프로젝트·작업 공간)에 맡긴다. API 키는 쓰임마다 따로
 * ({@code kasl.ai.<공급자>.api-key.admin}·{@code .member}·{@code .visitor}, {@link AiKeyScope}) 비밀 값으로 두고 설정 파일에 적지 않는다.
 * 주소를 바꿀 때만 {@code kasl.ai.<공급자>.base-url}을 적는다. 횟수 한도의 값은 처음 값이고, 최고관리자가 사이트 설정에서 정해 둔 범위 안에서 바꾼다({@link AiSettings}).
 *
 * @param enabled
 *            AI를 켠다. 기본은 꺼짐이고, 꺼져 있으면 공급자를 부르는 길이 없다
 * @param provider
 *            공급자의 이름({@code anthropic}, {@code openai}. 그 공급자 모듈을 의존성에 넣는다). 개발 환경만 {@code fake}를 쓸 수 있다
 * @param model
 *            기본 모델의 이름(공급자가 정한 이름 그대로). 작업·챗봇마다 따로 적지 않으면 이 모델을 쓴다. 기본값이 없다
 * @param effort
 *            기본 추론 강도(공급자에 그대로 넘긴다). 없으면 보내지 않는다
 * @param timeout
 *            공급자 호출을 한 번 시도할 때의 시간 제한
 * @param maxRetries
 *            공급자 호출의 재시도 횟수(연결 실패, 429, 5xx). 0~5
 * @param adminDailyRequests
 *            관리자 한 사람의 하루 요청 수 상한(한국 시간의 날 기준)의 처음 값. 사이트 설정 {@code kasl.ai.admin-daily-requests}로 바꾼다
 * @param usageRetention
 *            사용량 기록의 보관 기간
 * @param imageMaxSize
 *            공급자에 보내는 이미지 하나의 최대 크기(원본 바이트 기준). 0보다 크고 5MB 이하. 공급자는 base64로 바꾼 크기(원본의 4/3)로 한도를 잰다: Claude API는 이미지 하나
 *            10MB
 * @param tasks
 *            켠 작업과 작업별 설정
 * @param discloseWriting
 *            작성 보조를 받은 글도 공개 응답에 표시 값을 싣는다. 기본은 끔: 관리자가 AI로 쓴 사이트 글은 인공지능 기본법상 표시 의무가 없다(투명성 가이드라인의 "단순 이용자")
 * @param discloseTranslation
 *            AI 번역 글의 공개 응답에 표시 값을 싣는다. 기본은 끔(이유는 위와 같다). 번역 품질의 한계를 독자에게 알리고 싶은 사이트가 켠다
 * @param translation
 *            번역 초안의 용어집과 번역하지 않을 말의 처음 값(관리자 화면에서 고친다)
 * @param adminAssistant
 *            관리자 챗봇
 * @param visitorAssistant
 *            방문자 AI
 * @param transfer
 *            처리방침의 AI 공급자 위탁·국외 이전 사실. 계약에 달린 값이라 사이트가 적는다
 */
@ConfigurationProperties("kasl.ai")
@Validated
public record AiProperties(@DefaultValue("false") boolean enabled,
        @Nullable @Pattern(regexp = "[a-z][a-z0-9-]{0,29}") String provider, @Nullable String model,
        @Nullable @Pattern(regexp = "[a-z]{1,20}") String effort, @DefaultValue("60s") @NotNull Duration timeout,
        @DefaultValue("2") @Min(0) @Max(5) int maxRetries,
        @DefaultValue("50") @Min(0) int adminDailyRequests, @DefaultValue("13m") @NotNull Period usageRetention,
        @DefaultValue("3MB") @NotNull DataSize imageMaxSize,
        @Nullable @Valid Map<String, TaskSetting> tasks, @DefaultValue("false") boolean discloseWriting,
        @DefaultValue("false") boolean discloseTranslation,
        @DefaultValue @Valid Translation translation, @DefaultValue @Valid AdminAssistant adminAssistant,
        @DefaultValue @Valid VisitorAssistant visitorAssistant, @DefaultValue @Valid Transfer transfer) {

    /** 공급자에 보내는 이미지 하나의 최대 크기로 정할 수 있는 가장 큰 값. */
    private static final DataSize IMAGE_MAX_SIZE_LIMIT = DataSize.ofMegabytes(5);

    /**
     * 이미지 크기의 범위를 본다.
     */
    public AiProperties {
        if (imageMaxSize.toBytes() < 1 || imageMaxSize.compareTo(IMAGE_MAX_SIZE_LIMIT) > 0) {
            throw new IllegalArgumentException("kasl.ai.image-max-size는 0보다 크고 5MB 이하여야 합니다: " + imageMaxSize);
        }
    }

    /**
     * 번역 초안 설정. 여기 값은 처음 값이고, 관리자가 "AI 번역 용어집" 화면에서 고친다(설정 저장소).
     *
     * @param glossary
     *            용어집: 원문의 말과 언어별 번역. 번역할 글에 나오는 말만 보낸다
     * @param keep
     *            번역하지 않고 그대로 둘 말(회사·단체 이름, 사람 이름 등). 가명 기호로 바꿔 보내고 돌려받아 되돌린다
     */
    public record Translation(@Nullable @Valid List<GlossaryTerm> glossary, @Nullable List<String> keep) {

        /** 용어집이 없다. */
        public List<GlossaryTerm> glossaryOrEmpty() {
            return glossary == null ? List.of() : glossary;
        }

        /** 지킬 말이 없다. */
        public List<String> keepOrEmpty() {
            return keep == null ? List.of() : keep;
        }
    }

    /**
     * 용어집의 말 하나.
     *
     * @param term
     *            원문의 말
     * @param translations
     *            언어(BCP 47)별 번역
     */
    public record GlossaryTerm(@NotBlank @Size(max = 100) String term, @NotNull Map<String, String> translations) {
    }

    /**
     * 관리자 챗봇 설정. 기본은 꺼짐이다. 서버는 대화를 두지 않는다: 서명한 대화를 브라우저의 탭 저장소에 두고 질문마다 함께 받는다.
     *
     * @param enabled
     *            관리자 챗봇을 켠다. 기본은 꺼짐
     * @param model
     *            관리자 챗봇만 쓰는 모델(없으면 {@code kasl.ai.model})
     * @param effort
     *            관리자 챗봇만 쓰는 추론 강도(없으면 {@code kasl.ai.effort})
     * @param maxToolCalls
     *            질문 하나에 부를 수 있는 도구 수(병렬 호출도 하나씩 센다). 넘으면 도구를 더 부르지 않고 마무리한다
     * @param maxMessages
     *            대화 하나의 질문 수의 처음 값. 사이트 설정 {@code kasl.ai.admin-assistant.max-messages}로 바꾼다
     * @param maxInputChars
     *            질문 하나의 최대 글자 수
     * @param maxOutputTokens
     *            모델 호출 한 번의 출력 토큰 상한
     * @param conversationIdle
     *            이 시간 동안 쓰지 않은 대화는 이어 쓸 수 없다(서명의 기한)
     * @param actionValidity
     *            변경 작업 카드의 유효 시간. 지나면 [실행]할 수 없다
     */
    public record AdminAssistant(@DefaultValue("false") boolean enabled, @Nullable String model,
            @Nullable @Pattern(regexp = "[a-z]{1,20}") String effort,
            @DefaultValue("6") @Min(1) @Max(20) int maxToolCalls,
            @DefaultValue("40") @Min(1) int maxMessages, @DefaultValue("2000") @Min(1) int maxInputChars,
            @DefaultValue("3000") @Min(1) int maxOutputTokens,
            @DefaultValue("30m") @NotNull Duration conversationIdle,
            @DefaultValue("10m") @NotNull Duration actionValidity) {
    }

    /**
     * 방문자 AI 설정. 기본은 꺼짐이다. 공개 조회 도구만 쓰고 대화는 저장하지 않는다(서명한 대화를 브라우저의 탭 저장소에 둔다). 켜려면 방문자 키
     * ({@code kasl.ai.<공급자>.api-key.visitor})가 관리자 키와 따로 있어야 한다. 횟수 한도의 값은 처음 값이고 사이트 설정에서 바꾼다.
     *
     * @param enabled
     *            방문자 AI를 켠다. 기본은 꺼짐
     * @param model
     *            방문자 AI만 쓰는 모델(없으면 {@code kasl.ai.model})
     * @param effort
     *            방문자 AI만 쓰는 추론 강도(없으면 {@code kasl.ai.effort})
     * @param name
     *            AI의 이름(말투와 소개에 쓴다). 없으면 "안내 도우미"
     * @param tone
     *            말투 지시(프롬프트에 들어간다)
     * @param scope
     *            답할 범위 지시(프롬프트에 들어간다. 예: "교회 안내와 예배·행사 일정")
     * @param intro
     *            소개 문구. 언어(BCP 47)별. 없으면 기본 언어 값
     * @param contactPath
     *            사람 연결: 문의 양식·연락처 페이지의 사이트 안 경로. 한도에 닿거나 답하지 못할 때 알린다
     * @param pages
     *            AI 도우미 버튼을 켤 페이지의 경로 접두어(화면이 쓴다). 없으면 모든 공개 페이지
     * @param allowedLinkPrefixes
     *            답에 남겨 둘 수 있는 주소: {@code https://호스트[:포트][/경로 접두어]} 모양. 스킴·호스트·포트가 같고 경로가 그 접두어 아래인 주소만 남기고 그 밖의 주소는
     *            답에서 지운다. 모양이 틀리면 앱이 시작하지 않는다
     * @param maxToolCalls
     *            질문 하나에 부를 수 있는 도구 수
     * @param maxQuestions
     *            대화 하나의 질문 수(처음 값)
     * @param maxInputChars
     *            질문 하나의 최대 글자 수
     * @param maxOutputTokens
     *            모델 호출 한 번의 출력 토큰 상한
     * @param conversationIdle
     *            이 시간 동안 쓰지 않은 대화는 이어 쓸 수 없다(서명의 기한)
     * @param ipPerMinute
     *            방문자 한 사람(IPv4 주소, IPv6 /64)의 분당 질문 수(처음 값)
     * @param ipPerDay
     *            방문자 한 사람의 하루 질문 수(처음 값)
     * @param sessionPerDay
     *            브라우저 세션 하나의 하루 질문 수(처음 값)
     * @param sitePerDay
     *            사이트 전체(모든 방문자)의 하루 질문 수(처음 값). 0은 받지 않는다: 방문자 AI를 끄려면 {@code enabled}나 끄기 스위치를 쓴다
     */
    public record VisitorAssistant(@DefaultValue("false") boolean enabled, @Nullable String model,
            @Nullable @Pattern(regexp = "[a-z]{1,20}") String effort, @Nullable @Size(max = 40) String name,
            @Nullable @Size(max = 300) String tone, @Nullable @Size(max = 500) String scope,
            @Nullable Map<String, String> intro, @Nullable String contactPath, @Nullable List<String> pages,
            @Nullable List<String> allowedLinkPrefixes, @DefaultValue("3") @Min(1) @Max(10) int maxToolCalls,
            @DefaultValue("10") @Min(1) int maxQuestions, @DefaultValue("500") @Min(1) int maxInputChars,
            @DefaultValue("800") @Min(1) int maxOutputTokens, @DefaultValue("15m") @NotNull Duration conversationIdle,
            @DefaultValue("5") @Min(1) int ipPerMinute, @DefaultValue("30") @Min(1) int ipPerDay,
            @DefaultValue("20") @Min(1) int sessionPerDay, @DefaultValue("300") @Min(1) int sitePerDay) {
    }

    /**
     * 작업별 설정. 여기 적은 작업만 켜진다.
     *
     * @param enabled
     *            켠다(적어 두고 끌 수 있다)
     * @param model
     *            이 작업만 쓰는 모델(없으면 기본 모델)
     * @param effort
     *            이 작업만 쓰는 추론 강도
     * @param maxOutputTokens
     *            출력 토큰 상한(없으면 작업 정의의 값)
     */
    public record TaskSetting(@DefaultValue("true") boolean enabled, @Nullable String model,
            @Nullable @Pattern(regexp = "[a-z]{1,20}") String effort, @Nullable @Min(1) Integer maxOutputTokens) {
    }

    /**
     * 처리방침의 AI 공급자 위탁·국외 이전 사실({@code kasl.ai.transfer.*}). 공급자는 사이트가 고르고(공급자 모듈) 국가·보존 기간·학습 사용은 사이트와 공급자의 계약에 달려 있으므로
     * KASL은 칸만 두고 사이트가 적는다. 적은 값은 처리방침 사실({@code ai.transfer.*})로 나가 초안의 위탁·국외 이전 항목과 생성형 AI 부록을 채운다.
     *
     * <p>
     * AI를 켰는데 꼭 있어야 하는 칸(이전받는 자, 국가, 보유·이용 기간, 학습 사용, 학습에 쓰면 그 설명)이 비면 운영 환경에서는 앱이 시작하지 않고 개발 환경에서는 경고만 남긴다. 이전받는 자는
     * 공급자 모듈이 기본값({@link AiProviderFactory#defaultRecipient()})을 줄 수 있다. 계약의 상대방과 다르면 사이트가 적는다. 글은 처리방침에 그대로 들어간다(한국어로
     * 쓴다).
     *
     * @param recipient
     *            이전받는 자(수탁자)의 이름. 계약서의 법인 이름
     * @param contact
     *            이전받는 자의 개인정보 문의 연락처. 없으면 초안에 작성할 자리가 남는다
     * @param country
     *            이전되는 국가(여러 나라면 모두)
     * @param items
     *            이전되는 항목. 없으면 KASL이 켠 기능으로 적는다(입력한 글, 켠 경우 이미지)
     * @param method
     *            이전 시기와 방법. 없으면 KASL의 문장("AI 기능을 이용할 때마다 암호화된 네트워크로 전송")
     * @param retention
     *            이전받는 자의 보유·이용 기간(계약의 입력 보존 기간)
     * @param training
     *            이전받는 자가 입력을 모델 학습에 쓰는지(계약 조건)
     * @param trainingNote
     *            학습 사용에 덧붙일 설명. 학습에 쓰면({@code used}) 꼭 있어야 한다: 거부(Opt-out) 방법과 범위
     * @param basis
     *            국외 이전의 법적 근거(「개인정보 보호법」 제28조의8제1항의 해당 호). 없으면 초안에 작성할 자리가 남는다
     */
    public record Transfer(@Nullable @Size(max = 200) String recipient, @Nullable @Size(max = 300) String contact,
            @Nullable @Size(max = 200) String country, @Nullable @Size(max = 500) String items,
            @Nullable @Size(max = 300) String method, @Nullable @Size(max = 500) String retention,
            @Nullable Training training, @Nullable @Size(max = 500) String trainingNote,
            @Nullable @Size(max = 300) String basis) {
    }

    /** 이전받는 자가 입력을 모델 학습에 쓰는지. */
    public enum Training {

        /** 계약 조건에 따라 학습에 쓰지 않는다. */
        NOT_USED,

        /** 학습에 쓸 수 있다. 거부 방법을 {@code training-note}에 적는다. */
        USED
    }
}
