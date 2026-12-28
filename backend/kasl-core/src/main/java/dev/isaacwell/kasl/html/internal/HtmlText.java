package dev.isaacwell.kasl.html.internal;

/**
 * 글자 노드. 값은 이스케이프하지 않은 글자다({@link HtmlWriter}가 쓸 때 이스케이프한다).
 */
public record HtmlText(String text) implements HtmlNode {
}
