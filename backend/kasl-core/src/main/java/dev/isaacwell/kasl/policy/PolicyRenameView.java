package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.RenderedHtml;

/**
 * "이름만 바꾼 새 버전" 도우미: 초안의 본문에 적힌 옛 처리자 이름을 지금 이름으로 바꾼 본문. 화면이 차이를 보이고 확인을 받은 뒤 편집기에 넣고, 관리자가 저장한다.
 *
 * @param from
 *            옛 이름(직전 버전의 처리자 이름)
 * @param to
 *            지금 이름
 * @param bodyHtml
 *            바꾼 본문(저장본). 바로 뒤의 조사를 새 이름에 맞췄다
 * @param renderedHtml
 *            바꾼 본문의 출력본(차이표에 쓴다)
 * @param count
 *            바꾼 곳의 수
 */
@ModuleApi
public record PolicyRenameView(String from, String to, String bodyHtml, RenderedHtml renderedHtml, int count) {
}
