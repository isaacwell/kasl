package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.settings.Settings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.MessageSource;

/**
 * 국외 이전 질문에 저장한 답을 처리방침의 사실로 낸다. 다른 질문의 답과 달리 이 답은 공개 폼의 안내와 동의를 정하므로, 답을 바꾸면 시행 중인 처리방침에 "갱신 필요"가 뜨게 한다.
 */
public class PolicyOverseasFacts implements PolicyFactProvider {

    /** 사실의 이름. 값은 답을 관리자가 읽는 글로 정리한 것이다. */
    public static final String FACT_ANSWERS = "overseas.answers";

    private final Settings settings;

    private final MessageSource messages;

    private final boolean english;

    /**
     * @param settings
     *            설정 저장소
     * @param messages
     *            문구 사전
     * @param english
     *            사이트가 영어 화면을 켰는지. 나중에 켜면 영어 글을 적은 새 버전이 필요하다
     */
    public PolicyOverseasFacts(Settings settings, MessageSource messages, boolean english) {
        this.settings = settings;
        this.messages = messages;
        this.english = english;
    }

    @Override
    public List<PolicyFact> facts() {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        settings.get(PolicyQuestions.ANSWERS)
                .forEach((question, stored) -> answers.put(question, stored.answer()));
        return List.of(PolicyFact.of(FACT_ANSWERS, PolicyOverseas.summary(answers, english, messages)));
    }
}
