import { Disclosure } from '../../src/ui/index.ts';

/** 디스클로저: 접힌 것과 펼친 것 */
export function DisclosureDemo() {
  return (
    <div className="flex flex-col gap-3">
      <Disclosure summary="환불 규정 자세히 보기">
        <p>행사 7일 전까지 취소하면 전액을 돌려 드립니다.</p>
      </Disclosure>
      <Disclosure summary="준비물" defaultOpen>
        <p>신분증과 필기도구를 가져오세요.</p>
      </Disclosure>
    </div>
  );
}
