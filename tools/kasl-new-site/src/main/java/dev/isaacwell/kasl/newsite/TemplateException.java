package dev.isaacwell.kasl.newsite;

import java.io.Serial;

/** 템플릿 파일이 틀렸다(모르는 이름, 남은 <code>{{</code> 등). 사용자가 아니라 템플릿 원본의 잘못이라 생성기는 종료 코드 1로 멈춘다. */
public class TemplateException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public TemplateException(String message) {
        super(message);
    }
}
