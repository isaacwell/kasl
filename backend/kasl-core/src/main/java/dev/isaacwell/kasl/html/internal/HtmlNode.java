package dev.isaacwell.kasl.html.internal;

/**
 * 정화기가 다시 만든 본문의 노드: 요소({@link HtmlElement}) 아니면 글자({@link HtmlText}).
 */
public sealed interface HtmlNode permits HtmlElement, HtmlText {
}
