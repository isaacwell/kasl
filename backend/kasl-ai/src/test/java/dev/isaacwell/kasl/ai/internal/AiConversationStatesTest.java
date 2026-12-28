package dev.isaacwell.kasl.ai.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.ai.AiMessage;
import dev.isaacwell.kasl.ai.AiProfile;
import dev.isaacwell.kasl.ai.AiToolCall;
import dev.isaacwell.kasl.ai.AiToolResult;
import dev.isaacwell.kasl.ai.internal.AiConversationStates.Card;
import dev.isaacwell.kasl.ai.internal.AiConversationStates.Conversation;
import dev.isaacwell.kasl.ai.internal.AiExceptions.AiConversationExpiredException;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 서명한 대화: 서명·묶음·기한을 확인하고, 고친 대화와 다른 세션의 대화를 받지 않는다. DB와 공급자가 필요 없다.
 */
class AiConversationStatesTest {

    private static final Duration IDLE = Duration.ofMinutes(30);

    private static AiConversationStates createStates(MutableClock clock, String root) {
        return new AiConversationStates(new ServerKeys(root), clock);
    }

    private static AiConversationStates createStates(MutableClock clock) {
        return createStates(clock, "test-root-value-not-a-real-secret-0001");
    }

    private static Conversation createConversation(AiConversationStates states, String binding) {
        Conversation conversation = states.start(AiProfile.ADMIN_ASSISTANT, binding);
        conversation.messages()
                .add(AiMessage.user("질문"));
        conversation.messages()
                .add(AiMessage.assistant("", List.of(new AiToolCall("call_1", "test_read", "{\"word\":\"가\"}"))));
        conversation.messages()
                .add(AiMessage.toolResults(List.of(new AiToolResult("call_1", "결과", false))));
        conversation.messages()
                .add(AiMessage.assistant("답"));
        conversation.notes()
                .add("- test_write: 관리자가 거절했습니다.");
        conversation.actions()
                .put("card-1", new Card("card-1", "test_write", "{\"name\":\"가\"}", "‘가’를 바꿉니다", "PENDING",
                        AiConversationStates.newNonce(), states.cardExpiry(Duration.ofMinutes(10))));
        conversation.countQuestion();
        conversation.addChars(10);
        return conversation;
    }

    /** 서명은 그대로 두고 본문의 한 글자를 바꾼다. */
    private static String tamper(String token) {
        int dot = token.indexOf('.');
        String body = new String(Base64.getUrlDecoder()
                .decode(token.substring(0, dot)), StandardCharsets.ISO_8859_1);
        char[] chars = body.toCharArray();
        chars[chars.length / 2] = (char) (chars[chars.length / 2] ^ 1);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(new String(chars).getBytes(StandardCharsets.ISO_8859_1)) + token.substring(dot);
    }

    @Nested
    @DisplayName("seal·open 테스트")
    class SealOpenTest {

        @Test
        @DisplayName("서명한 대화를 같은 묶음으로 열면 메시지·도구 호출·사건·카드·질문 수가 그대로 돌아온다")
        void open_sameBinding_restoresConversation() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            String binding = states.adminBinding(1, "session-a");
            Conversation conversation = createConversation(states, binding);

            // When
            Conversation opened = states.open(states.seal(conversation, IDLE), AiProfile.ADMIN_ASSISTANT, binding);

            // Then
            Card card = AiConversationStates.find(opened, "card-1");
            assertThat(List.of(opened.id(), String.valueOf(opened.messages()), String.valueOf(opened.notes()), String
                    .valueOf(card == null ? null : card.arguments()), String.valueOf(opened.questions()),
                    String.valueOf(
                            opened.chars())))
                    .containsExactly(
                            conversation.id(), String.valueOf(conversation.messages()), String.valueOf(conversation
                                    .notes()),
                            "{\"name\":\"가\"}", "1", "10");
        }

        @Test
        @DisplayName("본문을 고친 대화(카드의 인자 등)는 서명이 맞지 않아 410이다")
        void open_tamperedBody_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            String binding = states.adminBinding(1, "session-a");
            String token = states.seal(createConversation(states, binding), IDLE);

