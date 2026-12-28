// @vitest-environment jsdom
import { cleanup, render } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { rendered } from '../styleguide/rendered-html.ts';
import { BodyHtml } from '../src/site/BodyHtml.tsx';
import { Prose } from '../src/site-ui/parts.tsx';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

const TABLE = '<table><tbody><tr><td><p>칸</p></td></tr></tbody></table>';

const boxes = () => [...document.querySelectorAll('[data-kasl-body-table]')];

/** jsdom은 배치를 하지 않는다: 상자의 보이는 폭과 내용의 폭을 정한다 */
function layout(clientWidth: number, scrollWidth: number) {
  vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(clientWidth);
  vi.spyOn(Element.prototype, 'scrollWidth', 'get').mockReturnValue(scrollWidth);
}

describe('BodyHtml의 표', () => {
  it('표마다 가로 스크롤 상자로 감싸고, 표가 없는 본문은 그대로 둔다', () => {
    const { container, unmount } = render(
      <BodyHtml html={rendered(`<p>앞</p>${TABLE}<p>사이</p>${TABLE}`)} />,
    );
    expect(boxes().map((box) => box.innerHTML)).toEqual([TABLE, TABLE]);
    expect([...container.firstElementChild!.children].map((each) => each.tagName)).toEqual([
      'P',
      'DIV',
      'P',
      'DIV',
    ]);
    unmount();

    render(<BodyHtml html={rendered('<p>표가 없는 글</p>')} />);
    expect(document.querySelector('[data-kasl-body]')?.innerHTML).toBe('<p>표가 없는 글</p>');
  });

  it('속성 값 안의 <table>은 표로 보지 않는다', () => {
    const { container } = render(<BodyHtml html={rendered('<img alt="<table> 태그 </table>">')} />);

    expect(boxes()).toEqual([]);
    expect(container.querySelector('img')?.alt).toBe('<table> 태그 </table>');
  });

  it('표가 넘치면 상자가 표 제목을 이름으로 한 영역이 되어 초점을 받는다. 요약은 이름에 넣지 않는다', () => {
    layout(300, 600);
    const caption =
      '<caption><span data-kasl-table-title>행사 일정</span><span data-kasl-table-summary>날짜별 장소</span></caption>';
    render(<BodyHtml html={rendered(TABLE.replace('<tbody>', `${caption}<tbody>`) + TABLE)} />);

    const [named, plain] = boxes();
    expect(named?.getAttribute('role')).toBe('region');
    expect(named?.getAttribute('tabindex')).toBe('0');
    expect(named?.getAttribute('aria-label')).toBe('행사 일정');
    expect(plain?.getAttribute('aria-label')).toBe('표');
  });

  it('넘치지 않으면 초점을 받지 않고 영역도 아니다', () => {
    layout(300, 300);
    render(<BodyHtml html={rendered(TABLE)} />);

    for (const name of ['tabindex', 'role', 'aria-label']) {
      expect(boxes()[0]?.hasAttribute(name), name).toBe(false);
    }
  });
});

describe('BodyHtml이 받는 값', () => {
  it('정화하지 않은 문자열을 넣으면 타입 오류다', () => {
    const raw: string = '<p>글</p>';
    // @ts-expect-error 저장본이나 입력한 글 같은 보통의 문자열
    expect(<BodyHtml html={raw} />).toBeDefined();
    // @ts-expect-error 문자열을 이어 붙이면 출력본이 아니다
    expect(<BodyHtml html={rendered('<p>글</p>') + raw} />).toBeDefined();
    // @ts-expect-error 사이트의 본문 부품도 같다
    expect(<Prose html={raw} />).toBeDefined();
  });

  it('출력본이 없으면 아무것도 그리지 않는다', () => {
    const { container } = render(<BodyHtml html={null} />);

    expect(container.childElementCount).toBe(0);
  });
});
