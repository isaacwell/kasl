import { Disclosure } from '../headless/Disclosure.tsx';
import { useControllableState } from '../headless/state.ts';

export interface TextAlternativeClassNames {
  root?: string;
  button?: string;
  panel?: string;
}

export interface TextAlternativeProps {
  /** 펼침 버튼의 글 ("이미지 내용 글로 보기") */
  summary: string;
  /** 이미지 내용을 옮긴 글. 줄바꿈을 그대로 보인다 */
  text: string;
  /** 펼친 상태. 주면 밖에서 상태를 쥔다(팝업존은 펼친 동안 자동 넘김을 멈춘다) */
  open?: boolean;
  onToggle?: (open: boolean) => void;
  /** 주지 않으면 공개 화면 스타일(`public.css`)의 `kasl-text-alternative` 모양을 쓴다 */
  classNames?: TextAlternativeClassNames;
}

/**
 * 이미지의 내용을 글로 보는 펼침 (WCAG 1.4.5·1.1.1, KWCAG 5.1.1). 포스터·도표처럼 글자나 도표가 있는
 * 이미지 뒤에 둔다. 버튼이라 링크 안에 넣지 않는다: 카드 링크 밖, 이미지 바로 뒤에 놓는다.
 *
 * - 접힌 동안은 버튼 한 줄만 차지해 카드 높이가 글 길이에 따라 늘지 않는다.
 * - 펼친 글은 보통 글자라 확대해도 흐려지지 않고 화면 낭독기도 읽는다.
 * - 버튼의 ▸·▾는 꾸밈이라 화면 낭독기에 읽히지 않는다(펼침 상태는 `aria-expanded`가 알린다).
 */
export function TextAlternative({
  summary,
  text,
  open,
  onToggle,
  classNames = {},
}: TextAlternativeProps) {
  const [isOpen, setOpen] = useControllableState(open, false, onToggle);
  return (
    <Disclosure
      summary={
        <>
          <span aria-hidden="true">{isOpen ? '▾' : '▸'}</span> {summary}
        </>
      }
      open={isOpen}
      onToggle={setOpen}
      className={classNames.root ?? 'kasl-text-alternative'}
      {...(classNames.button === undefined ? {} : { buttonClassName: classNames.button })}
      {...(classNames.panel === undefined ? {} : { panelClassName: classNames.panel })}
    >
      <p data-kasl-text-alternative="">{text}</p>
    </Disclosure>
  );
}
