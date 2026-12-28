import { ChatBubble, ChatLog } from '../../src/ui/index.ts';

/** 대화 말풍선: 내 말은 오른쪽, 상대(AI)의 말은 왼쪽. 말하는 이의 이름이 보이고 "이름:"으로 읽힌다 */
export function ChatBubbleDemo() {
  return (
    <div className="max-w-md">
      <ChatLog aria-label="대화 견본">
        <ChatBubble from="self" speaker="나">
          지운 글은 어디서 되살리나요?
        </ChatBubble>
        <ChatBubble
          from="other"
          speaker="AI 도우미"
          badge={<span className="text-text-muted font-normal">(AI가 만든 내용)</span>}
          footer="도구: 휴지통 조회 (실행함)"
        >
          {
            '지운 글은 휴지통에서 보관 기간 안에 복구할 수 있습니다.\n복구해도 다시 공개되지는 않습니다.'
          }
        </ChatBubble>
        <ChatBubble from="self" speaker="나">
          아주긴주소도줄을바꿔요https://example.org/very/long/path/that/should/wrap/inside/the/bubble
        </ChatBubble>
      </ChatLog>
    </div>
  );
}
