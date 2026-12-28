/*
 * 문단 모양: 본문(p)과 제목 단계 h2~h4. 도구 모음의 "문단 모양" 콤보박스, 알림, 저장 전 검사가 같은 이름을 쓴다.
 * h1은 글 제목이라 본문에는 없다.
 *
 * 이 파일은 Tiptap을 가져오지 않는다. 불러오는 동안의 자리(`RichTextEditor`, 관리자 기본 번들)도 쓰기 때문이다.
 * 선택에서 값을 읽는 함수는 `describe.ts`의 `blockTypeOf`다.
 */
import type { Translate } from './i18n.ts';

export const HEADING_LEVELS = [2, 3, 4] as const;
export type HeadingLevel = (typeof HEADING_LEVELS)[number];

/** 고를 수 있는 문단 모양 */
export type BlockType = 'paragraph' | 'h2' | 'h3' | 'h4';
export const BLOCK_TYPES: readonly BlockType[] = ['paragraph', 'h2', 'h3', 'h4'];

/**
 * 지금 선택의 문단 모양. 선택이 걸친 글 블록이 모두 같으면 그 모양, 다르면 `mixed`,
 * 글 블록이 아닌 것(이미지·동영상·가로줄)을 골랐으면 `none`이다.
 */
export type BlockTypeValue = BlockType | 'mixed' | 'none';

export function isHeadingLevel(level: number): level is HeadingLevel {
  return (HEADING_LEVELS as readonly number[]).includes(level);
}

/** 제목 단계의 이름: 대제목(h2)·중제목(h3)·소제목(h4). 범위 밖 단계는 가장 가까운 이름이다 */
export function headingName(level: number, t: Translate): string {
  const clamped = Math.min(Math.max(level, 2), 4);
  return t(`kasl.editor.heading.${isHeadingLevel(clamped) ? clamped : 2}`);
}

/** 문단 모양의 보이는 이름 */
export function blockTypeName(type: BlockType, t: Translate): string {
  return type === 'paragraph' ? t('kasl.editor.tool.paragraph') : headingName(Number(type[1]), t);
}

/** 콤보박스에 보일 수 있는 모든 글(선택지와 "여러 모양"·"해당 없음"). 폭을 가장 긴 글에 맞춘다 */
export function blockTypeTexts(t: Translate): string[] {
  return [
    ...BLOCK_TYPES.map((type) => blockTypeName(type, t)),
    t('kasl.editor.blockType.mixed'),
    t('kasl.editor.blockType.none'),
  ];
}
