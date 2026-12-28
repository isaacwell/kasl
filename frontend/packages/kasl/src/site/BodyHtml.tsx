import { useEffect, useMemo, useRef } from 'react';
import type { RenderedHtml } from '../api/rendered-html.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useLocale } from '../i18n/react.tsx';

/** 태그 하나. 속성 값 안의 `<`·`>`는 태그의 경계로 보지 않는다 */
const TAG = /<(\/?)([a-z][^\s/>]*)(?:"[^"]*"|'[^']*'|[^'">])*>/giu;

/**
 * 표마다 가로 스크롤 상자로 감싼다. 서버 렌더와 브라우저의 첫 그리기가 같게 글자 단계에서 한다.
 * 출력본은 서버가 다시 지은 HTML이라 여는 태그와 닫는 태그의 짝이 맞다.
 */
function wrapTables(html: string): string {
  return html.replace(TAG, (tag, close: string, name: string) => {
    if (name.toLowerCase() !== 'table') return tag;
    return close === '' ? `<div data-kasl-body-table="">${tag}` : `${tag}</div>`;
  });
}

/** 표 상자의 이름: 표의 제목(요약은 뺀다). 제목이 없으면 null */
function captionOf(box: Element): string | null {
  const caption = box.querySelector('caption')?.cloneNode(true) as Element | undefined;
  caption?.querySelector('[data-kasl-table-summary]')?.remove();
  const text = caption?.textContent.trim() ?? '';
  return text === '' ? null : text;
}

export interface BodyHtmlProps {
  /**
   * 서버의 본문 출력 함수가 낸 **출력본** HTML (공개 응답과 미리보기 응답의 `renderedHtml`). 없으면 아무것도 그리지 않는다.
   * 에디터의 저장본이나 사용자가 입력한 글은 타입이 달라 넣을 수 없다.
   */
  html: RenderedHtml | null | undefined;
  /** 바깥 요소에 더할 클래스(폭, 여백 등 사이트의 배치) */
  className?: string;
  /** 본문의 언어가 화면의 언어와 다를 때 (WCAG 3.1.2) */
  lang?: string;
}

/**
 * 에디터로 쓴 본문을 그린다.
 *
 * 출력본은 서버가 허용 목록으로 다시 지은 HTML이다(저장할 때 한 번, 출력할 때 한 번 더 정화한다).
 * 이미지의 주소·`srcset`·`alt`, 표의 제목 칸 연결, 새 창 알림, 동영상 틀은 서버가 이미 채웠으므로 여기서는 그대로 넣기만 한다.
 * 표만 가로 스크롤 상자로 감싼다: 좁은 화면에서 표가 넘치면 페이지가 아니라 그 상자 안에서만 스크롤한다(WCAG 1.4.10). 넘칠 때만 상자가
 * 표 제목을 이름으로 한 `region`이 되고 초점을 받아 화살표 키로 스크롤한다(2.1.1. 넘치지 않으면 Tab이 멈추지 않는다).
 * 모양은 `@isaacwell/kasl/styles/body.css`가 `[data-kasl-body]` 아래에 준다(공개 화면과 관리자 미리보기가 함께 쓴다).
 */
export function BodyHtml({ html, className, lang }: BodyHtmlProps) {
  const ref = useRef<HTMLDivElement>(null);
  const locale = useLocale();
  const wrapped = useMemo(() => wrapTables(html ?? ''), [html]);
  const tableName = kaslI18n.t(lang ?? locale, 'kasl.body.table');
  useEffect(() => {
    const boxes = [...(ref.current?.querySelectorAll('[data-kasl-body-table]') ?? [])];
    if (boxes.length === 0) return undefined;
    const measure = () => {
      for (const box of boxes) {
        if (box.scrollWidth > box.clientWidth + 1) {
          box.setAttribute('tabindex', '0');
          box.setAttribute('role', 'region');
          box.setAttribute('aria-label', captionOf(box) ?? tableName);
        } else {
          for (const name of ['tabindex', 'role', 'aria-label']) box.removeAttribute(name);
        }
      }
    };
    measure();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(measure);
    for (const box of boxes) {
      observer.observe(box);
      if (box.firstElementChild !== null) observer.observe(box.firstElementChild);
    }
    return () => {
      observer.disconnect();
    };
  }, [wrapped, tableName]);
  if (html === null || html === undefined) return null;
  // nosemgrep: kasl-react-dangerous-html -- 규칙이 쓰라고 권하는 코어의 본문 부품 자체다. 서버가 정화한 출력본만 받는다
  return (
    <div
      ref={ref}
      className={className}
      lang={lang}
      data-kasl-body=""
      // 서버가 정화해 낸 출력본만 넣는다
      dangerouslySetInnerHTML={{ __html: wrapped }}
    />
  );
}
