import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koSiteAdmin } from './ko.site.ts';

export const enSiteAdmin: Dictionary<typeof koSiteAdmin> = {
  // 개인정보 처리방침, 내부 관리계획, 사이트 설정, 옛 주소 리다이렉트 (관리자 화면)
  'kasl.policy.title': 'Privacy policy',
  'kasl.policy.description':
    'Manage the privacy policy published for visitors (and the privacy notice for children on sites that allow sign-up under 14) by version. A version in effect cannot be edited; to change it, create and enforce a new version.',
  'kasl.policy.versions': 'Versions',
  'kasl.internalPlanDocuments.title': 'Internal management plan',
  'kasl.internalPlanDocuments.description':
    'Manage, by version, the internal document that sets the rules administrators follow to keep personal data safe. A version in effect cannot be edited; to change it, create and enforce a new version.',
  'kasl.internalPlanDocuments.readCurrent': 'Read the version in effect',
  'kasl.internalPlanDocuments.backToList': 'Back to the internal management plan',
  'kasl.policy.kind.privacy': 'Privacy policy',
  'kasl.policy.kind.plan': 'Internal management plan',
  'kasl.policy.kind.child': 'Privacy notice for children',
  'kasl.policy.kind.privacy.help':
    'A public document. Announce a change in advance (7 days, or 30 days for a major change, is recommended) and publish a before-and-after comparison. Enforcing earlier than recommended requires a reason.',
  'kasl.policy.kind.child.help':
    'A notice in plain words for children under 14, published at /privacy/children. Its versions are separate from the privacy policy, so editing it does not create a new privacy policy version. Check it whenever the privacy policy changes.',
  'kasl.policy.kind.plan.help':
    'An internal document that is not published. Enforcing it requires an approval record. Administrators who are not super administrators can read the version in effect from the "Internal management plan" menu.',
  'kasl.internalPlan.title': 'Internal management plan',
  'kasl.internalPlan.description':
    'The plan every administrator who handles personal data must follow. It is read-only here; the super administrator writes and enforces it.',
  'kasl.internalPlan.meta': 'Version {version}, in effect from {date}',
  'kasl.internalPlan.none': 'No internal management plan is in effect yet',
  'kasl.internalPlan.noneBody': 'You can read it here once the super administrator enforces one.',
  'kasl.internalPlan.omitted': 'This site omits the internal management plan',
  'kasl.internalPlan.omittedBody':
    'A super administrator recorded on {date} that the internal management plan is omitted. Small businesses, individuals and groups that handle the personal data of fewer than 10,000 people may omit it. Administrators who handle personal data must still keep it safe.',
  'kasl.internalPlan.reviewLink': 'View yearly compliance reviews',
  'kasl.policy.status.draft': 'Draft',
  'kasl.policy.status.scheduled': 'Scheduled',
  'kasl.policy.status.current': 'In effect',
  'kasl.policy.status.archived': 'Previous',
  'kasl.policy.badge.major': 'Major change',
  'kasl.policy.badge.reconsent': 'Consent needed again',
  'kasl.policy.none': 'None',
  'kasl.policy.noCurrent': 'No {kind} is in effect. Write a draft and enforce it.',
  'kasl.policy.noCurrent.scheduled':
    'No {kind} is in effect yet. Version {version} takes effect on {date}.',
  'kasl.policy.create.assistant': 'Start with the drafting assistant',
  'kasl.policy.create.assistantOf': '{kind}: Start with the drafting assistant',
  'kasl.policy.create.copy': 'New version',
  'kasl.policy.create.copyOf': '{kind}: New version (based on the current one)',
  'kasl.policy.create.blank': 'Start from a blank page',
  'kasl.policy.create.blankOf': '{kind}: Start from a blank page',
  'kasl.policy.guide.show': 'Show the writing order and what the buttons do',
  'kasl.policy.guide.order':
    'Write and enforce the privacy policy first, then write the internal management plan from the "Internal management plan" menu.',
  'kasl.policy.gap.title': 'The privacy policy in effect does not cover some features',
  'kasl.policy.gap.GUEST_COMMENTS':
    'Comments from guests: the policy does not cover the personal information this site collects from guests who write comments (nickname, connection data and so on), so they are not accepted for now.',
  'kasl.policy.gap.VISITOR_AI':
    'Visitor AI: the policy does not cover sending questions from visitors to the AI service company and country this site is set to use now, so the visitor AI is not accepting questions from visitors for now.',
  'kasl.policy.gap.action':
    'They are accepted once you create a new version of the privacy policy below that reflects the changed settings and put it into effect. If the text already covers them, create a new version and put it into effect as it is. If a new version is scheduled, they are accepted from its effective date.',
  'kasl.policy.contactsFirst':
    'Before creating a draft, enter {items} in site settings first. The drafting assistant needs these values to create a draft.',
  'kasl.policy.guide.order.child':
    'Write and enforce the privacy policy first, then the privacy notice for children (it restates the policy answers in plain words). Write the internal management plan from the "Internal management plan" menu.',
  'kasl.policy.create.help':
    'When a version is in effect, [New version] copies its text and opens it in the editor. Reflect changed facts with [Drafting assistant] in the editor.',
  'kasl.policy.create.help.first':
    '[Start with the drafting assistant] opens the questions. The draft is created from your answers when you have answered every question and press [Save and create the draft] at the end. Until then, use [Save progress] to save your answers and continue later. If you start from a blank page you can still open [Drafting assistant] in the editor later.',
  // 초안 작성 도우미: 편집기에서 열고, 답은 사이트에 한 벌만 저장해 모든 문서가 함께 쓴다
  'kasl.policy.questions.title': 'Drafting assistant for the {kind}',
  'kasl.policy.questions.intro':
    'Answer the questions to put a draft made from the answers into the editor. Answers are saved once for the site and also used by the other documents and later versions. A draft can be created only when every question is answered.',
  'kasl.policy.questions.backToEditor': 'Back to the editor',
  'kasl.policy.questions.editorParent': 'the editor',
  'kasl.policy.questions.noDraft':
    'No draft is being edited, so only the answers are saved. To put them into a draft, create a new version from the document list and open [Drafting assistant] in the editor.',
  'kasl.policy.questions.scheduled':
    'Version {version} is scheduled, so only the answers are saved here. To put them into that version, cancel its schedule on its page and open the [Drafting assistant] from the draft.',
  'kasl.policy.questions.draftExists':
    'A draft (version {version}) is being edited. Only the answers are saved here. To put them into the draft, open [Drafting assistant] in that draft.',
  'kasl.policy.questions.draftExists.link': 'Open the drafting assistant for that draft',
  'kasl.policy.questions.known.show': 'Show items already set',
  'kasl.policy.questions.known.allSet': 'All values are set.',
  'kasl.policy.questions.known.missingSettings':
    '{count} value(s) are not entered: {names}. The draft cannot be created until they are entered.',
  'kasl.policy.questions.known.missingFile':
    '{count} value(s) are not set in the system configuration: {names}. They appear as "[작성 필요]" in the draft. Ask the site developer to set them.',
  'kasl.policy.questions.known.listedAbove':
    'Some required values are not entered. Enter them from "Some settings need to be entered first." above.',
  'kasl.policy.questions.known.optional':
    'All values the draft needs are entered. Optional items not entered: {names}.',
  'kasl.policy.questions.sharedMarkOf': '{mark}: {kinds}',
  'kasl.policy.questions.known.title': 'Items already set',
  'kasl.policy.questions.known.help':
    'These items are set in other menus and in the system settings. They go into the draft automatically.',
  'kasl.policy.questions.known.processorName': 'Name of the personal information controller',
  'kasl.policy.questions.known.officer': 'Chief privacy officer',
  'kasl.policy.questions.known.accessRequest': 'Department receiving access requests',
  'kasl.policy.questions.known.accessContact':
    'Contact of the department receiving access requests',
  'kasl.policy.questions.known.backupDays': 'Backup retention days',
  'kasl.policy.questions.known.privacyRecords':
    'Retention of request, breach notice and provision records',
  'kasl.policy.questions.known.reportRecords': 'Retention of report records',
  'kasl.policy.questions.known.accessLogDays': 'Retention days of visitor access logs',
  'kasl.policy.questions.known.aiProvider': 'AI service provider',
  'kasl.policy.questions.known.aiTraining': 'Whether the AI provider uses input for training',
  'kasl.policy.questions.known.aiTraining.used': 'Used for training',
  'kasl.policy.questions.known.aiTraining.not-used': 'Not used for training',
  'kasl.policy.questions.known.aiRetention': 'Input retention of the AI provider',
  'kasl.policy.questions.known.missingSetting': 'Not entered',
  'kasl.policy.questions.known.officerTitle': 'Position of the chief privacy officer',
  'kasl.policy.questions.known.officerTitleMissing': '{officer} (The title is not entered.)',
  'kasl.policy.questions.known.accessContactMissing': '{department} (The contact is not entered.)',
  'kasl.policy.questions.known.accessOfficer':
    'No separate department (the policy directs people to the privacy officer)',
  'kasl.policy.questions.known.missing':
    'Not entered (marked "[작성 필요]", to be filled in, in the draft)',
  'kasl.policy.questions.known.days': '{days} days',
  'kasl.policy.questions.known.noBackup': 'No backups',
  'kasl.policy.questions.known.configFile':
    'Set in the system settings. To change it, ask the site developer.',
  'kasl.policy.questions.known.commentSettings':
    'Set in [Comment settings]. To change it, ask an administrator who has permission for the comment settings.',
  'kasl.policy.questions.known.group.officer': 'Organization and officer',
  'kasl.policy.questions.known.group.admin': 'Administrator accounts and access',
  'kasl.policy.questions.known.group.training': 'Privacy training schedule',
  'kasl.policy.questions.known.group.retention': 'Retention periods',
  'kasl.policy.questions.known.group.legal': 'Legal profile of the organization',
  'kasl.policy.questions.known.group.members': 'Members and posts',
  'kasl.policy.questions.known.group.comments': 'Comments',
  'kasl.policy.questions.known.group.business': 'Business information',
  'kasl.policy.questions.known.group.sales': 'Sales',
  'kasl.policy.questions.known.group.ai': 'AI',
  'kasl.policy.questions.known.change.contacts': 'Change in the privacy policy contacts',
  'kasl.policy.questions.known.change.siteName': 'Change the site name',
  'kasl.policy.questions.known.change.businessInfo': 'Change in the business information',
  'kasl.policy.questions.known.change.comments': 'Change in the comment settings',
  'kasl.policy.questions.known.change.accessRules': 'Change in the IP access control',
  'kasl.policy.questions.known.change.workHours': 'Change in the working hours',
  'kasl.policy.questions.known.change.training': 'Change in privacy training',
  'kasl.policy.questions.known.change.legal': 'View the legal profile',
  'kasl.policy.questions.known.adminFile':
    'The automatic sign-out time is set in the system settings. To change it, ask the site developer.',
  'kasl.policy.questions.known.adminAccounts': 'Administrator accounts in use',
  'kasl.policy.questions.known.adminAccounts.count': '{count}',
  'kasl.policy.questions.known.sessionIdle': 'Idle time before automatic sign-out',
  'kasl.policy.questions.known.domesticOnly': 'Admin access from Korean IP addresses only',
  'kasl.policy.questions.known.allowOnly': 'Allowed IP list for the admin site',
  'kasl.policy.questions.known.workHours': 'Working hours',
  'kasl.policy.questions.known.workHours.unset': 'Not set',
  'kasl.policy.questions.known.incident': 'Whether intrusions (such as hacking) must be reported',
  'kasl.policy.questions.known.incident.more':
    'An information and communications service provider is a telecommunications business operator, or anyone who provides or mediates information for profit using its telecommunications services (Article 2(1)3 of the Network Act). It reports an intrusion within 24 hours of learning of it (Article 48-3(1)); if not a provider, give the reason. Users must be notified of intrusions that disrupt or stop the service for 2 hours or more, that lose, steal, leak, alter, damage or misuse user information or may do so, or that are similarly likely to seriously affect user information (Article 48-3(4) of the Act, Article 58-9 of the Decree). What to tell users and how also go into the plan.',
  'kasl.policy.questions.known.incident.yes': 'The organization must report them',
  'kasl.policy.questions.known.incident.no': 'The organization is not subject to reporting',
  'kasl.policy.questions.known.incident.reason': 'Why reporting does not apply',
  'kasl.policy.questions.list.title': 'Questions',
  'kasl.policy.questions.none':
    'There are no questions for this document. Fill in the places in the editor.',
  'kasl.policy.questions.lawGap':
    'The law sets no standard for this item, so you decide it yourself. Please also record the reason for later reference.',
  'kasl.policy.questions.lawGap.later': 'The field for the reason appears after you choose.',
  'kasl.policy.questions.reason': 'Reason for this choice',
  'kasl.policy.questions.reason.help':
    'We fill in a sentence that fits your choice when there is one. Edit it if it does not match your site. Saved with the answer and kept in the change record.',
  'kasl.policy.questions.clear': 'Clear the answer',
  'kasl.policy.questions.clearOf': '{label}: Clear the answer',
  'kasl.policy.questions.cleared':
    'Cleared the answer. Save to apply it; you must answer again before a draft can be created.',
  'kasl.policy.questions.save': 'Save progress',
  'kasl.policy.questions.save.help':
    '[Save progress] saves only the answers and does not change the draft.',
  'kasl.policy.questions.saveAndCreate': 'Save and create the draft',
  'kasl.policy.questions.saveAndApply': 'Save and put into the draft',
  'kasl.policy.questions.step': 'Step {current} of {total}: {title}',
  'kasl.policy.questions.step.help':
    'The questions are shown in {total} steps. You can go to the next step with fields left empty. [Save progress] saves the answers of all steps together and does not change the draft.',
  'kasl.policy.questions.step.skipped':
    'Steps with nothing to ask, given your earlier answers, are left out: {titles}.',
  'kasl.policy.questions.step.help.draft':
    'When every question is answered, use the button on the last step to create or change the draft.',
  'kasl.policy.questions.missingFirst.title': 'Some settings need to be entered first.',
  'kasl.policy.questions.missingFirst.help':
    'The draft must contain these values, so it cannot be created until they are entered. Enter them before answering the questions to avoid coming back.',
  'kasl.policy.questions.missing.title': 'To create the draft, fill in the following items.',
  'kasl.policy.questions.missing.questions': 'Unanswered questions: {count}',
  'kasl.policy.questions.missing.settings': 'Items to enter in {screen}: {count}',
  'kasl.policy.questions.missing.step': 'Step {step}: {title}',
  'kasl.policy.questions.missing.answer': 'Go to answer',
  'kasl.policy.questions.missing.other': 'Answer in the {document}',
  'kasl.policy.questions.missing.otherOf': '{label}: answer in the {document}',
  'kasl.policy.questions.missing.answerOf': '{label}: Go to answer',
  'kasl.policy.questions.missing.field': 'Answer this to create the draft.',
  'kasl.policy.questions.missing.confirmField':
    'Confirm or change the answer so that the draft can be created.',
  'kasl.policy.questions.missing.setting': 'Go to settings',
  'kasl.policy.questions.missing.settingOf': '{label}: Go to settings',
  'kasl.policy.questions.missing.setting.PROCESSOR_NAME':
    'Name of the personal information controller',
  'kasl.policy.questions.missing.setting.OFFICER':
    'Name of the chief privacy officer or the department in charge, and a contact',
  'kasl.policy.questions.missing.setting.OFFICER_CONTACT':
    'Phone number or email of the chief privacy officer or the department in charge',
  'kasl.policy.questions.missing.setting.OFFICER_NAME': 'Name of the chief privacy officer',
  'kasl.policy.questions.missing.setting.ACCESS_NOTICE':
    'How to show the notice included when answering access requests',
  'kasl.policy.questions.missing.setting.RECIPIENT_RETENTION': 'Retention period of the recipient',
  'kasl.policy.questions.missing.setting.PAYMENT_RECIPIENT':
    'The payment agency that receives buyers’ information (register it under the name given in the question)',
  'kasl.policy.questions.missing.setting.RECIPIENT_FACTORS':
    'Criteria for each factor when provision without consent continues',
  'kasl.policy.placeholdersLeft':
    '[작성 필요] (to be filled in) remains in {count} place(s). Fill them in the editor.',
  'kasl.policy.questions.step.otherErrors': 'Step {steps} has fields with errors.',
  'kasl.policy.questions.step.prev': 'Previous step',
  'kasl.policy.questions.step.next': 'Next step',
  'kasl.policy.questions.step.privacy-1': 'Legal bases: members',
  'kasl.policy.questions.step.privacy-2': 'Personal information processed',
  'kasl.policy.questions.step.privacy-3': 'Entrustment',
  'kasl.policy.questions.step.privacy-4': 'Personal information sent abroad: backups and servers',
  'kasl.policy.questions.step.privacy-5':
    'Personal information sent abroad: relay, email and others',
  'kasl.policy.questions.step.privacy-6': 'Sub-entrustment and AI training',
  'kasl.policy.questions.step.privacy-6.subcontract': 'Sub-entrustment',
  'kasl.policy.questions.step.privacy-6.ai': 'AI training',
  'kasl.policy.questions.saved': 'Saved the answers at {time}',
  'kasl.policy.questions.updatedAt': 'Answers last saved: {time}',
  'kasl.policy.questions.sharedMark': 'Shared',
  'kasl.policy.questions.sharedOnce': 'Answers to questions marked "{mark}" are used in {kinds}.',
  'kasl.policy.questions.shared': 'This answer is shared by: {kinds}.',
  'kasl.policy.questions.added': 'New question',
  'kasl.policy.questions.confirm.title': 'The question changed and needs checking',
  'kasl.policy.questions.confirm.body':
    'The saved answer is not used in drafts until it is checked. If it still fits the changed question, mark it as checked; otherwise change it and save.',
  'kasl.policy.questions.confirm.check': 'This answer fits the changed question',
  'kasl.policy.questions.derived':
    'Prefilled from the privacy policy answer. Rewrite it in words children can read easily.',
  'kasl.policy.questions.urgentBasis':
    'This basis is accepted only in urgent or emergency cases. Describe the reason for choosing it in detail.',
  'kasl.policy.questions.option.none': 'None',
  'kasl.policy.questions.option.text': 'Yes',
  'kasl.policy.questions.option.rows': 'There are trustees',
  'kasl.policy.questions.option.trustees.none': 'No trustees (nothing is entrusted)',
  'kasl.policy.questions.option.trustee': 'List it (recommended)',
  'kasl.policy.questions.option.not-trustee': 'Do not list it',
  'kasl.policy.questions.option.entrustment':
    'The AI company uses it only to do work for our site (entrustment)',
  'kasl.policy.questions.option.third-party':
    'The AI company also uses it to improve its own products (provision to a third party)',
  'kasl.policy.questions.option.payment-agent-trustee.trustee': 'List it',
  'kasl.policy.questions.option.payment-agent-trustee.not-used': 'No payment agency is used',
  'kasl.policy.questions.text.law': 'Law and article',
  'kasl.policy.questions.basis15.article': 'Article 15(1)',
  'kasl.policy.questions.basis15.options':
    'The choices follow the items of Article 15(1) of the Personal Information Protection Act: consent is item 1, legal obligation item 2, contract item 4, urgent interest item 5, legitimate interest item 6 and public safety item 7. Item 3 (duties of a public institution) applies only to public institutions, so it is not a choice.',
  'kasl.policy.questions.basis15.summary':
    'Personal information may be collected and used only on one of these grounds: consent, legal obligation, duties of a public institution, contract, urgent interest, legitimate interest, or public safety.',
  'kasl.policy.questions.basis17.article': 'Articles 17(1) and 26(1)',
  'kasl.policy.questions.basis17.summary':
    'Providing personal information to a third party needs a ground under Article 17(1) such as consent. Entrustment has a trustee process it only within the purpose of the entrusted task.',
  'kasl.policy.questions.basis26.article': 'Article 26(2)',
  'kasl.policy.questions.basis26.summary':
    'When processing is entrusted, the entrusted tasks and the trustees (including sub-trustees) must be disclosed so data subjects can check them easily at any time.',
  'kasl.policy.questions.basis23.article': 'Article 23(1)',
  'kasl.policy.questions.basis23.summary':
    'Information on thought or belief, joining or leaving a trade union or political party, political views, health, sex life and the like is sensitive information. It may be processed only with consent separate from other processing or when laws require or allow it.',
  'kasl.policy.questions.basis288.article': 'Article 28-8(1) and (2)',
  'kasl.policy.questions.basis288.summary':
    'Personal information may be transferred abroad only with separate consent, under a special provision of a law or treaty, for entrustment or storage needed for a contract, when the recipient is certified, or when the Personal Information Protection Commission recognizes equivalent protection. The items, country, timing and method, recipient name and contact, purpose and retention, and how to refuse must be disclosed.',
  'kasl.policy.questions.basis30.article': 'Article 30(1)',
  'kasl.policy.questions.basis30.summary':
    'A privacy policy must include the matters in this article, such as the purpose of processing, the processing and retention period, provision to third parties and entrustment.',
  'kasl.policy.questions.basisPlan.article': 'Article 4(1)',
  'kasl.policy.questions.basisPlan.summary':
    'An internal management plan must include 18 matters such as the protection organization, the chief privacy officer, training, access rights, access control, encryption, access records, malware prevention, vulnerability checks, physical safeguards, destruction, breach response, risk analysis and supervision of trustees. However, small businesses, individuals and groups that handle personal information of fewer than 10,000 data subjects may omit the internal management plan.',
  'kasl.policy.questions.basisChild.article': 'Article 22-2(3)',
  'kasl.policy.questions.basisChild.summary':
    'When informing children under 14 about processing, use an easy format and clear, plain language.',
  // 질문마다의 문구. 처리방침
  'kasl.policy.questions.q.identity-basis':
    'On what legal basis do you keep the results of member identity verification?',
  'kasl.policy.questions.q.identity-basis.short':
    'Legal basis for processing identity verification results',
  'kasl.policy.questions.q.identity-basis.help':
    'When members verify their identity in "My account", for example by phone, the result is kept. The privacy policy must state the basis. The items in the choices are those of Article 15(1) of the Personal Information Protection Act.',
  'kasl.policy.questions.q.identity-basis.more':
    'Which one applies depends on why the site verifies identity. The check of a guardian who gives consent is not part of this question.',
  'kasl.policy.questions.q.invite-basis':
    'On what legal basis do you use the email of people you invite to sign up?',
  'kasl.policy.questions.q.invite-basis.short':
    'Legal basis for processing the email of invited people',
  'kasl.policy.questions.q.invite-basis.help':
    'To send an invitation, the email of someone who is not yet a member must be stored. The privacy policy must state the basis. The items in the choices are those of Article 15(1) of the Personal Information Protection Act.',
  'kasl.policy.questions.q.invite-basis.more':
    'The basis depends on why the organization invites them (staff joining, promoting membership and so on).',
  'kasl.policy.questions.q.sensitive-items':
    'If membership of this site alone reveals sensitive information about a person, which kind is it?',
  'kasl.policy.questions.q.sensitive-items.short': 'Sensitive information revealed by membership',
  'kasl.policy.questions.q.sensitive-items.help':
    'For example, being a member of a religious organization reveals the religion of that person. Everything you choose goes as it is into two places of the privacy policy: the table of purposes and items, and the section on possible disclosure of sensitive information.',
  'kasl.policy.questions.q.other-processing':
    'Do you collect personal information outside this site, such as on paper forms or by phone?',
  'kasl.policy.questions.q.other-processing.short':
    'Personal information collected outside the site',
  'kasl.policy.questions.q.other-processing.help':
    'Personal information collected on this site goes into the privacy policy automatically. You must enter what you collect and keep outside the site, such as on paper forms, by phone or in person.',
  'kasl.policy.questions.q.identity-trustee':
    'Should the identity verification company be listed as a trustee in the privacy policy?',
  'kasl.policy.questions.q.identity-trustee.short':
    'Whether to list the identity verification company',
  'kasl.policy.questions.q.identity-trustee.help':
    'An outside company verifies the identity of members. If you regard this as entrusted work, list the company. If the contract says the company processes the data itself as an identity verification agency, do not list it.',
  'kasl.policy.questions.q.identity-trustee.text':
    'Legal name of the identity verification company',
  'kasl.policy.questions.q.payment-agent-trustee':
    'Should the payment agency be listed as a trustee in the privacy policy?',
  'kasl.policy.questions.q.payment-agent-trustee.short': 'Whether to list the payment agency',
  'kasl.policy.questions.q.payment-agent-trustee.help':
    'List it if your contract with the payment agency (PG) or the agency’s notice says that payment processing is “entrusted”.',
  'kasl.policy.questions.q.payment-agent-trustee.more':
    'Neither the law nor the guides of the Personal Information Protection Commission say whether a payment agency works on behalf of this site as a trustee or processes payment data as a separate business. Your organization decides after checking the contract and the agency’s notice.\nIf you do not list it, the policy of this site says that what buyers enter directly on the payment screen follows the agency’s own privacy policy. If this site then passes the buyer’s name or contact details to the agency, that is provision to a third party, so it is also listed under third-party provision in the privacy policy (Personal Information Protection Act, Article 30(1)3).',
  'kasl.policy.questions.q.payment-agent-trustee.text': 'Legal name of the payment agency',
  'kasl.policy.questions.q.trustees.sellingNote':
    'Also list the delivery company that ships the goods, because it receives the name, address and contact details of the buyer or recipient.',
  'kasl.policy.questions.q.trustees':
    'Have you entrusted work that handles personal information, such as running servers or sending email, to other outside companies?',
  'kasl.policy.questions.q.trustees.short': 'Trustees of processing',
  'kasl.policy.questions.q.trustees.help':
    'If an outside company (trustee) handles personal information for you, the policy must disclose its full name and work. A cloud server that stores it often counts, even with encryption, if the company can actually access it.',
  'kasl.policy.questions.q.trustees.more':
    'Check the following one by one. If an outside company stores or can see personal information in any of them, choose "There are trustees".\n- The server and database the site runs on. Example: a cloud such as AWS\n- The storage that keeps backups and access logs\n- A service that relays visitor traffic (CDN or security service). Example: Cloudflare\n- Sending email or text messages\n- Maintenance of the server or the site\nThe company names are only examples. Write the companies this site actually uses. If one company does several tasks, you may put them in one row, but list every task.\nBoth trustees and sub-trustees must be disclosed in the policy (Personal Information Protection Act, Article 26(2)). If the hosting company you entrusted uses AWS under its own contract, AWS is a sub-trustee: write it in the sub-trustee question.\nIf you are not sure, ask the person who built the site or manages the server: "Do we use outside companies for the server, database, backups, traffic relay, email or text messages, or maintenance of our site? For each one, please tell me the full name in the contract, the work entrusted to it and the country where personal information is stored."\nWhether a cloud company is a trustee depends on what it does and what it can access (integrated guide of the Personal Information Protection Commission, July 2025). Choose "No trustees" if there are none. If there are no AI or identity verification trustees either, the policy states that processing is not entrusted. The answer is used by both the entrustment section of the policy and the supervision of trustees in the internal plan.',
  'kasl.policy.questions.q.trustees.name': 'Trustee name',
  'kasl.policy.questions.q.trustees.task': 'Entrusted task',
  'kasl.policy.questions.q.trustees.row': 'Trustee {number}',
  'kasl.policy.questions.q.trustees.add': 'Add a trustee',
  'kasl.policy.questions.q.subcontract':
    'Has an outside company passed the work of handling personal information on to yet another company?',
  'kasl.policy.questions.q.subcontract.short': 'Sub-trustees',
  'kasl.policy.questions.q.subcontract.help':
    'A company that took over the work (sub-trustee) must also be disclosed. If the trustee publishes a page listing them, we recommend its address. If no company passed the work on, choose "No sub-entrustment".',
  'kasl.policy.questions.q.subcontract.more':
    'Sub-trustees must also be disclosed in the policy (Personal Information Protection Act, Article 26(2)). If the hosting company you entrusted uses AWS under its own contract, AWS is the sub-trustee.\nLarge cloud companies usually publish a page that lists their sub-trustees. With that address, you do not have to edit the policy when the company changes the list. Examples (addresses checked in December 2026):\n- AWS: https://aws.amazon.com/compliance/sub-processors/\n- Cloudflare: https://www.cloudflare.com/gdpr/subprocessors/\nThe company names are only examples. Write the pages of the companies this site actually uses.\nThe privacy policy guidelines say you can link to the privacy policy of a trustee to disclose its sub-trustees and their work. They do not mention separate list pages, so if the privacy policy of the company lists its sub-trustees, use that address first.\nIf a company has no such page, ask it: "Have you entrusted any work that handles the personal information of our site to another company? If so, please tell me its full name and the work. If you publish a page that lists sub-trustees, please tell me the address too."\nA trustee needs the consent of the organization that runs this site before it entrusts the work again (Personal Information Protection Act, Article 26(6)). You may also agree on the scope, conditions, notice and approval steps in the contract in advance and consent by being notified afterwards (integrated guide of the Personal Information Protection Commission, July 2025).',
  'kasl.policy.questions.overseas.intro':
    'If the servers, backup storage, traffic relay service or email service of the site are abroad, the personal information of visitors and members goes abroad. Your answers make both the table in the privacy policy that visitors and members read and the notice on the forms where visitors enter personal information.',
  'kasl.policy.questions.overseas.intro.timing':
    'The answers apply to the forms once the policy takes effect, so put the policy into effect before you start sending personal information abroad. If you are not sure about a question, ask the developer who built the site or the person who manages the server.',
  'kasl.policy.questions.overseas.intro.ai':
    'What is entered into AI features and sent to the AI provider comes from the system settings and is written in the policy separately. It is not asked here.',
  'kasl.policy.questions.q.overseas-backup': 'Do you keep backups abroad?',
  'kasl.policy.questions.q.overseas-backup.short': 'Backups and access records kept abroad',
  'kasl.policy.questions.q.overseas-backup.help':
    'A backup is a copy of the site data kept somewhere else. It contains all the personal information the site stores.',
  'kasl.policy.questions.q.overseas-hosting': 'Is the server or the database abroad?',
  'kasl.policy.questions.q.overseas-hosting.short': 'Servers and databases abroad',
  'kasl.policy.questions.q.overseas-hosting.help':
    'This asks where the server that runs the site and the database that stores its data are. Answer by where the server is, not by the nationality of the company. The country you choose is also written in the policy as the country where personal information is collected and processed.',
  'kasl.policy.questions.q.overseas-relay':
    'Is the service that relays visitor traffic run by a company abroad?',
  'kasl.policy.questions.q.overseas-relay.short': 'Traffic relay by a company abroad',
  'kasl.policy.questions.q.overseas-relay.help':
    'This is a service between visitors and the site that passes connections on and blocks attacks (often called a CDN or a web firewall). Everything visitors enter and send to the site passes through it.',
  'kasl.policy.questions.q.overseas-mail':
    'Does the site send email through a service that processes it abroad?',
  'kasl.policy.questions.q.overseas-mail.short': 'Email sent through a service abroad',
  'kasl.policy.questions.q.overseas-mail.help':
    'This asks about the service that sends mail to members and visitors, such as sign-up confirmation, password reset and replies to inquiries. The recipient’s email address and the message go to that service.',
  'kasl.policy.questions.q.overseas-other':
    'Do you send any other personal information to companies abroad?',
  'kasl.policy.questions.q.overseas-other.short': 'Other transfers abroad',
  'kasl.policy.questions.q.overseas-other.help':
    'Apart from backups, access records, servers, traffic relay and email, this asks whether personal information of visitors or members is sent abroad. Examples: chat, survey or analytics tools of companies abroad',
  'kasl.policy.questions.q.overseas-hosting.trustee':
    'Enter the company that runs the server in the trustees question even if you only use servers in Korea.',
  'kasl.policy.questions.q.ai-training-role':
    'How should the privacy policy describe the AI company using what is entered into the AI features of this site for training?',
  'kasl.policy.questions.q.ai-training-role.optionsNote':
    'This is the standard of the Supreme Court ruling that separates entrustment from provision to a third party. It is not a ruling about AI training.',
  'kasl.policy.questions.q.ai-training-role.short':
    'How to describe training use by the AI company',
  'kasl.policy.questions.q.ai-training-role.help':
    'The AI company may use the input to train its own models. Where the privacy policy states this depends on whether it is entrusted work (entrustment) or provision to a third party. The law sets no standard, so you must read the terms of the company and decide yourself.',
  'kasl.policy.questions.q.ai-training-role.more':
    "The privacy policy, internal plan and children's notice share this one answer.",
  // 질문마다의 문구. 아동용 개인정보 안내(처리방침의 답으로 미리 채우는 파생 질문)
  'kasl.policy.questions.q.child-other-processing':
    'Uses of personal information collected outside the site (plain words)',
  'kasl.policy.questions.q.child-other-processing.help':
    'Write the privacy policy answer in plain words.',
  'kasl.policy.questions.q.child-trustees': 'Where work is entrusted (plain words)',
  'kasl.policy.questions.q.child-trustees.help':
    'Write the trustees and their tasks in plain words. The task alone is enough.',
  'kasl.policy.questions.q.child-overseas-other':
    "Other children's information going to another country (plain words)",
  'kasl.policy.questions.q.child-overseas-other.help':
    'Write the answer to "Do you send any other personal information to companies abroad?" in the privacy policy in words children can read. Information that goes abroad through backups, servers, traffic relay, email and AI features is written in plain words automatically.',
  'kasl.policy.questions.q.child-admin-ai':
    "Whether administrators put children's information into AI",
  'kasl.policy.questions.q.child-admin-ai.help':
    "State whether administrators put children's information into AI when only they use AI features. Example: pasting the name of a child member or text written by a child into an AI writing feature",
  // 이용약관의 도우미
  'kasl.policy.questions.basisTermsClause.article': 'Article 3, Article 6(2), Article 9',
  'kasl.policy.questions.basisTermsClause.summary':
    'Important terms must be made known to people who sign up, and clauses that are hard to expect or that allow unfair termination may have no effect. That is why the terms state who can sign up.',
  'kasl.policy.questions.basisTermsMeasures.article': 'Article 44-2(5)',
  'kasl.policy.questions.basisTermsMeasures.summary':
    'Service providers must state in their terms, in advance and in detail, what measures they take on infringing information and how. Where to send questions and objections is part of that procedure.',
  'kasl.policy.questions.basisShipping.article':
    'Article 18(9) and (10), Guidelines on Consumer Protection in Electronic Commerce III.1',
  'kasl.policy.questions.basisShipping.summary':
    'On withdrawal, the buyer pays to return the goods, and the seller pays when the goods differ from the advertisement or the contract. The guidelines leave the first delivery fee to the agreement between the seller and the buyer.',
  'kasl.policy.questions.basisWithdrawal.article': 'Article 17(1), Article 35',
  'kasl.policy.questions.basisWithdrawal.summary':
    'A buyer can withdraw within 7 days of receiving the document stating the contract, or of receiving the goods if they arrive later. An agreement less favorable to the buyer has no effect.',
  'kasl.policy.questions.terms.intro':
    'Answer the questions to put a draft made from the answers into the editor. Answers are saved and also used for later versions. A draft can be created only when every question is answered.',
  'kasl.policy.questions.terms.notice.title': 'Before you use this draft',
  'kasl.policy.questions.terms.notice.scope':
    'The clauses about members in this draft are made for a free membership service.',
  'kasl.policy.questions.terms.notice.scope.guest':
    'The clauses about posts in this draft are made for a free service where visitors post, for example comments, without signing up. Visitors are not asked for consent, so it states only what the operator does and the rules for posts.',
  'kasl.policy.questions.terms.notice.notSelling':
    'If the site starts selling goods or paid services, tell the developer who built it. The clauses on orders, payment and withdrawal and the business information appear only after the developer turns on the sales settings.',
  'kasl.policy.questions.terms.notice.selling':
    'This draft contains clauses on orders, payment, supply, withdrawal and refunds for what the site sells ({kinds}). The clauses must match how the site actually takes orders. If the point at which a contract is formed or the name of the "Order history" screen differs, edit them.',
  'kasl.policy.questions.terms.notice.selling.recurring':
    'This draft contains clauses on orders, payment, supply, withdrawal and refunds, and recurring payment for what the site sells ({kinds}). The clauses must match how the site actually takes orders. If the point at which a contract is formed or the name of the "Order history" screen differs, edit them.',
  'kasl.policy.questions.terms.notice.selling.excluded':
    'This draft does not cover: marketplaces that sell for other sellers, door-to-door, telemarketing and multi-level sales, contracts with a penalty or a minimum term, recurring payments that can only be cancelled without a refund, instalments the seller collects directly and prepaid instalments (card instalments the buyer chooses on the payment screen are covered), gift certificates and points bought with money, items that need a separate permit or report, such as food, medicine and alcohol, and sales by overseas businesses. If you give buyers free reward points, add to the draft how they are earned, when they expire and how they are handled on a refund.',
  'kasl.policy.questions.terms.notice.start':
    'The draft is a starting point. Check that it matches how the site is run before you put it into effect.',
  'kasl.policy.questions.terms.notice.standard':
    'This draft is not a standard contract of the Korea Fair Trade Commission. It was newly written with reference to the structure and criteria of the standard contracts, so you cannot use the standard contract mark on it.',
  'kasl.policy.questions.terms.notice.selling.standard':
    'This draft is not a standard contract of the Fair Trade Commission. It was newly written from the statutes, so the standard contract mark must not be used on it.',
  'kasl.policy.questions.terms.notice.standard.basis.article': 'Article 19-3(8), Article 34(1)1',
  'kasl.policy.questions.terms.notice.standard.basis.summary':
    'The standard contract mark cannot be used on terms that differ from the standard contract. A violation can lead to an administrative fine of up to 50 million won.',
  'kasl.policy.questions.known.siteName': 'Site name',
  'kasl.policy.questions.known.signupMode': 'Sign-up method',
  'kasl.policy.questions.known.signupMode.open': 'Anyone can sign up',
  'kasl.policy.questions.known.signupMode.approval':
    'Approval (sign-up after an administrator approves)',
  'kasl.policy.questions.known.signupMode.invite': 'Invitation (only invited people can sign up)',
  'kasl.policy.questions.known.signupMode.closed': 'Sign-up closed',
  'kasl.policy.questions.known.under14': 'Sign-up by children under 14',
  'kasl.policy.questions.known.under14.block': 'Not accepted',
  'kasl.policy.questions.known.under14.guardian-consent':
    'Accepted with the consent of a legal guardian',
  'kasl.policy.questions.known.approvalRetention':
    'How long applications waiting for approval are kept',
  'kasl.policy.questions.known.dormantPurge':
    'Time until accounts not used for a long time are deleted',
  'kasl.policy.questions.known.dormantPurge.off': 'Not deleted',
  'kasl.policy.questions.known.comments': 'Comments by members',
  'kasl.policy.questions.known.guestComments': 'Comments by visitors who are not signed in',
  'kasl.policy.questions.known.uploads': 'Image uploads by members',
  'kasl.policy.questions.known.used': 'Used',
  'kasl.policy.questions.known.notUsed': 'Not used',
  'kasl.policy.questions.known.salesKinds': 'What the site sells',
  'kasl.policy.questions.known.salesKinds.goods': 'Goods that are delivered',
  'kasl.policy.questions.known.salesKinds.digital': 'Digital content',
  'kasl.policy.questions.known.salesKinds.service': 'Services and passes',
  'kasl.policy.questions.known.salesBuyers': 'Who can order',
  'kasl.policy.questions.known.salesBuyers.members': 'Members only',
  'kasl.policy.questions.known.salesBuyers.anyone': 'Also visitors who have not signed up',
  'kasl.policy.questions.known.salesRecurring': 'Recurring payment',
  'kasl.policy.questions.known.salesRecurring.none': 'Not used',
  'kasl.policy.questions.known.salesRecurring.prorated-refund':
    'Used (cancellation ends it at once and the unused part is refunded)',
  'kasl.policy.questions.known.salesRecurring.period-end-or-refund':
    'Used (cancellation ends it when the paid period ends or, if the buyer prefers, at once with the unused part refunded)',
  'kasl.policy.questions.known.salesEscrow': 'Purchase safety service',
  'kasl.policy.questions.known.salesEscrow.deposit': 'Payment deposit (escrow)',
  'kasl.policy.questions.known.salesEscrow.insurance': 'Consumer compensation insurance',
  'kasl.policy.questions.known.salesEscrow.not-applicable': 'Not applicable',
  'kasl.policy.questions.known.salesEscrow.unset':
    'Not entered yet (enter it in the business information)',
  'kasl.policy.questions.known.salesContact': 'Contact for buyers’ inquiries',
  'kasl.policy.questions.missing.setting.BUSINESS_INFO': 'Contact for buyers’ inquiries',
  'kasl.policy.questions.missing.setting.SITE_NAME': 'Site name',
  'kasl.policy.questions.option.disallow': 'Not allowed',
  'kasl.policy.questions.option.allow': 'Allowed',
  'kasl.policy.questions.q.terms-automated-signup': 'Sign-up and use by AI and automated programs',
  'kasl.policy.questions.q.terms-automated-signup.help':
    'Decide whether automated programs such as AI agents and macros may sign up and act as members by themselves. The clause you select goes into the terms. The law sets no answer, so the site decides.',
  'kasl.policy.questions.q.terms-automated-signup.note.clauseOnly':
    'This clause does not technically block sign-ups. Even if you select "Not allowed", automated programs can try to sign up. The terms are the ground for suspending or terminating such an account when you find one.',
  'kasl.policy.questions.q.terms-automated-signup.note.mode':
    'To actually reduce them, also consider the sign-up method. Current sign-up method: {mode}.',
  'kasl.policy.questions.q.terms-automated-signup.note.modes.approval':
    'Approval: an administrator reviews and approves applications.',
  'kasl.policy.questions.q.terms-automated-signup.note.modes.invite':
    'Invitation: only people invited by an administrator can sign up.',
  'kasl.policy.questions.q.terms-automated-signup.note.approval':
    'The current sign-up method is approval, so administrators can screen them out when deciding who signs up.',
  'kasl.policy.questions.q.terms-automated-signup.note.invite':
    'The current sign-up method is invitation, so administrators can screen them out when deciding who signs up.',
  'kasl.policy.questions.q.terms-automated-signup.note.modeChange':
    'The sign-up method is set in the system settings. To change it, ask the site developer.',
  'kasl.policy.questions.q.terms-automated-signup.note.crawlers':
    'Visitors who are not logged in and search or AI crawlers reading public pages are not affected by this item. That is set in "Search and AI crawling" of the site settings.',
  'kasl.policy.questions.q.terms-eligibility': 'Who can sign up',
  'kasl.policy.questions.q.terms-eligibility.help':
    'The terms state the criteria for approval or invitation. Without them it is hard to explain why you refused a sign-up or stopped an ineligible member.',
  'kasl.policy.questions.q.terms-post-kind': 'What visitors post',
  'kasl.policy.questions.q.terms-post-kind.help':
    'States what "posts" means in the terms. These are what can be reported and acted on.',
  'kasl.policy.questions.q.terms-sales-withdrawal':
    'How long a buyer can cancel a purchase (withdrawal)',
  'kasl.policy.questions.q.terms-sales-withdrawal.help':
    'A buyer can cancel a purchase without a reason within 7 days of receiving the document stating the contract or the goods, whichever is later. The seller can promise a longer period but cannot shorten it. If you promise buyers a longer period, enter the number of days.',
  'kasl.policy.questions.q.terms-sales-shipping':
    'If a buyer returns goods after a change of mind, do you refund the delivery fee paid with the order?',
  'kasl.policy.questions.q.terms-sales-shipping.help':
    'If the terms do not say who bears the delivery fee the buyer paid with the order, they may be read to mean that the seller refunds it. The answer goes into the refund clause of the terms.',
  'kasl.policy.questions.q.terms-sales-shipping.more':
    'The E-Commerce Act only says that the buyer pays to send the goods back. The seller and the buyer can agree on who bears the delivery fee paid with the order.\nIf the goods differ from the advertisement or the contract, the seller bears all delivery costs whatever you answer here.\nA buyer who pays KRW 200,000 or more by card in three or more instalments over two months or longer can also withdraw under the Installment Transactions Act. The seller then bears the cost of returning the goods, and the draft contains this clause.',
  // 초안에 넣기: 빈 본문이면 바로, 내용이 있으면 전체 바꾸기와 항목만 골라 넣기 가운데 고른다
  'kasl.policy.apply.title': 'Put into the draft',
  'kasl.policy.apply.help':
    'Your answers were saved. The editor already has text, so choose how to put the answers in.',
  'kasl.policy.apply.mode': 'How to put them in',
  'kasl.policy.apply.whole': 'Replace everything',
  'kasl.policy.apply.whole.help':
    'Replaces the whole text with the draft made from the answers. Changes made by hand in the editor are lost.',
  'kasl.policy.apply.sections': 'Choose changed sections only',
  'kasl.policy.apply.sections.help':
    'See what changes in each section and choose whether to put it in. Sections you do not choose stay as they are.',
  'kasl.policy.apply.mode.required': 'Choose how to put them in.',
  'kasl.policy.apply.next': 'Next',
  'kasl.policy.apply.back': 'Back',
  'kasl.policy.apply.confirm.title': 'Replace the whole text',
  'kasl.policy.apply.confirm.body': 'The text in the editor changes as shown in the table below.',
  'kasl.policy.apply.confirm.action': 'Replace everything',
  'kasl.policy.apply.diff.caption':
    'Differences between the current text and the text made from the answers',
  'kasl.policy.apply.noChange': 'The text made from the answers is the same as the current text.',
  'kasl.policy.apply.done': 'Put the draft made from the answers into the text.',
  // 편집기의 도구: 초안 작성 도우미, 미리 보기, 이름만 변경 도우미
  'kasl.policy.helper.open': 'Drafting assistant',
  'kasl.policy.edit.empty':
    'The text is empty. Answer the questions in [Drafting assistant] to put a draft in, or write in the editor directly.',
  'kasl.policy.preview.show': 'Preview',
  'kasl.policy.preview.hide': 'Close the preview',
  'kasl.policy.preview.title': 'Preview',
  'kasl.policy.preview.help':
    'Shows the last saved text as it looks on the public page. The table of contents is not shown here; the public page adds it automatically when there are two or more headings, so you do not need to write one.',
  'kasl.policy.preview.unsaved':
    'Unsaved changes do not appear in the preview. Save the draft first.',
  'kasl.policy.preview.empty': 'The saved text is empty.',
  'kasl.policy.rename.notice':
    'The text has the controller name of the previous version, "{from}". The current name is "{to}".',
  'kasl.policy.rename.action': 'Name change assistant',
  'kasl.policy.rename.confirm.title': 'Change the controller name',
  'kasl.policy.rename.confirm.body':
    'Changes {count} occurrence(s) of "{from}" in the text to "{to}". The text goes into the editor and is applied when you save.',
  'kasl.policy.rename.confirm.action': 'Put into the editor',
  'kasl.policy.rename.diff.caption': 'What changes with the new name',
  'kasl.policy.rename.done': 'Changed the name in the editor at {time}. Check it and save.',
  // 항목 다시 만들기. 도우미의 "바뀌는 항목만 골라 넣기"가 쓴다
  'kasl.policy.sections.title': 'Choose changed sections only',
  'kasl.policy.sections.help':
    'Creates one section again from the current answers and settings. Other sections stay as they are.',
  'kasl.policy.sections.preamble': 'Introduction',
  'kasl.policy.sections.regenerate': 'Regenerate this section',
  'kasl.policy.sections.regenerateOf': '{heading}: Regenerate this section',
  'kasl.policy.sections.fillIns': '[작성 필요] places: {count}',
  'kasl.policy.sections.edited': 'Edited by hand',
  'kasl.policy.sections.differs': 'Regenerating changes the text',
  'kasl.policy.sections.same': 'No changes',
  'kasl.policy.sections.unavailable':
    'A draft made with the current settings has no section with this heading, so it cannot be regenerated',
  'kasl.policy.rename.dirty':
    'There are unsaved changes, so the name cannot be replaced. Save the draft first.',
  'kasl.policy.sections.done': 'Regenerated the "{heading}" section at {time}',
  'kasl.policy.sections.missing': 'Not in the draft',
  'kasl.policy.sections.missing.help':
    'A draft made with the current settings has this section. Adding it places it here',
  'kasl.policy.sections.missing.summary': 'Sections not in the draft ({count}): {names}.',
  'kasl.policy.sections.numbers':
    'Section numbers differ from a draft made with the current settings. Adding or regenerating a section does not renumber the others. Delete any section you do not need first, then in the editor, check that no number is used twice and that numbers written in the text, such as "제17조", are still right.',
  'kasl.policy.sections.retired':
    'A draft made with the current settings no longer has this section. If you do not need it, delete it',
  'kasl.policy.sections.remove': 'Delete this section',
  'kasl.policy.sections.removeOf': '{heading}: Delete this section',
  'kasl.policy.sections.remove.body':
    'Deletes the "{heading}" section from the draft. If the other sections are still as generated, the sections after it are renumbered and references such as "제17조" are updated too. If any section was edited or added by hand, or a section is still missing, the numbers stay as they are and we tell you what to check after the deletion.',
  'kasl.policy.sections.remove.edited.body':
    'The "{heading}" section has changes made by hand. Deleting it removes them too. If the other sections are still as generated, the sections after it are renumbered and references such as "제17조" are updated too. If any section was edited or added by hand, or a section is still missing, the numbers stay as they are and we tell you what to check after the deletion.',
  'kasl.policy.sections.remove.action': 'Delete',
  'kasl.policy.sections.remove.caption': 'Text to delete from the "{heading}" section',
  'kasl.policy.sections.remove.after': 'After deletion',
  'kasl.policy.sections.removed': 'Deleted the "{heading}" section at {time}',
  'kasl.policy.sections.insert': 'Add this section',
  'kasl.policy.sections.insertOf': '{heading}: Add this section',
  'kasl.policy.sections.insert.body':
    'Adds the "{heading}" section to the draft. If you already wrote the same content under another heading, check that it is not repeated.',
  'kasl.policy.sections.insert.action': 'Add',
  'kasl.policy.sections.inserted': 'Added the "{heading}" section at {time}',
  'kasl.policy.sections.confirm.title': 'Regenerate an edited section',
  'kasl.policy.sections.confirm.body':
    'The "{heading}" section has changes made by hand. Regenerating replaces the current text in the table below with the new text.',
  'kasl.policy.sections.confirm.plain.title': 'Regenerate this section',
  'kasl.policy.sections.confirm.plain.body':
    'The "{heading}" section changes as shown in the table below.',
  'kasl.policy.sections.confirm.action': 'Regenerate',
  'kasl.policy.sections.diff.caption': 'Current and regenerated text of the "{heading}" section',
  'kasl.policy.sections.diff.before': 'Current text',
  'kasl.policy.sections.diff.after': 'Regenerated text',
  'kasl.policy.created.copy':
    'Copied the text in effect and created the draft of version {version}.',
  'kasl.policy.created.blank': 'Created an empty draft of version {version}.',
  'kasl.policy.created.answers': 'Created the draft of version {version} from your answers.',
  'kasl.policy.pendingExists':
    'Version {version} is scheduled to take effect. To change it before then, cancel its schedule on its page and edit the draft. You can create a new version after it takes effect.',
  'kasl.policy.draft.exists': 'There is a draft of version {version}.',
  'kasl.policy.draft.state.fillIns': 'Places to fill in: {count}',
  'kasl.policy.draft.state.empty': 'The text is empty',
  'kasl.policy.draft.state.overseas': 'Overseas transfer questions not answered',
  'kasl.policy.draft.state.ready': 'Ready to take effect',
  'kasl.policy.draft.edit': 'Edit',
  'kasl.policy.draft.editOf': 'Edit the draft of {kind} version {version}',
  'kasl.policy.draft.enforce': 'Put into effect',
  'kasl.policy.draft.enforceOf': 'Put into effect: {kind} version {version}',
  'kasl.policy.versionOf': '{kind} version {version}',
  'kasl.policy.list.caption': 'Versions of the {kind}',
  'kasl.policy.list.summary': '{total} in total, newest first.',
  'kasl.policy.column.version': 'Version',
  'kasl.policy.column.status': 'Status',
  'kasl.policy.column.effectiveFrom': 'Effective from',
  'kasl.policy.column.effectiveTo': 'Effective until',
  'kasl.policy.column.approval': 'Approval',
  'kasl.policy.approval.summary': '{name} ({date})',
  'kasl.policy.approval.detail':
    '{name} ({title}), approved on {date}, document number {reference}',
  'kasl.policy.backToList': 'Back to the list',
  'kasl.policy.summary.scheduledOn': 'Scheduled for',
  'kasl.policy.summary.updatedAt': 'Last edited',
  'kasl.policy.list.outdated.badge': 'Update needed',
  'kasl.policy.list.outdated.title': '{kind}: needs an update',
  'kasl.policy.list.outdated.names':
    'These site settings have changed since the text of version {version} was written.',
  'kasl.policy.list.outdated.rest': '{count} other settings',
  'kasl.policy.list.outdated.current':
    'Press [New version], reflect the changes and put it into effect.',
  'kasl.policy.list.outdated.draft':
    'Reflect the changes in the draft in progress (version {version}) and put it into effect.',
  'kasl.policy.list.outdated.scheduled':
    'This version is scheduled. Cancel the schedule on its page, reflect the changes in the draft and schedule it again.',
  'kasl.policy.list.outdated.link': 'See what changed in version {version}',
  'kasl.policy.outdated.title': 'Needs an update',
  'kasl.policy.outdated.current':
    '{count} site settings have changed since the text was written. Create a new version that reflects them.',
  'kasl.policy.outdated.draft':
    '{count} site settings have changed since the text was written. Update the draft in progress (version {version}) to reflect them and put it into effect.',
  'kasl.policy.outdated.coveredTitle': 'A version with the changed settings is scheduled',
  'kasl.policy.outdated.covered':
    '{count} site settings have changed since the text of this version was written. Version {version} takes effect on {date} and already reflects them.',
  'kasl.policy.outdated.pendingStale':
    '{count} site settings have changed since the text of this version was written. Version {version}, which takes effect on {date}, also differs from the current settings in {pendingCount} places. Cancel its schedule on its page, update the draft and schedule it again.',
  'kasl.policy.outdated.scheduled':
    '{count} site settings have changed since this version was scheduled. Cancel the schedule, update the draft to reflect them and schedule it again.',
  'kasl.policy.outdated.toPending': 'View version {version}',
  'kasl.policy.outdated.other':
    '{count} site settings differ from when the text was written. Check that the text matches the current settings.',
  'kasl.policy.outdated.wording':
    'The legal wording of the draft changed to follow amended laws or notices. In the draft, rebuild it with [Save and put into the draft] in the drafting helper, or replace the changed sections with [Regenerate this section].',
  'kasl.policy.facts.caption': 'Changed site settings',
  'kasl.policy.facts.key': 'Item',
  'kasl.policy.facts.value': 'When written',
  'kasl.policy.facts.currentValue': 'Now',
  'kasl.policy.edit.title': 'Edit the draft',
  'kasl.policy.field.body': 'Text',
  'kasl.policy.field.body.help':
    'Images are not allowed. Fill in every "[작성 필요]" (to be filled in) before enforcing.',
  'kasl.policy.field.body.help.more':
    'The body stores text only and links no files. The editor highlights each "[작성 필요]" (to be filled in) with a colour and a dashed line.',
  'kasl.policy.save': 'Save',
  'kasl.policy.saved.notPublic':
    'This draft is saved. Visitors cannot see it yet. To publish it, choose [Put into effect] in the document list.',
  'kasl.policy.saved.notPublic.fillIns':
    'This draft is saved. Visitors cannot see it yet. Fill in "[작성 필요]" (to be filled in) in {count} places, then choose [Put into effect] in the document list.',
  'kasl.policy.saved.plan':
    'This draft is saved. It is not in effect yet, so it does not appear in the internal plan that other administrators read. Choose [Put into effect] in the document list when it is ready.',
  'kasl.policy.saved.plan.fillIns':
    'This draft is saved. It is not in effect yet, so it does not appear in the internal plan that other administrators read. Fill in "[작성 필요]" (to be filled in) in {count} places, then choose [Put into effect] in the document list.',
  'kasl.policy.saved.toList': 'To the document list',
  'kasl.policy.processorNameMissing':
    'The content does not contain the current controller name "{name}". If you copied the previous version, correct the name in the content.',
  'kasl.policy.missingContacts':
    'Some values are not yet set in the site settings: {items}. You can write them directly in this draft. Once they are set in the site settings, the drafting assistant puts them in from the next draft.',
  'kasl.policy.missingContacts.processorName': 'Controller name',
  'kasl.policy.missingContacts.officerIdentity': "Privacy officer's name or department name",
  'kasl.policy.missingContacts.officerContact': "Privacy officer's phone number or email",
  'kasl.policy.missingContacts.link': 'Enter in site settings',
  'kasl.policy.enforce.pageTitle': 'Put into effect: {kind} version {version}',
  'kasl.policy.enforce.editDraft': 'Edit the draft',
  'kasl.policy.enforce.blocked.title': 'Fill in first',
  'kasl.policy.enforce.blocked.lead':
    'You can put this version into effect after you fill in and save the following.',
  'kasl.policy.enforce.blocked.place': '{heading}: {count} to fill in',
  'kasl.policy.enforce.blocked.go': 'Go to this place in the draft',
  'kasl.policy.enforce.blocked.goOf': '{heading}: go to this place in the draft',
  'kasl.policy.enforce.blocked.empty': 'The text is empty. Write the draft first.',
  'kasl.policy.enforce.blocked.overseas':
    'The questions on whether personal data is transferred overseas are not all answered. The answers decide the overseas transfer notice and consent that the forms show to visitors.',
  'kasl.policy.enforce.blocked.overseas.go': 'Go to the overseas transfer questions',
  'kasl.policy.enforce.body': 'Text',
  'kasl.policy.enforce.body.help':
    'This is the last saved draft. Once in effect, it is published to visitors exactly as it is.',
  'kasl.policy.enforce.body.help.terms':
    'This is the last saved draft. Once in effect, it is published to visitors exactly as it is and applies to people who use the site.',
  'kasl.policy.enforce.body.help.plan':
    'This is the last saved draft. Once in effect, every administrator can read it.',
  'kasl.policy.enforce.system.title': 'Checked by the system',
  'kasl.policy.enforce.system.all':
    'The system confirmed that all {count} required items are in the text.',
  'kasl.policy.enforce.system.some':
    'The system confirmed that {done} of the {count} required items are in the text. Check the other {rest} yourself below.',
  'kasl.policy.enforce.system.scope':
    'This only confirms that the items the law requires in this document are in the text. The system cannot tell whether the text matches what you actually do, so check that yourself below.',
  'kasl.policy.enforce.system.toggle': 'Show the result for each item',
  'kasl.policy.enforce.system.caption': 'Result for each required item',
  'kasl.policy.enforce.system.column.item': 'Required item',
  'kasl.policy.enforce.system.column.result': 'Result',
  'kasl.policy.enforce.system.same':
    'Present: exactly as made from the current settings and answers',
  'kasl.policy.enforce.system.same.absent':
    'None: every article is exactly as made from the current settings and answers',
  'kasl.policy.enforce.system.kept': 'Present: has a heading and content (edited by hand)',
  'kasl.policy.enforce.system.notApplicable': 'Not applicable: {basis}',
  'kasl.policy.enforce.system.ask': 'Check below',
  'kasl.policy.enforce.system.name': 'The text contains the controller name "{name}".',
  'kasl.policy.enforce.na.privacy-third-party': 'the list of recipients is empty',
  'kasl.policy.enforce.na.privacy-sensitive': 'membership of this site is not sensitive data',
  'kasl.policy.enforce.na.privacy-entrustment':
    'you answered that no work is entrusted to outside companies',
  'kasl.policy.enforce.na.privacy-overseas': 'you answered that no personal data is sent overseas',
  'kasl.policy.enforce.na.privacy-overseas-direct':
    'you answered that the server and the database are in Korea',
  'kasl.policy.enforce.questions.title': 'Things to check: {count}',
  'kasl.policy.enforce.questions.lead':
    'The system cannot tell these from the text alone, so an administrator needs to check them. The results are kept in the enforcement record of this version.',
  'kasl.policy.enforce.q.item.missing':
    'The system did not find a section with this heading in the text.',
  'kasl.policy.enforce.q.item.emptied':
    'The text has the heading of this item, but nothing under it.',
  'kasl.policy.enforce.q.item.column': 'The table for this item has no "{column}" column.',
  'kasl.policy.enforce.q.item.country':
    'You answered that the server is overseas ({country}), but the section on overseas collection and transfer does not name that country.',
  'kasl.policy.enforce.q.elsewhere': 'This item is written elsewhere in the text',
  'kasl.policy.enforce.q.notApplicable': 'This item does not apply to this site',
  'kasl.policy.enforce.q.choice': 'Choose what you found',
  'kasl.policy.enforce.q.important': 'These articles have nothing in bold.',
  'kasl.policy.enforce.q.important.check':
    'What matters to members is marked so that members can easily notice it',
  'kasl.policy.enforce.q.important.check.guest':
    'What matters to people who write posts is marked so that they can easily notice it',
  'kasl.policy.enforce.q.important.check.buyers':
    'What matters to buyers is marked so that they can easily notice it',
  'kasl.policy.enforce.q.deemed': 'Some articles were edited or added by hand.',
  'kasl.policy.enforce.q.deemed.check':
    'None of these articles says that members are deemed to consent if they do not object within a period',
  'kasl.policy.enforce.q.name.title': 'Controller name',
  'kasl.policy.enforce.q.name': 'The controller name in the text is the current name ({name})',
  'kasl.policy.enforce.q.name.help':
    'Tick this if it is the same controller and only the spelling differs, such as with a corporate suffix.',
  'kasl.policy.enforce.q.name.missing':
    'The system did not find the current controller name "{name}" in the text.',
  'kasl.policy.enforce.q.name.old': 'The former controller name "{old}" remains in the text.',
  'kasl.policy.enforce.q.facts.title': 'Changed site settings',
  'kasl.policy.enforce.q.facts.lead': 'Site settings changed after this draft was made.',
  'kasl.policy.enforce.q.facts.item': '{label}: {value} when the draft was made, {current} now',
  'kasl.policy.enforce.q.facts': 'The {count} changed site settings are reflected in the text',
  'kasl.policy.enforce.q.stale.title': 'Sections that would change if made again',
  'kasl.policy.enforce.q.stale.lead':
    'Something changed after this draft was made. Making these sections again with the current answers and site settings would change them.',
  'kasl.policy.enforce.q.stale':
    'Put these sections into effect as they are now, without making them again',
  'kasl.policy.enforce.q.section.new':
    'The site settings changed and this document now needs this section, but the text does not have it.',
  'kasl.policy.enforce.q.section.removed':
    'The previous version had this section, but this draft does not.',
  'kasl.policy.enforce.q.section.removedFirst':
    'The drafting assistant made this section, but the text no longer has it.',
  'kasl.policy.enforce.q.section':
    'This section is written under another heading, or is not needed in the document of this site',
  'kasl.policy.enforce.q.guest.lead':
    'The text has no article that applies to comments from guests. Once these terms are in effect, the site starts accepting comments from guests (if it already does, that continues).',
  'kasl.policy.enforce.q.guest': 'The text says what applies to comments from guests',
  'kasl.policy.enforce.q.agency.title': 'Work entrusted to outside companies',
  'kasl.policy.enforce.q.agency':
    'What the text says about entrustment matches what this site actually entrusts to outside companies',
  'kasl.policy.enforce.q.agency.help':
    'After you correct the answers in the assistant, put them into the draft again to change the text.',
  'kasl.policy.enforce.q.overseas.title': 'Overseas transfer',
  'kasl.policy.enforce.q.overseas.lead':
    'The section on overseas transfer was edited or written by hand. The forms tell visitors about overseas transfer using the answers in the drafting assistant.',
  'kasl.policy.enforce.q.overseas':
    'The section on overseas transfer matches what the forms will tell visitors',
  'kasl.policy.enforce.q.overseas.table':
    'The section on overseas transfer matches the table above',
  'kasl.policy.enforce.q.overseas.answer':
    'The section on overseas transfer matches the answer above',
  'kasl.policy.enforce.q.fix.draft': 'Edit the draft',
  'kasl.policy.enforce.q.fix.draftOf': '{subject}: edit the draft',
  'kasl.policy.enforce.q.fix.sections': 'Choose changed sections only',
  'kasl.policy.enforce.q.fix.sectionsOf': '{subject}: choose changed sections only',
  'kasl.policy.enforce.form.title': 'Confirm the text and set the date',
  'kasl.policy.enforce.read.privacy':
    'I have read the text, and it matches how this site actually processes personal data',
  'kasl.policy.enforce.read.child':
    'I have read the text, and it matches how this site actually processes the personal data of children under 14',
  'kasl.policy.enforce.read.plan':
    'I have read the text, and it matches the measures our organization takes or has decided to take to protect personal data',
  'kasl.policy.enforce.read.terms':
    'I have read the text, and the procedures in the terms match how this site is actually run',
  'kasl.policy.enforce.read.subject': 'Confirming the text',
  'kasl.policy.enforce.read.help':
    'If the text differs from what is actually done, the site operator may have to follow the text or may be breaking the law, so the administrator who puts it into effect confirms it. The administrator and the time are kept in the enforcement record of this version.',
  'kasl.policy.enforce.read.required': 'Read the text and confirm it.',
  'kasl.policy.enforce.answerRequired': 'Check this and mark it.',
  'kasl.policy.enforce.major': 'This version has a major change',
  'kasl.policy.enforce.major.help':
    'A change is major if the personal data items or purposes changed, or if personal data is newly provided to third parties or transferred overseas. Ticking this gives visitors a longer notice period, and the recommended effective date becomes {date}. Leave it unticked if you only fixed typos or wording.',
  'kasl.policy.enforce.reconsent': 'Data subjects must consent again to this change',
  'kasl.policy.enforce.reconsent.help':
    'The notice on the public page will tell visitors that consent is needed again.',
  'kasl.policy.enforce.result.now':
    '[Put into effect] publishes this version to visitors right away, and the version now in effect becomes a previous version. A version that took effect cannot be edited or deleted.',
  'kasl.policy.enforce.result.first':
    '[Put into effect] publishes this version to visitors right away. A version that took effect cannot be edited or deleted.',
  'kasl.policy.enforce.result.later':
    '[Schedule] tells visitors in advance that this version takes effect on {date}, and it takes effect at 00:00 KST that day. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.policy.enforce.result.laterQuiet':
    '[Schedule] puts this version into effect at 00:00 KST on {date} and publishes it to visitors from then. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.policy.enforce.result.plan.now':
    '[Put into effect] lets every administrator read this version right away, and the version now in effect becomes a previous version. It is not published to visitors. A version that took effect cannot be edited or deleted.',
  'kasl.policy.enforce.result.plan.first':
    '[Put into effect] lets every administrator read this version right away. It is not published to visitors. A version that took effect cannot be edited or deleted.',
  'kasl.policy.enforce.result.plan.later':
    '[Schedule] puts this version into effect at 00:00 KST on {date}, and every administrator can read it from then. It is not published to visitors. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.policy.enforce.result.noDate':
    'Choose the effective date to see here when this version takes effect.',
  'kasl.policy.enforce.changed':
    'While you were checking, another administrator edited the text or the site settings changed. Read what changed and check again. The effective date and approval record you entered are kept.',
  'kasl.policy.enforce.changed.blocked':
    'While you were checking, another administrator edited the text or the site settings changed, and something needs to be filled in first.',
  'kasl.policy.enforce.notDraft':
    'Another administrator already put this version into effect or scheduled it.',
  'kasl.policy.record.title': 'Checked at enforcement',
  'kasl.policy.record.system': 'Checked by the system: {count}',
  'kasl.policy.record.human': 'Checked by the administrator who put it into effect',
  'kasl.policy.record.answer': '{subject}: {answer}',
  'kasl.policy.enforce.date': 'Effective date',
  'kasl.policy.enforce.date.help':
    'Choose today to enforce now. A later date takes effect at 00:00 KST on that day.',
  'kasl.policy.enforce.date.helpNotice':
    'A date on or after {date} is recommended (the notice period). A later date takes effect at 00:00 KST that day and is announced on the public page until then.',
  'kasl.policy.enforce.dateRequired': 'Choose the effective date.',
  'kasl.policy.enforce.datePast': 'The effective date must be today or later.',
  'kasl.policy.enforce.early':
    'It is recommended to announce a privacy policy change {recommended} days in advance. The chosen date is {days} days away. Enter a reason to proceed.',
  'kasl.policy.enforce.earlyMajor':
    'It is recommended to announce a major change {recommended} days in advance. The chosen date is {days} days away. Enter a reason to proceed.',
  'kasl.policy.enforce.earlyReason': 'Reason for enforcing earlier than recommended',
  'kasl.policy.enforce.earlyReason.help':
    'For example: a typo fix or a changed contact. It is kept in the audit log. The before-and-after comparison is still published.',
  'kasl.policy.enforce.earlyReasonRequired':
    'Enter the reason for enforcing earlier than recommended.',
  'kasl.policy.enforce.notice.date.help':
    'A change to the terms must be announced to buyers at least 7 days in advance. You can choose {date} or later, and the change is announced on the terms page until then.',
  'kasl.policy.enforce.notice.date.error':
    'A change to the terms must be announced to buyers at least 7 days in advance. Choose {date} or later.',
  'kasl.policy.enforce.changeReason': 'Reason for changing the terms',
  'kasl.policy.enforce.changeReason.help':
    'It is shown as written in the announcement on the terms page, for buyers and other visitors to read. The terms of a site that sells promise to announce the reason in advance, so it is required. For example: The withdrawal period is extended from 7 to 14 days.',
  'kasl.policy.enforce.changeReasonRequired': 'Enter the reason for changing the terms.',
  'kasl.policy.enforce.overseas.link': 'View or change the answers about transfers abroad',
  'kasl.policy.enforce.overseas.title': 'Overseas transfers the forms will show visitors',
  'kasl.policy.enforce.overseas.caption':
    'Transfers abroad the forms will show visitors once this policy takes effect',
  'kasl.policy.enforce.overseas.none':
    'You answered that no personal information is sent abroad. Once this policy takes effect, the forms show visitors no notice about transfers abroad and ask for no consent.',
  'kasl.policy.enforce.overseas.noForms':
    'Your answers are below. These transfers do not involve what visitors enter in forms, so the forms show no notice.',
  'kasl.policy.enforce.overseas.transfers':
    'Once this policy takes effect, the forms listed below the table tell visitors about these transfers.',
  'kasl.policy.enforce.overseas.column.use': 'Use',
  'kasl.policy.enforce.overseas.column.recipient': 'Recipient (contact)',
  'kasl.policy.enforce.overseas.column.country': 'Country',
  'kasl.policy.enforce.overseas.column.whenHow': 'When and how',
  'kasl.policy.enforce.overseas.column.purpose': 'Purpose of use',
  'kasl.policy.enforce.overseas.column.retention': 'Kept for',
  'kasl.policy.enforce.overseas.use.backup': 'Backups',
  'kasl.policy.enforce.overseas.use.records': 'Access records',
  'kasl.policy.enforce.overseas.use.hosting': 'Server and database',
  'kasl.policy.enforce.overseas.use.relay': 'Traffic relay',
  'kasl.policy.enforce.overseas.use.mail': 'Sending email',
  'kasl.policy.enforce.overseas.use.other': 'Other',
  'kasl.policy.enforce.overseas.form.consent':
    '{name}: tells visitors and asks for consent to the transfer.',
  'kasl.policy.enforce.overseas.form.notice':
    '{name}: only tells visitors, without asking for consent (needed for the contract with the visitor).',
  'kasl.policy.checklist.child':
    "The children's notice has no items required by law, so there is no checklist. It need not contain every privacy policy item; plain language matters.",
  'kasl.policy.checklist.item.privacy-purpose': 'Purposes of processing',
  'kasl.policy.checklist.item.privacy-purpose.article': 'Article 30(1)1',
  'kasl.policy.checklist.item.privacy-purpose.summary':
    'The policy must state what the personal information is processed for, and be made public.',
  'kasl.policy.checklist.item.privacy-retention': 'Processing and retention periods',
  'kasl.policy.checklist.item.privacy-retention.article': 'Article 30(1)2',
  'kasl.policy.checklist.item.privacy-retention.summary':
    'The policy must state how long the information is processed and kept. It must be destroyed without delay once that period ends or the purpose is met (Article 21(1)).',
  'kasl.policy.checklist.item.privacy-third-party': 'Provision to third parties',
  'kasl.policy.checklist.item.privacy-third-party.article': 'Article 30(1)3',
  'kasl.policy.checklist.item.privacy-third-party.summary':
    'If personal information is provided to others, the policy must describe it. Leave it out if it is not provided to anyone.',
  'kasl.policy.checklist.item.privacy-destruction': 'Destruction procedure and method',
  'kasl.policy.checklist.item.privacy-destruction.article': 'Article 30(1)3-2',
  'kasl.policy.checklist.item.privacy-destruction.summary':
    'The policy must state how the information is destroyed. If another law requires some of it to be kept, state the basis and the items kept.',
  'kasl.policy.checklist.item.privacy-sensitive':
    'Possible disclosure of sensitive information and how to opt out',
  'kasl.policy.checklist.item.privacy-sensitive.article': 'Article 30(1)3-3',
  'kasl.policy.checklist.item.privacy-sensitive.summary':
    'If information shown in the service may include sensitive information such as health or beliefs and could invade privacy, the policy must say that it may be public and how to choose to keep it private.',
  'kasl.policy.checklist.item.privacy-entrustment': 'Entrustment of processing',
  'kasl.policy.checklist.item.privacy-entrustment.article': 'Article 30(1)4',
  'kasl.policy.checklist.item.privacy-entrustment.summary':
    'If processing is entrusted to others, the policy must describe it. The entrusted work and the trustees must be public and easy to check at any time (Article 26(2)).',
  'kasl.policy.checklist.item.privacy-pseudonymized': 'Processing of pseudonymized information',
  'kasl.policy.checklist.item.privacy-pseudonymized.article': 'Article 30(1)4-2',
  'kasl.policy.checklist.item.privacy-pseudonymized.summary':
    'If pseudonymized information is processed or combined for statistics, scientific research, archiving in the public interest or the like, the policy must describe it.',
  'kasl.policy.checklist.item.privacy-rights':
    'Rights and duties of data subjects and legal representatives',
  'kasl.policy.checklist.item.privacy-rights.article': 'Article 30(1)5',
  'kasl.policy.checklist.item.privacy-rights.summary':
    'The policy must state the rights and duties of data subjects and their legal representatives, and how to exercise those rights.',
  'kasl.policy.checklist.item.privacy-officer': 'Chief privacy officer or department and contacts',
  'kasl.policy.checklist.item.privacy-officer.article': 'Article 30(1)6',
  'kasl.policy.checklist.item.privacy-officer.summary':
    'So that people know where to ask or complain, the policy must give the name of the privacy officer or of the department in charge, with contacts such as a phone number.',
  'kasl.policy.checklist.item.privacy-auto-collection':
    'Automatic collection devices and how to refuse',
  'kasl.policy.checklist.item.privacy-auto-collection.article': 'Article 30(1)7',
  'kasl.policy.checklist.item.privacy-auto-collection.summary':
    'If a device that collects personal information automatically, such as cookies, is used, the policy must state how it is run and how to refuse it.',
  'kasl.policy.checklist.item.privacy-items': 'Items of personal information processed',
  'kasl.policy.checklist.item.privacy-items.article': 'Article 31(1)1',
  'kasl.policy.checklist.item.privacy-items.summary':
    'The policy must list the items of personal information processed. Its Enforcement Decree adds this under Article 30(1)8 of the Personal Information Protection Act.',
  'kasl.policy.checklist.item.privacy-overseas': 'Basis and details of transfers abroad',
  'kasl.policy.checklist.item.privacy-overseas.article': 'Article 31(1)2',
  'kasl.policy.checklist.item.privacy-overseas.summary':
    'If personal information is transferred abroad, the policy must state the basis for the transfer, the items, the country, time and method, the recipient, its purpose and retention period, and how to refuse.',
  'kasl.policy.checklist.item.privacy-safety': 'Safeguards for personal information',
  'kasl.policy.checklist.item.privacy-safety.article': 'Article 31(1)3',
  'kasl.policy.checklist.item.privacy-safety.summary':
    'The policy must describe the measures that keep the information safe, such as the internal plan, limits on access rights and encryption (Article 30 of the same Decree).',
  'kasl.policy.checklist.item.privacy-overseas-direct':
    'Country of processing when collecting directly from abroad',
  'kasl.policy.checklist.item.privacy-overseas-direct.article': 'Article 31(1)4',
  'kasl.policy.checklist.item.privacy-overseas-direct.summary':
    'If personal information of people in Korea is collected directly from abroad, the policy must name the country where it is processed.',
  'kasl.policy.checklist.item.plan-1': 'Organization for privacy protection',
  'kasl.policy.checklist.item.plan-1.article': 'Article 4(1)1',
  'kasl.policy.checklist.item.plan-1.summary':
    'The plan must set out who protects personal information and how they are organized.',
  'kasl.policy.checklist.item.plan-2':
    'Qualifications and designation of the chief privacy officer',
  'kasl.policy.checklist.item.plan-2.article': 'Article 4(1)2',
  'kasl.policy.checklist.item.plan-2.summary':
    'The plan must set out the qualifications of the privacy officer and how the officer is designated. The officer oversees the processing and protection of personal information (Article 31(1) of the Act).',
  'kasl.policy.checklist.item.plan-3': 'Roles of the officer and handlers',
  'kasl.policy.checklist.item.plan-3.article': 'Article 4(1)3',
  'kasl.policy.checklist.item.plan-3.summary':
    'The plan must set out what the privacy officer and the handlers each do and answer for.',
  'kasl.policy.checklist.item.plan-4': 'Supervision and training of handlers',
  'kasl.policy.checklist.item.plan-4.article': 'Article 4(1)4',
  'kasl.policy.checklist.item.plan-4.summary':
    'The plan must set out how handlers are supervised and trained. Training is held regularly with a set purpose, audience, content, schedule and method (Article 4(2)).',
  'kasl.policy.checklist.item.plan-5': 'Management of access rights',
  'kasl.policy.checklist.item.plan-5.article': 'Article 4(1)5',
  'kasl.policy.checklist.item.plan-5.summary':
    'Access rights must be limited to what each job needs, changed or removed without delay when the job changes, and the history kept for at least 3 years (Article 5).',
  'kasl.policy.checklist.item.plan-6': 'Access control',
  'kasl.policy.checklist.item.plan-6.article': 'Article 4(1)6',
  'kasl.policy.checklist.item.plan-6.summary':
    'Access must be limited by IP address or the like, access from outside must use a secure means of authentication, and idle sessions must be cut off after a set time (Article 6).',
  'kasl.policy.checklist.item.plan-7': 'Encryption',
  'kasl.policy.checklist.item.plan-7.article': 'Article 4(1)7',
  'kasl.policy.checklist.item.plan-7.summary':
    'Passwords must be stored so that they cannot be decrypted, and the information set by the standard and information sent over the Internet must be encrypted with a secure algorithm (Article 7).',
  'kasl.policy.checklist.item.plan-8': 'Keeping and checking access records',
  'kasl.policy.checklist.item.plan-8.article': 'Article 4(1)8',
  'kasl.policy.checklist.item.plan-8.summary':
    'Access records must be kept for at least 1 year (2 years for 50,000 or more data subjects, or for sensitive information and the like), and the plan must set how often and how they are checked and what follows (Article 8).',
  'kasl.policy.checklist.item.plan-9': 'Malware prevention',
  'kasl.policy.checklist.item.plan-9.article': 'Article 4(1)9',
  'kasl.policy.checklist.item.plan-9.summary':
    'Security software against malware must be kept up to date, and security updates must be applied as soon as they are announced (Article 9).',
  'kasl.policy.checklist.item.plan-10': 'Vulnerability checks',
  'kasl.policy.checklist.item.plan-10.article': 'Article 4(1)10',
  'kasl.policy.checklist.item.plan-10.summary':
    'The plan must set out how vulnerabilities are checked and fixed so that personal information is not leaked or stolen.',
  'kasl.policy.checklist.item.plan-11': 'Physical safeguards',
  'kasl.policy.checklist.item.plan-11.article': 'Article 4(1)11',
  'kasl.policy.checklist.item.plan-11.summary':
    'Entry to places where personal information is kept must be controlled, and documents and removable media must be kept under lock (Article 10).',
  'kasl.policy.checklist.item.plan-12': 'Safeguards for printing and copying',
  'kasl.policy.checklist.item.plan-12.article': 'Article 4(1)12',
  'kasl.policy.checklist.item.plan-12.summary':
    'When personal information is printed or output, the use must be specified and the items kept to a minimum, and printouts and copies must be managed safely (Article 12).',
  'kasl.policy.checklist.item.plan-13': 'Destruction',
  'kasl.policy.checklist.item.plan-13.article': 'Article 4(1)13',
  'kasl.policy.checklist.item.plan-13.summary':
    'The plan must set out how information is destroyed: by burning or shredding, with dedicated equipment, or by formatting or overwriting so that it cannot be recovered (Article 13).',
  'kasl.policy.checklist.item.plan-14': 'Breach response plan',
  'kasl.policy.checklist.item.plan-14.article': 'Article 4(1)14',
  'kasl.policy.checklist.item.plan-14.summary':
    'The plan must set out in advance who does what if personal information is leaked.',
  'kasl.policy.checklist.item.plan-15': 'Risk analysis and management',
  'kasl.policy.checklist.item.plan-15.article': 'Article 4(1)15',
  'kasl.policy.checklist.item.plan-15.summary':
    'The plan must set out how the risks of leakage or damage are analyzed and reduced.',
  'kasl.policy.checklist.item.plan-16': 'Supervision of trustees',
  'kasl.policy.checklist.item.plan-16.article': 'Article 4(1)16',
  'kasl.policy.checklist.item.plan-16.summary':
    'If processing is entrusted to others, the plan must set out how the trustees are managed and supervised. The one who entrusts has a duty to supervise (Article 26(4) of the Act).',
  'kasl.policy.checklist.item.plan-17': 'Making, changing and approving the internal plan',
  'kasl.policy.checklist.item.plan-17.article': 'Article 4(1)17',
  'kasl.policy.checklist.item.plan-17.summary':
    'The plan must set out how it is made, changed and approved. Important changes must be reflected at once and the revision history kept (Article 4(3)).',
  'kasl.policy.checklist.item.plan-18': 'Other matters for privacy protection',
  'kasl.policy.checklist.item.plan-18.article': 'Article 4(1)18',
  'kasl.policy.checklist.item.plan-18.summary':
    'If this site needs anything else to protect personal information, the plan must set it out as well.',
  'kasl.policy.enforce.action': 'Put into effect',
  'kasl.policy.enforce.schedule': 'Schedule',
  'kasl.policy.enforce.done':
    '{kind} version {version} is now in effect and published to visitors.',
  'kasl.policy.enforce.done.plan':
    '{kind} version {version} is now in effect. Every administrator can read it from now.',
  'kasl.policy.enforce.scheduled':
    '{kind} version {version} is scheduled to take effect on {date}.',
  'kasl.policy.approval.toggle': 'Record an approval',
  'kasl.policy.approval.toggle.help':
    'Optional for this document. Record it if there was an internal approval.',
  'kasl.policy.approval.legend': 'Approval record',
  'kasl.policy.approval.legendRequired': 'Approval record (required for the internal plan)',
  'kasl.policy.approval.name': 'Approver name',
  'kasl.policy.approval.jobTitle': 'Approver title',
  'kasl.policy.approval.jobTitle.help': 'For example: Director, Privacy officer',
  'kasl.policy.approval.approvedOn': 'Approval date',
  'kasl.policy.approval.reference': 'Document number',
  'kasl.policy.approval.reference.help': 'Enter it if there is one.',
  'kasl.policy.approval.nameRequired': 'Enter the approver name.',
  'kasl.policy.approval.titleRequired': 'Enter the approver title.',
  'kasl.policy.approval.dateRequired': 'Choose the approval date.',
  'kasl.policy.approval.dateFuture': 'The approval date cannot be later than today.',
  'kasl.policy.delete.action': 'Delete draft',
  'kasl.policy.delete.body':
    'The draft of version {version} will be deleted. This cannot be undone.',
  'kasl.policy.delete.done': 'The draft of version {version} was deleted.',
  'kasl.policy.scheduled.notice':
    'This version is waiting to take effect. Before the effective date you can cancel the schedule, return it to a draft and edit it.',
  'kasl.policy.cancel.action': 'Cancel schedule',
  'kasl.policy.cancel.body':
    'The schedule is cancelled and the version returns to a draft. The effective date and approval record are cleared and the public notice disappears.',
  'kasl.policy.cancel.done':
    'The schedule was cancelled. The version is a draft again. To put it into effect, choose [Put into effect] in the document list.',
  'kasl.policy.childCheck.scheduled':
    'Privacy policy version {version} takes effect on {date}. Check that the privacy notice for children still matches, and if it needs changes, schedule the revised notice for the same day or earlier.',
  'kasl.policy.childCheck.changed':
    'Privacy policy version {version} took effect on {date}. Check that the privacy notice for children still matches.',
  'kasl.policy.childCheck.confirm': 'Confirmed (no changes needed)',
  'kasl.policy.childCheck.done': 'The privacy notice for children was confirmed.',
  'kasl.policy.toNewVersion': 'Go to the list to create a new version',
  'kasl.policy.viewPublic': 'View the published document on the website',
  'kasl.policy.compare.pageTitle': 'Compare versions',
  'kasl.policy.compare.link': 'Compare with version {version}',
  'kasl.policy.compare.title': '{document}: version {version} compared with version {previous}',
  'kasl.policy.compare.titleFirst': '{document}: version {version}',
  'kasl.policy.compare.back': 'Back to version {version}',
  'kasl.policy.compare.none': 'There is no earlier version to compare',
  'kasl.policy.compare.noneBody':
    'No version took effect before this one, so there is nothing to compare.',
  'kasl.settings.title': 'Site settings',
  'kasl.settings.description':
    'Site settings that administrators can change. Changes are recorded in the audit log.',
  'kasl.adminTheme.title': 'Admin screen appearance',
  'kasl.adminTheme.description':
    'Set the primary color used for buttons, the current menu item, links and the focus indicator. Layout and components are the same on every site. Changes are recorded in the audit log.',
  'kasl.adminTheme.readOnly': 'Only super admins can change this',
  'kasl.adminTheme.readOnly.body': 'Showing the current values. Ask a super admin to change them.',
  'kasl.adminTheme.color.title': 'Primary color',
  'kasl.adminTheme.color.help':
    // eslint-disable-next-line kasl/no-raw-color -- 부품의 색이 아니라 적는 형식의 예다
    'Enter # and six hexadecimal digits (e.g. #177245), or pick from the palette.',
  'kasl.adminTheme.color.why':
    'It needs 3:1 against the light backgrounds so button borders and the current menu item stay visible.',
  'kasl.adminTheme.color.why.more': 'The color people recognize your organization by.',
  'kasl.adminTheme.dark.field': 'Dark theme primary color',
  'kasl.adminTheme.dark.picker': 'Dark theme primary color palette',
  'kasl.adminTheme.dark.why': 'Enter it only if the calculated color no longer looks like yours.',
  'kasl.adminTheme.dark.why.more':
    'In the dark theme the primary color is brightened to keep enough contrast. The color you enter is adjusted the same way for buttons and indicators.',
  'kasl.adminTheme.dark.clear': 'Clear and calculate from primary',
  'kasl.adminTheme.focus.field': 'Focus color',
  'kasl.adminTheme.focus.picker': 'Focus color palette',
  'kasl.adminTheme.focus.why': 'It needs 3:1 against the backgrounds.',
  'kasl.adminTheme.focus.why.more':
    'The color of the outline around where the keyboard is. It is the primary color by default. Choose another only if focus is hard to see with the primary color.',
  'kasl.adminTheme.focus.forcedColors':
    'People using a Windows high contrast theme see their device color instead of this color.',
  'kasl.adminTheme.focus.clear': 'Clear and use primary',
  'kasl.adminTheme.focus.problem.background':
    'Contrast between the focus color and the light backgrounds is {ratio}:1. Focus needs at least {required}:1 to be seen.',
  'kasl.adminTheme.focus.suggestion': 'Suggested darker focus color of the same hue: {color}',
  'kasl.adminTheme.focus.useSuggestion': 'Use suggested focus color',
  'kasl.adminTheme.focus.likePrimary.title':
    'The focus color is almost the same as the primary color',
  'kasl.adminTheme.focus.likePrimary':
    'You can save it. If you leave it empty, the focus color follows the primary color when it changes.',
  'kasl.adminTheme.color.field': 'Primary color',
  'kasl.adminTheme.color.picker': 'Primary color palette',
  'kasl.adminTheme.computed': 'Calculated from the primary color: {color}',
  // eslint-disable-next-line kasl/no-raw-color -- 부품의 색이 아니라 적는 모양의 예다
  'kasl.adminTheme.color.invalid': 'Enter # and six hexadecimal digits (e.g. #177245).',
  'kasl.adminTheme.color.checking': 'Calculating contrast',
  'kasl.adminTheme.color.problem.title': 'This color cannot be saved',
  'kasl.adminTheme.color.problem.lightBackground':
    'Contrast with the light backgrounds is {ratio}:1. Button borders and the current menu item need at least {required}:1.',
  'kasl.adminTheme.color.suggestion': 'Suggested darker color of the same hue: {color}',
  'kasl.adminTheme.color.useSuggestion': 'Use suggested color',
  'kasl.adminTheme.preview.title': 'Preview',
  'kasl.adminTheme.preview.light': 'Light theme',
  'kasl.adminTheme.preview.dark': 'Dark theme',
  'kasl.adminTheme.preview.button': 'Save',
  'kasl.adminTheme.preview.selected': 'Selected row',
  'kasl.adminTheme.preview.link': 'Link',
  'kasl.adminTheme.preview.focus': 'Focus',
  'kasl.adminTheme.preview.values':
    'Button {fill}, indicator {primary}, link {link}, focus {focus}',
  'kasl.adminTheme.edit.summary': 'View or change the brand color (currently {color})',
  'kasl.adminTheme.ratio.allPass': 'Contrast: all meet the minimum',
  'kasl.adminTheme.ratio.someFail': 'Contrast: {count} below the minimum',
  'kasl.adminTheme.ratio.details': 'Show contrast ratios',
  'kasl.adminTheme.ratio.item': '{name} {ratio}:1 (needs {required}:1, {result})',
  'kasl.adminTheme.ratio.button': 'Button text',
  'kasl.adminTheme.ratio.background': 'Background vs primary',
  'kasl.adminTheme.ratio.link': 'Link',
  'kasl.adminTheme.ratio.focus': 'Focus',
  'kasl.adminTheme.ratio.pass': 'pass',
  'kasl.adminTheme.ratio.fail': 'fail',
  'kasl.adminTheme.color.save': 'Save primary color',
  'kasl.adminTheme.color.reset': 'Reset to default color',
  'kasl.adminTheme.color.saved':
    'Primary color saved at {time}. It applies to the admin screens right away.',
  'kasl.adminTheme.color.resetDone': 'Primary color reset to the default green.',
  'kasl.adminTheme.logo.title': 'Site logo',
  'kasl.adminTheme.logo.help':
    'Shown with the site name in the admin header and on the sign-in screen. It goes through the same upload checks as other images. Because people who are not signed in see it, it is a public file.',
  'kasl.adminTheme.logo.field': 'Logo image',
  'kasl.adminTheme.logo.none': 'No logo. Only the site name is shown.',
  'kasl.adminTheme.logo.required': 'Choose a logo image to upload.',
  'kasl.adminTheme.logo.altRequired':
    'Enter alternative text for the logo (e.g. "Demo Culture Foundation logo"). It identifies the site, so it cannot be decorative.',
  'kasl.adminTheme.logo.save': 'Save logo',
  'kasl.adminTheme.logo.remove': 'Remove logo',
  'kasl.adminTheme.logo.saved': 'Logo saved at {time}.',
  'kasl.adminTheme.logo.removed': 'Logo removed. Only the site name is shown.',
  'kasl.settings.tabs': 'Setting groups',
  'kasl.settings.empty': 'There are no settings you can change',
  'kasl.settings.emptyBody':
    'This account has no permission to change any setting. Ask a super administrator if needed.',
  'kasl.settings.on': 'In use',
  'kasl.settings.off': 'Not in use',
  'kasl.settings.emptyValue': '(empty)',
  'kasl.settings.labelOf': '{label} ({language})',
  'kasl.settings.current': 'Current value',
  'kasl.settings.state.stored': 'Changed value',
  'kasl.settings.state.storedAt': 'Changed value · {at}',
  'kasl.settings.state.empty': 'Empty (optional)',
  'kasl.settings.state.emptyRequired': 'Not entered (required)',
  'kasl.settings.state.defaultValue': 'Default: {value}',
  'kasl.settings.period.amount': 'Number',
  'kasl.settings.period.unit': 'Unit',
  'kasl.settings.period.unit.Y': 'years',
  'kasl.settings.period.unit.M': 'months',
  'kasl.settings.period.unit.D': 'days',
  'kasl.settings.period.value.Y': '{count} year(s)',
  'kasl.settings.period.value.M': '{count} month(s)',
  'kasl.settings.period.value.D': '{count} day(s)',
  'kasl.settings.period.unset': 'Not chosen yet',
  'kasl.settings.duration.unit.M': 'minutes',
  'kasl.settings.duration.unit.H': 'hours',
  'kasl.settings.duration.unit.D': 'days',
  'kasl.settings.duration.value.M': '{count} minute(s)',
  'kasl.settings.duration.value.H': '{count} hour(s)',
  'kasl.settings.duration.value.D': '{count} day(s)',
  'kasl.settings.yearMonth.yearOption': '{year}',
  'kasl.settings.dates.item': 'Date {number}',
  'kasl.settings.dates.month': 'Month',
  'kasl.settings.dates.day': 'Day',
  'kasl.settings.dates.monthOption': 'Month {month}',
  'kasl.settings.dates.dayOption': '{day}',
  'kasl.settings.dates.value': '{month}/{day}',
  'kasl.settings.dates.empty': 'No dates set.',
  'kasl.settings.dates.add': 'Add a date',
  'kasl.settings.dates.removeShort': 'Remove',
  'kasl.settings.dates.remove': 'Remove date {number}',
  'kasl.settings.dates.max': 'You can set up to {max} dates.',
  'kasl.settings.json.dedicated':
    'This setting has a structured value and is not edited here. Change it on its dedicated screen.',
  'kasl.settings.badge.readOnly': 'View only here',
  'kasl.settings.badge.reauth': 'Identity check when saving',
  'kasl.settings.toDedicated': 'Go to the screen that changes "{label}"',
  'kasl.settings.readOnly':
    'This setting cannot be changed here. Change it on the dedicated screen named in the help text.',
  'kasl.settings.reasonRequired':
    'A reason is required to change this setting. Say why in one sentence.',
  'kasl.settings.error.integer': 'Enter a number. Example: 20',
  'kasl.settings.error.duration': 'Enter the time as a number of 0 or more and choose a unit.',
  'kasl.settings.error.period':
    'Enter a period like the example. Example: P1M (1 month), P1Y (1 year)',
  'kasl.settings.error.periodAmount':
    'Enter the period as a number of 1 or more and choose a unit.',
  'kasl.settings.error.json': 'This is not valid JSON. Check the brackets and quotes.',
  'kasl.settings.help.list': 'One item per line.',
  'kasl.settings.saveOf': 'Save {label}',
  'kasl.settings.saveOfLanguage': 'Save {label} ({language})',
  'kasl.settings.saved': 'Saved "{label}" at {time}.',
  'kasl.settings.savedOf': 'Saved the {language} value of "{label}" at {time}.',
  'kasl.settings.reset': 'Reset to default',
  'kasl.settings.resetOf': 'Reset {label} to default',
  'kasl.settings.resetOfLanguage': 'Reset {label} ({language}) to default',
  'kasl.settings.reset.body': '"{label}" will be reset to its default ({value}).',
  'kasl.settings.reset.body.empty': 'Clears "{label}". This setting has no default.',
  'kasl.settings.reset.body.language':
    'Clears the {language} value of "{label}". Pages in {language} will show the {mainLanguage} value.',
  'kasl.settings.reset.done': '"{label}" was reset to its default at {time}.',
  'kasl.settings.reset.done.empty': '"{label}" was cleared at {time}.',
  'kasl.settings.form.basis': 'Show the legal basis',
  'kasl.settings.form.range': 'Enter {min} to {max}.',
  'kasl.settings.form.rangeUnit': 'Enter {min} to {max} {unit}.',
  'kasl.settings.form.period.unset': 'Not chosen yet',
  'kasl.settings.form.period.set': 'Set a period',
  'kasl.settings.form.period.amount': '{label}: number',
  'kasl.settings.form.period.unit': '{label}: unit',
  'kasl.settings.form.period.years': 'years',
  'kasl.settings.form.period.months': 'months',
  'kasl.settings.form.period.days': 'days',
  'kasl.settings.form.period.amountError': 'Enter a number of 1 or more. Example: 3',
  'kasl.policyContacts.title': 'Details shown in the privacy policy',
  'kasl.policyContacts.description':
    'Used in the drafts of the privacy policy, the privacy notice for children and the internal management plan. Changing them marks the documents in force as "needs an update". The drafting assistant cannot create a draft while required values are blank; optional values left blank are left out of the draft.',
  'kasl.policyContacts.description.more':
    "These are asked because the law requires them in the privacy policy. What must be stated is the officer's name or the department name, and a contact (Personal Information Protection Act, Article 30(1), item 6). The access request department is an item of the Standard Personal Information Protection Guidelines, Article 19, item 16, which the Act recommends following (Article 12(1)).",
  'kasl.policyContacts.description.basis.article': 'Article 30(1), item 6',
  'kasl.policyContacts.description.basis.summary':
    'The privacy policy must state the name of the chief privacy officer, or the department in charge, and their contact details.',
  'kasl.policyContacts.status.required': 'Required items still to fill in: {items}.',
  'kasl.policyContacts.status.recommended':
    'All required items are filled in. Adding these too would be even better (optional): {items}.',
  'kasl.policyContacts.status.done': 'All required and recommended items are filled in.',
  'kasl.policyContacts.missing.processorName': 'controller name',
  'kasl.policyContacts.missing.officerIdentity': 'name or department name',
  'kasl.policyContacts.missing.officerContact': 'phone number or email',
  'kasl.policyContacts.missing.officerName': 'name',
  'kasl.policyContacts.missing.officerDepartment': 'department name',
  'kasl.policyContacts.missing.officerPhone': 'phone number',
  'kasl.policyContacts.missing.officerEmail': 'email',
  'kasl.policyContacts.processorName.commercial': 'Business name',
  'kasl.policyContacts.processorName.nonprofit': 'Name of the corporation or organization',
  'kasl.policyContacts.processorName.help':
    'The name written in the privacy policy as the personal information controller (the registered name for a corporation). It is also used in the title of the privacy policy.',
  'kasl.policyContacts.processorName.helpConfigured':
    'The name written in the privacy policy as the personal information controller (the registered name for a corporation). If left blank, "{name}" set when the site was created is used.',
  'kasl.policyContacts.officer.legend': 'Chief privacy officer and department',
  'kasl.policyContacts.officer.group':
    'At least one of the name and the department name, and at least one of the phone number and the email, must be stated (Personal Information Protection Act, Article 30(1), item 6). The privacy policy writing guide (page 72) recommends stating all of them.',
  'kasl.policyContacts.officer.hint.identity': 'Enter the name or the department name.',
  'kasl.policyContacts.officer.hint.contact': 'Enter the phone number or the email.',
  'kasl.policyContacts.officer.help':
    'The privacy policy must state the name of the chief privacy officer or the name of the department, and a contact, so that people can reach them with questions and complaints. If a small business does not designate a chief privacy officer, the business owner or representative becomes the chief privacy officer, so enter the representative\'s name and the position "Representative".',
  'kasl.policyContacts.officer.help.more':
    'Under Article 31(1) proviso and (2) of the Personal Information Protection Act and Article 32(1) of its Enforcement Decree, a small business (fewer than 5 regular employees, or fewer than 10 in mining, manufacturing, construction and transport) may choose not to designate a chief privacy officer, and then the business owner or representative becomes the chief privacy officer. The owner or representative may also be designated (Article 32(2), item 2(a) of the Enforcement Decree). If no business contact is set, the contact form on the site may also show this phone number and email as another way to reach you.',
  'kasl.policyContacts.officer.help.basis.article': 'Article 30(1), item 6',
  'kasl.policyContacts.officer.help.basis.summary':
    'The privacy policy must state the name of the chief privacy officer, or the department in charge, and their contact details.',
  'kasl.policyContacts.officer.name': 'Name',
  'kasl.policyContacts.officer.title': 'Position',
  'kasl.policyContacts.officer.phone': 'Phone number',
  'kasl.policyContacts.officer.email': 'Email',
  'kasl.policyContacts.officer.department': 'Privacy department',
  'kasl.policyContacts.officer.department.help':
    "The department that handles complaints. The privacy officer's phone number and email are shown with it.",
  'kasl.policyContacts.noDepartment': 'There is no separate department',
  'kasl.policyContacts.noDepartment.help':
    'Choose this if the organization is not divided into departments. The department field is then cleared, and the privacy officer section of the privacy policy states only the privacy officer. Where access requests are received is set separately below. Who chose this and when is kept in the change record.',
  'kasl.policyContacts.noDepartment.more':
    'The law requires the privacy policy to state the name of the chief privacy officer or the name of the department handling complaints, with contact details (Article 30(1), item 6 of the Personal Information Protection Act), but does not say what to enter when there is no department. So the organization chooses and the choice is recorded.',
  'kasl.policyContacts.access.legend': 'Department receiving access requests',
  'kasl.policyContacts.access.help':
    'Where requests to access, correct, delete or stop processing are received. It is stated in the privacy policy.',
  'kasl.policyContacts.access.byOfficer':
    'Received at the contact of the privacy officer (department)',
  'kasl.policyContacts.access.byOfficer.help':
    'If chosen, the two fields below are cleared and the privacy policy directs requests to the contact of the privacy officer (department) entered above. If a separate department receives them, clear this and enter the department name.',
  'kasl.policyContacts.access.help.basis.article': 'Article 19, item 16',
  'kasl.policyContacts.access.help.basis.summary':
    "The privacy policy is to state the department that receives and handles access requests. If there is none, it directs requests to the privacy officer's contact (privacy policy writing guide, page 65).",
  'kasl.policyContacts.access.department': 'Department name',
  'kasl.policyContacts.access.contact': 'Contact',
  'kasl.policyContacts.access.contact.help':
    'Enter a phone number or an email address (optional). If left blank, the privacy policy states only the department name.',
  'kasl.policyContacts.nameChange.legend': 'Why the name changed',
  'kasl.policyContacts.nameChange.help':
    'Asked because documents are enforced or scheduled and the current name "{from}" is changing. Versions already enforced keep the name they had. The reason is kept in the change record.',
  'kasl.policyContacts.changedMeanwhile':
    'Another administrator changed these details in the meantime.',
  'kasl.policyContacts.nameChange.required': 'Choose why the name changed.',
  'kasl.policyContacts.nameChange.rename': 'Only the name changed',
  'kasl.policyContacts.nameChange.transfer':
    'The controller changed through a business transfer or merger',
  'kasl.policyContacts.transfer.title': 'Data subjects must be informed in advance',
  'kasl.policyContacts.transfer.body':
    'When personal information is transferred through a business transfer or merger, data subjects must be informed in advance of the transfer, the name, address, phone number and other contacts of the transferee, and how they can act if they do not want the transfer.',
  'kasl.policyContacts.transfer.how':
    'Inform them in writing, by email, fax, phone or text message. If that is impossible without fault, post it on the website for at least 30 days. If the transferring party already informed them, the transferee need not inform them again.',
  'kasl.policyContacts.transfer.article': 'Article 27(1) and (2)',
  'kasl.policyContacts.transfer.summary':
    'In a business transfer or merger, the transferring party must inform data subjects in advance and the transferee without delay. Article 29 of the Enforcement Decree of the same Act sets how to inform them.',
  'kasl.policyContacts.save': 'Save the privacy policy details',
  'kasl.settings.ai.title': 'AI crawler setting status',
  'kasl.settings.ai.current':
    'The setting is "{policy}" (set by an administrator). robots.txt reflects it immediately.',
  'kasl.settings.ai.currentDefault':
    'The setting is "{policy}" (the site default). robots.txt reflects it immediately.',
  'kasl.settings.ai.pending.title': 'Waiting for the edge (CDN/WAF) setting',
  'kasl.settings.ai.pending.body':
    'After the operator sets the AI bot setting of the edge (CDN/WAF) to "{policy}", press [Mark as applied].',
  'kasl.settings.ai.changedAt': 'Changed: {at}',
  'kasl.settings.ai.confirm': 'Mark as applied',
  'kasl.settings.ai.confirmed': 'The edge setting was confirmed.',
  'kasl.settings.ai.noRecipients':
    'Nobody receives operation alert mail. Changing this setting will not notify the operator, so tell them yourself.',
  'kasl.settings.ai.where': 'Change the value under "AI crawlers" in the list below.',
  'kasl.settings.ai.edgeSync.on':
    'Bots that ignore robots.txt are blocked at the edge (CDN/WAF, a service in front of the site that filters incoming traffic); the operator changes that setting separately. The operator is notified automatically by email when you change the "AI crawlers" value.',
  'kasl.settings.ai.edgeSync.off':
    'This site does not keep the AI bot setting of the edge (CDN/WAF, a service in front of the site that filters incoming traffic) in step. Changing this only updates robots.txt and does not notify the operator.',
  'kasl.redirects.title': 'Old address redirects',
  'kasl.redirects.description':
    'Send visitors and search engines from old addresses to new ones. Rules added automatically by features that rename addresses also appear here.',
  'kasl.redirects.add.title': 'Add a rule',
  'kasl.redirects.add.action': 'Add rule',
  'kasl.redirects.field.oldPath': 'Old address',
  'kasl.redirects.field.oldPath.help':
    'An address inside the site starting with /, without a language prefix (such as /en). Example: /intro',
  'kasl.redirects.field.newPath': 'New address',
  'kasl.redirects.field.newPath.help':
    'An address inside the site starting with /. Example: /about',
  'kasl.redirects.field.prefix': 'Also move addresses below it',
  'kasl.redirects.field.prefix.help':
    'Addresses below the old address (such as /intro/history) go to the same place below the new address.',
  'kasl.redirects.field.note': 'Note',
  'kasl.redirects.field.note.help': 'Why the rule was added (optional, up to 200 characters).',
  'kasl.redirects.error.oldRequired': 'Enter the old address.',
  'kasl.redirects.error.newRequired': 'Enter the new address.',
  'kasl.redirects.error.notPath':
    'Enter an address inside the site starting with /. Rules that send visitors to other sites can be abused for phishing, so addresses of other sites are not allowed.',
  'kasl.redirects.error.same': 'The old and new addresses are the same.',
  'kasl.redirects.error.exists':
    'A rule for the same old address already exists. Delete it first, then add it again.',
  'kasl.redirects.added': 'Added the rule at {time}: {from} → {to}',
  'kasl.redirects.added.oldPathLive':
    'The old address {from} is in use now, so this rule applies only after that page is removed.',
  'kasl.redirects.added.oldPathLivePrefix':
    'The old address {from} is in use now, so this rule applies only to missing addresses below it.',
  'kasl.redirects.added.newPathUnknown':
    'The new address {to} does not exist on the site now. Check that it is correct.',
  'kasl.redirects.state.notApplied': 'Not applied now',
  'kasl.redirects.state.belowOnly': 'Applied only to missing addresses below it',
  'kasl.redirects.state.newPathUnknown': 'Not on the site now',
  'kasl.redirects.search': 'Search addresses and notes',
  'kasl.redirects.empty': 'There are no redirect rules',
  'kasl.redirects.emptyBody': 'If a page has moved, add its old and new addresses.',
  'kasl.redirects.emptySearch': 'No rule matches "{q}". Try another search.',
  'kasl.redirects.caption': 'Redirect rules',
  'kasl.redirects.summary': '{total} in total, newest first.',
  'kasl.redirects.column.scope': 'Scope',
  'kasl.redirects.scope.exact': 'This address only',
  'kasl.redirects.scope.prefix': 'Including addresses below',
  'kasl.redirects.column.source': 'Added by',
  'kasl.redirects.source.admin': 'Administrator',
  'kasl.redirects.source.board': 'System (boards)',
  'kasl.redirects.source.auto': 'System (added automatically)',
  'kasl.redirects.note.none': 'None',
  'kasl.redirects.column.createdAt': 'Added',
  'kasl.redirects.remove': 'Delete rule',
  'kasl.redirects.remove.body':
    'The rule {from} → {to} will be deleted. The old address will show "Page not found" again.',
  'kasl.redirects.removed': 'Deleted the rule for {from}.',
  'kasl.redirects.gone': 'The rule for {from} has already been deleted.',
  // Version information and open-source notices
  'kasl.systemInfo.title': 'Version information',
  'kasl.systemInfo.description':
    'The version of this site and of the underlying software it runs on. When you report a problem, include the values on this screen.',
  'kasl.systemInfo.kasl': 'Underlying software version',
  'kasl.systemInfo.site': 'Site version',
  'kasl.systemInfo.release': 'Release',
  'kasl.systemInfo.commit': 'Commit',
  'kasl.systemInfo.none': 'Unknown',
  'kasl.systemInfo.devBuild': 'Development build',
  'kasl.systemInfo.notices': 'Open-source notices',
  'kasl.systemInfo.noticesDescription':
    'Names, versions, licenses and license texts of the open-source software used by this site (server and browser).',
  'kasl.notices.files':
    'The notice files you can download contain every notice the open-source licenses require. This page shows the same content in tabs so it is easier to find.',
  'kasl.notices.downloadServer': 'Download the open-source notices for the server',
  'kasl.notices.downloadBrowser': 'Download the open-source notices for the browser',
  'kasl.notices.downloaded': 'Downloaded {name}.',
  'kasl.notices.tabs': 'Open-source notice contents',
  'kasl.notices.search': 'Search by open-source name',
  'kasl.notices.found': '{count} open-source components with "{q}" in the name.',
  'kasl.notices.emptySearch': 'No open-source component has "{q}" in its name.',
  'kasl.notices.server': 'Open source used on the server',
  'kasl.notices.serverSummary': '{count} components used by the server (backend).',
  'kasl.notices.browser': 'Open source used in the browser',
  'kasl.notices.browserSummary': '{count} packages used in the browser.',
  'kasl.notices.missingServer':
    'This build has no server notices. Development builds may not have them.',
  'kasl.notices.missingBrowser':
    'This build has no browser notices. Development builds may not have them.',
  'kasl.notices.dataSources': 'Data sources',
  'kasl.notices.dataSourcesSummary':
    'Sources and licenses of data (such as list files) that do not appear in the server and browser open-source lists.',
  'kasl.notices.provider': 'Included in',
  'kasl.notices.details': 'Details',
  'kasl.notices.texts': 'License texts',
  'kasl.notices.textsSummary':
    'Each identical text appears once under its license type, with the components that use it. Texts with different copyright lines appear separately.',
  'kasl.notices.textsFound': '{count} license texts',
  'kasl.notices.emptyTexts': 'No license text matches the selected license type and name.',
  'kasl.notices.expandAll': 'Expand all listed texts',
  'kasl.notices.collapseAll': 'Collapse all listed texts',
  'kasl.notices.column.name': 'Name',
  'kasl.notices.column.version': 'Version',
  'kasl.notices.column.license': 'License',
  'kasl.notices.column.text': 'Text',
  'kasl.notices.noText': 'No license file',
  'kasl.notices.textLink': '{kind} text',
  'kasl.notices.kind.label': 'License type',
  'kasl.notices.kind.all': 'All types',
  'kasl.notices.kind.notice': 'NOTICE files',
  'kasl.notices.kind.other': 'Other licenses',
  'kasl.notices.kindCount': '{kind} ({count})',
  'kasl.notices.ownerMore': '{owner} and {count} more',
  'kasl.notices.owners': 'Components that use this text ({count})',

  // System maintenance notice
  'kasl.maintenanceSchedule.title': 'System maintenance notice',
  'kasl.maintenanceSchedule.description':
    'Enter the start, expected end and details of an upcoming system maintenance to announce it at the top of the public site and the admin screens. The server maintenance mode (the maintenance page) is turned on separately on the server by the operator.',
  'kasl.maintenanceSchedule.lead':
    'Shown from {hours} hours before the start until the expected end. It disappears by itself after the expected end.',
  'kasl.maintenanceSchedule.current.title': 'Current schedule',
  'kasl.maintenanceSchedule.current.none': 'No system maintenance is scheduled.',
  'kasl.maintenanceSchedule.current.period': '{from} – {to}',
  'kasl.maintenanceSchedule.current.reasonNone': '(No details)',
  'kasl.maintenanceSchedule.current.updated': '{name}, {at}',
  'kasl.maintenanceSchedule.status.label': 'Status',
  'kasl.maintenanceSchedule.status.waiting': 'Not shown yet',
  'kasl.maintenanceSchedule.status.shown': 'Shown',
  'kasl.maintenanceSchedule.status.ended': 'Ended',
  'kasl.maintenanceSchedule.column.period': 'Period',
  'kasl.maintenanceSchedule.column.reason': 'Details',
  'kasl.maintenanceSchedule.column.updated': 'Last edited by',
  'kasl.maintenanceSchedule.form.create': 'Add a schedule',
  'kasl.maintenanceSchedule.form.edit': 'Edit the schedule',
  'kasl.maintenanceSchedule.field.period': 'Maintenance period (KST)',
  'kasl.maintenanceSchedule.field.startsAt': 'Start date',
  'kasl.maintenanceSchedule.field.startsAtTime': 'Start time',
  'kasl.maintenanceSchedule.field.endsAt': 'Expected end date',
  'kasl.maintenanceSchedule.field.endsAtTime': 'Expected end time',
  'kasl.maintenanceSchedule.field.reason': 'Details',
  'kasl.maintenanceSchedule.field.reasonOf': 'Details ({language})',
  'kasl.maintenanceSchedule.field.reason.empty':
    'If left empty, only the date and time are shown in that language.',
  'kasl.maintenanceSchedule.field.reason.help':
    'A short description shown to visitors as is, so do not include personal data. One line, up to 100 characters. Example: server move',
  'kasl.maintenanceSchedule.error.dateRequired': 'Enter a date.',
  'kasl.maintenanceSchedule.error.timeRequired': 'Enter a time.',
  'kasl.maintenanceSchedule.error.invalid': 'This date or time does not exist.',
  'kasl.maintenanceSchedule.error.order': 'The expected end must be after the start.',
  'kasl.maintenanceSchedule.error.reasonLength': 'Use up to 100 characters.',
  'kasl.maintenanceSchedule.saveNotice.strong':
    'Saving does not put the site into maintenance mode.',
  'kasl.maintenanceSchedule.saveNotice.body':
    'When the maintenance starts, the operator must turn on maintenance mode on the server.',
  'kasl.maintenanceSchedule.save': 'Save',
  'kasl.maintenanceSchedule.saved':
    'The system maintenance schedule was saved at {time}. Let the operator know the schedule.',
  'kasl.maintenanceSchedule.delete': 'Delete the schedule',
  'kasl.maintenanceSchedule.delete.body':
    'Deleting the schedule removes the system maintenance notice from the public site and the admin screens right away.',
  'kasl.maintenanceSchedule.deleted': 'The system maintenance schedule was deleted.',
  'kasl.maintenanceSchedule.preview': 'What visitors see',
  // 운영 주체의 법적 성격. 질문의 글은 새 사이트 생성기(LegalQuestionTexts)와 같게 둔다
  'kasl.legal.title': 'Legal profile',
  'kasl.legal.description':
    'The site adjusts feature defaults, on-screen guidance and the privacy policy draft to the answers to seven questions about your organization. This page is read-only.',
  'kasl.legal.lead':
    'The answers are written into the site configuration files by your developer when the site is built, so they cannot be changed on this page or in the Site settings menu. To change an answer, your developer edits the configuration and deploys the site again.',
  'kasl.legal.lead.more':
    'No answer lowers the level of security, accessibility or privacy protection: organizations without a legal duty still follow the same procedures that prevent harm. When an answer used in the privacy policy draft changes, the privacy policy is marked "Update needed" to remind you to bring it in line with the new answer.',
  'kasl.legal.changed':
    'If the nature of your organization has changed, tell your developer. Existing data and holds need to be reviewed.',
  'kasl.legal.summary.caption': 'Questions and current answers',
  'kasl.legal.summary.question': 'Question',
  'kasl.legal.explain.summary': 'Show explanation: why we ask, what this answer changes',
  'kasl.legal.current': 'Current answer',
  'kasl.legal.why': 'Why we ask',
  'kasl.legal.changes': 'What this answer changes',
  'kasl.legal.q1.title': '1. Type of organization',
  'kasl.legal.q1.why':
    'This site is built for private organizations (nonprofit and commercial), so public institutions and schools are not supported. The scope of public institutions follows the text of the Public Records Management Act and its Enforcement Decree below. The site does not decide borderline cases (corporations established by special acts, investment or contribution institutions of local governments, private kindergartens and schools, alternative schools and so on): read the text and decide for your organization. Commercial operators must report security incidents (Information and Communications Network Act Article 48-3) and take temporary measures (Article 44-2).',
  'kasl.legal.q1.changes': 'This answer changes the following.',
  'kasl.legal.q1.changes.duty':
    'Security incident reports and temporary measures: for commercial operators they are shown as legal duties; for other organizations they are shown as possibly not legal duties. Either way, the same procedures are followed to prevent harm.',
  'kasl.legal.q1.changes.public':
    'Public institutions and schools: they are not supported, so the site does not start with this answer.',
  'kasl.legal.law.original.summary': 'Show the law text',
  'kasl.legal.q1.law.title': 'Scope of public institutions (original text)',
  'kasl.legal.q1.law.act': 'Public Records Management Act, Article 3 (Definitions) item 1',
  'kasl.legal.q1.law.act.text':
    'The term "public institution" means a State agency, a local government, or any other institution prescribed by Presidential Decree.',
  'kasl.legal.q1.law.decree':
    'Enforcement Decree of the Public Records Management Act, Article 3 (Scope of public institutions)',
  'kasl.legal.q1.law.decree.text':
    'The institutions prescribed by Presidential Decree in Article 3 item 1 of the Act are the following.',
  'kasl.legal.q1.law.item1':
    '1. Institutions under Article 4 of the Act on the Management of Public Institutions',
  'kasl.legal.q1.law.item2':
    '2. Local public corporations and local public agencies under the Local Public Enterprises Act',
  'kasl.legal.q1.law.item3':
    '3. Among investment and contribution institutions under Article 2(1) of the Act on the Management of Local Government-Invested or Funded Institutions, those designated by ordinance of the local government concerned',
  'kasl.legal.q1.law.item4':
    '4. Corporations established under special acts (excluding cultural centers under the Local Cultural Center Promotion Act and unions and associations established under special acts)',
  'kasl.legal.q1.law.item5':
    '5. Schools of all levels established under the Early Childhood Education Act, the Elementary and Secondary Education Act, the Higher Education Act or other acts',
  'kasl.legal.q1.law.amended':
    'From 26 February 2027, item 3 is replaced by the following items 3 and 3-2 (amended 25 August 2026).',
  'kasl.legal.q1.law.amended.item3':
    '3. Among investment institutions designated and announced under Article 5 of the Act on the Management of Local Government-Invested or Funded Institutions: (a) those in which local governments hold 50 percent or more; (b) those in which local governments hold less than 50 percent and that are designated by ordinance of the local government concerned',
  'kasl.legal.q1.law.amended.item3-2':
    '3-2. Contribution institutions designated and announced under Article 5 of the same Act',
  'kasl.legal.type.nonprofit': 'Private nonprofit',
  'kasl.legal.type.commercial': 'Commercial',
  'kasl.legal.q2.title':
    '2. Facilities under Article 34(2) of the Act on the Protection of Children and Youth against Sex Offenses',
  'kasl.legal.q2.why':
    'Heads and staff of these facilities must report sexual crimes against children and youth to investigative agencies (fine up to KRW 3 million, Article 67(4) of the Act on the Protection of Children and Youth against Sex Offenses).',
  'kasl.legal.q2.changes':
    'If any facility applies, administrators who open a child sexual exploitation report on the report screen see: "This organization must report sex offenses against children and youth that it learns of in its work. Report to investigative agencies (e.g. 112) in addition to deleting." It reminds them on the spot that deleting the post is not enough and the case must also be reported to investigative agencies.',
  'kasl.legal.facility.none': 'None',
  'kasl.legal.facility.kindergarten': 'Kindergarten',
  'kasl.legal.facility.childcare': 'Daycare center or childcare support center',
  'kasl.legal.facility.school':
    'School, commissioned education institution or international school',
  'kasl.legal.facility.education-office-facility':
    'Education office student counseling or commissioned education facility',
  'kasl.legal.facility.academy': 'Private academy or tutoring center',
  'kasl.legal.facility.sports-organization': 'Sports organization',
  'kasl.legal.facility.medical': 'Medical institution',
  'kasl.legal.facility.child-welfare': 'Child welfare facility',
  'kasl.legal.facility.disability-welfare': 'Disability welfare facility',
  'kasl.legal.facility.single-parent-welfare': 'Single-parent family welfare facility',
  'kasl.legal.facility.youth-activity': 'Youth activity facility',
  'kasl.legal.facility.youth-counseling': 'Youth counseling center or youth shelter',
  'kasl.legal.facility.out-of-school-youth': 'Out-of-school youth support center',
  'kasl.legal.facility.youth-rehabilitation': 'Youth protection and rehabilitation center',
  'kasl.legal.facility.prostitution-victim-support':
    'Support facility or counseling center for prostitution victims',
  'kasl.legal.facility.domestic-violence-support': 'Domestic violence counseling center or shelter',
  'kasl.legal.facility.sexual-violence-support': 'Sexual violence counseling center or shelter',
  'kasl.legal.facility.entertainment-agency': 'Entertainment agency',
  'kasl.legal.q3.title': '3. Does membership by itself reveal sensitive information?',
  'kasl.legal.q3.why':
    'Sensitive information under Article 23 of the Personal Information Protection Act (beliefs, union or party membership, political views, health, etc.) needs separate consent from the person, and a breach must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency even for one person.',
  'kasl.legal.q3.changes': 'If the answer is "Yes", the following changes.',
  'kasl.legal.q3.changes.consent':
    'Signup: a separate consent to the processing of sensitive information is added to the signup screen. This consent is required to join, so a member who wants to withdraw it has to leave.',
  'kasl.legal.q3.changes.policy':
    'Privacy policy draft: a section stating that sensitive information is processed is added.',
  'kasl.legal.q3.changes.breach':
    'Personal information breach reports: a breach must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency even if only one person is affected.',
  'kasl.legal.q3.examples.caption': 'Examples',
  'kasl.legal.q3.examples.group': 'Members of',
  'kasl.legal.q3.examples.answer': 'Answer',
  'kasl.legal.q3.examples.patients': 'Patient or disability groups',
  'kasl.legal.q3.examples.patients.answer': 'Yes (health)',
  'kasl.legal.q3.examples.religion': 'Religious groups',
  'kasl.legal.q3.examples.religion.answer': 'Yes (beliefs)',
  'kasl.legal.q3.examples.union': 'Labor unions',
  'kasl.legal.q3.examples.union.answer': 'Yes (union membership)',
  'kasl.legal.q3.examples.party': 'Political parties or groups',
  'kasl.legal.q3.examples.party.answer': 'Yes (party membership, political views)',
  'kasl.legal.q3.examples.community': 'Local clubs and hobby groups',
  'kasl.legal.q3.examples.community.answer': 'No',
  'kasl.legal.q3.examples.business': 'Company or shop websites',
  'kasl.legal.q3.examples.business.answer': 'No',
  'kasl.legal.q4.title': '4. Are you a value-added telecommunications business?',
  'kasl.legal.q4.why':
    'Telecommunications operators must keep internet log records for three months under the Protection of Communications Secrets Act. The procedure of the Telecommunications Business Act for asking the Korea Communications Standards Commission for a review, when it is hard to judge whether a reported post is illegally filmed material, is also only for value-added telecommunications operators and the like (Enforcement Decree, Article 30-5(3)).',
  'kasl.legal.q4.changes':
    'The privacy policy draft gives a different retention period and basis for visitor access records (access logs), and reports of illegally filmed material are handled differently.',
  'kasl.legal.q4.changes.yes':
    '"Yes": the three-month retention duty under the Protection of Communications Secrets Act fixes the period at 93 days, and it says the records are kept under that Act and then destroyed.',
  'kasl.legal.q4.changes.no':
    '"No": there is no such duty, so the number of days chosen when the site was created is used (93 recommended), and it says the records are kept as long as needed to find the cause of security incidents and deal with misuse, then destroyed.',
  'kasl.legal.q4.changes.reviewYes':
    '"Yes": you can ask the Korea Communications Standards Commission to review reports of illegally filmed material that are hard to judge, and the report form and the privacy policy draft say that the reporter’s information may be passed to the Korea Communications Standards Commission.',
  'kasl.legal.q4.changes.reviewNo':
    '"No": an administrator checks the post and removes it or shows it again. The information in the report form is not sent to the Korea Communications Standards Commission.',
  'kasl.legal.q4.criteria.title':
    'Criteria (Articles 2 and 22 of the Telecommunications Business Act, Article 30 of the Enforcement Decree)',
  'kasl.legal.q4.criteria.what':
    'A value-added telecommunications business runs, as a business, an internet service that connects the communications of other people. Online communities, social media and chat rooms where users exchange posts or messages are such services. Go through the list from the top.',
  'kasl.legal.q4.criteria.registered':
    'If you filed a report of a value-added telecommunications business with the Ministry of Science and ICT, the answer is "Yes".',
  'kasl.legal.q4.criteria.special':
    'If your business is a service whose main purpose is to let users send files to each other, such as web storage or P2P file sharing (Article 104 of the Copyright Act), or a text message sending service, you must register instead of filing a report (Article 2, subparagraph 14 and Article 22(2) of the Telecommunications Business Act). You must register even if your capital is KRW 100 million or less, and the answer is "Yes".',
  'kasl.legal.q4.criteria.deemed':
    'Even if you did not file one, you are deemed to have filed it if you run such a service as a business and your capital is KRW 100 million or less (Article 22(5)1 of the Telecommunications Business Act, Article 30(1) of its Enforcement Decree). The answer is "Yes".',
  'kasl.legal.q4.criteria.required':
    'If you run such a service as a business and your capital is more than KRW 100 million, you must file a report (Article 22(1) of the Telecommunications Business Act). Once filed, the answer is "Yes".',
  'kasl.legal.q4.criteria.none':
    'If you do not run such a service as a business, the answer is "No".',
  'kasl.legal.q4.criteria.gap':
    'The law gives no clear criteria on whether a board or comments run by a nonprofit organization, or inquiries and comments on a company website, are a value-added telecommunications business. The site does not decide this for you: choose from the criteria above, tell your developer, and keep a record of why you chose it.',
  'kasl.legal.q7.title': '7. Are you a preventive measure operator?',
  'kasl.legal.q7.why':
    'Larger value-added telecommunications operators and operators of web storage or P2P file sharing services must take measures in advance to stop illegally filmed material from spreading (Article 22-5(2) of the Telecommunications Business Act). They are called "preventive measure operators" (Article 30-6(1) of the Enforcement Decree). They are chosen from value-added telecommunications operators (those that filed a report, are deemed to have filed one, or registered), so if question 4 is "No", the answer is "No".',
  'kasl.legal.q7.changes':
    '"Yes": the app checks at startup, or enforces on the handling screens, the duties of the "Standards for technical and administrative measures to prevent the distribution of illegally filmed material" that this site provides. "No": nothing is checked.',
  'kasl.legal.q7.changes.reports':
    'The form and result of reports of illegally filmed material are kept for 3 years (Article 5(4) of the Standards for Technical and Administrative Measures to Prevent the Distribution of Illegally Filmed Material). Even if the configured retention for handling records is shorter than 3 years, these reports are kept for 3 years and other reports are deleted after the configured period.',
  'kasl.legal.q7.changes.comments':
    'The notice about illegally filmed material on the comment form cannot be turned off (Article 8 of the Standards for Technical and Administrative Measures to Prevent the Distribution of Illegally Filmed Material).',
  'kasl.legal.q7.changes.notice':
    'The processing period of a formal report of illegally filmed material can be extended only once (Article 5(3) of the Standards for Technical and Administrative Measures to Prevent the Distribution of Illegally Filmed Material). A report that was extended once cannot be extended again.',
  'kasl.legal.q7.changes.policy':
    'The privacy policy draft states in the report row that report forms and results for illegally filmed material are kept for 3 years under these standards.',
  'kasl.legal.q7.changes.other':
    'Search restrictions for reported material, filtering of uploaded videos with government-designated technology (Articles 6 and 7 of the Standards for Technical and Administrative Measures to Prevent the Distribution of Illegally Filmed Material) and the prevention plan (Article 3 of the same standards) are not part of this site. Organizations answering "Yes" provide them separately.',
  'kasl.legal.q7.criteria.title':
    'Criteria (Article 30-6(1) of the Enforcement Decree of the Telecommunications Business Act, Annex 3-2)',
  'kasl.legal.q7.criteria.special':
    'If you run a service whose main purpose is to let users send files to each other, such as web storage or P2P file sharing (Article 104 of the Copyright Act), the answer is "Yes" whatever your revenue or number of users (Article 30-6(1) 1). This covers services that reward people for uploading files with points or storage space, services that charge people for downloading, and services that earn revenue from sharing with P2P technology (the notice of the Ministry of Culture, Sports and Tourism on the scope of special types of online service providers).',
  'kasl.legal.q7.criteria.general':
    'For other value-added telecommunications operators, the answer is "Yes" if you provide a service below and your size also meets the threshold (Article 30-6(1) 2).',
  'kasl.legal.q7.criteria.service':
    'You provide a service where users post text, photos or videos to share with many people (social media, online communities, chat rooms), personal broadcasting, or search.',
  'kasl.legal.q7.criteria.excluded':
    'Services mainly for selling goods, finance, medical care, education, newspapers and magazines, news, music, broadcasting, games or comics, and services of the state, local governments and public institutions are excluded.',
  'kasl.legal.q7.criteria.scale':
    'Revenue from value-added telecommunications services in the previous year was KRW 1 billion or more, or the average daily users over the last 3 months of the previous year were 100,000 or more.',
  'kasl.legal.q7.criteria.yearly':
    'The size threshold uses the previous year, so check again each year.',
  'kasl.legal.q5.title':
    '5. Must you guarantee liability for damages (insurance, mutual aid or a reserve)?',
  'kasl.legal.q5.why':
    'Under Article 39-7 of the Personal Information Protection Act, a personal information controller that meets both requirements below must join insurance or mutual aid or set aside a reserve to pay damages for leaks and similar incidents. The site cannot know your revenue or the number of data subjects, so it does not decide this: please judge from the criteria below.',
  'kasl.legal.q5.changes':
    'With "Required", the following changes. With "Exempt" or "Below the threshold", nothing changes.',
  'kasl.legal.q5.changes.notice':
    '"What applies with the current answers" on this page tells you to join insurance or mutual aid or set aside a reserve.',
  'kasl.legal.q5.changes.review':
    '"Records of duties done" below on this screen asks and records whether the liability guarantee is in place ("Done" or "Not yet").',
  'kasl.legal.q5.changes.alert':
    'Review alert: an alert appears on the dashboard if no answer is recorded, if the answer is "Not yet", or one year after "Done" was recorded (to check insurance renewal and changes in revenue and data subjects every year).',
  'kasl.legal.q5.criteria.title':
    'Criteria (Article 48-7(1) of the Enforcement Decree of the Personal Information Protection Act; both must be met)',
  'kasl.legal.q5.criteria.revenue':
    'Revenue of 1 billion won or more in the previous year (previous business year for corporations). If revenue is not calculated, income from profit-making business under Article 4(3)1 of the Corporate Tax Act is used (Article 31-2(1)1 of the Enforcement Decree).',
  'kasl.legal.q5.criteria.subjects':
    'A daily average of 10,000 or more data subjects (excluding your own staff) whose personal information was stored and managed during the three months before the end of the previous year. Count everyone whose information you store, not only members (for example, form submitters).',
  'kasl.legal.q5.exempt.title':
    'Exemptions (Article 39-7(2) of the Personal Information Protection Act, Article 48-7(2) and (3) of its Enforcement Decree)',
  'kasl.legal.q5.exempt.public-interest':
    'Public interest corporations under the Act on the Establishment and Operation of Public Interest Corporations',
  'kasl.legal.q5.exempt.nonprofit':
    'Organizations registered under Article 4 of the Assistance for Non-Profit, Non-Governmental Organizations Act',
  'kasl.legal.q5.exempt.small-business':
    'Small business owners whose processor for storing and managing personal information has insurance, mutual aid or a reserve for that work (small business owners as defined in Article 2(1) of the Framework Act on Small Business Owners)',
  'kasl.legal.q5.exempt.other-law':
    'Those that already have insurance, mutual aid or a reserve under another law',
  'kasl.legal.q5.criteria.scale':
    'Question 5 is decided only by the two requirements above, regardless of small or medium enterprise status under the Framework Act on Small and Medium Enterprises or your industry.',
  'kasl.legal.q5.criteria.how':
    'If an exemption below applies, the answer is "Exempt". If none applies and you meet both requirements, it is "Required". If none applies and you miss either requirement, it is "Below the threshold".',
  'kasl.legal.q5.exempt.only':
    'These four are the only exemptions. Article 39-7(2)1 of the Personal Information Protection Act names "nonprofit corporations and organizations", but Article 48-7(2) of its Enforcement Decree limits them to public interest corporations (item 2) and registered nonprofit civil organizations (item 3). Other nonprofit corporations and organizations (incorporated associations or foundations that are not public interest corporations, unregistered organizations and so on) are judged by the two requirements above; if they do not calculate revenue, income from profit-making business is counted.',
  'kasl.legal.q5.amounts.caption':
    'Minimum coverage (Annex 1-4 of the Enforcement Decree of the Personal Information Protection Act; a reserve must be at least the same amount)',
  'kasl.legal.q5.amounts.subjects': 'Data subjects (daily average)',
  'kasl.legal.q5.amounts.revenue-low': 'Revenue 1 to 5 billion won',
  'kasl.legal.q5.amounts.revenue-mid': 'Over 5 to 80 billion won',
  'kasl.legal.q5.amounts.revenue-high': 'Over 80 billion won',
  'kasl.legal.q5.amounts.small': '10,000 to under 100,000',
  'kasl.legal.q5.amounts.small.low': '50 million won',
  'kasl.legal.q5.amounts.small.mid': '100 million won',
  'kasl.legal.q5.amounts.small.high': '200 million won',
  'kasl.legal.q5.amounts.medium': '100,000 to under 1 million',
  'kasl.legal.q5.amounts.medium.low': '100 million won',
  'kasl.legal.q5.amounts.medium.mid': '200 million won',
  'kasl.legal.q5.amounts.medium.high': '500 million won',
  'kasl.legal.q5.amounts.large': '1 million or more',
  'kasl.legal.q5.amounts.large.low': '200 million won',
  'kasl.legal.q5.amounts.large.mid': '500 million won',
  'kasl.legal.q5.amounts.large.high': '1 billion won',
  'kasl.legal.damage.required': 'Required',
  'kasl.legal.damage.exempt': 'Exempt',
  'kasl.legal.damage.below': 'Below the threshold',
  'kasl.legal.q6.title': '6. Must you designate and report a chief information security officer?',
  'kasl.legal.q6.why':
    'Information and communications service providers must designate a chief information security officer (CISO) and report them to the Minister of Science and ICT (Article 45-3(1) of the Act on Promotion of Information and Communications Network Utilization and Information Protection, "Network Act" below). Providers are telecommunications operators and those who, for profit, provide information or mediate its provision using their telecommunications services (Article 2(1)3 of the Network Act). If you registered a value-added telecommunications business (question 4), this can apply even to a nonprofit. The site cannot know your capital or company size, so it does not decide this: please judge from the criteria below.',
  'kasl.legal.q6.changes': 'With "Designate and report", the following changes.',
  'kasl.legal.q6.changes.notice':
    '"What applies with the current answers" on this page shows the reporting deadline, the CISO duties and the information security committee. With "Designate only", it only says that the owner or representative is the CISO if none is reported.',
  'kasl.legal.q6.changes.review':
    '"Records of duties done" below on this screen asks and records whether the CISO has been designated and reported ("Designated and reported" or "Not yet").',
  'kasl.legal.q6.changes.alert':
    'Review alert: an alert appears on the dashboard if no answer is recorded or the answer is "Not yet".',
  'kasl.legal.q6.criteria.title':
    'Reporting exemption and who serves (Article 36-7 of the Enforcement Decree of the Network Act)',
  'kasl.legal.q6.criteria.how.none':
    'If question 4 is "No" and you do not provide information on the internet for profit either, the answer is "Not an information and communications service provider".',
  'kasl.legal.q6.criteria.how.designate':
    'If you are a provider and your capital is KRW 100 million or less, or you are a small enterprise, the answer is "Designate only (exempt from reporting)".',
  'kasl.legal.q6.criteria.how.report':
    'Otherwise the answer is "Designate and report". A medium enterprise that processes personal information is also "Designate and report".',
  'kasl.legal.q6.criteria.exempt':
    'Exempt from reporting: those with capital (operating assets if not a corporation) of 100 million won or less, small enterprises under the Framework Act on Small and Medium Enterprises, and medium enterprises that are none of: a telecommunications operator, required to obtain ISMS certification, a controller required to publish a privacy policy (Article 30(2) of the Personal Information Protection Act), or a mail-order business required to report. A medium enterprise that must publish a privacy policy is not exempt (see the legal text under "Medium enterprises and the privacy policy" below). To tell whether you are a small or medium enterprise, open "How to tell whether you are a small or medium enterprise" below.',
  'kasl.legal.q6.criteria.deemed':
    'If an exempt provider does not report, the owner or representative is deemed to be the CISO.',
  'kasl.legal.q6.criteria.who':
    'Who serves: for exempt providers, the owner or representative; otherwise an executive such as the owner or representative, a director, an executive officer or a managing partner. Medium enterprises that are not exempt may also designate the head of the department in charge of information security.',
  'kasl.legal.q6.criteria.large':
    'For large providers, such as those with total assets of 5 trillion won or more at the end of the previous business year, the CISO must work full time, may not hold other duties and needs additional qualifications (Article 45-3(3) of the Network Act, Article 36-7(5) and (6) of its Enforcement Decree).',
  'kasl.legal.q6.criteria.deadline':
    'Deadline: submit the designation report within six months of the date the duty arises (Article 36-8 of the Enforcement Decree of the Network Act).',
  'kasl.legal.q6.criteria.qualification':
    'Qualifications: a CISO who is designated and reported must meet one of the qualifications in Article 36-7(4) of the Enforcement Decree of the Network Act, such as a degree and experience in information security or IT, or ISMS auditor certification.',
  'kasl.legal.q6.duties.title': 'Duties of the CISO (Article 45-3(4) of the Network Act)',
  'kasl.legal.q6.duties.plan':
    'Establishing, carrying out and improving the information security plan',
  'kasl.legal.q6.duties.audit':
    'Regular audits and improvement of information security status and practices',
  'kasl.legal.q6.duties.risk': 'Identifying and assessing security risks and preparing measures',
  'kasl.legal.q6.duties.training': 'Planning and running security training and drills',
  'kasl.legal.q6.duties.resources': 'Managing security staff and budget',
  'kasl.legal.q6.duties.board': 'Reporting the security status and key matters to the board',
  'kasl.legal.q6.duties.review':
    'Security review when introducing, launching or changing systems or services (Article 36-7(7) of the Enforcement Decree of the Network Act)',
  'kasl.legal.q6.duties.vendors':
    'Regular security checks and supervision of contractors that build or run systems and of cloud service providers (Article 36-7(7) of the Enforcement Decree of the Network Act)',
  'kasl.legal.q6.duties.optional':
    'The CISO may also serve as the privacy officer and in similar roles (Article 45-3(4)2 of the Network Act). The CISO of a large provider may not hold duties other than those above.',
  'kasl.legal.q6.committee.title':
    'Information security committee (Article 45-4 of the Network Act)',
  'kasl.legal.q6.committee.body':
    'Providers not exempt from reporting (Article 36-7(1)2 to 4 of the Enforcement Decree of the Network Act) must set up and run an information security committee (Article 36-10 of the same Decree). The CISO chairs it; members are the heads (or staff in charge) of security, personal information, IT, compliance, finance and HR, plus people the CISO designates. It meets at least once a year to deliberate on security staff and budget and the CISO duties (plan, audits, risks, training), and reports the results to the chief executive (and serious matters to the board, Article 36-11 of the same Decree). There is no fine provision for this duty.',
  'kasl.legal.q6.policy.title': 'Medium enterprises and the privacy policy (legal text)',
  'kasl.legal.q6.policy.lead':
    'One condition for a medium enterprise to be exempt from reporting is that it is not "a personal information controller required to publish a privacy policy". The legal text below shows who that is.',
  'kasl.legal.q6.policy.decree':
    'Article 36-7(1)1(c) of the Enforcement Decree of the Information and Communications Network Act',
  'kasl.legal.q6.policy.decree.text':
    'A medium enterprise under Article 2(2) of the Framework Act on Small and Medium Enterprises that is none of the following:',
  'kasl.legal.q6.policy.decree.item1':
    '1) A telecommunications operator under the Telecommunications Business Act',
  'kasl.legal.q6.policy.decree.item2':
    '2) A person required to obtain information security management system certification under Article 47(2) of the Act',
  'kasl.legal.q6.policy.decree.item3':
    '3) A personal information controller required to publish a privacy policy under Article 30(2) of the Personal Information Protection Act',
  'kasl.legal.q6.policy.decree.item4':
    '4) A mail-order business required to report under Article 12 of the Act on the Consumer Protection in Electronic Commerce',
  'kasl.legal.q6.policy.act30':
    'Article 30 of the Personal Information Protection Act (Establishment and Disclosure of Privacy Policy)',
  'kasl.legal.q6.policy.act30.para1':
    '(1) A personal information controller shall establish a policy on the processing of personal information (the "privacy policy") that includes the following. In this case, a public institution establishes the privacy policy for the personal information files subject to registration under Article 32. (Items omitted)',
  'kasl.legal.q6.policy.act30.para2':
    '(2) When a personal information controller establishes or changes its privacy policy, it shall disclose it by the method prescribed by Presidential Decree so that data subjects can easily check it.',
  'kasl.legal.q6.policy.act2': 'Article 2, item 5 of the Personal Information Protection Act',
  'kasl.legal.q6.policy.act2.text':
    '"Personal information controller" means a public institution, corporation, organization, individual or the like that processes personal information, directly or through another person, to operate personal information files for work purposes.',
  'kasl.legal.q6.policy.reading':
    'Article 30(1) and (2) of the Personal Information Protection Act place the duty to establish and publish a privacy policy on personal information controllers, with no exception by size or industry for private entities. So a medium enterprise that is a personal information controller (Article 2, item 5 of the same Act) falls under Article 36-7(1)1(c)3) of the Enforcement Decree of the Network Act and is not exempt from reporting. Please check whether you use the personal information received through this site (member sign-up, inquiry forms and so on) for your work.',
  'kasl.legal.q6.sme.summary':
    'How to tell whether you are a small or medium enterprise (Article 2 of the Framework Act on Small and Medium Enterprises and its Enforcement Decree)',
  'kasl.legal.q6.sme.lead':
    'The small and medium enterprises in Article 36-7(1) of the Enforcement Decree of the Network Act are those under Article 2(2) of the Framework Act on Small and Medium Enterprises. You must first be an SME under Article 2(1) of the same Act; SMEs are then divided into small and medium enterprises by the average revenue of their main industry. The site cannot know your revenue or total assets, so it does not decide this: please judge from the criteria below.',
  'kasl.legal.q6.sme.range.title':
    'Are you an SME? (Article 2(1) of the Framework Act on Small and Medium Enterprises, Article 3 of its Enforcement Decree)',
  'kasl.legal.q6.sme.range.profit':
    'An enterprise doing business for profit that meets both the size and the independence requirements (Article 2(1)1 of the Framework Act on Small and Medium Enterprises).',
  'kasl.legal.q6.sme.range.size':
    'Size: the average revenue of your main industry is at or below the "SME" threshold in the table below, and total assets are under 500 billion won (Article 3(1)1 of the Enforcement Decree of the Framework Act on Small and Medium Enterprises, Annex 1).',
  'kasl.legal.q6.sme.range.independence':
    'Independence: an enterprise whose largest shareholder is a corporation with total assets of 500 billion won or more (not counting nonprofit corporations and some others) holding 30% or more of its shares directly or indirectly is not an SME. If you belong to related enterprises (a group in which an externally audited enterprise controls another domestic enterprise), the average revenue of the controlling and controlled enterprises added up as in Annex 2 must also meet the threshold (Articles 2(3), 3(1)2, 3-2 and 7-4 of the Enforcement Decree of the Framework Act on Small and Medium Enterprises).',
  'kasl.legal.q6.sme.range.group':
    'Companies in a business group subject to disclosure under the Monopoly Regulation and Fair Trade Act are not SMEs (proviso to Article 2(1) of the Act).',
  'kasl.legal.q6.sme.range.grace':
    'An enterprise that stops being an SME because it grew is still treated as an SME for five years from the following year, except in cases such as a merger with a non-SME (Article 2(3) of the Framework Act on Small and Medium Enterprises, Article 9 of its Enforcement Decree).',
  'kasl.legal.q6.sme.range.period':
    'SME status applies for one year from the day three months after the end of the previous business year (Article 3-3(1) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises). Please check again every year after closing your accounts.',
  'kasl.legal.q6.sme.split.title':
    'Small and medium enterprises (Article 2(2) of the Framework Act on Small and Medium Enterprises, Article 8 of its Enforcement Decree)',
  'kasl.legal.q6.sme.split.small':
    'Small enterprise: an SME whose main industry average revenue is at or below the "small" threshold in the table below (Article 8(1) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises, Annex 3).',
  'kasl.legal.q6.sme.split.medium':
    'Medium enterprise: an SME that is not a small enterprise (Article 8(2) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises).',
  'kasl.legal.q6.sme.split.neither':
    'If you are not an SME, you are neither a small nor a medium enterprise. Then you are exempt from reporting only if your capital is 100 million won or less (Article 36-7(1)1(a) of the Enforcement Decree of the Network Act).',
  'kasl.legal.q6.sme.calc.title':
    'Calculating average revenue and total assets (Articles 4, 7 and 7-2 of the Enforcement Decree of the Framework Act on Small and Medium Enterprises)',
  'kasl.legal.q6.sme.calc.revenue':
    'Revenue: the revenue in the income statement prepared under generally accepted accounting practice, or operating income equivalent to revenue where the industry uses it (Article 7(1) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises).',
  'kasl.legal.q6.sme.calc.average':
    'Average revenue: if the previous three business years total 36 months, divide their total revenue by 3. If the business period is 12 to under 36 months, average the business years of 12 months; if you started, merged or split in the previous or current business year, convert to annual revenue (Article 7(2) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises).',
  'kasl.legal.q6.sme.calc.industry':
    'Main industry: if you run two or more industries, the one with the largest share of average revenue (Article 4(1) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises). Industries follow the Korean Standard Industrial Classification published under Article 22 of the Statistics Act (Note 1 to Annexes 1 and 3).',
  'kasl.legal.q6.sme.calc.assets':
    'Total assets: total assets in the statement of financial position at the end of the previous business year, or on the date of start-up, merger or split if that happened in the current business year (Article 7-2 of the Enforcement Decree of the Framework Act on Small and Medium Enterprises).',
  'kasl.legal.q6.sme.table.caption':
    'Average revenue thresholds by main industry (Annexes 1 and 3 of the Enforcement Decree of the Framework Act on Small and Medium Enterprises)',
  'kasl.legal.q6.sme.table.industry': 'Main industry (code)',
  'kasl.legal.q6.sme.table.sme': 'SME (Annex 1, at most)',
  'kasl.legal.q6.sme.table.small': 'Small enterprise (Annex 3, at most)',
  'kasl.legal.q6.sme.table.except': '{code} (excluding {except})',
  'kasl.legal.q6.sme.table.note':
    'Note 2 to Annex 1: the SME threshold for new seats for motor vehicles (C30393), railway vehicle seats (within C31202) and aircraft seats (within C31322) is 150 billion won. Note 2 to Annex 3: the small enterprise threshold for railway vehicle seats and aircraft seats is 12 billion won.',
  'kasl.legal.q6.sme.check.title': 'Where to check',
  'kasl.legal.q6.sme.check.body':
    'The Minister of SMEs and Startups may set out by public notice how SME status is confirmed and the details of the assessment (Articles 3-3(4) and 10(1) of the Enforcement Decree of the Framework Act on Small and Medium Enterprises). If your financial statements (income statement, statement of financial position) do not settle it, please ask the Ministry of SMEs and Startups, which is responsible for the Act.',
  'kasl.legal.q6.sme.nonprofit.title': 'What about nonprofit corporations and organizations?',
  'kasl.legal.q6.sme.nonprofit.scope':
    'Article 2(1)1 of the Framework Act on Small and Medium Enterprises covers "enterprises doing business for profit". Others that can be SMEs are social enterprises not mainly for profit, cooperatives and social cooperatives under the Framework Act on Cooperatives, consumer cooperatives and SME cooperatives that meet the size threshold (Article 3(1)1 of its Enforcement Decree) and whose largest shareholder is not a corporation with total assets of 500 billion won or more holding 30% or more (Article 2(1)2 to 5 of the Framework Act, Article 3(2) to (5) of its Enforcement Decree).',
  'kasl.legal.q6.sme.nonprofit.amended':
    'From 30 March 2027, village enterprises, self-sufficiency enterprises and medical corporations under the Medical Service Act that meet criteria set by Presidential Decree are added (Article 2(1)6 to 8 of the Framework Act on Small and Medium Enterprises, amended 29 September 2026). The version of its Enforcement Decree checked when this guidance was written (in force from 2 January 2026) does not yet set those criteria.',
  'kasl.legal.q6.sme.nonprofit.gap':
    'For other nonprofit corporations and organizations (incorporated associations, foundations, nonprofit civil organizations and so on), the law does not say how the capital, small enterprise and medium enterprise criteria in Article 36-7(1)1 of the Enforcement Decree of the Network Act apply. "Membership organizations" are not among the industries in Annexes 1 and 3 of the Enforcement Decree of the Framework Act on Small and Medium Enterprises either (they are excluded even from repair and other personal services). The site does not fill this gap for you. If you are an information and communications service provider (see "Why do we ask?"), read the legal text, choose between "Designate and report" and "Designate only", tell your developer, and keep a record of why you chose it.',
  'kasl.legal.q6.sme.industry.pulp': 'Pulp, paper and paper products',
  'kasl.legal.q6.sme.industry.primary-metal': 'Basic metals',
  'kasl.legal.q6.sme.industry.electrical': 'Electrical equipment',
  'kasl.legal.q6.sme.industry.apparel': 'Apparel, clothing accessories and fur',
  'kasl.legal.q6.sme.industry.leather': 'Leather, bags and footwear',
  'kasl.legal.q6.sme.industry.furniture': 'Furniture',
  'kasl.legal.q6.sme.industry.food': 'Food products',
  'kasl.legal.q6.sme.industry.chemical':
    'Chemicals and chemical products (excluding pharmaceuticals)',
  'kasl.legal.q6.sme.industry.rubber': 'Rubber and plastic products',
  'kasl.legal.q6.sme.industry.fabricated-metal':
    'Fabricated metal products (excluding machinery and furniture)',
  'kasl.legal.q6.sme.industry.machinery': 'Other machinery and equipment',
  'kasl.legal.q6.sme.industry.motor-vehicle': 'Motor vehicles and trailers',
  'kasl.legal.q6.sme.industry.other-transport': 'Other transport equipment',
  'kasl.legal.q6.sme.industry.construction': 'Construction',
  'kasl.legal.q6.sme.industry.wholesale-retail': 'Wholesale and retail trade',
  'kasl.legal.q6.sme.industry.agriculture': 'Agriculture, forestry and fishing',
  'kasl.legal.q6.sme.industry.mining': 'Mining and quarrying',
  'kasl.legal.q6.sme.industry.tobacco': 'Tobacco products',
  'kasl.legal.q6.sme.industry.textile': 'Textiles (excluding apparel)',
  'kasl.legal.q6.sme.industry.wood': 'Wood and wood products (excluding furniture)',
  'kasl.legal.q6.sme.industry.coke': 'Coke, briquettes and refined petroleum products',
  'kasl.legal.q6.sme.industry.electronics':
    'Electronic components, computers, audio-visual and communication equipment',
  'kasl.legal.q6.sme.industry.other-manufacturing': 'Other manufacturing',
  'kasl.legal.q6.sme.industry.utilities': 'Electricity, gas, steam and air conditioning supply',
  'kasl.legal.q6.sme.industry.water-supply': 'Water supply',
  'kasl.legal.q6.sme.industry.transport': 'Transportation and storage',
  'kasl.legal.q6.sme.industry.information': 'Information and communication',
  'kasl.legal.q6.sme.industry.beverage': 'Beverages',
  'kasl.legal.q6.sme.industry.printing': 'Printing and reproduction of recorded media',
  'kasl.legal.q6.sme.industry.pharmaceutical': 'Pharmaceuticals and medicinal chemicals',
  'kasl.legal.q6.sme.industry.non-metallic': 'Other non-metallic mineral products',
  'kasl.legal.q6.sme.industry.precision':
    'Medical, precision and optical instruments, watches and clocks',
  'kasl.legal.q6.sme.industry.sewage':
    'Sewage, waste management and materials recovery (excluding water supply)',
  'kasl.legal.q6.sme.industry.business-support':
    'Business facilities management and business support services (excluding rental)',
  'kasl.legal.q6.sme.industry.repair-machinery': 'Repair of industrial machinery and equipment',
  'kasl.legal.q6.sme.industry.professional': 'Professional, scientific and technical services',
  'kasl.legal.q6.sme.industry.health-welfare': 'Human health and social work',
  'kasl.legal.q6.sme.industry.arts': 'Arts, sports and recreation',
  'kasl.legal.q6.sme.industry.personal-service':
    'Repair and other personal services (excluding membership organizations)',
  'kasl.legal.q6.sme.industry.accommodation': 'Accommodation and food services',
  'kasl.legal.q6.sme.industry.finance': 'Financial and insurance activities',
  'kasl.legal.q6.sme.industry.real-estate': 'Real estate',
  'kasl.legal.q6.sme.industry.rental': 'Rental and leasing (excluding real estate)',
  'kasl.legal.q6.sme.industry.education': 'Education',
  'kasl.legal.q6.sme.amount.15': '1.5 billion won',
  'kasl.legal.q6.sme.amount.30': '3 billion won',
  'kasl.legal.q6.sme.amount.40': '4 billion won',
  'kasl.legal.q6.sme.amount.50': '5 billion won',
  'kasl.legal.q6.sme.amount.60': '6 billion won',
  'kasl.legal.q6.sme.amount.80': '8 billion won',
  'kasl.legal.q6.sme.amount.100': '10 billion won',
  'kasl.legal.q6.sme.amount.120': '12 billion won',
  'kasl.legal.q6.sme.amount.140': '14 billion won',
  'kasl.legal.q6.sme.amount.400': '40 billion won',
  'kasl.legal.q6.sme.amount.600': '60 billion won',
  'kasl.legal.q6.sme.amount.800': '80 billion won',
  'kasl.legal.q6.sme.amount.1000': '100 billion won',
  'kasl.legal.q6.sme.amount.1200': '120 billion won',
  'kasl.legal.q6.sme.amount.1500': '150 billion won',
  'kasl.legal.q6.sme.amount.1800': '180 billion won',
  'kasl.legal.ciso.report': 'Designate and report',
  'kasl.legal.ciso.designate': 'Designate only (exempt from reporting)',
  'kasl.legal.ciso.not-provider': 'Not an information and communications service provider',
  'kasl.legal.answer.yes': 'Yes',
  'kasl.legal.answer.no': 'No',
  'kasl.legal.applied.title': 'What applies with the current answers',
  'kasl.legal.applied.commercial':
    'Security incident reports (Article 48-3 of the Information and Communications Network Act, within 24 hours) and temporary measures (Article 44-2) are shown as legal duties of this organization.',
  'kasl.legal.applied.noncommercial':
    'Security incident reports and temporary measures may not be legal duties for this organization, but the same procedures are followed to prevent harm.',
  'kasl.legal.applied.childProtection':
    'When a child sexual exploitation report is opened on the report screen, a notice says that it must also be reported to investigative agencies under Article 34(2) of the Act on the Protection of Children and Youth.',
  'kasl.legal.applied.sensitive':
    'Separate consent to the processing of sensitive information is collected from people who sign up. To withdraw this consent, a member has to leave. If personal information is leaked, it must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency even if only one person is affected.',
  'kasl.legal.applied.notSensitive':
    'A personal information breach must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency when 1,000 or more people are affected or when it results from unauthorized external access. A breach of sensitive or unique identifying information must be reported even if only one person is affected.',
  'kasl.legal.place.link':
    'e-Civil Service Center of the Ministry of Science and ICT (emsit.go.kr)',
  'kasl.legal.place.ciso':
    'Sign in to the e-Civil Service Center of the Ministry of Science and ICT (in Korean) and use "정보보호 최고책임자 지정 신고". You can also report by mail, fax or in person to the regional radio management office for your area.',
  'kasl.legal.place.telecom':
    'Report under "부가통신사업 신고" on the e-Civil Service Center of the Ministry of Science and ICT (in Korean). You can also report by mail or in person to the regional radio management office for your area.',
  'kasl.legal.applied.telecomReport':
    'If your capital is more than KRW 100 million and you have not reported the value-added telecommunications business yet, you must report it (Article 22(1) of the Telecommunications Business Act).',
  'kasl.legal.applied.telecom':
    'The privacy policy draft states that visitor access records are kept for 3 months (93 days) under the Protection of Communications Secrets Act. You can ask the Korea Communications Standards Commission to review reports of illegally filmed material that are hard to judge.',
  'kasl.legal.applied.noTelecom':
    'The privacy policy draft states that visitor access records are kept as long as needed to find the cause of security incidents and deal with misuse, together with the number of days chosen when the site was created. Reports of illegally filmed material are checked and handled by an administrator without requesting a review.',
  'kasl.legal.applied.damageGuarantee':
    'You must join insurance or mutual aid or set aside a reserve to pay damages for personal information leaks and similar incidents (Article 39-7 of the Personal Information Protection Act). Record whether this is done under "Records of duties done" on this screen and check again every year.',
  'kasl.legal.applied.noDamageGuarantee':
    'You answered that the liability guarantee (insurance, mutual aid or a reserve) does not apply. Check again if your revenue or the number of data subjects grows.',
  'kasl.legal.applied.ciso':
    'You must designate a chief information security officer and report them to the Minister of Science and ICT within six months of the date the duty arises (Article 45-3 of the Information and Communications Network Act, Article 36-8 of the Enforcement Decree). The CISO oversees the duties listed under question 6 (including reporting to the board) and an information security committee must meet at least once a year (Article 45-4, Articles 36-10 and 36-11 of the Enforcement Decree). Record whether this is done under "Records of duties done" on this screen.',
  'kasl.legal.applied.cisoDesignate':
    'You must designate a chief information security officer but need not report them. If none is reported, the owner or representative is deemed to be the CISO (Article 36-7(3) of the Enforcement Decree of the Network Act).',
  'kasl.legal.applied.preventive':
    'As a preventive measure operator, records of reports of illegally filmed material are kept for at least 3 years (records of other reports are kept for the configured period), the notice about illegally filmed material on the comment form stays on, and the processing period of a formal report is extended only once. Search restrictions, video filtering and the prevention plan are provided separately by the organization (Articles 3, 6 and 7 of the Standards for Technical and Administrative Measures to Prevent the Distribution of Illegally Filmed Material).',
  'kasl.legal.applied.noPreventive':
    'The app does not check the duties of preventive measure operators (such as keeping records of reports of illegally filmed material for 3 years). Check again if revenue or users grow.',
  'kasl.legal.applied.noCiso':
    'You answered that you are not an information and communications service provider, so designating and reporting a CISO is not shown.',
  'kasl.legal.duty.damageGuarantee':
    'Is the liability guarantee (insurance, mutual aid or a reserve) in place?',
  'kasl.legal.duty.damageGuarantee.help':
    'With revenue of 1 billion won or more in the previous year and personal information of a daily average of 10,000 or more people stored over the last three months, join insurance or mutual aid or set aside a reserve.',
  'kasl.legal.duty.damageGuarantee.help.more':
    'An answer is needed when the liability guarantee applies according to the legal profile. Minimum coverage is set by Annex 1-4 of the Enforcement Decree of the Personal Information Protection Act. Coverage can lapse and size can change, so an alert appears one year after "Done" is recorded; check and record again then.',
  'kasl.legal.duty.damageGuarantee.help.basis.article': 'Article 39-7 (1)',
  'kasl.legal.duty.damageGuarantee.help.basis.summary':
    'A controller meeting the Presidential Decree criteria on revenue and data volume (Article 48-7 of the Enforcement Decree of the same Act: revenue of 1 billion won or more and a daily average of 10,000 or more people over three months) must join insurance or mutual aid or set aside a reserve to pay damages.',
  'kasl.legal.duty.damageGuarantee.DONE': 'Done',
  'kasl.legal.duty.damageGuarantee.DONE.help':
    'Insurance or mutual aid is in place, or a reserve is set aside, at or above the minimum amount.',
  'kasl.legal.duty.damageGuarantee.NOT_YET': 'Not yet',
  'kasl.legal.duty.damageGuarantee.NOT_YET.help':
    'A review alert appears until it is done. If you decided it does not apply, choose this and follow the guidance below.',
  'kasl.legal.duty.damageGuarantee.required': 'Choose whether the liability guarantee is in place.',
  'kasl.legal.duty.ciso': 'Have you designated and reported a chief information security officer?',
  'kasl.legal.duty.ciso.help':
    'An information and communications service provider designates a CISO and reports them to the Minister of Science and ICT within six months of the date the duty arises.',
  'kasl.legal.duty.ciso.help.more':
    'An answer is needed when designating and reporting a CISO applies according to the legal profile. The deadline is set by Article 36-8 of the Enforcement Decree of the same Act. An alert appears if nothing is recorded or the answer is "Not yet". Failing to designate or report can lead to a fine of up to 30 million won (Article 76 (2) item 6-2 of the Act).',
  'kasl.legal.duty.ciso.help.basis.article': 'Article 45-3 (1)',
  'kasl.legal.duty.ciso.help.basis.summary':
    'An information and communications service provider must designate an executive meeting the Presidential Decree criteria as CISO and report them to the Minister of Science and ICT; providers meeting the asset or revenue criteria may skip the report.',
  'kasl.legal.duty.ciso.DONE': 'Designated and reported',
  'kasl.legal.duty.ciso.DONE.help': 'A CISO has been designated and the report has been filed.',
  'kasl.legal.duty.ciso.NOT_YET': 'Not yet',
  'kasl.legal.duty.ciso.NOT_YET.help':
    'A review alert appears until it is done. If you decided it does not apply, choose this and follow the guidance below.',
  'kasl.legal.duty.ciso.required': 'Choose whether a CISO has been designated and reported.',
  'kasl.legal.duty.notTarget.title': 'If you decided this does not apply',
  'kasl.legal.duty.notTarget.after':
    'Once the site is redeployed, this question is no longer asked and the review alert goes away. Until then, record "Not yet".',
  'kasl.legal.duty.damageGuarantee.notTarget.check':
    'On this screen, check the two conditions in question 5 again (revenue of 1 billion won or more last year, and 10,000 or more people a day on average over the last 3 months).',
  'kasl.legal.duty.damageGuarantee.notTarget.record':
    "Keep the grounds for deciding it does not apply (last year's revenue, average number of data subjects a day) in your organization's documents.",
  'kasl.legal.duty.damageGuarantee.notTarget.request':
    'The answers are set in the system settings and cannot be changed on the admin screens. Ask the site developer to change the answer to question 5 to "Exempt" or "Below the threshold" and redeploy the site.',
  'kasl.legal.duty.ciso.notTarget.check':
    'On this screen, check question 6 again: whether you are an information and communications service provider, and the exemption criteria for reporting.',
  'kasl.legal.duty.ciso.notTarget.record':
    "Keep the grounds for deciding it does not apply (whether you operate for profit, capital, company size) in your organization's documents.",
  'kasl.legal.duty.ciso.notTarget.request':
    'The answers are set in the system settings and cannot be changed on the admin screens. Ask the site developer to change the answer to question 6 to "Designate only (exempt from reporting)" or "Not an information and communications service provider" and redeploy the site.',
  'kasl.legal.scale.title': 'Duties that come with a larger scale',
  'kasl.legal.scale.lead':
    'If your organization meets a criterion below, it must do the work itself. Except for the notice of use and provision, this site has no screen that records this work, so keep a record in your own documents of when you began to qualify and what you did. Check again here once a year.',
  'kasl.legal.scale.dpo.title': 'Designating and reporting the privacy officer',
  'kasl.legal.scale.dpo.body':
    'This applies to organizations with annual revenue over 180 billion won that process sensitive or unique identifying information of 50,000 or more people or personal information of 1 million or more people, universities with 20,000 or more students, and tertiary general hospitals. Report the designation, change or removal of the privacy officer to the Personal Information Protection Commission within six months, under "CPO 신고" on the Personal Information Portal (in Korean).',
  'kasl.legal.scale.dpo.place.link': 'Personal Information Portal (privacy.go.kr)',
  'kasl.legal.scale.dpo.body.more':
    'Schools and medical institutions are excluded from the revenue criterion, and university enrollment, including graduate students, is counted at the end of the previous year. A corporation needs a board resolution to designate, change or remove the privacy officer. The privacy officer must have at least four years of combined privacy, information security and IT experience, including at least two years in privacy. The report is due within six months of the event; for unavoidable reasons, such as difficulty convening the board, an extension of up to one year can be requested. The scope, qualifications and deadline are set by Article 32 (3) and (4) of the Enforcement Decree of the Personal Information Protection Act and its Annex 1.',
  'kasl.legal.scale.dpo.body.basis.article': 'Article 31 (3)',
  'kasl.legal.scale.dpo.body.basis.summary':
    'A controller meeting the Presidential Decree criteria on revenue and data volume must obtain a board resolution (for corporations) when designating, changing or removing the privacy officer and report it to the Personal Information Protection Commission.',
  'kasl.legal.scale.transfer.title': 'Requests to transmit personal information',
  'kasl.legal.scale.transfer.body':
    "Organizations with average revenue over 180 billion won that process sensitive or unique identifying information of 50,000 or more people or personal information of 1 million or more people (from 20 February 2027), and designated organizations in health care, telecommunications and energy, must follow data subjects' requests to transmit their personal information. From 30 December 2027 this also covers universities with 20,000 or more enrolled students, and providers of online job information designated by notice of the Personal Information Protection Commission.",
  'kasl.legal.scale.transfer.body.more':
    'The number of data subjects is the daily average over the last three months of the previous year. Schools and medical institutions are excluded from the revenue criterion. The number of university students includes graduate students and is counted as of 1 April of the previous year. Data subjects can ask for their personal information to be sent to themselves or to another organization. This site has no such feature, so if your organization qualifies, tell your developer so it can be built separately. The scope is set by Article 42-2 of the Enforcement Decree of the Personal Information Protection Act.',
  'kasl.legal.scale.transfer.body.basis.article': 'Article 35-2 (1)',
  'kasl.legal.scale.transfer.body.basis.summary':
    'A data subject may ask a controller meeting the Presidential Decree criteria on processing capacity to transmit to them their own personal information processed on the basis of consent, a contract and similar grounds.',
  'kasl.legal.scale.youth.title': 'Designating a youth protection officer',
  'kasl.legal.scale.youth.body':
    'This applies to organizations that provide or broker media harmful to youth and either had a daily average of 100,000 or more users over the last three months of the previous year or had 1 billion won or more in information and communications service revenue in the previous year. Designate a youth protection officer by the end of April every year.',
  'kasl.legal.scale.youth.body.more':
    'The youth protection officer is designated from among executives or heads of the department in charge of youth protection, and is responsible for blocking and managing information harmful to youth and for planning youth protection. The scope and deadline are set by Articles 25 and 27 of the Enforcement Decree of the Network Act.',
  'kasl.legal.scale.youth.body.basis.article': 'Article 42-3 (1)',
  'kasl.legal.scale.youth.body.basis.summary':
    'An information and communications service provider meeting the Presidential Decree criteria on daily average users and revenue must designate a youth protection officer to protect youth from information harmful to them on information networks.',
  'kasl.legal.scale.isms.title': 'Information security management system (ISMS) certification',
  'kasl.legal.scale.isms.body':
    'Organizations with 10 billion won or more in information and communications service revenue in the previous year, a daily average of 1 million or more users in the previous year, or tertiary general hospitals and universities with 10,000 or more students whose revenue or income in the previous year was 150 billion won or more must obtain ISMS certification.',
  'kasl.legal.scale.isms.body.more':
    'University enrollment is counted as of 31 December of the previous year. Financial companies are excluded from the revenue and user criteria. The scope is set by Article 49 (2) of the Enforcement Decree of the Network Act.',
  'kasl.legal.scale.isms.body.basis.article': 'Article 47 (2)',
  'kasl.legal.scale.isms.body.basis.summary':
    'A provider whose revenue or income in the previous year is 150 billion won or more, whose information and communications service revenue is 10 billion won or more, or whose daily average users in the previous year are 1 million or more, and who meets the Presidential Decree criteria, must obtain ISMS certification.',
  'kasl.legal.scale.networkBlock.title':
    'Blocking the internet on computers that handle personal information',
  'kasl.legal.scale.networkBlock.body':
    'This applies to organizations that stored and managed the personal information of a daily average of 1 million or more users over the last three months of the previous year. Block the internet on the computers of people who can set access rights for administrators or who can download or destroy personal information. If the site runs in the cloud, block all internet access other than to that service.',
  'kasl.legal.scale.networkBlock.body.more':
    'This site can limit the IP addresses administrators connect from, but it cannot block the internet on their computers, so your organization must block it on those computers or on your internal network. The computer of a person who can only download or destroy personal information may be left unblocked if the risk analysis set out in your internal management plan finds the risk to be markedly low, or if you have applied measures that reduce it. This exception does not cover computers of people who can download or destroy sensitive information or personal information that must be encrypted, such as passwords, resident registration numbers and account numbers (Article 7 (1) and (2) of the same standards).',
  'kasl.legal.scale.networkBlock.body.basis.article': 'Article 6-2',
  'kasl.legal.scale.networkBlock.body.basis.summary':
    'A controller that stores and manages the personal information of a daily average of 1 million or more users over the last three months of the previous year must block the internet on the computers of personnel who can set access rights or can download or destroy personal information.',
  'kasl.legal.scale.termsNotice.title':
    'Businesses that must tell users directly when terms change',
  'kasl.legal.scale.termsNotice.body':
    'Regardless of scale, this applies to financial companies and electronic financial business operators (such as prepaid credit accepted by other businesses, or simple payment services). When you change the terms for electronic financial transactions, post the change and tell your users one month before it takes effect, even if the change is not unfavorable to them.',
  'kasl.legal.scale.termsNotice.body.more':
    'This site announces changes on the terms of use page but does not email members about them. If this applies to you, set the effective date at least one month ahead and ask the site developer to build a way to tell users and to record that they were told. Also tell users that they can end the contract up to the business day before the effective date. In other industries, the governing law, license conditions or standard terms may also require direct notice, so check them.',
  'kasl.legal.scale.termsNotice.body.basis.article': 'Article 24 (3) and (4)',
  'kasl.legal.scale.termsNotice.body.basis.summary':
    'A financial company or electronic financial business operator that changes its terms must post the change and tell users one month before the effective date, and users may end the contract up to the business day before that date.',
  'kasl.legal.duty.title': 'Records of duties done',
  'kasl.legal.duty.lead':
    'Record here whether your organization has done the duties the answers above say apply to it. Each save adds a record, and records cannot be changed or deleted.',
  'kasl.legal.duty.save.damageGuarantee': 'Save the liability guarantee record',
  'kasl.legal.duty.save.ciso': 'Save the CISO record',
  'kasl.legal.duty.saved': 'Recorded as "{answer}" at {time}.',
  'kasl.legal.duty.last': 'Last record: {date} "{status}" ({name})',
  'kasl.legal.duty.last.none': 'No records kept.',
  'kasl.legal.duty.failed': 'The records of duties done could not be loaded.',
  'kasl.legal.scale.usageNotice.title':
    'Duty to tell data subjects how personal information was used and provided',
  'kasl.legal.scale.usageNotice.body':
    'It applies to organizations that, on a daily average from October to December last year, handled sensitive or unique identifying information of 50,000 or more people, or personal information of 1,000,000 or more people. They tell the data subjects at least once a year how their personal information was used and to whom it was provided.',
  'kasl.legal.scale.usageNotice.body.more':
    'Choose every year on the notice of use and provision screen whether your organization is covered, and record the notices there.',
  'kasl.legal.scale.usageNotice.body.basis.article': 'Article 15-3 (1)',
  'kasl.legal.scale.usageNotice.body.basis.summary':
    'The duty to notify use and provision applies to controllers that, by the daily average over the last three months of the previous year, process sensitive or unique identifying information of 50,000 or more people or personal information of 1,000,000 or more people.',
  'kasl.legal.scale.usageNotice.link': 'Go to the notice of use and provision',
  'kasl.legal.sales.title': 'Selling goods or paid services',
  'kasl.legal.sales.lead':
    'What this site sells, as recorded by the developer in the site configuration. If it differs from what you actually sell, tell the developer.',
  'kasl.legal.sales.kinds': 'What is sold',
  'kasl.legal.sales.buyers': 'Who can order',
  'kasl.legal.sales.recurring': 'Recurring payments',
  'kasl.legal.sales.kind.goods': 'Goods that are delivered',
  'kasl.legal.sales.kind.digital': 'Digital content',
  'kasl.legal.sales.kind.service': 'Services and passes',
  'kasl.legal.sales.kind.none': 'None',
  'kasl.legal.sales.members': 'Only members can order',
  'kasl.legal.sales.anyone': 'People without an account can also order',
  'kasl.legal.sales.recurring.none': 'None',
  'kasl.legal.sales.recurring.prorated-refund':
    'Yes: after cancelling, use ends at once and the unused part is refunded',
  'kasl.legal.sales.recurring.period-end-or-refund':
    'Yes: after cancelling, use continues until the paid period ends without a refund or, if the buyer prefers, ends at once and the unused part is refunded',
  'kasl.legal.sales.nonprofit':
    'The Act on the Consumer Protection in Electronic Commerce also applies to a nonprofit that sells as a business (Article 2, subparagraph 3). If you earn from sales you may be an information and communications service provider (Network Act Article 2(1)3), so check the answers to questions 4 and 6 below again and tell the developer if they are wrong.',
  'kasl.accessibilityMark.title': 'Web accessibility mark',
  'kasl.accessibilityMark.description':
    'If the site is certified for web accessibility, enter the mark and the certificate details issued by the certifier. The mark appears in the same place in the footer of every public page in the site’s default language and is removed automatically after the expiry date. Pages in other languages count as separate sites that need their own certification, so the mark does not appear there.',
  'kasl.accessibilityMark.law.title.short': 'Use of the mark',
  'kasl.accessibilityMark.law.title': 'Only certified sites may show the mark',
  'kasl.accessibilityMark.law.body':
    'Showing the certification mark or a similar sign without certification is subject to a fine, and not following the display rules can lead to cancellation. For this reason the site does not come with the mark image. After you receive the certificate, upload the mark file issued by the certifier here.',
  'kasl.accessibilityMark.law.body.basis.article': 'Article 22 (3)',
  'kasl.accessibilityMark.law.body.basis.summary':
    'Anyone without accessibility quality certification must not display the certification or a similar sign, or advertise as certified.',
  'kasl.accessibilityMark.law.body.more':
    'A violation is subject to a fine of up to 5 million won (Digital Inclusion Act, Article 37 (2) item 3). If a certified party does not follow the display or advertising rules, the certifier may cancel the certification (Article 22 (4) item 2 of the same Act).',
  'kasl.accessibilityMark.current.title': 'Current certification',
  'kasl.accessibilityMark.current.none':
    'No certification is registered. The public site shows no mark.',
  'kasl.accessibilityMark.current.alt': 'Text alternative on the public site',
  'kasl.accessibilityMark.current.updated': 'Last edited by',
  'kasl.accessibilityMark.current.updatedValue': '{name}, {at}',
  'kasl.accessibilityMark.status.label': 'Status',
  'kasl.accessibilityMark.status.notStarted': 'Not started',
  'kasl.accessibilityMark.status.shown': 'Shown',
  'kasl.accessibilityMark.status.expiring': 'Expiring soon',
  'kasl.accessibilityMark.status.expired': 'Expired',
  'kasl.accessibilityMark.status.notStarted.text':
    'The mark appears on the public site from the certification date ({date}).',
  'kasl.accessibilityMark.status.shown.text':
    'The mark is shown on the public site. It expires on {date} ({days} days left). From {alert} days before expiry, the admin dashboard and the operations alert email remind you to renew it.',
  'kasl.accessibilityMark.status.expiring.text':
    'Expires on {date} ({days} days left). Please renew the certification: a renewal must be requested from the certifier before the expiry date. After renewal, update the dates and the mark from the new certificate.',
  'kasl.accessibilityMark.status.expired.text':
    'Expired on {date}; the mark was removed from the public site and the mark file is no longer public (it is still shown on this screen). If you renewed, update it with the new mark from the certifier and the dates on the new certificate; if you will not renew, delete the details.',
  'kasl.accessibilityMark.form.create': 'Enter certification details',
  'kasl.accessibilityMark.form.edit': 'Edit certification details',
  'kasl.accessibilityMark.form.guide':
    'The bottom of the mark shows the certifier and the validity period (for example 한국정보접근성인증평가원 2026.12.04~2027.12.03). Enter them below exactly as they appear on the mark. Because the validity period is part of the mark, an old mark cannot be reused: when you renew, get the new mark from the certifier and upload it.',
  'kasl.accessibilityMark.field.image': 'Mark file',
  'kasl.accessibilityMark.field.image.help':
    'Upload the mark file (PNG or JPEG) exactly as issued by the certifier. The design is set by law, so do not change its colors or text or redraw it. The text alternative is generated from the certifier and expiry date below. Replacing the mark or deleting the details deletes the previous mark file.',
  'kasl.accessibilityMark.field.image.help.basis.article': 'Article 23 (1)',
  'kasl.accessibilityMark.field.image.help.basis.summary':
    'The certification must be displayed using the design drawn up according to Annex 3.',
  'kasl.accessibilityMark.field.certifier': 'Certifier',
  'kasl.accessibilityMark.field.certifier.help':
    'Exactly as written on the mark (e.g. 한국정보접근성인증평가원).',
  'kasl.accessibilityMark.field.certifier.help.more':
    'The mark must name its certifier, so it is shown as written next to the mark and in its text alternative.',
  'kasl.accessibilityMark.field.certifier.basis.article': 'Article 23 (1), Annex 3 item 3',
  'kasl.accessibilityMark.field.certifier.basis.summary':
    'The accessibility certification must be shown with the design in Annex 3, and the design must clearly show the certifier and the validity period.',
  'kasl.accessibilityMark.field.certifiedOn': 'Certification date',
  'kasl.accessibilityMark.field.certifiedOn.help':
    'The certification date on the certificate (start of validity). Entering it fills the expiry date with the day before one year later.',
  'kasl.accessibilityMark.field.certifiedOn.help.more':
    'The mark appears on the public site from this date and the validity period is written next to it.',
  'kasl.accessibilityMark.field.expiresOn': 'Expiry date',
  'kasl.accessibilityMark.field.expiresOn.help':
    'The expiry date on the certificate. It cannot be more than one year after the certification date; if the filled date differs from the certificate, use the certificate.',
  'kasl.accessibilityMark.field.expiresOn.help.more':
    'After this date the mark is removed automatically and the mark file is no longer public. Renewal reminders appear on the dashboard and in operations emails from {days} days before.',
  'kasl.accessibilityMark.field.expiresOn.help.basis.article': 'Article 21',
  'kasl.accessibilityMark.field.expiresOn.help.basis.summary':
    'Accessibility quality certification is valid for one year from the date of certification.',
  'kasl.accessibilityMark.field.scope': 'Scope',
  'kasl.accessibilityMark.field.scope.help':
    'What was certified (for example https://www.example.or.kr, whole Korean site).',
  'kasl.accessibilityMark.field.scope.help.more':
    'Certification is per site, and each language site is certified separately. Promotion must state the scope and validity, so it is written next to the mark.',
  'kasl.accessibilityMark.field.scope.help.basis.article': 'Article 23 (2)',
  'kasl.accessibilityMark.field.scope.help.basis.summary':
    'Anyone promoting an accessibility quality certification must state its scope and validity period.',
  'kasl.accessibilityMark.error.image': 'Upload the mark file issued by the certifier.',
  'kasl.accessibilityMark.error.certifier': 'Enter the certifier.',
  'kasl.accessibilityMark.error.scope': 'Enter the scope.',
  'kasl.accessibilityMark.error.dateRequired': 'Enter a date.',
  'kasl.accessibilityMark.error.order': 'The expiry date must be after the certification date.',
  'kasl.accessibilityMark.error.tooLong':
    'Certification is valid for one year. The expiry date cannot be more than one year after the certification date. Check the dates on the certificate.',
  'kasl.accessibilityMark.save': 'Save',
  'kasl.accessibilityMark.delete': 'Delete certification details',
  'kasl.accessibilityMark.delete.body':
    'Deleting the details and the mark file removes the mark from the public site right away. Delete them when the certification was cancelled or will not be renewed.',
  'kasl.accessibilityMark.deleted': 'The certification details were deleted.',
};
