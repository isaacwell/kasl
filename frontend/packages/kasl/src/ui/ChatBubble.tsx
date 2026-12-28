import type { HTMLAttributes, LiHTMLAttributes, ReactNode, Ref } from 'react';

/*
 * 대화의 말풍선. 관리자 AI 도우미와 공개 화면의 방문자 AI가 함께 쓴다.
 *
 * - 대화는 순서 있는 목록(`ChatLog`, `<ol>`)이고 말 하나가 항목(`ChatBubble`, `<li>`)이다.
 * - 내 말은 오른쪽(`from="self"`), 상대(AI 등)의 말은 왼쪽(`from="other"`)이다. 오른쪽에서 왼쪽으로 쓰는 언어에서는 논리 방향을 따라 뒤바뀐다.
 * - **말하는 이를 색만으로 나누지 않는다**(KWCAG 5.3.2): 말풍선마다 이름(`speaker`)이 보이고, 이름 뒤의 쌍점이 화면 낭독기에만 읽혀
 *   "나: …", "AI 도우미: …"로 들린다. 자리(왼쪽·오른쪽), 테두리 굵기, 꼬리 쪽 모서리도 다르다.
 * - 색은 토큰 계약의 이름만 쓴다. 글자는 `text`, 바탕은 `surface-raised`(상대)·`selected`(나, 대표 색을 옅게 깐 바탕)라 관리자·공개 토큰
 *   모두에서 본문 대비 4.5:1이 빌드의 대비 검사로 보장된다(`@contrast --color-text, --color-text-muted … on --color-surface`,
 *   `… on --color-selected`). 대화를 한 단 올린 바탕(`surface-raised`) 위에 놓아도 두 말풍선이 구별된다.
 *   상대 쪽은 한 단 올린 바탕에 장식 선(`line`), 내 쪽은 투명 테두리다(Windows 대비 테마에서도 말풍선의 경계가 남는다).
 * - 좁은 폭에서도 읽히게 말풍선은 줄의 5/6까지만 넓어지고, 긴 낱말·주소는 줄을 바꾼다.
 */

export interface ChatLogProps extends HTMLAttributes<HTMLOListElement> {
  /** 목록 요소 (새 말이 보이게 스크롤할 때 등) */
  ref?: Ref<HTMLOListElement>;
  children: ReactNode;
}

/** 말풍선을 담는 대화 목록 (`<ol>`) */
export function ChatLog({ className = '', children, ref, ...rest }: ChatLogProps) {
  return (
    <ol ref={ref} className={`flex flex-col gap-3 ${className}`.trim()} {...rest}>
      {children}
    </ol>
  );
}

export interface ChatBubbleProps extends Omit<LiHTMLAttributes<HTMLLIElement>, 'children'> {
  /** 누구의 말인지: 내 말(`self`, 오른쪽), 상대의 말(`other`, 왼쪽) */
  from: 'self' | 'other';
  /** 말하는 이의 이름. 보이고, 화면 낭독기에는 "이름:"으로 읽힌다 */
  speaker: string;
  /** 이름의 언어가 화면의 언어와 다르면 그 언어 (WCAG 3.1.2) */
  speakerLang?: string | undefined;
  /** 이름 옆의 표시(예: "AI가 만든 내용" 배지) */
  badge?: ReactNode;
  /** 말의 본문. 꾸밈 없는 글이면 줄바꿈을 그대로 보인다 */
  children: ReactNode;
  /** 본문 아래의 덧붙임(쓴 도구, 안내 등) */
  footer?: ReactNode;
}

const BUBBLE = {
  self: 'bg-selected rounded-ee-sm border-transparent',
  other: 'bg-surface-raised border-line rounded-es-sm',
} as const;

/** 말풍선 하나 (`<li>`). `ChatLog` 안에 둔다 */
export function ChatBubble({
  from,
  speaker,
  speakerLang,
  badge,
  children,
  footer,
  className = '',
  ...rest
}: ChatBubbleProps) {
  return (
    <li
      className={`flex flex-col ${from === 'self' ? 'items-end' : 'items-start'} ${className}`.trim()}
      data-from={from}
      {...rest}
    >
      <div
        className={`text-text flex max-w-5/6 min-w-0 flex-col gap-1 rounded-2xl border px-3.5 py-2.5 ${BUBBLE[from]}`}
        data-kasl-chat-bubble=""
      >
        <p className="text-text-muted flex flex-wrap items-center gap-2 text-sm font-bold">
          <span>
            {speakerLang === undefined ? speaker : <span lang={speakerLang}>{speaker}</span>}
            <span className="sr-only">:</span>
          </span>
          {badge}
        </p>
        <div className="break-words whitespace-pre-wrap">{children}</div>
        {footer !== undefined && <div className="text-text-muted text-sm">{footer}</div>}
      </div>
    </li>
  );
}
