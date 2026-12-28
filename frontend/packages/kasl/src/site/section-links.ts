import { type RefObject, useEffect, useLayoutEffect, useRef } from 'react';
import { NavigationType, useLocation, useNavigate, useNavigationType } from 'react-router';
import { focusByCode } from '../headless/a11y/focus.tsx';

/**
 * 주소의 조각(`#sec-…`)을 id로 푼다. 브라우저가 한글을 퍼센트 인코딩해 주므로 되돌린다.
 * 잘못된 인코딩이면 받은 글자 그대로다.
 */
export function fragmentId(hash: string): string {
  const raw = hash.startsWith('#') ? hash.slice(1) : hash;
  try {
    return decodeURIComponent(raw);
  } catch {
    return raw;
  }
}

/**
 * 본문 안의 같은 페이지 링크(공개 처리방침의 자동 목차)로 그 제목에 초점을 옮긴다.
 *
 * - 링크를 누르면 라우터로 조각만 바꾼다(`navigate({ hash })`). 브라우저의 조각 이동에 맡기면 라우터가 그 이동을
 *   "뒤로 가기"처럼 받아 저장한 스크롤 위치로 되돌릴 수 있다. 뒤로 가기·앞으로 가기는 라우터가 스크롤을 되살린다.
 * - 주소가 바뀌면 그 id의 제목으로 스크롤하고 초점을 준다. 제목은 Tab 순서에 넣지 않고(`tabindex="-1"`) 초점이
 *   떠나면 tabindex를 지운다(페이지 이동 뒤 `<h1>`과 같은 방식). 다른 페이지에서 `/privacy#sec-…`로 들어오면
 *   `<h1>` 대신 그 제목에 초점이 간다(`RouterShell`이 이미 조각의 대상에 초점이 있으면 `<h1>`으로 옮기지 않는다).
 * - JS가 없으면 서버가 그린 같은 id와 링크로 브라우저가 스크롤한다(초점 대신 탐색 시작점이 옮겨진다).
 *
 * @param container 본문을 감싼 요소. 이 안의 링크와 제목만 다룬다
 * @param html 본문 HTML. 바뀌면(다른 버전) 다시 찾는다
 */
export function useSectionLinks(container: RefObject<HTMLElement | null>, html: string): void {
  const navigate = useNavigate();
  const location = useLocation();
  const navigationType = useNavigationType();
  const initial = useRef(true);

  useEffect(() => {
    const root = container.current;
    if (root === null) return undefined;
    const onClick = (event: MouseEvent) => {
      if (
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey ||
        !(event.target instanceof Element)
      ) {
        return;
      }
      const link = event.target.closest('a[href^="#"]');
      if (link === null || !root.contains(link)) return;
      const id = fragmentId(link.getAttribute('href') ?? '');
      const target = document.getElementById(id);
      if (id === '' || target === null || !root.contains(target)) return;
      event.preventDefault();
      void navigate({ pathname: location.pathname, search: location.search, hash: `#${id}` });
    };
    root.addEventListener('click', onClick);
    return () => {
      root.removeEventListener('click', onClick);
    };
  }, [container, navigate, location.pathname, location.search]);

  useLayoutEffect(() => {
    const first = initial.current;
    initial.current = false;
    const root = container.current;
    const id = fragmentId(location.hash);
    if (root === null || id === '') return;
    const target = document.getElementById(id);
    if (target === null || !root.contains(target)) return;
    // 뒤로·앞으로 가기는 라우터가 저장한 스크롤을 되살리므로 초점만 옮긴다
    if (navigationType !== NavigationType.Pop || first) {
      target.scrollIntoView({ block: 'start' });
    }
    if (!target.hasAttribute('tabindex')) {
      target.tabIndex = -1;
      target.addEventListener(
        'blur',
        () => {
          target.removeAttribute('tabindex');
        },
        { once: true },
      );
    }
    focusByCode(target, { preventScroll: true });
    // 이동마다 한 번만 판단한다. key가 이동을 대표한다(같은 목차 항목을 다시 눌러도 새 key다)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.key, html]);
}
