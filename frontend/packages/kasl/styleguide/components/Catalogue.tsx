import { COMPONENT_DEMOS } from './registry.ts';

/**
 * 기본 UI 부품 목록: 부품마다 `<h2>` 구역 하나. 관리자 화면(관리자 토큰)과 공개 화면 견본(공개 토큰)이 같은 목록을 그린다.
 * 같은 부품이 두 토큰에서 모두 제대로 그려지는지(대비, 24×24px, Windows 대비 테마, 좁은 화면) E2E가 이 화면으로 본다.
 */
export function Catalogue() {
  return (
    <div className="flex flex-col gap-10">
      {COMPONENT_DEMOS.map(({ id, title, Demo }) => (
        <section
          key={id}
          aria-labelledby={`pattern-${id}`}
          data-pattern={id}
          className="border-line flex flex-col gap-4 border-t pt-6"
        >
          <h2 id={`pattern-${id}`} className="text-xl font-bold">
            {title}
          </h2>
          <Demo />
        </section>
      ))}
    </div>
  );
}
