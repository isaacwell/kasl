package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 게이트웨이에 맡기는 단발 작업 하나. {@link #builder(String, AdminPrincipal)}로 만든다.
 *
 * @param task
 *            작업의 이름
 * @param admin
 *            요청한 관리자. 권한과 관리자별 한도, 감사 기록의 행위자다
 * @param inputs
 *            입력(이름 → 글). 지시가 아닌 자료로 구분해 보낸다
 * @param images
 *            이미지 입력(이미지를 받는 작업만)
 * @param pseudonyms
 *            가명 처리할 값(이름, IP 등). 보낼 때 임시 기호로 바꾸고 응답에서 되돌린다
 * @param personalDataConfirmed
 *            입력의 전화번호·이메일을 사람이 확인하고 보내기로 했는지
 * @param target
 *            편집 화면의 작업이면 그 화면의 글(권한 확인에 쓴다). 없으면 {@code null}
 */
public record AiRequest(String task, AdminPrincipal admin, Map<String, String> inputs, List<AiImage> images,
        List<String> pseudonyms, boolean personalDataConfirmed, @Nullable AiEditTarget target) {

    public AiRequest {
        inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
        images = List.copyOf(images);
        pseudonyms = List.copyOf(pseudonyms);
    }

    /** 요청을 만들기 시작한다. */
    public static Builder builder(String task, AdminPrincipal admin) {
        return new Builder(task, admin);
    }

    /** {@link AiRequest}를 만든다. */
    public static final class Builder {

        private final String task;

        private final AdminPrincipal admin;

        private final Map<String, String> inputs = new LinkedHashMap<>();

        private final List<AiImage> images = new ArrayList<>();

        private final List<String> pseudonyms = new ArrayList<>();

        private boolean personalDataConfirmed;

        private @Nullable AiEditTarget target;

        private Builder(String task, AdminPrincipal admin) {
            this.task = task;
            this.admin = admin;
        }

        /** 입력 하나. */
        public Builder input(String name, String text) {
            inputs.put(name, text);
            return this;
        }

        /** 입력 여럿. */
        public Builder inputs(Map<String, String> values) {
            inputs.putAll(values);
            return this;
        }

        /** 이미지 하나. */
        public Builder image(AiImage image) {
            images.add(image);
            return this;
        }

        /** 가명 처리할 값. 빈 값은 무시한다. */
        public Builder pseudonym(String value) {
            if (!value.isBlank()) {
                pseudonyms.add(value);
            }
            return this;
        }

        /** 입력의 전화번호·이메일을 사람이 확인했다. */
        public Builder personalDataConfirmed(boolean confirmed) {
            this.personalDataConfirmed = confirmed;
            return this;
        }

        /** 편집 화면의 작업이 다루는 글. */
        public Builder target(@Nullable AiEditTarget editTarget) {
            this.target = editTarget;
            return this;
        }

        /** 요청을 만든다. */
        public AiRequest build() {
            return new AiRequest(task, admin, inputs, images, pseudonyms, personalDataConfirmed, target);
        }
    }
}
