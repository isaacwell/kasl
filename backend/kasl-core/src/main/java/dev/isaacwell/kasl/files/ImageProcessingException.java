package dev.isaacwell.kasl.files;

/**
 * 이미지 처리기가 처리하지 못했을 때 던진다. 메시지는 개발자용이고 파일 내용이나 원본 주소(일회용 토큰)를 담지 않는다.
 */
public class ImageProcessingException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    /**
     * @param reason
     *            실패의 종류
     * @param message
     *            개발자용 설명
     */
    public ImageProcessingException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /**
     * 실패의 종류.
     */
    public Reason reason() {
        return reason;
    }

    /**
     * 실패의 종류. 어느 것도 자동으로 다시 시도하지 않는다.
     */
    public enum Reason {

        /** imaging이 그 이미지를 처리할 수 없다고 답했다(깨진 파일, 화소 한도). 같은 파일을 다시 올려도 같다. */
        REJECTED,

        /** 앞의 처리가 끝나지 않아 기다리다 그만뒀거나 imaging이 바쁘다고 답했다. 잠시 뒤에는 될 수 있다. */
        BUSY,

        /** imaging 설정이 없거나 imaging에 접속할 수 없다. */
        UNAVAILABLE,

        /** 처리 중에 실패했다: 시간 초과, 연결 끊김(메모리 초과로 종료), 오류 응답, 결과가 기대와 다름. */
        FAILED
    }
}
