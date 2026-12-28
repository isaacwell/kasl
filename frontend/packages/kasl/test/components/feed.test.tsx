// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Feed as HeadlessFeed } from '../../src/headless/Feed.tsx';
import { Feed } from '../../src/ui/Feed.tsx';

/*
 * APG Feed (https://www.w3.org/WAI/ARIA/apg/patterns/feed/)의 키보드 표와 역할·속성 표.
 */

afterEach(() => {
  cleanup();
});

const items = [1, 2, 3, 4].map((index) => ({
  id: `a${String(index)}`,
  title: `Article ${String(index)}`,
  description: `Summary ${String(index)}`,
  content: <a href={`#a${String(index)}`}>{`Read ${String(index)}`}</a>,
}));

const article = (index: number) =>
  screen.getByRole('article', { name: `Article ${String(index)}` });

function Page({
  Component,
  ...props
}: { Component: typeof Feed } & Partial<Parameters<typeof Feed>[0]>) {
  return (
    <>
      <button type="button">Before</button>
      <Component items={items} label="News" headingLevel={3} {...props} />
      <button type="button">After</button>
    </>
  );
}

describe.each([
  ['headless', HeadlessFeed],
  ['ui', Feed],
] as const)('%s Feed', (_, Component) => {
  describe('역할·속성', () => {
    it('이름이 있는 role="feed" 안에 글(article)이 있고, 글마다 초점을 받는다', () => {
      render(<Page Component={Component} />);

      const feed = screen.getByRole('feed', { name: 'News' });
      const articles = within(feed).getAllByRole('article');
      expect(articles).toHaveLength(4);
      expect(articles.every((element) => element.tabIndex === 0)).toBe(true);
    });

    it('글의 이름은 제목(지정한 단계), 설명은 요약이다', () => {
      render(<Page Component={Component} />);

      expect(within(article(2)).getByRole('heading', { level: 3 }).textContent).toBe('Article 2');
      const describedBy = article(2).getAttribute('aria-describedby')!;
      expect(document.getElementById(describedBy)?.textContent).toBe('Summary 2');
    });

    it('aria-posinset은 위치, aria-setsize는 전체 수다. 전체를 모르면 -1이다', () => {
      const { unmount } = render(<Page Component={Component} total={10} />);
      expect([
        article(3).getAttribute('aria-posinset'),
        article(3).getAttribute('aria-setsize'),
      ]).toEqual(['3', '10']);
      unmount();

      render(<Page Component={Component} />);
      expect(article(1).getAttribute('aria-setsize')).toBe('-1');
    });

    it('불러오는 동안 피드는 aria-busy="true"다', () => {
      const { rerender } = render(
        <Page Component={Component} loading hasMore onLoadMore={() => undefined} />,
      );
      expect(screen.getByRole('feed').getAttribute('aria-busy')).toBe('true');

      rerender(<Page Component={Component} />);
      expect(screen.getByRole('feed').getAttribute('aria-busy')).toBe('false');
    });
  });

  describe('키보드', () => {
    it('PageDown은 다음 글, PageUp은 이전 글로 초점을 옮긴다. 글 안의 링크에서도 된다', () => {
      render(<Page Component={Component} />);

      article(1).focus();
      fireEvent.keyDown(article(1), { key: 'PageDown' });
      expect(document.activeElement).toBe(article(2));

      const link = within(article(2)).getByRole('link');
      link.focus();
      fireEvent.keyDown(link, { key: 'PageDown' });
      expect(document.activeElement).toBe(article(3));
      fireEvent.keyDown(article(3), { key: 'PageUp' });
      expect(document.activeElement).toBe(article(2));
    });

    it('처음과 끝에서는 더 가지 않는다', () => {
      render(<Page Component={Component} />);

      article(1).focus();
      fireEvent.keyDown(article(1), { key: 'PageUp' });
      expect(document.activeElement).toBe(article(1));
      article(4).focus();
      fireEvent.keyDown(article(4), { key: 'PageDown' });
      expect(document.activeElement).toBe(article(4));
    });

    it('Ctrl+End는 피드 뒤의 첫 요소, Ctrl+Home은 피드 앞의 마지막 요소로 나간다', () => {
      render(<Page Component={Component} />);

      article(2).focus();
      fireEvent.keyDown(article(2), { key: 'End', ctrlKey: true });
      expect(document.activeElement).toBe(screen.getByRole('button', { name: 'After' }));
      article(3).focus();
      fireEvent.keyDown(article(3), { key: 'Home', ctrlKey: true });
      expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Before' }));
    });
  });

  describe('상태', () => {
    it('끝 가까운 글에 초점이 오면 더 불러온다. 불러오는 중이거나 더 없으면 부르지 않는다', () => {
      const onLoadMore = vi.fn();
      const { rerender } = render(<Page Component={Component} hasMore onLoadMore={onLoadMore} />);

      article(2).focus();
      expect(onLoadMore).not.toHaveBeenCalled();
      article(3).focus();
      expect(onLoadMore).toHaveBeenCalledOnce();

      rerender(<Page Component={Component} hasMore loading onLoadMore={onLoadMore} />);
      article(4).focus();
      rerender(<Page Component={Component} onLoadMore={onLoadMore} />);
      article(3).focus();
      expect(onLoadMore).toHaveBeenCalledOnce();
    });
  });
});

describe('ui Feed의 [더 보기]', () => {
  it('더 불러올 글이 있으면 피드 뒤에 [더 보기] 버튼을 둔다. 불러오는 중에는 aria-disabled이고 누르지 않는다', () => {
    const onLoadMore = vi.fn();
    const { rerender } = render(<Page Component={Feed} hasMore onLoadMore={onLoadMore} />);

    const more = screen.getByRole('button', { name: '더 보기' });
    expect(
      screen.getByRole('feed').compareDocumentPosition(more) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    fireEvent.click(more);
    expect(onLoadMore).toHaveBeenCalledOnce();

    rerender(<Page Component={Feed} hasMore loading onLoadMore={onLoadMore} />);
    expect(more.getAttribute('aria-disabled')).toBe('true');
    expect(screen.getByText('불러오는 중')).toBeDefined();
    fireEvent.click(more);
    expect(onLoadMore).toHaveBeenCalledOnce();

    rerender(<Page Component={Feed} onLoadMore={onLoadMore} />);
    expect(screen.queryByRole('button', { name: '더 보기' })).toBeNull();
  });
});
