import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode, Ref } from 'react';
import { useSubmitWhenReady } from '../headless/hydrated.ts';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useRenderLink } from '../headless/link.tsx';

/*
 * 버튼 종류. 테두리·바탕 없는 글자 버튼은 두지 않는다: 버튼 줄에서 버튼으로 보이지 않는다.
 * 도구 모음·표 줄 안의 작은 동작은 아이콘 버튼(`IconButton`, 이름은 `label`)으로 한다.
 */
export type ButtonVariant = 'primary' | 'secondary' | 'danger';
export type ButtonSize = 'md' | 'sm';

/**
 * 쓸 수 없는 버튼의 모양. 불투명도로 흐리게 하지 않는다.
 *
 * - 글자는 보조 글자 색(한 단 올린 바탕과 4.5:1 이상, 대비 검사), 바탕은 한 단 올린 바탕, 테두리는 장식 선이고 그림자·마우스 반응이 없다. 아이콘은 `currentColor`라
 *   글자와 같은 색이다.
 * - "선명하게"에서는 테두리가 점선, Windows 대비 테마에서는 글자·테두리가 GrayText다(`controls.css`).
 * - 기본은 `aria-disabled="true"`다(초점을 받고, 누르면 이유를 알린다). 이유는 버튼 가까이에 글로 두고 `aria-describedby`로 잇는다. `disabled`
 *   속성을 쓰는 곳도 같은 모양이다.
 * - 쓸 수 없게·쓸 수 있게 바뀔 때 색을 서서히 바꾸지 않는다: 주 버튼의 바탕과 글자가 섞이는 동안 글자가 바탕에 묻혀 거의 보이지 않는다. 주·위험 버튼에는 색 전환이 아예 없고, 색
 *   전환이 있는 보조 버튼도 쓸 수 없는 동안에는 `transition-none`이다.
 */
export const DISABLED_CLASS =
  'aria-disabled:transition-none disabled:transition-none aria-disabled:bg-surface-raised aria-disabled:text-text-muted aria-disabled:border-line aria-disabled:cursor-not-allowed aria-disabled:shadow-none aria-disabled:hover:bg-surface-raised aria-disabled:hover:border-line aria-disabled:hover:text-text-muted aria-disabled:hover:brightness-100 disabled:bg-surface-raised disabled:text-text-muted disabled:border-line disabled:cursor-not-allowed disabled:shadow-none disabled:hover:bg-surface-raised disabled:hover:border-line disabled:hover:text-text-muted disabled:hover:brightness-100';

/**
 * 테두리 없는 버튼(테두리 없는 아이콘 버튼, 표의 쪽 이동)의 쓸 수 없는 모양: 평소에 없던 테두리·바탕을 만들지 않고
 * 글자·아이콘만 보조 글자 색으로 바꾼다. 마우스를 올려도 바탕이 생기지 않는다.
 * "선명하게"에서는 다른 버튼처럼 점선 테두리가 보이고(`kasl-button-quiet`, `controls.css`),
 * Windows 대비 테마에서는 글자·테두리가 GrayText다.
 */
export const QUIET_DISABLED_CLASS =
  'kasl-button-quiet aria-disabled:transition-none disabled:transition-none aria-disabled:text-text-muted aria-disabled:cursor-not-allowed aria-disabled:hover:bg-transparent aria-disabled:hover:text-text-muted disabled:text-text-muted disabled:cursor-not-allowed disabled:hover:bg-transparent disabled:hover:text-text-muted';

