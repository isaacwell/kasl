package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 올린 파일을 받지 않을 때 던진다. 응답의 {@code code}는 프론트 업로드 부품의 {@code UploadErrorCode}와 같은 이름이다
 * ({@code frontend/packages/kasl/src/editor/upload/types.ts}).
 */
public class UploadRejectedException extends ApiException {

    private final Reason reason;

    /**
     * @param reason
     *            받지 않는 이유
     */
    public UploadRejectedException(Reason reason) {
        super(reason.status, reason.code, reason.messageKey);
        this.reason = reason;
    }

    /**
     * @param reason
     *            받지 않는 이유
     * @param messageKey
     *            기본 문구 대신 쓸 메시지 키(예: 이미지 형식별 안내)
     * @param messageArguments
     *            메시지의 자리 값
     */
    public UploadRejectedException(Reason reason, String messageKey, Object... messageArguments) {
        super(reason.status, reason.code, messageKey, messageArguments);
        this.reason = reason;
    }

    /**
     * 받지 않는 이유.
     */
    public Reason reason() {
        return reason;
    }

    /**
     * 받지 않는 이유. 괄호 안은 응답의 상태 코드와 {@code code}다.
     */
    public enum Reason {

        /**
         * 악성프로그램 검사에서 탐지됐거나, 서버의 실시간 백신이 받은 파일을 지우거나 막거나 바꿨다 (422 {@code blocked}). 둘의 구분은 감사 로그의 {@code detected_by}에만
         * 있다.
         */
        BLOCKED(HttpStatus.UNPROCESSABLE_CONTENT, "blocked"),

        /** 검사기가 응답하지 않는다. 검사 없이 저장하지 않는다 (503 {@code scanUnavailable}). */
        SCAN_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "scanUnavailable"),

        /** 암호가 걸렸거나 너무 복잡해 검사할 수 없다 (422 {@code unscannable}). */
        UNSCANNABLE(HttpStatus.UNPROCESSABLE_CONTENT, "unscannable"),

        /** 매크로가 든 문서다(매크로 전용 형식, OOXML 안의 매크로, {@code clamd}가 알린 옛 형식 문서의 매크로) (422 {@code macro}). */
        MACRO(HttpStatus.UNPROCESSABLE_CONTENT, "macro"),

        /** 받지 않는 형식이거나 확장자와 내용이 다르다 (415 {@code unsupported}). */
        UNSUPPORTED(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported"),

        /** 문서 용량 한도를 넘었다 (413 {@code tooLarge}). */
        TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "tooLarge"),

        /** 이미지 원본의 용량·화소 한도를 넘었다 (413 {@code overLimit}). */
        OVER_LIMIT(HttpStatus.CONTENT_TOO_LARGE, "overLimit"),

        /** 이미지의 세로가 슬롯 상한을 넘었다 (422 {@code tooTall}). */
        TOO_TALL(HttpStatus.UNPROCESSABLE_CONTENT, "tooTall"),

        /** 인터레이스 PNG다 (422 {@code interlaced}). */
        INTERLACED(HttpStatus.UNPROCESSABLE_CONTENT, "interlaced"),

        /**
         * 그 밖의 이유로 저장하지 못했다 (500 {@code failed}): 임시 파일에 쓰기·디스크에 내리기 실패, 저장소 전체의 문제(같은 폴더의 확인 파일도 실패), imaging 실패 등. 받은
         * 뒤 그 파일에만 생긴 이상은 이것이 아니라 {@link #BLOCKED}다.
         */
        FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "failed");

        private final HttpStatus status;

        private final String code;

        private final String messageKey;

        Reason(HttpStatus status, String code) {
            this.status = status;
            this.code = code;
            this.messageKey = "kasl.files.upload.error." + code;
        }

        /**
         * 응답의 {@code code}.
         */
        public String code() {
            return code;
        }

        /**
         * 기본 문구의 메시지 키.
         */
        public String messageKey() {
            return messageKey;
        }
    }
}
