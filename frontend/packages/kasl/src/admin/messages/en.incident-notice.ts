import type { koIncidentNotice } from './ko.incident-notice.ts';

/** 유출 통지문 작성 도우미와 통지문을 쓰는 화면의 문구(영어) */
export const enIncidentNotice = {
  'kasl.privacyIncidents.draft.section.title': '1. Notice text',
  'kasl.privacyIncidents.draft.section.none':
    'Write the notice for the people affected first. What is already in the incident record and the privacy policy is filled in, and you are asked only for what is missing. One notice text is used for both email notices and the website posting.',
  'kasl.privacyIncidents.draft.start': 'Write the notice',
  'kasl.privacyIncidents.draft.edit': 'Edit the notice',
  'kasl.privacyIncidents.draft.next': 'Write the next notice',
  'kasl.privacyIncidents.draft.next.help':
    'Write the next notice to send people who got an earlier notice newly confirmed details, a correction, or the finding that their information was not leaked. Your answers are kept, but sentences you edited in the current notice are replaced by a new draft. Records of notices already sent do not change.',
  'kasl.privacyIncidents.draft.next.leftBehind':
    'There is no email notice on record for: {groups}. If you start a new notice, the current one is replaced and can no longer be emailed to them. If they still need the current notice, send it first.',
  'kasl.privacyIncidents.draft.next.replace': 'Start the new notice',
  'kasl.privacyIncidents.draft.status': '{kind} · edited by {name} on {at}',
  'kasl.privacyIncidents.draft.status.complete': 'All items required by law are included.',
  'kasl.privacyIncidents.draft.status.missing': '{count} required item(s) missing: {items}',
  'kasl.privacyIncidents.draft.missing.where': '{item} ({where})',
  'kasl.privacyIncidents.draft.missing.language': '{language} notice',
  'kasl.privacyIncidents.draft.send.title': '2. Send by email',
  'kasl.privacyIncidents.draft.send.blocked.none': 'You can send after the notice is written.',
  'kasl.privacyIncidents.draft.send.blocked.missing':
    'The notice cannot be sent because required items are missing.',
  'kasl.privacyIncidents.draft.outside.title': '3. People who cannot be reached by email',
  'kasl.privacyIncidents.draft.outside.help':
    'Tell people without an email address directly by text message, phone or letter, and record it. If many of the people affected rarely check their email, a text message as well is recommended (Personal Information Protection Commission guide). If you have no contact details at all for some people, post the notice on the website for at least {days} days and record it. A posting cannot replace a notice to people whose contact details you have.',
  'kasl.privacyIncidents.draft.outside.help.basis.article': 'Article 39(3) and Article 39-3(4)',
  'kasl.privacyIncidents.draft.outside.help.basis.summary':
    "Where there is a justifiable reason, such as not knowing the data subject's contact details, the notice may be replaced by posting the required information on the website for at least 30 days.",
  'kasl.privacyIncidents.draft.page.title': 'Write the notice',
  'kasl.privacyIncidents.draft.page.description':
    'Prepare the text for the people affected. Nothing is sent from this screen. You send the notice from "Send by email" on the incident screen, after choosing and checking the recipients.',
  'kasl.privacyIncidents.draft.step.questions': 'Step 1: Check and answer',
  'kasl.privacyIncidents.draft.step.text': 'Step 2: Review and edit the notice',
  'kasl.privacyIncidents.draft.known.title': 'What we already know',
  'kasl.privacyIncidents.draft.known.help':
    'Taken from the incident record, the organisation details and the privacy policy contacts. You do not need to enter these again. If something is wrong, fix it from the link below it.',
  'kasl.privacyIncidents.draft.known.kind': 'Type of notice',
  'kasl.privacyIncidents.draft.known.kind.from':
    'The incident type is "{kind}", so this will be a "{notice}".',
  'kasl.privacyIncidents.draft.known.contact': 'Department and contact for reports of harm',
  'kasl.privacyIncidents.draft.known.contact.from':
    'From the privacy officer contact in the privacy policy',
  'kasl.privacyIncidents.draft.known.report':
    'Report to the Personal Information Protection Commission',
  'kasl.privacyIncidents.draft.known.report.note':
    'The report is mentioned in the notice only when it is recorded as "Reported". In the next step, edit the sentence to name the body you actually reported to.',
  'kasl.privacyIncidents.draft.unknown.option': 'Not confirmed yet',
  'kasl.privacyIncidents.draft.unknown.clearedOthers': 'All other selections were cleared.',
  'kasl.privacyIncidents.draft.unknown.cleared': '"{option}" was cleared.',
  'kasl.privacyIncidents.draft.unknown.help':
    'Items you have not confirmed go into the notice as "We have not confirmed this yet. We will tell you as soon as it is confirmed." Send people what you know first, then send a further notice when more is confirmed.',
  'kasl.privacyIncidents.draft.unknown.help.basis.article': 'Article 39(2)',
  'kasl.privacyIncidents.draft.unknown.help.basis.summary':
    'If the leaked items or the time and circumstances are not yet confirmed, first notify the fact of the leak, what is confirmed so far, ways to reduce harm, the response and remedies, the contact department and legal rights; notify further details as soon as they are confirmed.',
  'kasl.privacyIncidents.draft.q1.help':
    'Select every item that applies. The notice lists all of them without omission.',
  'kasl.privacyIncidents.draft.q1.help.more':
    'The Personal Information Protection Commission\'s breach response guide gives "etc." and merging home and work numbers into "phone number" as examples of what not to do.',
  'kasl.privacyIncidents.draft.q1.perGroup': 'Personal information of {group}',
  'kasl.privacyIncidents.draft.q1.sameAsFirst': 'Same as the first group',
  'kasl.privacyIncidents.draft.q1.other': 'Other items',
  'kasl.privacyIncidents.draft.q1.other.help':
    'One per line, exactly as it should appear in the notice. List every item on its own line instead of shortening with "etc." Do not enter anyone\'s actual values, such as a real number or address.',
  'kasl.privacyIncidents.draft.q1.sensitiveMismatch':
    'You selected a unique identifier such as a resident registration number, but the incident record says "No" for sensitive information or unique identifiers. Correct the incident record before sending. A leak of unique identifiers must be reported to the Personal Information Protection Commission even for one person.',
  'kasl.privacyIncidents.draft.q1-1.hashed': 'Only one-way encrypted values were leaked',
  'kasl.privacyIncidents.draft.q1-1.hashed.help':
    'This site stores member, administrator and guest comment passwords only in one-way encrypted form. Choose this when the stored values were leaked.',
  'kasl.privacyIncidents.draft.q1-1.plain': 'Unencrypted passwords were leaked',
  'kasl.privacyIncidents.draft.q1-1.plain.help':
    'For example, passwords typed into a phishing page or written in another document.',
  'kasl.privacyIncidents.draft.q2.help':
    'Write when and how the leak happened, in words for the people affected. Enter confirmed facts only.',
  'kasl.privacyIncidents.draft.q2.record': '"When and how it was leaked" in the incident record',
  'kasl.privacyIncidents.draft.q2.record.help':
    'This text does not go into the notice by itself. It may contain internal notes or staff names. After copying it, read it and keep only what the people affected should be told.',
  'kasl.privacyIncidents.draft.q2.record.take': 'Copy from the incident record',
  'kasl.privacyIncidents.draft.q2.record.taken':
    'The text from the incident record was added to your answer. Read it and edit it.',
  'kasl.privacyIncidents.draft.q2.record.already':
    'The text from the incident record is already in your answer.',
  'kasl.privacyIncidents.draft.q3.help':
    'Select only what you have actually done. Anything not selected is left out of the notice.',
  'kasl.privacyIncidents.draft.q3.other': 'Other steps taken',
  'kasl.privacyIncidents.draft.q3.other.help':
    'If you took a measure that is not listed above, enter it as a sentence for the people affected to read. It goes into the notice as written.',
  'kasl.privacyIncidents.draft.q3.remedy': 'Remedy arrangements you have set up (if any)',
  'kasl.privacyIncidents.draft.q3.remedy.help':
    'Enter any dedicated help desk or compensation process. Leave blank if there is none; the notice will then only ask people to contact the department.',
  'kasl.privacyIncidents.draft.answers.skipped':
    '{count} question(s) were left unanswered. The leaked items and when and how it happened go in as "not confirmed yet". Your response and the contact details must be entered before the email can be sent.',
  'kasl.privacyIncidents.draft.toText': 'Next: review the notice',
  'kasl.privacyIncidents.draft.toQuestions': 'Back: check and answer',
  'kasl.privacyIncidents.draft.variant.mail': 'Email notice',
  'kasl.privacyIncidents.draft.variant.group': 'Notice for {group}',
  'kasl.privacyIncidents.draft.variant.posting': 'Website posting',
  'kasl.privacyIncidents.draft.variant.help':
    'The leaked items differ between groups, so there is a separate notice for each. Each recipient must be able to tell which of their own information was leaked.',
  'kasl.privacyIncidents.draft.text.subject': 'Email subject',
  'kasl.privacyIncidents.draft.text.subject.help':
    'In the recipient\'s inbox this appears after "[{site}] ". The subject alone should say what the email is about.',
  'kasl.privacyIncidents.draft.text.intro': 'Opening',
  'kasl.privacyIncidents.draft.text.closing': 'Closing',
  'kasl.privacyIncidents.draft.text.block.help':
    'The draft was made from your answers. Use it as it is or edit it. Check that nothing in it is untrue.',
  'kasl.privacyIncidents.draft.text.response.help':
    'Do not enter temporary passwords or codes. Everyone sees the same text.',
  'kasl.privacyIncidents.draft.text.edited':
    'You edited this box. Changing your answers will not change it.',
  'kasl.privacyIncidents.draft.text.regenerate': 'Rewrite from the answers',
  'kasl.privacyIncidents.draft.text.regenerate.confirm':
    'Your edits to this box will be lost and replaced with a draft from the answers.',
  'kasl.privacyIncidents.draft.text.missing.title': 'Required items are missing',
  'kasl.privacyIncidents.draft.text.missing.body':
    'A "{kind}" must contain the items below. The email cannot be sent while they are missing. Select an item to go to its box.',
  'kasl.privacyIncidents.draft.text.missing.filled': '{item} (filled in; save to apply)',
  'kasl.privacyIncidents.draft.text.missing.basis.article':
    'Article 34(1); Enforcement Decree of the same Act, Articles 39(2) and 39-2(2)',
  'kasl.privacyIncidents.draft.text.missing.basis.summary':
    'A leak notice must include the leaked items, the time and circumstances, ways to reduce harm, the response and remedies, the contact department and legal rights. If the items or circumstances are unconfirmed, say so and notify the rest first. A possible-leak notice must include the items possibly leaked, the suspected time and circumstances, ways to reduce harm, the response, the contact, and that a further notice will follow once confirmed.',
  'kasl.privacyIncidents.draft.text.personal.warning':
    "There is an email address or phone number outside the contact box. Check that it is not a recipient's personal information or a password. The same text goes to every recipient.",
  'kasl.privacyIncidents.draft.lang.choice': 'Notice for people who use {language}',
  'kasl.privacyIncidents.draft.lang.choice.help':
    'Decide which notice goes to people who used {language} when they signed up or submitted. One email never mixes two languages.',
  'kasl.privacyIncidents.draft.lang.write': 'Write a notice in {language}',
  'kasl.privacyIncidents.draft.lang.write.help':
    'Standard sentences are filled in in {language}. Text you wrote yourself (time and circumstances, other steps) is not translated, so enter it again in {language}.',
  'kasl.privacyIncidents.draft.lang.default': 'Do not write one: send the {default} notice',
  'kasl.privacyIncidents.draft.lang.untranslated':
    'This is still the text written in {default}. Enter it again in {language}.',
  'kasl.privacyIncidents.draft.save': 'Save',
  'kasl.privacyIncidents.draft.saved': 'The notice has been saved.',
  'kasl.privacyIncidents.draft.saveAndBack': 'Save and return to the incident',
  'kasl.privacyIncidents.draft.conflict':
    'The notice was changed in another window or by another administrator. What you entered is still on screen.',
  'kasl.privacyIncidents.draft.channel.text': 'The notice sent from this screen',
  'kasl.privacyIncidents.draft.channel.none': 'There is no notice yet. Write the notice first.',
  'kasl.privacyIncidents.draft.channel.count.byLanguage': '{language} notice: {people}',
  'kasl.privacyIncidents.draft.channel.previewStale':
    'The notice or the incident record changed after you checked it, so no email was sent. The preview has been updated. Check it again before sending.',
  'kasl.privacyIncidents.draft.channel.recipientsChanged':
    'The number of recipients changed while you were checking, so no email was sent. The number has been updated. Check it again before sending.',
  'kasl.privacyIncidents.draft.channel.previousOnly':
    'Send only to people the earlier email notice was addressed to',
  'kasl.privacyIncidents.draft.channel.previousOnly.help':
    "This notice follows the earlier one. The people it was addressed to include anyone whose email could not be sent, unless none of that notice's emails were sent. When you check the recipients, you are told how many people were left out and what to do. People told by text message, phone, letter or website posting are not included, because this site has no record of who they are.",
  'kasl.privacyIncidents.draft.channel.excluded':
    '{people} an earlier leak notice was addressed to were left out, so that people told their information was leaked are not told that it was not.',
  'kasl.privacyIncidents.draft.channel.excluded.BREACH_NOT_NOTICED':
    '{people} who were never sent a leak notice by email were left out, so that people told only of a possible leak, or told that nothing was leaked, do not get a text that says their information was leaked. If a leak is confirmed for any of them, send them a leak notice first.',
  'kasl.privacyIncidents.draft.channel.excluded.RESULT_NOTICED':
    '{people} an earlier notice of the result (a leak notice or a no-leak notice) was addressed to were left out, so that they are not told that it is still unconfirmed.',
  'kasl.privacyIncidents.draft.channel.alreadyNoticed':
    '{people} whose no-leak notice email was already sent or is being sent were left out, so that they are not told the same result twice. If what you told them earlier was wrong, send them "{breach}" or "{correction}" instead of this notice.',
  'kasl.privacyIncidents.draft.channel.alreadyNoticed.forgotten':
    '{people} who were already sent the no-leak notice by email were left out. {failed} of the earlier emails could not be sent, but 30 days have passed and it is no longer known who did not get them. These people will not get the email again, so tell them directly by text message, phone or letter and record it. If what you told them earlier was wrong, send them "{breach}" or "{correction}" instead of this notice.',
  'kasl.privacyIncidents.draft.channel.withoutPrevious.BREACH':
    '{people} who were not sent the notice of a possible leak by email were left out, because "{option}" is checked. If the information of any of them was leaked, clear the box and send them the leak notice too.',
  'kasl.privacyIncidents.draft.channel.withoutPrevious.FOLLOW_UP':
    '{people} who were not sent the earlier notice by email were left out, because "{option}" is checked. A follow-up notice covers only what is new or corrected. If the information of any of them was leaked, send them a leak notice first; if it may have been leaked, send them a notice of a possible leak first.',
  'kasl.privacyIncidents.draft.channel.withoutPrevious.NOT_LEAKED':
    '{people} who were not sent the notice of a possible leak by email were left out, because "{option}" is checked. If you told any of them about the possible leak in another way, such as by phone, tell them the result too. If the information of any of them was leaked, send them a leak notice, not this one.',
  'kasl.privacyIncidents.draft.channel.outdated':
    'Your answers, the incident record or the privacy policy changed, so these parts differ from a new draft: {items}. The text now in the notice will be sent as it is. If it is wrong, edit the notice before sending.',
  'kasl.privacyIncidents.draft.channel.refreshed':
    'The notice was changed, so the preview was made again. Check it again.',
  'kasl.privacyIncidents.draft.posting.copy': 'Copy the posting text',
  'kasl.privacyIncidents.draft.posting.copied': 'The posting title and text have been copied.',
  'kasl.privacyIncidents.draft.posting.where':
    'Paste the copied text into the popup zone or the notice board and keep it posted for at least {days} days. A place visible from the home page is recommended so visitors can find it easily. Then record it under [Record a homepage posting] on the incident screen.',
  'kasl.privacyIncidents.draft.posting.popupZone': 'Post in the popup zone',
  'kasl.privacyIncidents.draft.posting.stale':
    'The email notice was edited after this posting text was made.',
  'kasl.privacyIncidents.draft.posting.rebuild': 'Rebuild the posting from the email notice',
  'kasl.privacyIncidents.draft.posting.record.text':
    'The current website posting text is saved with the record.',
  'kasl.privacyIncidents.draft.manual.source': 'Text used',
  'kasl.privacyIncidents.draft.manual.source.draft': 'I used the notice written here',
  'kasl.privacyIncidents.draft.manual.source.other': 'I used different text',
  'kasl.privacyIncidents.draft.manual.source.other.text': 'The full text used',
  'kasl.privacyIncidents.draft.manual.source.other.help':
    "Paste the text actually used, from the title to the end. Remove recipients' names and contact details.",
  'kasl.privacyIncidents.draft.q0': 'Which notice to send now',
  'kasl.privacyIncidents.draft.q0.reason':
    'Why we ask: each notice has its own items required by law. You can change this until a notice is given with this text.',
  'kasl.privacyIncidents.draft.q0.changing':
    'Changing the kind of notice makes a new notice. Your answers are kept, but sentences you edited in the notice and the website posting you made will be lost.',
  'kasl.privacyIncidents.draft.type': 'What happened to the personal information?',
  'kasl.privacyIncidents.draft.type.reason':
    'Why we ask: the title and sentences of the notice follow your answer. The people affected must be told in all four cases, and the reporting criteria and deadlines are the same. "Leak" in the questions on this screen means the incident you choose here.',
  'kasl.privacyIncidents.draft.type.basis.article': 'Article 23(2), Article 34(1) and (4)',
  'kasl.privacyIncidents.draft.type.basis.summary':
    'The Act treats loss, theft, leakage, forgery, alteration and damage of personal information alike: the people affected must be told, and incidents that meet the criteria must be reported.',
  'kasl.privacyIncidents.draft.type.required': 'Choose what kind of incident this is.',
  'kasl.privacyIncidents.draft.type.LEAK': 'Leak',
  'kasl.privacyIncidents.draft.type.LEAK.help':
    'Personal information went outside, or people without permission could see it.',
  'kasl.privacyIncidents.draft.type.LOSS': 'Loss',
  'kasl.privacyIncidents.draft.type.LOSS.help':
    'A laptop, storage device, document or the like containing personal information was lost.',
  'kasl.privacyIncidents.draft.type.THEFT': 'Theft',
  'kasl.privacyIncidents.draft.type.THEFT.help':
    'Someone stole personal information or an item containing it.',
  'kasl.privacyIncidents.draft.type.DAMAGE': 'Forgery, alteration or damage',
  'kasl.privacyIncidents.draft.type.DAMAGE.help':
    'Someone without permission forged or changed personal information, or it became unusable, for example through ransomware. There are cases where data quickly restored from a backup was not treated as damaged (Personal Information Protection Commission guide). It depends on the situation, so check the guide.',
  'kasl.privacyIncidents.draft.kind.BREACH': 'Leak notice',
  'kasl.privacyIncidents.draft.kind.BREACH.help':
    'Tell people that their personal information was leaked.',
  'kasl.privacyIncidents.draft.kind.POSSIBILITY': 'Possible-leak notice',
  'kasl.privacyIncidents.draft.kind.POSSIBILITY.help':
    'Tell people first that their personal information may have been leaked.',
  'kasl.privacyIncidents.draft.kind.UPDATE': 'Further notice (newly confirmed details)',
  'kasl.privacyIncidents.draft.kind.UPDATE.help':
    'Tell people what was confirmed after the earlier notice.',
  'kasl.privacyIncidents.draft.kind.CORRECTION': 'Further notice (correction)',
  'kasl.privacyIncidents.draft.kind.CORRECTION.help':
    'Correct something in the earlier notice that was wrong.',
  'kasl.privacyIncidents.draft.kind.NOT_LEAKED': 'Not-leaked notice',
  'kasl.privacyIncidents.draft.kind.NOT_LEAKED.help':
    'Tell people who got a possible-leak notice that their information was not leaked. This must be done as soon as it is confirmed.',
  'kasl.privacyIncidents.draft.q1': 'Personal information leaked',
  'kasl.privacyIncidents.draft.q1.possible': 'Personal information that may have been leaked',
  'kasl.privacyIncidents.draft.q1.LOSS': 'Personal information lost',
  'kasl.privacyIncidents.draft.q1.THEFT': 'Personal information stolen',
  'kasl.privacyIncidents.draft.q1.DAMAGE': 'Personal information forged, altered or damaged',
  'kasl.privacyIncidents.draft.q1.possible.LOSS': 'Personal information that may have been lost',
  'kasl.privacyIncidents.draft.q1.possible.THEFT': 'Personal information that may have been stolen',
  'kasl.privacyIncidents.draft.q1.possible.DAMAGE':
    'Personal information that may have been forged, altered or damaged',
  'kasl.privacyIncidents.draft.q1.reason':
    'Why we ask: every leaked item must be listed, and what people can do to protect themselves depends on the items.',
  'kasl.privacyIncidents.draft.q1-1': 'In what form were the passwords leaked?',
  'kasl.privacyIncidents.draft.q1-1.short': 'Form of the leaked passwords',
  'kasl.privacyIncidents.draft.q1-1.reason':
    'Why we ask: if unencrypted passwords were leaked, people must be told to change them immediately.',
  'kasl.privacyIncidents.draft.q1-1.unknown': 'Not confirmed yet',
  'kasl.privacyIncidents.draft.q2': 'When and how it was leaked',
  'kasl.privacyIncidents.draft.q2.possible': 'When and how the leak is suspected to have happened',
  'kasl.privacyIncidents.draft.q2.reason': 'Why we ask: the law requires this in the notice.',
  'kasl.privacyIncidents.draft.q3': 'What you have done so far',
  'kasl.privacyIncidents.draft.q3.reason':
    'Why we ask: the law requires your response in the notice, and it may state only what was actually done.',
  'kasl.privacyIncidents.draft.q4': 'Department and contact for reports of harm',
  'kasl.privacyIncidents.draft.q4.reason':
    'Why we ask: the law requires the department and contact for reports of harm in the notice. We ask only for what is not saved in the contacts for the privacy policy.',
  'kasl.privacyIncidents.draft.q4.help': 'Enter a phone number or an email address (or both).',
  'kasl.privacyIncidents.draft.q4.department': 'Department',
  'kasl.privacyIncidents.draft.q4.department.help':
    'If your organization has no separate department, enter the position or name of the person who will receive reports of harm (for example, the representative or the secretary general). If you choose "There is no separate department" in the contacts for the privacy policy and save the name of the privacy officer, this will not be asked again.',
  'kasl.privacyIncidents.draft.q4.phone': 'Phone',
  'kasl.privacyIncidents.draft.q4.email': 'Email',
  'kasl.privacyIncidents.draft.q5.update': 'What has been confirmed since',
  'kasl.privacyIncidents.draft.q5.update.reason':
    'Why we ask: what was newly confirmed differs for each incident. It must be notified as soon as it is confirmed.',
  'kasl.privacyIncidents.draft.q5.correction': 'What needs correcting',
  'kasl.privacyIncidents.draft.q5.correction.reason':
    'Why we ask: what was wrong in the earlier notice, and how, differs for each incident.',
  'kasl.privacyIncidents.draft.q6': 'How you confirmed there was no leak',
  'kasl.privacyIncidents.draft.q6.reason':
    'Why we ask: telling people how it was checked helps them trust the result. If left blank, only the result is given.',
  'kasl.privacyIncidents.draft.known.processor': 'Name of the personal information controller',
  'kasl.privacyIncidents.draft.known.site': 'Site name',
  'kasl.privacyIncidents.draft.known.none': 'Not entered',
  'kasl.privacyIncidents.draft.known.contact.none':
    'Nothing is saved in the contacts for the privacy policy. Enter it in the question below.',
  'kasl.privacyIncidents.draft.known.contact.missing':
    'Not saved: {items}. Enter what the notice needs in the question below.',
  'kasl.privacyIncidents.draft.known.reported': 'Reported',
  'kasl.privacyIncidents.draft.known.notReported': 'Not recorded as reported',
  'kasl.privacyIncidents.draft.known.previous': 'Earlier notice',
  'kasl.privacyIncidents.draft.known.previous.value': '{kind}, {at}',
  'kasl.privacyIncidents.draft.known.link.incident': 'Edit the incident record',
  'kasl.privacyIncidents.draft.known.link.organization': 'Edit the organisation details',
  'kasl.privacyIncidents.draft.known.link.contact': 'Edit the privacy policy contacts',
  'kasl.privacyIncidents.draft.questions.title': 'Questions',
  'kasl.privacyIncidents.draft.questions.count.help':
    'You can go on without answering what you have not confirmed.',
  'kasl.privacyIncidents.draft.deadline': 'Deadline for notifying the people affected: {deadline}',
  'kasl.privacyIncidents.draft.text.mail.title': 'Email notice',
  'kasl.privacyIncidents.draft.text.posting.title': 'Website posting',
  'kasl.privacyIncidents.draft.text.variants': 'Notices',
  'kasl.privacyIncidents.draft.text.language': 'Language of the notice',
  'kasl.privacyIncidents.draft.text.fixed':
    'Item headings cannot be changed. They are how recipients and the regulator find each required item.',
  'kasl.privacyIncidents.draft.text.alsoOtherGroups':
    'Save the edits in the notices for the other groups too',
  'kasl.privacyIncidents.draft.text.alsoOtherGroups.help':
    'The leaked items and the ways to reduce harm differ between groups, so those are saved in this notice only.',
  'kasl.privacyIncidents.draft.text.outdated':
    'The answers or the incident record changed, so this box differs from the new draft. Check it.',
  'kasl.privacyIncidents.draft.text.posting.subject': 'Posting title',
  'kasl.privacyIncidents.draft.text.posting.subject.help':
    'Visitors should be able to tell what this is about from the title alone.',
  'kasl.privacyIncidents.draft.text.sent':
    '{count} notice(s) have already been sent with this text. Edits apply only to notices sent from now on; records of notices already sent do not change.',
  'kasl.privacyIncidents.draft.text.mail.help':
    'Choose the recipients and send from "Send by email" on the incident screen. Nothing is sent to the people affected from this screen.',
  'kasl.privacyIncidents.draft.text.preview.unsaved':
    'This preview includes changes you have not saved. Save them to send this text.',
  'kasl.privacyIncidents.draft.problem.language':
    'Choose and save which notice goes to people who use {language} before sending.',
  'kasl.privacyIncidents.draft.problem.groups':
    'The affected groups in the incident record changed after the notice was written. Check the leaked items again in "Step 1: Check and answer" and save before sending.',
  'kasl.privacyIncidents.draft.problem.group':
    'The people this screen sends to are not among the affected groups in the incident record. Check the affected groups in the incident record.',
  'kasl.privacyIncidents.draft.problem.kind':
    'The incident type changed after the notice was written. Write a new notice that matches the incident. Your answers are kept, but sentences you edited are replaced by a new draft.',
  'kasl.privacyIncidents.draft.problem.type':
    'You have not chosen what kind of incident this is. Answer the first question in "Step 1: Check and answer" and save before sending.',
  'kasl.privacyIncidents.draft.problem.kind.action': 'Write a notice that matches the incident',
  'kasl.privacyIncidents.draft.posting.none':
    'There is no website posting yet. It is made from the email notice, and you can edit it afterwards.',
  'kasl.privacyIncidents.draft.posting.build': 'Make the website posting',
  'kasl.privacyIncidents.draft.posting.notLeaked':
    'A website posting cannot be made. Some people in this incident had their information leaked, but the current notice says that nothing was leaked. The website cannot tell who is reading, so people whose information was leaked would also be told that it was not. Tell the people whose information was not leaked by email or a direct notice.',
  'kasl.privacyIncidents.draft.posting.build.unsaved':
    'Save your changes before making the website notice.',
  'kasl.privacyIncidents.draft.posting.rebuild.confirm':
    'Your edits to the website posting will be lost and replaced with the content of the email notice.',
  'kasl.privacyIncidents.draft.posting.copyFailed':
    'It could not be copied. Select the title and text above and copy them yourself.',
  'kasl.privacyIncidents.draft.posting.unsaved': 'Save your changes before copying.',
  'kasl.privacyIncidents.draft.posting.open': 'View the website posting',
  'kasl.privacyIncidents.draft.manual.source.posting':
    'I posted the website posting text written here',
  'kasl.privacyIncidents.draft.manual.source.posting.other': 'I posted different text',
  'kasl.privacyIncidents.draft.manual.source.posting.other.text': 'The full text posted',
  'kasl.privacyIncidents.draft.manual.source.posting.other.help':
    "Paste the text actually posted, from the title to the end. Remove individuals' names and contact details.",
  'kasl.privacyIncidents.draft.manual.open': 'View the notice',
  'kasl.privacyIncidents.draft.manual.leave':
    'You have entered something. It will be lost if you close this window without saving.',
  'kasl.privacyIncidents.draft.manual.leave.keep': 'Keep editing',
  'kasl.privacyIncidents.draft.manual.leave.close': 'Close without saving',
  'kasl.privacyIncidents.draft.manual.source.required': 'Choose which text was used.',
  'kasl.privacyIncidents.draft.manual.source.none':
    'There is no complete notice written here, so this cannot be chosen.',
  'kasl.privacyIncidents.draft.manual.source.none.posting':
    'There is no complete website posting written here, so this cannot be chosen.',
  'kasl.privacyIncidents.draft.manual.text.required': 'Paste the full text used.',
  'kasl.privacyIncidents.draft.manual.variant': 'Which notice did you use?',
  'kasl.privacyIncidents.draft.manual.variant.required': 'Choose which notice was used.',
  'kasl.privacyIncidents.draft.conflict.reload': 'Load the latest notice',
  'kasl.privacyIncidents.draft.conflict.next':
    'The boxes you edited are kept when the latest notice is loaded. Check them and save again.',
  'kasl.privacyIncidents.draft.closed':
    'The notice of a closed incident cannot be edited. To notify something more, reopen the incident on its screen.',
  'kasl.privacyIncidents.draft.record.missingSubjects':
    'The number of people affected has not been entered. A leak affecting 1,000 or more people must be reported to the Personal Information Protection Commission. Enter it in the incident details once confirmed.',
  'kasl.privacyIncidents.draft.item.NAME': 'Name',
  'kasl.privacyIncidents.draft.item.LOGIN_ID': 'User ID',
  'kasl.privacyIncidents.draft.item.NICKNAME': 'Nickname',
  'kasl.privacyIncidents.draft.item.EMAIL': 'Email address',
  'kasl.privacyIncidents.draft.item.PASSWORD': 'Password',
  'kasl.privacyIncidents.draft.item.MOBILE': 'Mobile phone number',
  'kasl.privacyIncidents.draft.item.HOME_PHONE': 'Home phone number',
  'kasl.privacyIncidents.draft.item.WORK_PHONE': 'Work phone number',
  'kasl.privacyIncidents.draft.item.BIRTH_DATE': 'Date of birth',
  'kasl.privacyIncidents.draft.item.ADDRESS': 'Address',
  'kasl.privacyIncidents.draft.item.INQUIRY': 'What was written in an inquiry or application',
  'kasl.privacyIncidents.draft.item.ATTACHMENT': 'Files attached to an inquiry or application',
  'kasl.privacyIncidents.draft.item.COMMENT': 'Posts or comments written privately',
  'kasl.privacyIncidents.draft.item.IP': 'IP address',
  'kasl.privacyIncidents.draft.item.RRN': 'Resident registration number',
  'kasl.privacyIncidents.draft.item.PASSPORT': 'Passport number',
  'kasl.privacyIncidents.draft.item.DRIVER_LICENSE': "Driver's license number",
  'kasl.privacyIncidents.draft.item.ALIEN_REGISTRATION': 'Alien registration number',
  'kasl.privacyIncidents.draft.item.BANK_ACCOUNT': 'Bank account number',
  'kasl.privacyIncidents.draft.item.CARD': 'Credit card number',
  'kasl.privacyIncidents.draft.item.MORE_UNKNOWN': 'Still checking whether there are more items',
  'kasl.privacyIncidents.draft.item.UNKNOWN': 'Not confirmed yet',
  'kasl.privacyIncidents.draft.measure.BLOCKED':
    'Blocked the route of the leak (access route, account)',
  'kasl.privacyIncidents.draft.measure.PATCHED': 'Fixed the weakness or setting that caused it',
  'kasl.privacyIncidents.draft.measure.RETRIEVED':
    'Recovered the leaked information or asked for it to be deleted',
  'kasl.privacyIncidents.draft.measure.DELETED_CONFIRMED':
    'Confirmed that the leaked information was deleted',
  'kasl.privacyIncidents.draft.measure.PASSWORD_RESET':
    'Reset the passwords of the affected accounts',
  'kasl.privacyIncidents.draft.measure.PASSWORD_RESET.help':
    'Select this only if every affected account was actually reset.',
  'kasl.privacyIncidents.draft.measure.SESSIONS_ENDED':
    'Signed the affected accounts out of all devices',
  'kasl.privacyIncidents.draft.measure.POLICE': 'Reported it to the police',
  'kasl.privacyIncidents.draft.measure.NONE_YET':
    'No steps yet; still establishing the cause and extent',
} satisfies Record<keyof typeof koIncidentNotice, string>;
