package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiPersonalDataRule;
import dev.isaacwell.kasl.ai.AiTask;
import dev.isaacwell.kasl.ai.AiTaskPermission;
import java.util.List;

/**
 * 코어가 주는 단발 작업의 정의. 프롬프트는 여기(코드)에 두고 버전을 붙인다: 고치면 버전을 올린다.
 *
 * <p>
 * 모두 제안만 한다. 저장과 공개는 사람이 한다. 작성 보조와 대체 텍스트 제안은 그 글을 편집할 권한이 있는 사람만 부른다(요청이 편집 화면의 글을 알리고 서버가 그 종류 메뉴의 만들기·고치기 권한을 본다).
 * 번역 초안은 원문 읽기가 그 종류의 만들기 권한을 본다.
 */
public final class BuiltinTasks {

    /** 본문 HTML로 답하는 작업이 쓸 수 있는 태그. 그 밖의 것은 정화가 걷어 낸다. */
    private static final String HTML_RULE = """
            결과는 HTML 조각으로만 답한다. 쓸 수 있는 태그는 p, h2, h3, ul, ol, li, strong, em, blockquote, a(href)뿐이다. \
            이미지, 표, 스크립트, 스타일은 넣지 않는다. 코드 블록 표시(```)나 설명을 덧붙이지 않는다.""";

    private static final String HONESTY_RULE = """
            입력에 없는 사실(날짜, 숫자, 이름, 연락처)을 지어내지 않는다. 입력과 같은 언어로 답한다.""";

    private BuiltinTasks() {
    }

    /** 코어 작업 전부. */
    public static List<AiTask> all() {
        return List.of(summarize(), seoMeta(), polish(), draft(), contentCheck(), altText(), translate());
    }

    private static AiTask summarize() {
        return AiTask.builder(AiFeature.TASK_SUMMARIZE, "1", "kasl.ai.task.summarize")
                .system("""
                        기업·기관·단체 웹사이트의 글을 요약한다. 입력 text의 핵심을 세 문장 이내의 꾸밈 없는 글로 요약한다. \
                        제목, 목록, 머리말 없이 요약문만 답한다.
                        """ + HONESTY_RULE)
                .inputs("text")
                .permission(AiTaskPermission.editing())
                .maxOutputTokens(1_500)
                .build();
    }

    private static AiTask seoMeta() {
        return AiTask.builder(AiFeature.TASK_SEO_META, "1", "kasl.ai.task.seo-meta")
                .system("""
                        기업·기관·단체 웹사이트 글의 검색용 제목과 설명을 제안한다. 입력 text를 읽고 title(40자 이내)과 \
                        description(80자 이상 150자 이내, 한두 문장)을 만든다. 과장하거나 낚는 표현을 쓰지 않는다.
                        """ + HONESTY_RULE)
                .inputs("text")
                .outputSchema("""
                        {"type":"object","properties":{"title":{"type":"string"},"description":{"type":"string"}},
                         "required":["title","description"],"additionalProperties":false}
                        """)
                .permission(AiTaskPermission.editing())
                .maxOutputTokens(1_500)
                .build();
    }

    private static AiTask polish() {
        return AiTask.builder(AiFeature.TASK_POLISH, "1", "kasl.ai.task.polish")
                .system("""
                        기업·기관·단체 웹사이트의 글을 다듬는다. 입력 text의 뜻과 사실, 문단 구성을 바꾸지 않고 맞춤법, 띄어쓰기, \
                        어색한 문장만 고친다. 입력 instruction이 있으면 다듬는 방향(말투 등)으로만 참고한다.
                        """ + HTML_RULE + "\n" + HONESTY_RULE)
                .inputs("text", "instruction")
                .htmlOutput()
                .permission(AiTaskPermission.editing())
                .maxOutputTokens(8_000)
                .build();
    }

    private static AiTask draft() {
        return AiTask.builder(AiFeature.TASK_DRAFT, "1", "kasl.ai.task.draft")
                .system("""
                        기업·기관·단체 웹사이트에 올릴 글의 초안을 쓴다. 입력 outline(쓸 내용의 메모)을 바탕으로 정중한 안내문 말투의 \
                        초안을 만든다. 메모에 없는 일정, 장소, 금액, 연락처는 지어내지 않고 [확인 필요]라고 적는다.
                        """ + HTML_RULE + "\n" + HONESTY_RULE)
                .inputs("outline", "instruction")
                .htmlOutput()
                .permission(AiTaskPermission.editing())
                .maxInputChars(5_000)
                .maxOutputTokens(8_000)
                .build();
    }

