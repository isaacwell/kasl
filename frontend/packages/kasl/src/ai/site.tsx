import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import type { SiteModule } from '../site/define.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import { alertClass, fieldErrorClass, noticeBoxClass } from '../site-ui/classes.ts';
import { primaryButtonClass, inputClass, linkClass, subtleButtonClass } from '../site-ui/parts.tsx';
import { hasVisitorAiStatus } from './status.ts';
import type { VisitorAssistantClassNames } from './VisitorAssistant.tsx';

/*
 * `@isaacwell/kasl/ai/site`: AI(선택 모듈 `kasl-ai`)의 사이트 묶음.
 * `defineSite({ modules: [ai()] })`로 넣으면 기본 배치의 본문 뒤, 푸터 앞에 방문자 AI가 놓인다. 상태는 서버가 첫 HTML의
 * 초기 데이터로 준다: 사이트가 방문자 AI를 켜지 않았으면 아무것도 그리지 않고 API도 부르지 않는다.
 * 관리자 화면(작성 보조, 대체 텍스트 제안, 번역 초안, 챗봇, 사용량)은 관리자 진입 파일이 `@isaacwell/kasl/ai/admin`에서 불러온다.
 */

/**
 * 방문자 AI의 기본 모양. 버튼 아래로 펼쳐진다(내용을 덮지 않는다).
 * 대화 창은 채팅방처럼 머리(이름·소개·[새 대화]) → AI 안내 → 말풍선이 쌓이는 자리(한 단 올린 바탕) → 입력 칸과 [보내기] 순이다.
 * 말풍선은 기본 UI의 `ChatBubble`이 그린다(내 말 오른쪽, AI의 말 왼쪽).
 */
export const visitorAssistantClassNames: VisitorAssistantClassNames = {
  root: 'max-w-page mx-auto flex w-full flex-col items-start gap-4 px-4 pb-10 md:px-6',
  // 펼친 상태는 토글 버튼의 눌린 모양과 같다: 대표 색 테두리 + 고른 바탕 + 굵게
  toggle: `${subtleButtonClass} aria-expanded:border-primary aria-expanded:bg-selected aria-expanded:font-bold`,
  panel:
    'border-line bg-surface rounded-card shadow-raised flex w-full max-w-2xl flex-col overflow-hidden border',
  header: 'border-line flex flex-wrap items-start justify-between gap-3 border-b px-5 py-4',
  title: 'text-xl font-bold',
  intro: 'text-text-muted',
  // 색만이 아니라 시작 쪽 굵은 선과 굵기로 알린다 (KWCAG 5.4.1)
  notice: `${noticeBoxClass} mx-5 mt-4`,
  body: 'bg-surface-raised border-line mx-5 mt-4 flex flex-col gap-3 rounded-card border p-4',
  empty: 'text-text-muted',
  // 비어 있는 동안에도 알림 영역은 남겨 두고(화면 낭독기가 바뀐 글을 읽도록) 화면에서만 자리를 차지하지 않는다
  status: 'text-text-muted empty:sr-only',
  form: 'flex flex-col px-5 pt-4 pb-5',
  field: 'flex flex-col gap-1.5',
  label: 'font-bold',
  composer: 'flex flex-wrap items-end gap-2',
  input: `${inputClass} min-w-0 flex-1 basis-60 resize-y`,
  help: 'text-text-muted',
  error: fieldErrorClass,
  actions: 'flex flex-wrap items-center gap-x-4 gap-y-2 px-5 py-4',
  button: primaryButtonClass,
  secondaryButton: subtleButtonClass,
  alert: `${alertClass} mx-5 mt-4`,
  link: linkClass,
};

const LazyVisitorAssistant = lazyPage(
  async () => {
    const { VisitorAssistant } = await import('./VisitorAssistant.tsx');
    return () => <VisitorAssistant classNames={visitorAssistantClassNames} />;
  },
  undefined,
  // 덧붙이는 기능이라 받지 못하면 버튼 없이 둔다. 보던 화면은 그대로다
  () => null,
);

/** 방문자 AI를 켠 사이트(서버가 첫 HTML에 상태를 실은 사이트)에서만 코드를 받는다 */
function SiteVisitorAssistant() {
  const queryClient = useQueryClient();
  const [enabled] = useState(() => hasVisitorAiStatus(queryClient));
  return enabled ? <LazyVisitorAssistant /> : null;
}

/** AI 모듈의 사이트 묶음. 공개 라우트는 없다(방문자 AI는 배치의 자리에 놓인다) */
export function ai(): SiteModule {
  return { id: 'ai', routes: [], layout: { afterMain: SiteVisitorAssistant } };
}
