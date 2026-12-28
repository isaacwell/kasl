package dev.isaacwell.kasl.web;

import dev.isaacwell.kasl.html.RenderedHtml;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 첫 HTML의 서버 본문에 넣을 값. 코어의 HTML 템플릿 하나가 {@code
 *
<h1>}, 날짜, 본문 HTML, 링크 목록으로 그린다(헤더·메뉴·레이아웃 없음). 검색엔진이 읽는 내용이고 화면은 React가 다시 그린다.
 *
 * @param title
 *            {@code <h1>}의 글
 * @param date
 *            글의 날짜(게시 시각). 없으면 {@code null}
 * @param html
 *            본문의 출력본({@code HtmlBodies.render} 등이 돌려준 값). 다른 글자는 {@code title}, {@code texts}, {@code links}로 넘긴다. 코어는
 *            이 값을 이스케이프하지 않고 그대로 넣는다
 * @param texts
 *            글자 문단(정렬 목록의 항목 이름과 설명처럼 HTML이 아닌 내용). 코어가 이스케이프해 문단으로 그린다
 * @param links
 *            링크 목록(목록 페이지의 글들, 첨부 등). 봇이 따라간다
 * @param titleLang
 *            {@code <h1>} 글의 언어 태그(BCP 47, 예: {@code ko}). 그 언어의 값이 없어 기본 언어 값으로 대신한 이름처럼 페이지의 언어와 다를 수 있을 때만 준다. 페이지의
 *            언어와 다르면 코어가 {@code <h1 lang>}을 붙인다(WCAG 3.1.2). 없으면 {@code null}
 */
public record PageBody(String title, @Nullable Instant date, @Nullable RenderedHtml html, List<String> texts,
        List<PageLink> links, @Nullable String titleLang) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public PageBody {
        texts = List.copyOf(texts);
        links = List.copyOf(links);
    }

    /**
     * 제목의 언어 없이 만든다(제목이 늘 페이지의 언어인 본문).
     */
    public PageBody(String title, @Nullable Instant date, @Nullable RenderedHtml html, List<String> texts,
            List<PageLink> links) {
        this(title, date, html, texts, links, null);
    }

    /**
     * 제목만 있는 본문.
     */
    public static PageBody titled(String title) {
        return new PageBody(title, null, null, List.of(), List.of(), null);
    }

    /** 날짜를 정한다. */
    public PageBody withDate(@Nullable Instant newDate) {
        return new PageBody(title, newDate, html, texts, links, titleLang);
    }

    /** 본문 HTML({@code HtmlBodies.render}의 출력본)을 정한다. */
    public PageBody withHtml(@Nullable RenderedHtml renderedHtml) {
        return new PageBody(title, date, renderedHtml, texts, links, titleLang);
    }

    /** 글자 문단 하나를 더한다. */
    public PageBody withText(String text) {
        List<String> added = new ArrayList<>(texts);
        added.add(text);
        return new PageBody(title, date, html, added, links, titleLang);
    }

    /** 링크 하나를 더한다. */
    public PageBody withLink(String href, String text) {
        List<PageLink> added = new ArrayList<>(links);
        added.add(new PageLink(href, text));
        return new PageBody(title, date, html, texts, added, titleLang);
    }

    /** 링크 목록을 정한다. */
    public PageBody withLinks(List<PageLink> newLinks) {
        return new PageBody(title, date, html, texts, newLinks, titleLang);
    }

    /**
     * 제목 글의 언어를 정한다. 페이지의 언어와 같으면 코어가 {@code lang}을 붙이지 않는다.
     *
     * @param language
     *            언어 태그(BCP 47). {@code null}이면 페이지의 언어로 본다
     */
    public PageBody withTitleLang(@Nullable String language) {
        return new PageBody(title, date, html, texts, links, language);
    }
}
