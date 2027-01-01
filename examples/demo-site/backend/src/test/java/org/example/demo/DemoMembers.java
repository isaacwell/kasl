package org.example.demo;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.LogLeakMarkers;

/**
 * 여러 기능의 테스트가 함께 쓰는 도우미: 실제 가입·로그인으로 회원을 만든다. 이메일과 비밀번호는 지어낸 값이고 로그 누출 검사에 알린다. 기능 패키지끼리는 서로 참조할 수 없어 공통 패키지에 둔다.
 */
public final class DemoMembers {

    public static final String PASSWORD = "Maple-Harbor-Lantern-27";

    private DemoMembers() {
    }

    /** 이 이름으로 가입하는 회원의 이메일. */
    public static String emailOf(String name) {
        String local = "demo-member-" + name + "-0199";
        LogLeakMarkers.register(local, PASSWORD);
        return local + "@example.org";
    }

    /** 코드로 이메일을 확인하고 가입한 뒤 로그인한 브라우저. 닉네임은 "회원 {name}"이다. */
    public static AdminBrowser create(AdminTestClient admins, CapturedMails mails, String name) {
        String email = emailOf(name);
        AdminBrowser browser = admins.newBrowser();
        // 가입은 이메일 → 6자리 코드 → 정보 순서다
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + email + "\"}");
        String code = mails.codeOf(mails.lastTo(email));
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + code + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD + "\",\"nickname\":\"" + "회원 " + name
                + "\",\"ageOver14\":true,\"termsVersion\":1}");
        browser.postJson("/api/member/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                + "\"}");
        return browser;
    }
}
