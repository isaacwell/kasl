import type { AnchorHTMLAttributes, ReactNode } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { VisuallyHidden } from './a11y/VisuallyHidden.tsx';

export interface NewWindowLinkProps extends Omit<
  AnchorHTMLAttributes<HTMLAnchorElement>,
  'target' | 'rel'
> {
  href: string;
  children: ReactNode;
  /** 새 창 표시 아이콘. 기본은 코어의 작은 화살표 아이콘. 사이트 디자인의 아이콘으로 바꿀 수 있다 */
  icon?: ReactNode;
}

function DefaultIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="1em"
      height="1em"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
      focusable="false"
    >
      <path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5" />
    </svg>
  );
}

/**
 * 줄을 바꾸지 않게 하는 글자(WORD JOINER, 폭 없음). 글과 아이콘 사이에서 줄이 바뀌어 아이콘만 다음 줄로 떨어지지 않게 한다.
 * 아이콘 쪽은 `base.css`의 `[data-kasl-new-window]`가 붙인다
 */
const NO_BREAK = '\u2060';

/**
 * 새 창으로 열리는 링크 (KWCAG 7.2.1).
 * `target="_blank"`만으로는 알린 것으로 보지 않으므로, 아이콘(보는 사람용)과 "새 창" 글자(화면 낭독기용)를 함께 넣는다.
 * 글자는 링크 이름의 일부가 되어 링크 목록으로 훑을 때도 읽힌다.
 */
export function NewWindowLink({ href, children, icon, ...rest }: NewWindowLinkProps) {
  const t = useKaslT();
  return (
    <a {...rest} href={href} target="_blank" rel="noopener noreferrer">
      {children}
      <span aria-hidden="true" data-kasl-new-window="">
        {NO_BREAK}
        {icon ?? <DefaultIcon />}
      </span>
      <VisuallyHidden>{` (${t('kasl.a11y.newWindow')})`}</VisuallyHidden>
    </a>
  );
}
