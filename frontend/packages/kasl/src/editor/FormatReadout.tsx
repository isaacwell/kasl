import { Button } from '../ui/Button.tsx';
import { InfoIcon } from '../ui/icons.tsx';

export interface FormatReadoutProps {
  /** 보일 문장. 화면 낭독기에 알린 "현재 서식 읽기" 문장과 같다 */
  text: string;
  /** 문장 앞에 굵게 보일 이름("현재 서식") */
  label: string;
  /** 닫기 버튼에 보이는 글("닫기") */
  closeText: string;
  /** 닫기 버튼의 접근 이름("현재 서식 닫기"). 보이는 글을 포함한다 (WCAG 2.5.3) */
  closeLabel: string;
  /** 닫기 버튼, 또는 닫기 버튼에서 Esc. 부르는 쪽이 상자를 치우고 편집 영역으로 초점을 돌려보낸다 */
  onClose: () => void;
}

/** 보이는 "현재 서식 읽기" 결과를 찾는 표식(E2E) */
export const FORMAT_READOUT_ATTRIBUTE = 'data-kasl-format-readout';

/**
 * "현재 서식 읽기"(도구 모음 버튼, Alt+F9)의 결과를 도구 모음 아래에 눈으로 보이게 띄우는 상자.
 * 화면 낭독기 알림만 있으면 보는 사람(화면 확대, 낭독기 없이 키보드만 쓰는 사람)에게는 눌러도 아무 일이 없어 보인다.
 *
 * - **두 번 읽히지 않게**: 이 상자는 live 영역이 아니다(`aria-live`·`role="status"`·`role="alert"`를 두지 않고, 조상에도 없다).
 *   새로 그려져도 낭독기는 알리지 않고, 알림은 `announce()`(화면 밖의 알림 영역)로 한 번만 나간다.
 *   `aria-hidden`으로 숨기지 않은 것은 닫기 버튼이 초점을 받기 때문이다(숨긴 요소 안의 초점은 axe `aria-hidden-focus` 위반이고
 *   낭독기 사용자가 이름 없는 곳에 들어간다). 가상 커서로 읽어 가다 만나면 마지막 결과를 다시 읽을 수 있을 뿐이다.
 * - **언제 사라지나**: 정해진 시간으로는 사라지지 않는다(읽는 속도와 확대 배율에 따라 걸리는 시간이 달라 WCAG 2.2.1에 걸리지 않게).
 *   커서를 옮기거나 글을 고치면(내용이 지금 위치와 맞지 않게 되므로), Esc, [닫기]로 닫는다. 다시 읽으면 다시 보인다.
 *   WCAG 1.4.13(초점·호버로 나타나는 콘텐츠)의 해당은 아니지만 그 뜻(닫을 수 있음, 스스로 사라지지 않음)을 따른다.
 * - **초점**: 보일 때 초점을 옮기지 않는다(편집 영역이나 도구 모음에 그대로 있다).
 * - **모양**: 알림 상자(`Notice`)의 정보 색조와 같은 토큰. 색만이 아니라 아이콘·굵은 이름·아래 선으로 구분한다.
 *   글 흐름 안에 들어가 편집 영역을 아래로 밀 뿐 글을 덮지 않고(커서가 가려지지 않는다), 좁은 폭에서는 줄을 바꾼다(1.4.10).
 *   Windows 대비 테마에서는 바탕이 빠져도 테두리와 글자가 시스템 색으로 남는다.
 */
export function FormatReadout({ text, label, closeText, closeLabel, onClose }: FormatReadoutProps) {
  return (
    <div
      className="bg-info-surface border-info text-text flex flex-wrap items-start gap-x-3 gap-y-1 border-b px-3 py-2"
      {...{ [FORMAT_READOUT_ATTRIBUTE]: '' }}
    >
      <InfoIcon className="text-info mt-0.5 size-5 shrink-0" />
      <p className="min-w-0 flex-1">
        <strong className="font-bold">{label}</strong> <span>{text}</span>
      </p>
      <Button
        size="sm"
        aria-label={closeLabel}
        onClick={onClose}
        // 상자 안에서 초점을 받는 것은 이 버튼뿐이다. 여기서도 Esc로 닫는다
        onKeyDown={(event) => {
          if (event.key !== 'Escape') return;
          event.preventDefault();
          onClose();
        }}
      >
        {closeText}
      </Button>
    </div>
  );
}
