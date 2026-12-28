package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiMessage;
import dev.isaacwell.kasl.ai.AiProfile;
import dev.isaacwell.kasl.ai.AiToolCall;
import dev.isaacwell.kasl.ai.AiToolResult;
import dev.isaacwell.kasl.ai.internal.AiExceptions.AiConversationExpiredException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.security.ServerKeys;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 서명한 대화. 서버는 대화를 메모리에도 DB에도 두지 않는다: 다음 차례에 필요한 것(질문, 답, 도구 호출과 그 결과, 모델에게 알릴 도구 사건, 확인 카드)을 묶어 HMAC-SHA256으로 서명해 돌려주고,
 * 브라우저가 탭 저장소({@code sessionStorage})에 두었다가 다음 질문과 함께 보낸다.
 *
 * <ul>
 * <li><b>모양</b>: {@code <본문>.<서명>}. 본문은 JSON을 deflate로 줄인 뒤 base64url로 적은 것이고 서명은 본문 글자의 HMAC이다. 서명은 암호화가 아니다: 대화는 그
 * 사람이 쓴 것과 그 사람이 볼 수 있는 도구 결과뿐이다.
 * <li><b>키</b>: 서버 비밀 값에서 용도별로 파생한다({@link ServerKeys}): 관리자 대화와 방문자 대화의 키가 다르다. 새 운영 비밀 값을 늘리지 않는다.
 * <li><b>묶음</b>: 관리자 대화는 그 관리자와 <b>로그인 세션 식별자</b>에, 방문자 대화는 방문자 세션 값({@code sessionId})과 <b>날짜</b>(한국 시간)에 묶인다. 다른 세션,
 * 다른 날에는 이어 쓸 수 없다. 묶음 값은 해시로만 담는다(세션 식별자가 브라우저 저장소에 남지 않게).
 * <li><b>기한</b>: 마지막으로 쓴 때부터 {@code conversation-idle}.
 * <li><b>확인 카드</b>도 서명된 본문에 있어 인자를 바꿀 수 없다. 카드마다 일회용 번호가 있고, 실행·거절할 때 DB에 적어 두 번 쓰지 못하게 한다({@link AiActionNonces}).
 * </ul>
 * 서명이 맞지 않거나, 묶음이 다르거나, 기한이 지났거나, 너무 크면 410 {@code ai-conversation-expired}다.
 */
public class AiConversationStates {

    /** 받을 수 있는 서명된 대화의 최대 글자 수. 서버가 내는 것은 대화의 글자 수 상한 때문에 이보다 훨씬 작다. */
    public static final int MAX_TOKEN_CHARS = 1_000_000;

    /** 풀어낸 본문의 최대 바이트 수. */
    static final int MAX_PAYLOAD_BYTES = 4 * 1024 * 1024;

    private static final int VERSION = 1;

    private static final String HMAC = "HmacSHA256";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder()
            .withoutPadding();

    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final byte[] adminKey;

    private final byte[] visitorKey;

    private final byte[] bindingKey;

    private final Clock clock;

    public AiConversationStates(ServerKeys keys, Clock clock) {
        this.adminKey = keys.derive("kasl.ai.conversation.admin");
        this.visitorKey = keys.derive("kasl.ai.conversation.visitor");
        this.bindingKey = keys.derive("kasl.ai.conversation.binding");
        this.clock = clock;
    }

    /** 관리자 대화의 묶음: 그 관리자의 그 로그인 세션. */
    public String adminBinding(long adminId, String sessionId) {
        return mac(bindingKey, "admin\n" + adminId + "\n" + sessionId);
    }

    /** 방문자 대화의 묶음: 그 방문자 세션 값의 오늘(한국 시간). */
    public String visitorBinding(String sessionId) {
        return mac(bindingKey, "visitor\n" + sessionId + "\n" + KstTime.toDate(clock.instant()));
    }

    /** 새 대화. */
    public Conversation start(AiProfile profile, String binding) {
        return new Conversation(profile, UUID.randomUUID()
                .toString(), binding, 0, 0, new ArrayList<>(), new ArrayList<>(), new LinkedHashMap<>());
    }

