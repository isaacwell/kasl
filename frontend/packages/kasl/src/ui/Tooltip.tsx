import {
  type TooltipProps as HeadlessTooltipProps,
  Tooltip as HeadlessTooltip,
} from '../headless/Tooltip.tsx';

export type TooltipProps = Omit<HeadlessTooltipProps, 'className'>;

/*
 * 모양 (토큰만 쓴다): 어두운 말풍선(밝은 테마) / 밝은 말풍선(어두운 테마), 글자 4.5:1. 투명 테두리는 Windows 대비 테마의 경계다.
 * 폭은 20rem까지이고 글은 줄바꿈된다(화면 가장자리에서는 자리 계산이 화면 안으로 당긴다, 1.4.10). 툴팁 위로 포인터를 옮길 수 있게 기준 요소와 4px만 떨어진다.
 */
const TOOLTIP =
  'rounded-control bg-tooltip text-on-tooltip shadow-raised z-30 max-w-xs border border-transparent px-2.5 py-1 text-sm font-medium';

/**
 * 툴팁 (APG Tooltip). 동작은 headless `Tooltip`, 모양은 토큰이다(관리자·공개 화면 공용).
 * 보조 설명에만 쓴다. 아이콘 버튼의 이름은 `IconButton`의 `label`이 맡고, 꼭 필요한 정보는 화면에 글로 둔다.
 *
 * ```tsx
 * <Tooltip content="저장하지 않은 내용은 사라집니다">
 *   {(props) => <Button {...props}>새로 고침</Button>}
 * </Tooltip>
 * ```
 */
export function Tooltip(props: TooltipProps) {
  return <HeadlessTooltip {...props} className={TOOLTIP} />;
}