/*
 * 모든 버튼의 공통 모양.
 *
 * - 크기: 누르는 요소는 가장 작은 것도 32px이라 24×24px 기준(KWCAG 6.1.3)을 넘는다.
 * - 그림자: 버튼에는 없다(평평한 모양). 판·카드·떠 있는 목록의 그림자는 그대로다.
 * - 주·위험 버튼: 흰 글자를 얹는 채움 토큰(`primary-fill`, `danger-fill`)이고 투명한 테두리를 둔다. Windows 대비 테마에서는 채우지 않고 ButtonFace
 *   바탕 + ButtonText 2px 테두리다(`kasl-button-fill`, `controls.css`). 선택됨·지금 위치·누름 상태도 Highlight로 채우지 않고 2px
 *   Highlight 테두리로 그린다.
 *   인쇄할 때는 배경이 찍히지 않으므로 글자색 테두리로 모양을 남긴다.
 * - 보조 버튼: 테두리는 바탕과 3:1인 `line-button`이고, 마우스를 올리면 한 단 진해진다(보조 글자 색).
 * - 테두리 굵기: 테두리 있는 보통 크기 버튼(주·보조·위험)은 2px이다(1px은 약해 보인다). 옆 여백을 1px 줄여(`kasl-button-px`, `controls.css`) 크기는
 *   1px 테두리일 때와 같다. 작은 버튼(`sm`, 머리글 등)은 1px이다(작은 크기에 2px은 무겁다). 테두리 없는 아이콘 버튼은 1px 투명 테두리다.
 * - 초점 표시: base.css의 `:focus-visible`(`--color-focus-ring`)이 모든 요소에 준다.
 * - 색 전환(`transition-colors`): 보조 버튼(마우스를 올릴 때 테두리·바탕)에만 둔다. 주·위험 버튼과 테두리 없는 아이콘 버튼에 두면 쓸 수 있게 바뀌는 순간과 누름이
 *   켜지고 꺼지는 순간에 글자와 바탕이 섞여 대비가 1:1 가까이 떨어진다. 주·위험 버튼의 마우스 반응은 밝기(filter)라 색 전환이 필요 없다.
 */
/** 이름이 길면 담는 폭 안에서 줄을 바꾼다(`max-w-full`): 줄지 않는 버튼이 좁은 화면(320px)에 가로 스크롤을 만들지 않는다 (WCAG 1.4.10) */
const BASE =
  'rounded-control inline-flex max-w-full shrink-0 cursor-pointer items-center justify-center gap-2 text-control font-semibold no-underline';
/** 테두리 두께는 크기에 따른다: 보통 2px, 작은 버튼 1px */
const BORDERED: Record<ButtonSize, string> = { md: 'border-2', sm: 'border' };

const VARIANT: Record<ButtonVariant, string> = {
  primary:
    'kasl-button-fill bg-primary-fill text-on-primary-fill border-transparent hover:brightness-110 print:border-current',
  secondary:
    'bg-surface text-text border-line-button transition-colors hover:border-text-muted hover:bg-surface-raised',
  danger:
    'kasl-button-fill bg-danger-fill text-on-danger-fill border-transparent hover:brightness-110 print:border-current',
};

/**
 * 아이콘 버튼: 아이콘은 보조 글자 색(4.5:1 이상), 마우스를 올리면 옅은 바탕. 누름 상태는 대표 색(채움 토큰)으로 채운다.
 * Windows 대비 테마에서는 채우지 않고(아이콘은 CanvasText) 2px Highlight 테두리로 보인다. 안 눌린 버튼은 테두리가 없어
 * 테두리의 있고 없음이 표시다(크기는 고정이라 그대로, 관리자 메뉴의 지금 위치와 같은 규칙).
 */
const ICON =
  'text-text-muted hover:not-aria-pressed:not-aria-disabled:not-disabled:kasl-overlay-fill hover:text-text not-forced-colors:aria-pressed:bg-primary-fill not-forced-colors:aria-pressed:text-on-primary-fill border border-transparent forced-colors:aria-pressed:border-2 forced-colors:aria-pressed:border-primary print:aria-pressed:border-current';

const SIZE: Record<ButtonSize, string> = {
  md: 'min-h-10 kasl-button-px py-1',
  sm: 'min-h-8 px-3 py-0.5 text-sm',
};
const ICON_SIZE: Record<ButtonSize, string> = { md: 'size-10', sm: 'size-8' };

/** 버튼 모양의 클래스. 링크나 다른 요소를 버튼처럼 보이게 할 때도 쓴다 */
export function buttonClass(
  variant: ButtonVariant = 'secondary',
  size: ButtonSize = 'md',
  className = '',
): string {
  return `${BASE} ${BORDERED[size]} ${DISABLED_CLASS} ${VARIANT[variant]} ${SIZE[size]} ${className}`.trim();
}

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  /** 기본 `secondary`. 한 화면의 주된 동작 하나에만 `primary`, 되돌릴 수 없는 동작에 `danger` */
  variant?: ButtonVariant;
  size?: ButtonSize;
  ref?: Ref<HTMLButtonElement>;
}

