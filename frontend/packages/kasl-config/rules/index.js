import dialogCloseGuard from './dialog-close-guard.js';
import featureBoundaries from './feature-boundaries.js';
import formLeaveGuard from './form-leave-guard.js';
import noAdminInPublic from './no-admin-in-public.js';
import noArbitraryValue from './no-arbitrary-value.js';
import noCoreInternals from './no-core-internals.js';
import noFocusInAnimationFrame from './no-focus-in-animation-frame.js';
import noHardcodedText from './no-hardcoded-text.js';
import noPlaceholder from './no-placeholder.js';
import noRawColor from './no-raw-color.js';
import noRenderedHtmlCast from './no-rendered-html-cast.js';

/**
 * KASL 자체 ESLint 규칙 묶음.
 * 사이트와 코어가 지킬 규칙을 린트가 검사하게 한다.
 *
 * @type {import('eslint').ESLint.Plugin}
 */
export default {
  meta: { name: '@isaacwell/kasl-config' },
  rules: {
    'dialog-close-guard': dialogCloseGuard,
    'feature-boundaries': featureBoundaries,
    'form-leave-guard': formLeaveGuard,
    'no-admin-in-public': noAdminInPublic,
    'no-arbitrary-value': noArbitraryValue,
    'no-core-internals': noCoreInternals,
    'no-focus-in-animation-frame': noFocusInAnimationFrame,
    'no-hardcoded-text': noHardcodedText,
    'no-placeholder': noPlaceholder,
    'no-raw-color': noRawColor,
    'no-rendered-html-cast': noRenderedHtmlCast,
  },
};