    /**
     * 서명된 대화를 연다.
     *
     * @throws AiConversationExpiredException
     *             서명·묶음·기한·크기가 맞지 않을 때
     */
    public Conversation open(String token, AiProfile profile, String binding) {
        if (token.length() > MAX_TOKEN_CHARS) {
            throw new AiConversationExpiredException();
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot != token.lastIndexOf('.')) {
            throw new AiConversationExpiredException();
        }
        String body = token.substring(0, dot);
        byte[] signature;
        try {
            signature = DECODER.decode(token.substring(dot + 1));
        } catch (IllegalArgumentException e) {
            throw new AiConversationExpiredException();
        }
        if (!MessageDigest.isEqual(signature, rawMac(key(profile), body))) {
            throw new AiConversationExpiredException();
        }
        Stored stored;
        try {
            stored = JSON.readValue(inflate(DECODER.decode(body)), Stored.class);
        } catch (IllegalArgumentException | JacksonException | DataFormatException e) {
            throw new AiConversationExpiredException();
        }
        if (stored.v() != VERSION || !profile.name()
                .equals(stored.profile()) || !MessageDigest.isEqual(binding.getBytes(StandardCharsets.UTF_8),
                        stored
                                .binding()
                                .getBytes(StandardCharsets.UTF_8))
                || Instant.ofEpochSecond(stored.expiresAt())
                        .isBefore(clock.instant())) {
            throw new AiConversationExpiredException();
        }
        List<AiMessage> messages = new ArrayList<>();
        for (StoredMessage message : stored.messages()) {
            messages.add(message.toMessage());
        }
        Map<String, Card> actions = new LinkedHashMap<>();
        for (Card card : stored.actions()) {
            actions.put(card.id(), card);
        }
        return new Conversation(profile, stored.id(), stored.binding(), stored.questions(), stored.chars(), messages,
                new ArrayList<>(stored.notes()), actions);
    }

    /**
     * 대화에 서명한다. 기한은 지금부터 {@code idle}이다.
     */
    public String seal(Conversation conversation, Duration idle) {
        List<StoredMessage> messages = new ArrayList<>();
        for (AiMessage message : conversation.messages()) {
            messages.add(StoredMessage.of(message));
        }
        Stored stored = new Stored(VERSION, conversation.profile()
                .name(), conversation.id(), conversation.binding(),
                clock.instant()
                        .plus(idle)
                        .getEpochSecond(),
                conversation.questions(), conversation.chars(), messages, List.copyOf(conversation.notes()), List
                        .copyOf(conversation.actions()
                                .values()));
        String body = ENCODER.encodeToString(deflate(JSON.writeValueAsBytes(stored)));
        return body + "." + ENCODER.encodeToString(rawMac(key(conversation.profile()), body));
    }

    private byte[] key(AiProfile profile) {
        return profile == AiProfile.ADMIN_ASSISTANT ? adminKey : visitorKey;
    }

    private static String mac(byte[] key, String text) {
        return HexFormat.of()
                .formatHex(rawMac(key, text), 0, 16);
    }