/**
 * 버튼. 실제 `<button>`이고 `type`의 기본값은 `button`이다(폼 안에서 뜻하지 않게 제출되지 않게).
 * 위험한 버튼(`danger`)은 잘못 누르지 않게 다른 버튼과 떨어뜨려 놓는다.
 * 보내기 버튼(`type="submit"`)은 미리 만든 HTML에서 스크립트가 준비될 때까지 `disabled`다(브라우저가 폼을 직접 보내지 않게).
 */
export function Button({ variant, size, className, type = 'button', ...rest }: ButtonProps) {
  const whenReady = useSubmitWhenReady();
  return (
    <button
      type={type}
      className={buttonClass(variant, size, className)}
      {...rest}
      {...(type === 'submit' ? whenReady : {})}
    />
  );
}

export interface IconButtonProps extends Omit<ButtonProps, 'children' | 'aria-label'> {
  /** 없으면 테두리 없는 아이콘 버튼(도구 모음·표 줄 안). 버튼 줄에 놓을 때는 `secondary` 등 */
  variant?: ButtonVariant;
  /** 버튼의 이름. 아이콘만 있는 버튼은 이름이 없으면 화면 낭독기가 "버튼"이라고만 읽는다 (KWCAG 5.1.1, 8.2.1) */
  label: string;
  /** 아이콘 (`aria-hidden`인 것) */
  children: ReactNode;
}

/** 아이콘만 있는 버튼. `label`이 필수다. */
export function IconButton({
  label,
  variant,
  size = 'md',
  className = '',
  type = 'button',
  children,
  ...rest
}: IconButtonProps) {
  return (
    <button
      type={type}
      aria-label={label}
      className={`${BASE} ${variant === undefined ? `${ICON} ${QUIET_DISABLED_CLASS}` : `${BORDERED[size]} ${DISABLED_CLASS} ${VARIANT[variant]}`} ${ICON_SIZE[size]} ${className}`.trim()}
      {...rest}
    >
      {children}
    </button>
  );
}

export interface LinkButtonProps extends Omit<AnchorHTMLAttributes<HTMLAnchorElement>, 'href'> {
  /** 앱 안의 경로. 라우터 링크로 그린다(`RenderLinkProvider`가 정한 링크, 없으면 보통 링크) */
  to?: string;
  /** 바깥 주소. `to`와 둘 중 하나만 준다 */
  href?: string;
  /** 새 창으로 여는지. 알림 표시가 붙는다 (`href`와 함께) */
  newWindow?: boolean;
  variant?: ButtonVariant;
  size?: ButtonSize;
  children: ReactNode;
}

/** 버튼 모양의 링크. 페이지를 옮기는 것은 버튼이 아니라 링크로 만든다(화면 낭독기가 역할을 다르게 읽는다). */
export function LinkButton({
  to,
  href,
  newWindow = false,
  variant,
  size,
  className,
  children,
  ...rest
}: LinkButtonProps) {
  const renderLink = useRenderLink();
  const classes = buttonClass(variant, size, className);
  if (to !== undefined) {
    return renderLink({ to, className: classes, ...rest, children });
  }
  if (newWindow && href !== undefined) {
    return (
      <NewWindowLink href={href} className={classes} {...rest}>
        {children}
      </NewWindowLink>
    );
  }
  return (
    <a href={href} className={classes} {...rest}>
      {children}
    </a>
  );
}

const TEXT_LINK = 'text-link inline-flex min-h-6 items-center gap-1 underline';

export type TextLinkProps = Omit<LinkButtonProps, 'variant' | 'size'>;

/** 글 안의 링크. 색만으로 구분하지 않도록 밑줄을 긋는다 (KWCAG 5.4.1). */
export function TextLink({
  to,
  href,
  newWindow = false,
  className = '',
  children,
  ...rest
}: TextLinkProps) {
  const renderLink = useRenderLink();
  const classes = `${TEXT_LINK} ${className}`.trim();
  if (to !== undefined) {
    return renderLink({ to, className: classes, ...rest, children });
  }
  if (newWindow && href !== undefined) {
    return (
      <NewWindowLink href={href} className={classes} {...rest}>
        {children}
      </NewWindowLink>
    );
  }
  return (
    <a href={href} className={classes} {...rest}>
      {children}
    </a>
  );
}