            // When, Then
            assertThatThrownBy(() -> states.open(tamper(token), AiProfile.ADMIN_ASSISTANT, binding)).isInstanceOf(
                    AiConversationExpiredException.class);
        }

        @Test
        @DisplayName("다른 로그인 세션(또는 다른 관리자)에서는 이어 쓸 수 없다")
        void open_otherSession_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            String token = states.seal(createConversation(states, states.adminBinding(1, "session-a")), IDLE);

            // When, Then
            assertThatThrownBy(() -> states.open(token, AiProfile.ADMIN_ASSISTANT, states.adminBinding(1,
                    "session-b"))).isInstanceOf(AiConversationExpiredException.class);
        }

        @Test
        @DisplayName("관리자 대화를 방문자 대화로 열 수 없다(용도마다 키가 다르다)")
        void open_otherProfile_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            String binding = states.adminBinding(1, "session-a");
            String token = states.seal(createConversation(states, binding), IDLE);

            // When, Then
            assertThatThrownBy(() -> states.open(token, AiProfile.VISITOR_ASSISTANT, binding)).isInstanceOf(
                    AiConversationExpiredException.class);
        }

        @Test
        @DisplayName("기한(마지막으로 쓴 때부터 conversation-idle)이 지나면 410이다")
        void open_afterIdle_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            String binding = states.adminBinding(1, "session-a");
            String token = states.seal(createConversation(states, binding), IDLE);
            clock.advance(IDLE.plusSeconds(1));

            // When, Then
            assertThatThrownBy(() -> states.open(token, AiProfile.ADMIN_ASSISTANT, binding)).isInstanceOf(
                    AiConversationExpiredException.class);
        }

        @Test
        @DisplayName("방문자 대화는 날짜(한국 시간)에 묶여 날이 바뀌면 이어 쓸 수 없다")
        void open_visitorNextDay_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            Conversation conversation = states.start(AiProfile.VISITOR_ASSISTANT, states.visitorBinding(
                    "browser-session-1"));
            String token = states.seal(conversation, Duration.ofDays(2));
            clock.advance(Duration.ofDays(1));

            // When, Then
            assertThatThrownBy(() -> states.open(token, AiProfile.VISITOR_ASSISTANT, states.visitorBinding(
                    "browser-session-1"))).isInstanceOf(AiConversationExpiredException.class);
        }

        @Test
        @DisplayName("서버 비밀 값이 바뀌면 지난 대화는 이어 쓸 수 없다")
        void open_otherServerKey_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates first = createStates(clock, "test-root-value-not-a-real-secret-0001");
            AiConversationStates second = createStates(clock, "test-root-value-not-a-real-secret-0002");
            String token = first.seal(createConversation(first, first.adminBinding(1, "s")), IDLE);

            // When, Then
            assertThatThrownBy(() -> second.open(token, AiProfile.ADMIN_ASSISTANT, second.adminBinding(1, "s")))
                    .isInstanceOf(AiConversationExpiredException.class);
        }

        @Test
        @DisplayName("모양이 틀렸거나 너무 큰 글은 410이다")
        void open_malformedOrHuge_isExpired() {
            // Given
            MutableClock clock = new MutableClock();
            AiConversationStates states = createStates(clock);
            String binding = states.adminBinding(1, "s");
            String huge = "a".repeat(AiConversationStates.MAX_TOKEN_CHARS + 1) + ".b";

            // When, Then
            assertThat(List.of(failsToOpen(states, "not-a-token", binding), failsToOpen(states, "a.b.c", binding),
                    failsToOpen(states, huge, binding))).containsExactly(true, true, true);
        }

        private boolean failsToOpen(AiConversationStates states, String token, String binding) {
            try {
                states.open(token, AiProfile.ADMIN_ASSISTANT, binding);
                return false;
            } catch (AiConversationExpiredException e) {
                return true;
            }
        }

        @Test
        @DisplayName("묶음 값에는 세션 식별자가 그대로 들어가지 않는다(해시)")
        void adminBinding_sessionId_isHashed() {
            // Given
            AiConversationStates states = createStates(new MutableClock());

            // When
            String binding = states.adminBinding(1, "session-identifier-value");

            // Then
            assertThat(binding).doesNotContain("session-identifier-value")
                    .hasSize(32);
        }
    }
}