    private static byte[] rawMac(byte[] key, String text) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }

    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setInput(input);
            deflater.finish();
            ByteArrayOutputStream output = new ByteArrayOutputStream(Math.max(64, input.length / 3));
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                output.write(buffer, 0, deflater.deflate(buffer));
            }
            return output.toByteArray();
        } finally {
            deflater.end();
        }
    }

    /** 서명을 확인한 본문만 푼다. 그래도 크기에 상한을 둔다. */
    private static byte[] inflate(byte[] input) throws DataFormatException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(input);
            ByteArrayOutputStream output = new ByteArrayOutputStream(input.length * 3);
            byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    throw new DataFormatException("압축한 본문이 중간에 끊겼습니다");
                }
                output.write(buffer, 0, count);
                if (output.size() > MAX_PAYLOAD_BYTES) {
                    throw new DataFormatException("본문이 너무 큽니다");
                }
            }
            return output.toByteArray();
        } finally {
            inflater.end();
        }
    }

    /**
     * 열어 둔 대화 하나(이 요청 안에서만 고친다).
     */
    public static final class Conversation {

        private final AiProfile profile;

        private final String id;

        private final String binding;

        private int questions;

        private long chars;

        private final List<AiMessage> messages;

        private final List<String> notes;

        private final Map<String, Card> actions;

        Conversation(AiProfile profile, String id, String binding, int questions, long chars, List<AiMessage> messages,
                List<String> notes, Map<String, Card> actions) {
            this.profile = profile;
            this.id = id;
            this.binding = binding;
            this.questions = questions;
            this.chars = chars;
            this.messages = messages;
            this.notes = notes;
            this.actions = actions;
        }

        /** 프로필. */
        public AiProfile profile() {
            return profile;
        }

        /** 대화 식별자(감사 기록에 남는다). */
        public String id() {
            return id;
        }

        String binding() {
            return binding;
        }

        /** 지금까지 받은 질문 수. */
        public int questions() {
            return questions;
        }

        void countQuestion() {
            questions++;
        }

        /** 대화에 쌓인 글자 수(어림). */
        public long chars() {
            return chars;
        }

        void addChars(long count) {
            chars += count;
        }

        /** 메시지(고칠 수 있다). */
        public List<AiMessage> messages() {
            return messages;
        }

        /** 다음 질문에 앞서 모델에게 알릴 도구 사건(고칠 수 있다). */
        public List<String> notes() {
            return notes;
        }

        /** 확인 카드(고칠 수 있다). */
        public Map<String, Card> actions() {
            return actions;
        }
    }

    /**
     * 변경 작업의 확인 카드.
     *
     * @param id
     *            카드 id
     * @param tool
     *            도구 이름
     * @param arguments
     *            인자(JSON 객체 글자). 서명 안에 있어 바꿀 수 없다
     * @param summary
     *            카드에 보일 설명(만들 때 그린 글)
     * @param status
     *            {@code PENDING}, {@code EXECUTED}, {@code REJECTED}, {@code FAILED}
     * @param nonce
     *            일회용 번호. 실행·거절할 때 DB에 적는다
     * @param expiresAt
     *            유효 시간의 끝(초)
     */
    public record Card(String id, String tool, String arguments, String summary, String status, String nonce,
            long expiresAt) {

        /** 상태를 바꾼 카드. */
        Card withStatus(String next) {
            return new Card(id, tool, arguments, summary, next, nonce, expiresAt);
        }
    }

    /** 서명하는 본문. 이름은 짧게 둔다(브라우저 저장소의 크기). */
    record Stored(int v, String profile, String id, String binding, long expiresAt, int questions, long chars,
            List<StoredMessage> messages, List<String> notes, List<Card> actions) {

        Stored {
            messages = messages == null ? List.of() : messages;
            notes = notes == null ? List.of() : notes;
            actions = actions == null ? List.of() : actions;
        }
    }

    /** 메시지 하나(이미지는 대화에 들어가지 않는다). */
    record StoredMessage(String role, String text, List<AiToolCall> calls, List<AiToolResult> results) {

        StoredMessage {
            text = text == null ? "" : text;
            calls = calls == null ? List.of() : calls;
            results = results == null ? List.of() : results;
        }

        static StoredMessage of(AiMessage message) {
            return new StoredMessage(message.role()
                    .name(), message.text(), message.toolCalls(), message.toolResults());
        }

        AiMessage toMessage() {
            return new AiMessage(AiMessage.Role.valueOf(role), text, List.of(), calls, results);
        }
    }

    /** 이 대화의 카드 가운데 아직 기다리는 것. */
    static List<Card> pending(Conversation conversation) {
        List<Card> pending = new ArrayList<>();
        for (Card card : conversation.actions()
                .values()) {
            if ("PENDING".equals(card.status())) {
                pending.add(card);
            }
        }
        return pending;
    }

    /** 카드의 일회용 번호(128비트 난수). */
    static String newNonce() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    /** 기한이 지난 카드인지. */
    boolean expired(Card card) {
        return Instant.ofEpochSecond(card.expiresAt())
                .isBefore(clock.instant());
    }

    /** 카드의 기한. */
    long cardExpiry(Duration validity) {
        return clock.instant()
                .plus(validity)
                .getEpochSecond();
    }

    /** 대화 안의 그 카드. 없으면 {@code null}. */
    static @Nullable Card find(Conversation conversation, String actionId) {
        return conversation.actions()
                .get(actionId);
    }
}
