/** `requestAnimationFrame(…)`·`window.requestAnimationFrame(…)` 안의 초점 옮기기(`focusByCode(…)`, `….focus()`) */
const FOCUS_IN_FRAME =
  ":matches(CallExpression[callee.name='requestAnimationFrame'], CallExpression[callee.property.name='requestAnimationFrame'])" +
  " :matches(CallExpression[callee.name='focusByCode'], CallExpression[callee.property.name='focus'])";

/**
 * 다음 화면 갱신(`requestAnimationFrame`)에 맡겨 초점을 옮기지 못하게 한다.
 * 비동기 응답 뒤처럼 이벤트 밖에서 바꾼 상태는 React가 그 프레임보다 늦게 그릴 수 있어, 새로 나타날 요소가 아직 없거나 비어 있다:
 * 초점이 문서로 빠지거나 빈 내용이 읽힌다. 상태를 바꾼 렌더 뒤에 옮기는 `useFocusAfterRender`(`@isaacwell/kasl/headless`)를 쓴다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: 'requestAnimationFrame 안에서 초점을 옮기지 않습니다' },
    schema: [],
    messages: {
      focusInFrame:
        'requestAnimationFrame 안에서 초점을 옮기지 마세요. 바꾼 상태의 렌더가 그 프레임보다 늦으면 대상이 아직 없어 초점이 문서로 빠집니다. 상태를 바꾸는 자리에서 useFocusAfterRender(@isaacwell/kasl/headless)를 부르세요.',
    },
  },
  create(context) {
    return {
      [FOCUS_IN_FRAME](/** @type {import('estree').Node} */ node) {
        context.report({ node, messageId: 'focusInFrame' });
      },
    };
  },
};
