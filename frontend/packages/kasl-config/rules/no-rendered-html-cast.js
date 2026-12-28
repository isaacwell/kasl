/** 브랜드 속성(`unique symbol`)의 이름. `@isaacwell/kasl/api`의 `rendered-html.ts`와 같아야 한다 */
const BRAND = /^__@renderedHtml@/;

/**
 * 그 타입이거나 그 타입이 든 유니언(`RenderedHtml | null`)인지.
 *
 * @param {any} type
 * @returns {boolean}
 */
function isRenderedHtml(type) {
  if (type.isUnion()) return type.types.some(isRenderedHtml);
  return (
    type.isIntersection() &&
    type.getProperties().some((/** @type {any} */ property) => BRAND.test(property.escapedName))
  );
}

/**
 * 문자열을 본문 출력본(`RenderedHtml`)으로 단언하지 못하게 한다. 출력본은 서버가 정화한 HTML이라는 표시이고 `BodyHtml`이 그대로
 * 화면에 넣으므로, 단언하면 정화하지 않은 글자의 스크립트가 방문자의 브라우저에서 돌 수 있다. 타입 이름을 바꾸거나
 * `BodyHtmlProps['html']`로 적어도 잡게 타입 정보로 판정한다. 이미 출력본인 값의 단언은 그대로 둔다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '문자열을 본문 출력본(RenderedHtml)으로 단언하지 않습니다' },
    schema: [],
    messages: {
      cast: '문자열을 RenderedHtml로 단언하지 마세요. 정화하지 않은 HTML이 화면에 들어가면 스크립트가 실행될 수 있습니다. HTML은 서버가 HtmlBodies.render로 정화해 API 응답으로 보낸 값만 쓰고, 글자는 React의 글자로 그리세요.',
    },
  },
  create(context) {
    const services = context.sourceCode.parserServices;
    /** @param {any} node */
    const check = (node) => {
      if (!isRenderedHtml(services.getTypeAtLocation(node))) return;
      if (isRenderedHtml(services.getTypeAtLocation(node.expression))) return;
      context.report({ node, messageId: 'cast' });
    };
    return { TSAsExpression: check, TSTypeAssertion: check };
  },
};
