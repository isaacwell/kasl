import { useAiAdminT } from './messages/index.ts';
import { useCallback, useEffect, useMemo, useState } from 'react';
import type { AdminNavEntry } from '../../admin/AdminLayout.tsx';
import type { NavFilter } from '../../admin/extensions.tsx';
import { SidePanelToggle } from '../../admin/SidePanel.tsx';
import { AI_GLOSSARY_PATH, AI_USAGE_PATH, TRANSLATE_TASK, useAiStatusProbe } from './api.ts';

/**
 * 상단 막대의 [AI 도우미]: 오른쪽 곁 패널(`AssistantPanel`)을 열고 닫는 버튼이다(화면을 옮기지 않는다).
 * 패널이 그려질 때(관리자 챗봇을 쓸 수 있을 때)만 보인다. **AI를 쓸 수 없으면 아무것도 그리지 않는다**(모듈 없음, 꺼짐, 일시 중지).
 *
 * [AI 번역 용어집]과 [AI 사용량]은 여기가 아니라 관리자 메뉴의 "설정" 묶음에 있다(`createAiAdmin().nav`).
 */
export function AiHeaderLinks() {
  const t = useAiAdminT();
  return <SidePanelToggle>{t('kasl.ai.assistant.title')}</SidePanelToggle>;
}

/**
 * 메뉴가 AI의 상태를 기다리는 기한(밀리초). API 요청에는 시간 제한이 없어 연결이 멈추면 답이 오지 않으므로, 이 시간이 지나면
 * AI 항목을 감춘 채 메뉴를 그린다. 메뉴 전체를 기다리게 하므로 짧게 두되, 느린 서버의 보통 응답보다는 길게 둔다.
 */
export const AI_NAV_STATUS_DEADLINE_MS = 4_000;

/**
 * AI 메뉴 항목을 지금 AI의 상태로 거른다(`AdminExtensions.useNavFilter`). 메뉴는 서버의 메뉴·권한으로만 걸러지는데, AI는 사이트 설정과
 * 끄기 스위치에 따라 있다가 없어진다.
 * - [AI 번역 용어집]: 사이트가 AI를 켰고 번역 초안 작업이 있을 때(메뉴 `ai-glossary`의 조회 권한은 서버 메뉴가 본다)
 * - [AI 사용량]: 사이트가 AI를 켰을 때(최고관리자). 일시 중지 중에도 남는다(상태를 확인하고 사이트 설정에서 풀 수 있게)
 *
 * 상태를 묻는 동안은 `pending`이다(메뉴가 그린 뒤에 항목이 끼어들지 않게, `NavFilter`). 묻기에 실패하면 AI 항목을 감춘 채 바로
 * 확정하고, 기한(`AI_NAV_STATUS_DEADLINE_MS`)이 지나도 답이 없으면 AI 항목을 감춘 채 확정한다. 기한이 지난 뒤에 답이 와도
 * 이 화면이 떠 있는 동안에는 바꾸지 않는다(그린 메뉴에 항목이 끼어들게 되므로). 다음에 관리자 화면을 열 때 다시 묻는다.
 */
export function useAiNavFilter(): NavFilter {
  const probe = useAiStatusProbe();
  const [expired, setExpired] = useState(false);
  const waiting = probe.pending && !expired;
  useEffect(() => {
    if (!waiting) return undefined;
    const timer = setTimeout(() => {
      setExpired(true);
    }, AI_NAV_STATUS_DEADLINE_MS);
    return () => {
      clearTimeout(timer);
    };
  }, [waiting]);
  // 기한이 지난 뒤에 온 답은 쓰지 않는다. 기한 전에 온 답은 그 뒤의 바뀜(사이트 설정에서 AI를 끄고 켬)을 따른다
  const ai = expired ? null : probe.status;
  const filter = useCallback(
    (item: AdminNavEntry) => {
      if (item.to === AI_USAGE_PATH) return ai?.enabled === true;
      if (item.to === AI_GLOSSARY_PATH) {
        return ai?.enabled === true && ai.tasks.some((task) => task.key === TRANSLATE_TASK);
      }
      return true;
    },
    [ai],
  );
  return useMemo(() => ({ pending: waiting, filter }), [waiting, filter]);
}
