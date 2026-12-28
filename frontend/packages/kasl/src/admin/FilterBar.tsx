import type { ReactNode, Ref } from 'react';
import { Button, type ButtonVariant } from './Button.tsx';
import { useKaslAdminT } from './messages/index.ts';

export interface FilterBarProps {
  /**
   * 입력 칸(`TextField`, `SelectField`)을 그대로 넣고, 버튼·체크박스는 `FilterBarControls`로 감싸 넣는다.
   * 칸을 다른 상자로 감싸지 않는다(칸의 레이블·입력칸·설명 글이 줄의 칸에 직접 놓여야 맞춰진다).
   */
  children: ReactNode;
  /** 줄 전체의 폭 등(`max-w-xl`) */
  className?: string;
}

/**
 * 필터 줄: 입력 칸과 버튼을 한 줄에 둔다(목록 위의 검색·필터, 칸 하나와 [적용] 같은 줄).
 *
 * 칸마다 레이블 → 입력칸 → 설명 글 → 오류의 네 줄을 CSS grid의 subgrid로 나눠 쓴다. 그래서 설명 글이나 오류가 붙은 칸과
 * 없는 칸이 한 줄에 있어도 입력칸의 위치가 같고, 버튼(`FilterBarControls`)은 입력칸 줄에 맞춰 선다. 펼친 보조 도움말((?))은
 * 레이블 줄 안에 놓여, 한 칸에서 펼치면 그 줄의 입력칸이 모두 함께 내려간다. 칸은 같은 폭
 * (14rem 이상)으로 나뉘고 자리가 모자라면 다음 줄로 내려간다(좁은 화면에서는 한 줄에 하나).
 */
export function FilterBar({ children, className = '' }: FilterBarProps) {
  return (
    <div
      className={`filter-bar-cols grid gap-x-3 gap-y-1.5 *:row-span-4 *:grid *:grid-rows-subgrid *:items-start *:gap-y-1.5 ${className}`.trim()}
    >
      {children}
    </div>
  );
}

/**
 * 필터 줄의 버튼·체크박스 자리. 입력칸 줄의 위에 맞춰 놓인다: 버튼은 입력칸과 같은 높이(40px)라 위아래가 맞고,
 * 작은 버튼은 입력칸 높이 안에서 가운데에 선다. 체크박스(`checkbox`)는 첫 줄이 입력칸의 가운데에 오게 내려 두어
 * 레이블이 두 줄로 넘어가도 칸이 어긋나지 않는다. 버튼이 여럿이면 함께 넣는다.
 */
export function FilterBarControls({
  children,
  checkbox = false,
}: {
  children: ReactNode;
  /** 안에 든 것이 체크박스 칸(`CheckboxField`)이다 */
  checkbox?: boolean;
}) {
  return (
    <div>
      <div
        className={
          checkbox
            ? 'row-start-2 self-start pt-2'
            : 'row-start-2 flex min-h-10 flex-wrap items-center gap-2 self-start'
        }
      >
        {children}
      </div>
    </div>
  );
}

/**
 * 필터의 [적용] 버튼(제출 버튼). 목록의 조건은 고르는 즉시 바뀌지 않고 이 버튼을 눌러야 바뀐다(KWCAG 7.2.1).
 * 모든 관리자 목록이 같은 이름 "적용"을 쓴다. 검색어 하나만 받는 검색 줄은 [검색]을 쓴다.
 * 필터 칸의 입력 중인 값은 `useFilterDraft`(주소에 조건을 두는 목록)나 화면 상태 두 벌(적용한 값·입력 중인 값)로 둔다
 */
export function FilterApplyButton({
  variant,
  ref,
}: {
  variant?: ButtonVariant;
  ref?: Ref<HTMLButtonElement>;
}) {
  const t = useKaslAdminT();
  return (
    <Button
      type="submit"
      {...(variant === undefined ? {} : { variant })}
      {...(ref === undefined ? {} : { ref })}
    >
      {t('kasl.filter.apply')}
    </Button>
  );
}
