package dev.isaacwell.kasl.ai;

/**
 * 도구가 실패했을 때 던진다. <b>메시지는 모델에게 그대로 전해지므로</b> 내부 정보(경로, SQL, 사람 이름)를 담지 않는다. 모델은 이 글을 읽고 사용자에게 설명하거나 다른 방법을 찾는다.
 */
public class AiToolException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 만든다. */
    public AiToolException(String message) {
        super(message);
    }
}
