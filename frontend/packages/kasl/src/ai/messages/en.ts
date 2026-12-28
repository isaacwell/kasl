import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koAi } from './ko.ts';

export const enAi: Dictionary<typeof koAi> = {
  'kasl.ai.personalData.RESIDENT_NUMBER': 'resident registration number',
  'kasl.ai.personalData.FOREIGNER_NUMBER': 'foreigner registration number',
  'kasl.ai.personalData.PASSPORT_NUMBER': 'passport number',
  'kasl.ai.personalData.DRIVER_LICENSE': 'driver licence number',
  'kasl.ai.personalData.CARD_NUMBER': 'card number',
  'kasl.ai.personalData.PHONE': 'phone number',
  'kasl.ai.personalData.EMAIL': 'email address',
  'kasl.ai.error.personalData.confirmable':
    'Nothing was sent because the text contains what looks like: {kinds}. You can send it again after confirming.',
  'kasl.ai.error.personalData.blocked':
    'This cannot be sent because the text contains what looks like: {kinds}. This kind of information is never sent to the AI service. Remove it and try again.',
  'kasl.ai.error.personalData.visitor':
    'Nothing was sent because the text looks like it contains personal data. Remove it and try again.',
  'kasl.ai.error.limit.adminDaily':
    'You have used all of your AI requests for today. Try again tomorrow.',
  'kasl.ai.error.limit.conversation':
    'You have asked as many questions as this conversation allows. Start a new conversation.',
  'kasl.ai.error.limit.visitorMinute': 'Too many questions. Try again in a moment.',
  'kasl.ai.error.limit.visitorDay':
    'You have asked as many questions as allowed today. Try again tomorrow.',
  'kasl.ai.error.limit.siteDay': 'We cannot take more questions today. Please come back tomorrow.',
  'kasl.ai.error.limit.other': 'The usage limit was reached. Try again later.',
  'kasl.ai.error.visitorClosed': 'This is not available right now.',
  'kasl.ai.error.unavailable.disabled': 'AI features are not enabled on this site.',
  'kasl.ai.error.unavailable.paused':
    'AI features are paused. A super administrator can set "AI features" back to in use in the site settings.',
  'kasl.ai.error.unavailable.taskOff': 'This task is not enabled on this site.',
  'kasl.ai.error.unavailable.providerFailed':
    'The AI service is not responding. Try again in a moment.',
  'kasl.ai.error.unavailable.timeout':
    'The AI service took too long and the request was stopped. Try again in a moment.',
  'kasl.ai.error.unavailable.other': 'AI features are not available right now. Try again later.',
  'kasl.ai.error.refused':
    'The AI did not answer this request. Change the text and try again, or write it yourself.',
  'kasl.ai.error.invalidOutput':
    'The AI returned an unusable answer (cut off or in the wrong format). Try again.',
  'kasl.ai.error.conversationExpired':
    'The conversation has expired. Ask again in a new conversation.',
  'kasl.ai.error.forbidden': 'You do not have permission to use this AI task.',
  'kasl.ai.error.network': 'Could not reach the server. Check your connection and try again.',
  'kasl.ai.error.other': 'The request could not be completed. Try again in a moment.',

  'kasl.ai.chat.log': 'Conversation',
  'kasl.ai.chat.empty': 'No conversation yet. Enter a question below.',
  'kasl.ai.chat.you': 'Me',
  'kasl.ai.chat.input': 'Question',
  'kasl.ai.chat.input.help': 'Up to {max} characters. Questions left in this conversation: {left}.',
  'kasl.ai.chat.send': 'Send',
  'kasl.ai.chat.writing': 'The AI is writing an answer.',
  'kasl.ai.chat.replyAnnounce': 'AI answer: {reply}',
  'kasl.ai.chat.new': 'New conversation',
  'kasl.ai.chat.started': 'Starting a new conversation.',
  'kasl.ai.chat.expired':
    'The previous conversation expired, so this continues in a new one. The AI does not remember what came before.',
  'kasl.ai.chat.error.empty': 'Enter a question.',
  'kasl.ai.chat.error.tooLong':
    'The question is too long. Up to {max} characters are allowed, so remove {over}.',
  'kasl.ai.chat.notice.REFUSED': 'The AI did not answer this question.',
  'kasl.ai.chat.notice.TRUNCATED': 'The answer was long and was cut off.',
  'kasl.ai.chat.notice.TOOL_LIMIT':
    'The answer stops here because the tool limit for one question was reached.',
  'kasl.ai.chat.notice.FAILED': 'An answer could not be produced. Ask again.',

  'kasl.ai.visitor.toggle': 'Ask {name}',
  'kasl.ai.visitor.enterHelp': 'Enter starts a new line. Use the [{send}] button to send.',
  'kasl.ai.visitor.contact': 'Contact us',
  'kasl.ai.visitor.contactHelp': 'To ask the site staff directly, use {contact}.',
  'kasl.ai.visitor.privacyPending':
    'This site is preparing the privacy policy that covers questions from visitors, so it does not take them for now.',
  'kasl.ai.visitor.storage':
    'The conversation stays only in this browser tab and is gone when you close it. The site does not store the content of questions and answers.',

  // Provider usage limit, image send confirmation, glossary
  'kasl.ai.error.quota': 'The AI usage limit has been reached. Please tell a super administrator.',
};
