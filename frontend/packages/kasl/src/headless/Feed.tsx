import { type KeyboardEvent, type ReactNode, createElement, useId, useRef } from 'react';
import { tabbableElements } from './a11y/focus.tsx';

export interface FeedItem {
  id: string;
  /** 글의 제목. 글(`article`)의 이름이 된다 */
  title: ReactNode;
  /** 글의 요약. 주면 글의 설명(`aria-describedby`)이 된다 */
  description?: ReactNode;
  /** 제목 아래의 나머지 내용 (링크, 사진, 날짜 등) */
  content?: ReactNode;
}

export interface FeedClassNames {
  root?: string;
  article?: string;
  title?: string;
  description?: string;
}

export interface FeedProps {
  items: readonly FeedItem[];
  /** 피드의 이름 (예: "새 소식") */
  label: string;
  /** 글 제목의 단계(2~6). 페이지의 제목 구조에 맞춘다 */
  headingLevel: 2 | 3 | 4 | 5 | 6;
  /** 모두 몇 개인지. 모르면 생략한다(`aria-setsize="-1"`) */
  total?: number;
  /** 더 불러올 글이 있는지 */
  hasMore?: boolean;
  /** 글을 더 불러오는 중인지. 그동안 피드는 `aria-busy`다 */
  loading?: boolean;
  /** 더 불러온다. 끝에서 두 번째 글에 초점이 오면 부른다(쓰는 쪽은 "더 보기" 버튼도 함께 둔다) */
  onLoadMore?: () => void;
  classNames?: FeedClassNames;
}

/** 끝에서 몇 번째 글에 닿으면 더 불러올지 */
const LOAD_AHEAD = 2;

/**
 * 피드 (APG Feed): 글이 이어 붙는 목록(새 소식, 게시물 흐름). 직접 만든다: 기본 요소에 해당하는 것이 없다.
 *
 * - `role="feed"` 안의 각 글은 `<article>`이고 초점을 받는다(`tabIndex=0`). 이름은 제목, 설명은 요약이고,
 *   `aria-posinset`·`aria-setsize`로 몇 번째인지 알린다(전체 수를 모르면 -1).
 * - 키보드(APG): 글 안 어디서든 PageDown은 다음 글, PageUp은 이전 글로 초점을 옮긴다. Ctrl+End는 피드 뒤의 첫 요소,
 *   Ctrl+Home은 피드 앞의 마지막 요소로 나간다. Tab은 글 안의 링크 등을 차례로 지난다.
 * - 끝 가까운 글에 초점이 오면 `onLoadMore`를 부르고, 불러오는 동안 `aria-busy`다. 무한 스크롤만으로 두지 않는다:
 *   피드 뒤의 내용(바닥글)에 닿을 수 있게 쓰는 쪽이 "더 보기" 버튼을 둔다(기본 UI `Feed`는 둔다).
 *
 * 사람 확인(국내 화면 낭독기): 피드 안에서 PageDown·PageUp이 화면 낭독기에 가로채이지 않고 글을 옮기는지(가상 커서를 끄고),
 * 글마다 "3 / 10" 같은 위치와 제목이 읽히는지, 더 불러온 뒤 읽던 자리가 그대로인지.
 */
export function Feed({
  items,
  label,
  headingLevel,
  total,
  hasMore = false,
  loading = false,
  onLoadMore,
  classNames = {},
}: FeedProps) {
  const rootRef = useRef<HTMLDivElement>(null);
  const baseId = useId();

  const articles = () => [
    ...(rootRef.current?.querySelectorAll<HTMLElement>(':scope > article') ?? []),
  ];

  /** 피드 밖으로 나간다: 앞(Ctrl+Home)이면 피드 앞의 마지막, 뒤(Ctrl+End)면 피드 뒤의 첫 Tab 자리 */
  const leave = (direction: 'before' | 'after') => {
    const root = rootRef.current;
    if (root === null) return;
    const all = tabbableElements(document.body);
    const outside = all.filter((element) => !root.contains(element));
    const target =
      direction === 'after'
        ? outside.find(
            (element) =>
              (root.compareDocumentPosition(element) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0,
          )
        : outside.findLast(
            (element) =>
              (root.compareDocumentPosition(element) & Node.DOCUMENT_POSITION_PRECEDING) !== 0,
          );
    target?.focus();
  };

  const onKeyDown = (event: KeyboardEvent<HTMLElement>) => {
    if (event.nativeEvent.isComposing) return;
    const list = articles();
    const index = list.indexOf(event.currentTarget);
    if (event.key === 'PageDown' || event.key === 'PageUp') {
      const next = list[event.key === 'PageDown' ? index + 1 : index - 1];
      event.preventDefault();
      next?.focus();
    } else if (event.ctrlKey && (event.key === 'End' || event.key === 'Home')) {
      event.preventDefault();
      leave(event.key === 'End' ? 'after' : 'before');
    }
  };

  return (
    <div
      ref={rootRef}
      role="feed"
      aria-label={label}
      aria-busy={loading}
      className={classNames.root}
    >
      {items.map((item, index) => {
        const titleId = `${baseId}-${item.id}-title`;
        const descriptionId = `${baseId}-${item.id}-description`;
        return (
          // eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions -- APG Feed: 글이 PageUp·PageDown을 받는다
          <article
            key={item.id}
            // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex -- APG Feed: 글마다 초점을 받는다
            tabIndex={0}
            aria-labelledby={titleId}
            aria-describedby={item.description === undefined ? undefined : descriptionId}
            aria-posinset={index + 1}
            aria-setsize={total ?? -1}
            className={classNames.article}
            onKeyDown={onKeyDown}
            onFocus={(event) => {
              if (event.target !== event.currentTarget) return;
              if (hasMore && !loading && index >= items.length - LOAD_AHEAD) onLoadMore?.();
            }}
          >
            {createElement(
              `h${String(headingLevel)}`,
              { id: titleId, className: classNames.title },
              item.title,
            )}
            {item.description !== undefined && (
              <p id={descriptionId} className={classNames.description}>
                {item.description}
              </p>
            )}
            {item.content}
          </article>
        );
      })}
    </div>
  );
}
