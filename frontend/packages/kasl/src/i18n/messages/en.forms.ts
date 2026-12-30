import type { Dictionary } from '../dictionary.ts';
import type { koForms } from './ko.forms.ts';

export const enForms: Dictionary<typeof koForms> = {
  'kasl.publicForm.choose': 'Select',
  'kasl.publicForm.chooseNone': 'None',
  'kasl.publicForm.error.required': '{label}: enter a value.',
  'kasl.publicForm.error.choose': '{label}: choose one.',
  'kasl.publicForm.error.check': '{label}: tick this box to send the form.',
  'kasl.publicForm.error.tooLong':
    '{label}: enter up to {max} characters. You have {length}. Shorten the text.',
  'kasl.publicForm.error.email': 'Check the email address. Example: name@example.org',
  'kasl.publicForm.error.fourteenOrOlder':
    'Tick this box if you are 14 or older. If you are under 14, please do not send this form. Contact us with a parent or guardian instead. {contact}',
  'kasl.publicForm.error.collection':
    'You need to agree to the collection and use of personal information to send this form. If you do not agree, please contact us another way. {contact}',
  'kasl.publicForm.error.transfer':
    'You need to agree to the overseas transfer of personal information to send this form. If you do not agree, please contact us another way. {contact}',
  'kasl.publicForm.privacy.title': 'How we use your personal information',
  'kasl.publicForm.privacy.items': 'What we collect',
  'kasl.publicForm.privacy.purpose': 'Why we collect it',
  'kasl.publicForm.privacy.retention': 'How long we keep it',
  'kasl.publicForm.privacy.refusal':
    'You may choose not to agree. In that case this form cannot be sent, so please contact us another way. {contact}',
  'kasl.publicForm.privacy.policy': 'Read the privacy policy',
  'kasl.publicForm.privacy.policyLanguage': 'The full privacy policy is available in Korean.',
  'kasl.publicForm.transfer.title': 'Overseas transfer of your personal information',
  'kasl.publicForm.transfer.lead':
    'The information you enter in this form is sent overseas as described below.',
  'kasl.publicForm.transfer.recipient': 'Recipient (contact)',
  'kasl.publicForm.transfer.country': 'Country',
  'kasl.publicForm.transfer.sentItems': 'Information sent',
  'kasl.publicForm.transfer.whenHow': 'When and how',
  'kasl.publicForm.transfer.purpose': 'Purpose of use by the recipient',
  'kasl.publicForm.transfer.retention': 'Retention period by the recipient',
  'kasl.publicForm.policyChanged':
    'The privacy policy changed after you opened this form. What you entered is still here. Please read the information below again and agree to it.',
  'kasl.publicForm.consent.fourteenOrOlder': 'I am 14 or older',
  'kasl.publicForm.consent.fourteenOrOlder.help':
    'We need the consent of a parent or guardian to receive personal information from anyone under 14. This form cannot collect that consent, so we ask your age here. If you are under 14, please do not send this form. Contact us with a parent or guardian instead. {contact}',
  'kasl.publicForm.consent.collection':
    'I agree to the collection and use of my personal information',
  'kasl.publicForm.consent.transfer': 'I agree to the overseas transfer of my personal information',
  'kasl.publicForm.honeypot': 'Leave this field empty',
  'kasl.publicForm.requiredNote': 'Required fields are marked "required" next to their names.',
  'kasl.publicForm.submit': 'Send',
  'kasl.publicForm.submitting': 'Sending',
  'kasl.publicForm.leave':
    'You have not sent this form yet. If you leave this page, what you entered in the form is lost.',
  'kasl.publicForm.failed.rateLimited':
    'We could not accept the form because there were too many requests. Try again in a little while. What you entered is still here.',
  'kasl.publicForm.failed.rateLimitedFor':
    'We could not accept the form because there were too many requests. Try again in about {minutes} min. What you entered is still here.',
  'kasl.publicForm.failed.policyChanged':
    'The privacy policy changed and you need to agree again, but we could not load the updated information. Send the form again in a little while. What you entered is still here.',
  'kasl.publicForm.failed.stale': 'Copy what you entered, reload the page, and send it again.',
  'kasl.publicForm.failed.generic':
    'We could not confirm that the form was received. Send it again in a little while; it will not be received twice. What you entered is still here.',
  'kasl.publicForm.privacyPending':
    'This site is preparing its privacy policy, so it cannot accept this form yet. Please try again after the policy is published.',
  'kasl.publicForm.done.title': 'We received your form',
  'kasl.publicForm.done.body': 'Received at {at}.',
  'kasl.publicForm.done.again': 'Write another',
  'kasl.publicForm.replyLink.lead': 'Already sent an inquiry?',
  'kasl.publicForm.replyLink': 'Get the link to your reply again',
  'kasl.publicForm.done.replyTo': 'We will email this address when the answer is ready:',
  'kasl.publicForm.done.reply':
    'If the address is wrong, you will not get the answer, so send the form again with [Write another]. If you were signed in, you can also find it under "My inquiries" on your account page.',
  'kasl.publicForm.done.replyLinkLead': 'Lost the answer notification email?',
  'kasl.formReply.title': 'Inquiry answer',
  'kasl.formReply.description':
    'Read your inquiry and its answer through the link in the notification email.',
  'kasl.formReply.question': 'Your inquiry',
  'kasl.formReply.answer': 'Answer',
  'kasl.formReply.form': 'Form',
  'kasl.formReply.receivedAt': 'Sent at',
  'kasl.formReply.waiting': 'There is no answer yet. We will email you when it is ready.',
  'kasl.formReply.repliedAt': 'Answered at {at}.',
  'kasl.formReply.purgeAt': 'The inquiry and the answer will be deleted on {date}.',
  'kasl.formReply.linkExpires':
    'This link can be opened until {at}. For security, the access code was removed from the address bar, so to read this again, select the link in the email again.',
  'kasl.formReply.unusable':
    'This link cannot be used. It may have expired or been replaced by a newer link. Get a new link below.',
  'kasl.formReply.failed': 'We could not load the inquiry. Try again in a little while.',
  'kasl.formReply.askAgain.lead': 'Do you have another question?',
  'kasl.formReply.askAgain': 'Ask again',
  'kasl.formReply.retry': 'Try again',
  'kasl.formReply.required': '(required)',
  'kasl.formReply.resend.lead':
    'If you lost the link in the notification email or it expired, enter the email address you used for the inquiry. If there is an answered inquiry, we will send a new link to that address.',
  'kasl.formReply.resend.email': 'Email address',
  'kasl.formReply.resend.help': 'Example: name@example.org',
  'kasl.formReply.resend.invalid': 'Check the email address. Example: name@example.org',
  'kasl.formReply.resend.submit': 'Get a new link',
  'kasl.formReply.resend.sending': 'Sending',
  'kasl.formReply.resend.done':
    'We received your request. If an answered inquiry was sent from that address, a new link is on its way. If no email arrives, check the address or contact us another way.',
  'kasl.formReply.resend.rateLimited': 'Too many requests. Try again in about an hour.',
  'kasl.formReply.resend.failed': 'We could not send the request. Try again in a little while.',
};
