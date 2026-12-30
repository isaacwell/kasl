package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 테스트용 사이트가 더하는 처리방침 사실. 회원·신고·댓글·AI 모듈이 없는 코어의 테스트에서 그 모듈들의 사실(가입 방식 {@code member.signup-mode}, 만 14세 미만 가입
 * {@code member.under-14}, 신고 대상 {@code report.targets}, 비회원 댓글 {@code comment.guest}, 방문자 AI {@code ai.*})을 내는 사이트를 흉내
 * 낸다. 기본은 아무 사실도 내지 않는다. 사실을 바꾼 테스트는 끝날 때 {@link Mutable#clear()}로 되돌린다.
 */
@Configuration(proxyBeanMethods = false)
public class TestPolicyFacts {

    @Bean
    Mutable mutableTestPolicyFacts() {
        return new Mutable();
    }

    /**
     * 테스트가 바꾸는 사실 묶음.
     */
    public static final class Mutable implements PolicyFactProvider {

        private final Map<String, String> facts = new TreeMap<>();

        private int collected;

        /** 만 14세 미만 가입을 법정대리인 동의로 켠 사이트의 사실(회원 모듈이 내는 값과 같다). */
        public void enableUnder14() {
            put("member.under-14", "guardian-consent");
            put("member.under-14.guardian", "phone-identity;PT120H");
        }

        /** 회원 모듈이 있는 사이트의 가입 방식(회원 모듈이 내는 값과 같다: open, approval, invite, closed). */
        public void useSignupMode(String mode) {
            put("member.signup-mode", mode);
        }

        /** 신고·임시조치를 하는 콘텐츠가 댓글인 사이트(신고 모듈이 내는 값과 같다). */
        public void useReportTargets() {
            put("report.targets", "comment");
        }

        /** 비회원 댓글을 받는 사이트(신고 모듈과 댓글 모듈이 내는 값과 같다). */
        public void useGuestComments() {
            useReportTargets();
            put("comment.guest", "nickname,password-hash,ip-hash,email-optional,reply-notice-optional");
        }

        /** 방문자 AI를 켠 사이트(AI 모듈이 내는 값과 같다). */
        public void useVisitorAi(String provider, String recipient, String country) {
            put("ai.provider", provider);
            put("ai.visitor-assistant", "true");
            put("ai.transfer.recipient", recipient);
            put("ai.transfer.country", country);
        }

        public synchronized void put(String key, String value) {
            facts.put(key, value);
        }

        public synchronized void clear() {
            facts.clear();
        }

        /** 지금까지 사실을 모은 횟수. */
        public synchronized int collected() {
            return collected;
        }

        @Override
        public synchronized List<PolicyFact> facts() {
            collected++;
            return facts.entrySet()
                    .stream()
                    .map(entry -> PolicyFact.of(entry.getKey(), entry.getValue()))
                    .toList();
        }
    }
}
