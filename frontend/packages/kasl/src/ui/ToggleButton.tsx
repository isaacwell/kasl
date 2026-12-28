import { useControllableState } from '../headless/state.ts';
import { type ButtonProps, type ButtonSize, buttonClass } from './Button.tsx';
import { CheckIcon } from './icons.tsx';

export interface ToggleButtonProps extends Omit<
  ButtonProps,
  'variant' | 'onChange' | 'value' | 'defaultValue' | 'aria-pressed'
> {
  /** 눌린 상태. 주면 밖에서 상태를 쥔다 */
  pressed?: boolean;
  defaultPressed?: boolean;
  onChange?: (pressed: boolean) => void;
}

/*
 * 눌린 상태는 색만이 아니라 체크 표시, 굵은 글자, 대표 색 테두리(`primary`)로 보인다 (KWCAG 5.4.1, 1.4.11).
 * 테두리는 눌리지 않아도 2px이다(테두리 있는 버튼 모두). Windows 대비 테마에서는 바탕색이 사라져도 체크 표시가 남는다.
 * 눌린 버튼에 마우스를 올리면 고른 바탕 위에 반투명 겹침(`kasl-overlay-fill`, 글자 색 7%)을 얹어 한 단 진하게 한다(고른 바탕이 마우스 바탕을 덮어,
 * 겹치지 않으면 변화가 없다). 쓸 수 없으면 반응하지 않는다.
 */
const PRESSED =
  'aria-pressed:border-primary aria-pressed:bg-selected aria-pressed:font-bold aria-pressed:hover:not-aria-disabled:not-disabled:kasl-overlay-fill group';

/**
 * 토글 버튼의 모양(보조 버튼 + 눌린 상태). 부품 없이 `aria-pressed`를 직접 주는 버튼(공개 화면 모듈의 [비밀번호 보기] 등)이
 * 같은 모양을 쓰게 내보낸다. 체크 표시는 `ToggleButton`만 그린다: 직접 쓰는 곳은 대표 색 테두리·바탕·굵기로 보인다.
 */
export function toggleButtonClass(size: ButtonSize = 'md', className = ''): string {
  return buttonClass('secondary', size, `${PRESSED} ${className}`.trim());
}

/**
 * 토글 버튼 (APG Button, toggle). 기본 요소 `<button>`에 `aria-pressed`를 준 것이라 Enter·Space는 브라우저가 처리한다.
 * "굵게", "음소거"처럼 켜고 끄는 버튼에 쓴다. 저장 버튼을 눌러야 적용되는 설정은 체크박스, 바로 적용되는 설정은 스위치(`SwitchField`)다.
 *
 * - **이름은 상태에 따라 바꾸지 않는다**(APG). "음소거"는 눌렸을 때도 "음소거"이고 상태는 `aria-pressed`가 알린다.
 *   이름을 바꿔야 하는 버튼(재생 ↔ 정지)은 `aria-pressed` 없이 보통 `Button`의 글자를 바꾼다.
 *
 * 사람 확인(국내 화면 낭독기): "음소거 전환 버튼, 눌림"처럼 상태가 읽히는지, 누른 뒤 바뀐 상태가 읽히는지.
 */
export function ToggleButton({
  pressed,
  defaultPressed = false,
  onChange,
  onClick,
  size,
  className = '',
  type = 'button',
  children,
  ...rest
}: ToggleButtonProps) {
  const [isPressed, setPressed] = useControllableState(pressed, defaultPressed, onChange);
  return (
    <button
      {...rest}
      type={type}
      aria-pressed={isPressed}
      className={toggleButtonClass(size, className)}
      onClick={(event) => {
        onClick?.(event);
        if (!event.defaultPrevented) setPressed(!isPressed);
      }}
    >
      <CheckIcon className="hidden size-5 shrink-0 group-aria-pressed:block" />
      {children}
    </button>
  );
}
