import type { ComponentType } from 'react';
import { ErrorIcon, type IconProps, InfoIcon, SuccessIcon, WarningIcon } from './icons.tsx';

/** 뜻을 나타내는 색조. 색은 보조이고 뜻은 글자와 아이콘이 전한다 (KWCAG 5.4.1) */
export type Tone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';

/** 색조의 바탕과 테두리. 알림 상자는 이것 위에 보통 글자 색으로 글을 쓰고 아이콘만 색조의 글자 색이다 */
export const TONE_SURFACE_CLASS: Record<Tone, string> = {
  neutral: 'bg-surface-raised border-line-strong',
  info: 'bg-info-surface border-info',
  success: 'bg-success-surface border-success',
  warning: 'bg-warning-surface border-warning',
  danger: 'bg-danger-surface border-danger',
};

/** 색조의 글자 색(아이콘도 `currentColor`라 같은 색). 그 색조의 바탕과 4.5:1을 두 토큰 파일이 선언한다 */
export const TONE_TEXT_CLASS: Record<Tone, string> = {
  neutral: 'text-text',
  info: 'text-info',
  success: 'text-success',
  warning: 'text-warning',
  danger: 'text-danger',
};

/** 색조의 바탕·글자·테두리. 알림 상자(`Notice`, `Alert`)와 관리자의 상태 표시가 함께 쓴다 */
export const TONE_CLASS: Record<Tone, string> = {
  neutral: `${TONE_SURFACE_CLASS.neutral} ${TONE_TEXT_CLASS.neutral}`,
  info: `${TONE_SURFACE_CLASS.info} ${TONE_TEXT_CLASS.info}`,
  success: `${TONE_SURFACE_CLASS.success} ${TONE_TEXT_CLASS.success}`,
  warning: `${TONE_SURFACE_CLASS.warning} ${TONE_TEXT_CLASS.warning}`,
  danger: `${TONE_SURFACE_CLASS.danger} ${TONE_TEXT_CLASS.danger}`,
};

/** 색조마다 모양이 다른 아이콘. 색을 구별하지 못해도 모양으로 뜻을 안다 */
export const TONE_ICON: Record<Tone, ComponentType<IconProps>> = {
  neutral: InfoIcon,
  info: InfoIcon,
  success: SuccessIcon,
  warning: WarningIcon,
  danger: ErrorIcon,
};
