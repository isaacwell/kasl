package dev.isaacwell.kasl.i18n.internal;

import java.util.List;

/**
 * 코어의 문구 사전 파일. 키의 영역({@code kasl.<영역>.})마다 파일 하나({@code messages/kasl/<파일>.properties}, 영어는 {@code _en})이고 작은 영역은 가까운
 * 파일에 묶는다. 영역과 파일의 짝은 {@code CoreMessageFilesTest}가 본다. 한 키는 한 파일에만 있다(빌드의 {@code checkKaslMessages})라 파일의 순서는 찾는 결과를
 * 바꾸지 않는다.
 */
public final class CoreMessages {

    /** 코어 사전 파일들이 있는 클래스패스 폴더. */
    public static final String DIRECTORY = "messages/kasl/";

    /** 파일 이름(확장자와 언어 접미어 없이). 새 파일을 더하면 여기에도 적는다. */
    public static final List<String> FILES = List.of("audit", "auth", "content", "error", "files", "forms",
            "incident-notice", "launch", "mail", "ops", "policy", "privacy", "retention", "review", "sales", "settings",
            "terms", "type");

    /** {@code MessageSource}에 넣을 기본 이름({@code messages/kasl/audit} 등). */
    public static final List<String> BASENAMES = FILES.stream()
            .map(file -> DIRECTORY + file)
            .toList();

    private CoreMessages() {
    }
}