    private static AiTask contentCheck() {
        return AiTask.builder(AiFeature.TASK_CONTENT_CHECK, "1", "kasl.ai.task.content-check")
                .system("""
                        기업·기관·단체 웹사이트에 올릴 글을 점검한다. 입력 text에서 다음을 찾는다. \
                        ① personal-data: 공개하면 안 될 개인정보(개인의 연락처, 주소, 계좌, 건강·신앙 등 민감한 사정). \
                        [PHONE] 같은 기호는 이미 찾은 것이니 다시 적지 않는다. \
                        ② vague-link: "여기", "클릭", "바로가기"처럼 목적지를 알 수 없는 링크 문구. \
                        ③ other: 그 밖에 읽는 사람이 오해할 수 있는 곳(빠진 날짜·장소 등). \
                        찾은 것마다 type, excerpt(문제가 된 부분을 30자 이내로 그대로), suggestion(고칠 방향 한 문장)을 적는다. \
                        없으면 issues를 빈 목록으로 답한다. 글을 고쳐 쓰지 않는다.
                        """)
                .inputs("text")
                .outputSchema(
                        """
                                {"type":"object","properties":{"issues":{"type":"array","items":{"type":"object",
                                 "properties":{"type":{"type":"string","enum":["personal-data","vague-link","other"]},
                                 "excerpt":{"type":"string"},"suggestion":{"type":"string"}},
                                 "required":["type","excerpt","suggestion"],"additionalProperties":false}}},
                                 "required":["issues"],"additionalProperties":false}
                                """)
                .personalDataRule(AiPersonalDataRule.MASK)
                .permission(AiTaskPermission.editing())
                .maxOutputTokens(4_000)
                .build();
    }

    private static AiTask altText() {
        return AiTask.builder(AiFeature.TASK_ALT_TEXT, "1", "kasl.ai.task.alt-text")
                .system("""
                        웹 접근성(KWCAG 5.1.1)을 위한 이미지 대체 텍스트 후보를 만든다. 화면 낭독기 사용자가 이미지를 보지 않고도 \
                        같은 정보를 얻게 한다. 입력 context는 이미지가 쓰일 글의 정보이고 참고만 한다. \
                        alt: 이미지가 전하는 내용을 한두 문장(125자 이내)으로. "이미지", "사진"으로 시작하지 않는다. \
                        imageText: 이미지 안에 보이는 글자를 빠짐없이 읽는 순서대로 옮긴다(없으면 빈 글). 포스터나 안내문이면 이것이 가장 중요하다. \
                        longDescription: 도표, 조직도, 약도처럼 한두 문장으로 부족한 이미지에만 자세한 설명을 쓴다(아니면 빈 글). \
                        uncertain: 내용을 확신할 수 없으면(흐림, 잘림, 읽기 어려운 글자, 누구인지·어디인지 알아야 뜻이 통하는 사진) true. \
                        사람의 신원, 나이, 인종, 건강 상태를 추측하지 않는다. 보이는 것만 적는다. 한국어로 답한다.
                        """)
                .inputs("context")
                .outputSchema("""
                        {"type":"object","properties":{"alt":{"type":"string"},"imageText":{"type":"string"},
                         "longDescription":{"type":"string"},"uncertain":{"type":"boolean"}},
                         "required":["alt","imageText","longDescription","uncertain"],"additionalProperties":false}
                        """)
                .images()
                .permission(AiTaskPermission.editing())
                .maxInputChars(2_000)
                .maxOutputTokens(4_000)
                .build();
    }

    /**
     * 번역 초안. 입력은 서버가 원문 글에서 만들어 넣는다(범용 API로는 부르지 않는다). 번역 글(임시)을 만드는 것도 사람이 결과를 확인한 뒤의 별도 요청이다.
     */
    private static AiTask translate() {
        return AiTask.builder(AiFeature.TASK_TRANSLATE, "1", "kasl.ai.task.translate")
                .system("""
                        기업·기관·단체 웹사이트의 글을 다른 언어로 번역한다. 입력은 title(제목), body(본문 HTML), images(이미지 설명 목록, JSON), \
                        glossary(용어집), language(번역할 언어)다. \
                        - 뜻, 어조, 사실을 바꾸지 않는다. 덧붙이거나 줄이지 않는다. 입력에 없는 사실을 지어내지 않는다. \
                        - body는 HTML 구조를 그대로 두고 글자만 번역한다. 태그, 속성(특히 img의 data- 속성과 a의 href), 순서를 바꾸거나 지우지 않는다. \
                        - 번역하지 않을 말([[P1]] 같은 기호)은 그대로 둔다. 숫자, 날짜, 주소, 전화번호는 그대로 둔다(날짜 표기만 그 언어의 관례로 맞춰도 된다). \
                        - glossary에 "원문 => 번역" 줄이 있으면 그 번역을 반드시 쓴다. \
                        - images의 각 항목은 fileId를 그대로 두고 alt와 longDescription만 번역한다. 목록이 비었으면 빈 목록으로 답한다. \
                        - title은 꾸밈 없는 글이다.
                        """)
                .inputs("title", "body", "images", "glossary", "language")
                .outputSchema(
                        """
                                {"type":"object","properties":{"title":{"type":"string"},"body":{"type":"string"},
                                 "images":{"type":"array","items":{"type":"object","properties":{"fileId":{"type":"string"},
                                 "alt":{"type":"string"},"longDescription":{"type":"string"}},
                                 "required":["fileId","alt","longDescription"],"additionalProperties":false}}},
                                 "required":["title","body","images"],"additionalProperties":false}
                                """)
                .htmlFields("body")
                .permission(AiTaskPermission.anyAdmin())
                .maxInputChars(60_000)
                .maxOutputTokens(16_000)
                .internalOnly()
                .build();
    }
}
