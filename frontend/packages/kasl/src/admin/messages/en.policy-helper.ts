import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koPolicyHelper } from './ko.policy-helper.ts';

export const enPolicyHelper: Dictionary<typeof koPolicyHelper> = {
  'kasl.policy.questions.preview.title': 'Preview: {label}',
  'kasl.policy.questions.preview.fixedCount': 'Sentences always in this item ({count} paragraphs)',
  'kasl.policy.questions.preview.answer': 'Sentences made from this answer',
  'kasl.policy.questions.preview.unanswered': '[작성 필요: {label}]',
  'kasl.policy.questions.preview.missing': '{count} field(s) not decided yet:',
  'kasl.policy.questions.progress': '{count} of {total} answered',
  'kasl.policy.questions.option.other': 'Other (enter it)',
  'kasl.policy.questions.otherText': '{label}: other',
  'kasl.policy.questions.select.none': 'Not chosen',
  'kasl.policy.questions.trustee.empty':
    'There is no company to choose. First write the companies you entrusted work to in the trustees question.',
  'kasl.policy.questions.trustee.staleOption': '{name} (not in the trustee list)',
  'kasl.policy.questions.trustee.staleError':
    'This company is not in the trustee list. If its name changed or it was removed from the list, choose again.',
  // 수탁자는 없다고, 홈페이지 운영은 맡겼다고 답했을 때의 경고
  'kasl.policy.questions.agencyMismatch.title':
    'The answers about trustees and site operation conflict',
  'kasl.policy.questions.agencyMismatch.body':
    'You answered that there are no trustees and that site operation is outsourced. If left as is, the operator is missing from the entrustment section of the privacy policy, while the internal plan says a trustee operates the site.',
  'kasl.policy.questions.agencyMismatch.outsourced':
    'If operation is outsourced, enter the name of the operator and its work in the question about trustees.',
  'kasl.policy.questions.agencyMismatch.outsourced.link': 'Go to the question about trustees',
  'kasl.policy.questions.agencyMismatch.child.body':
    "You answered that no work is entrusted and that site operation is outsourced. If left as is, the work of the operator is missing from the children's notice, while the internal plan says a trustee operates the site.",
  'kasl.policy.questions.agencyMismatch.child.outsourced':
    'If operation is outsourced, write the entrusted work in plain words in the question about where work is entrusted.',
  'kasl.policy.questions.agencyMismatch.child.outsourced.link':
    'Go to the question about where work is entrusted',
  'kasl.policy.questions.agencyMismatch.own':
    'If it is not outsourced, change the answer about site operation to say so.',
  'kasl.policy.questions.agencyMismatch.own.link': 'Go to the question about site operation',
  'kasl.policy.questions.rows.row': '{label} #{number}',
  'kasl.policy.questions.rows.add': 'Add {label}',
  'kasl.policy.questions.rows.named': '{row} ({name})',
  'kasl.policy.questions.rows.number': 'No.',
  'kasl.policy.questions.rows.status': 'Status',
  'kasl.policy.questions.rows.complete': 'Complete',
  'kasl.policy.questions.rows.toWrite': 'Fields to fill in',
  'kasl.policy.questions.rows.toFix': 'Fields to correct',
  'kasl.policy.questions.rows.blankCell': 'Not entered',
  'kasl.policy.questions.rows.empty': 'Nothing has been added yet.',
  'kasl.policy.questions.rows.emptyRequired':
    'Nothing has been added yet. Please add at least one entry.',
  'kasl.policy.questions.rows.edit': 'Edit',
  'kasl.policy.questions.rows.editOf': 'Edit {row}',
  'kasl.policy.questions.rows.remove': 'Remove',
  'kasl.policy.questions.rows.removeOf': 'Remove {row}',
  'kasl.policy.questions.rows.dialog':
    'What you enter goes into the table first and is saved together with the answers on this page. You can leave required fields you do not know yet blank and fill them in later. The table marks required fields left blank.',
  'kasl.policy.questions.rows.submitAdd': 'Add to table',
  'kasl.policy.questions.rows.submitEdit': 'Update table',
  'kasl.policy.questions.rows.allBlank':
    'Nothing has been entered. Please fill in at least one field.',
  'kasl.policy.questions.rows.added': 'Added to the table: {row}',
  'kasl.policy.questions.rows.edited': 'Updated in the table: {row}',
  'kasl.policy.questions.rows.removed': 'Removed from the table: {row}',
  // 칸으로 나누지 않은 질문(근거 고르기, 수탁자인지, AI 학습 활용)의 선택지 안내
  'kasl.policy.questions.q.identity-basis.o.contract':
    'When the service requires identity verification (contract, item 4)',
  'kasl.policy.questions.q.identity-basis.o.contract.help':
    'Choose this when a service is only for verified members and you need the verification to provide it.',
  'kasl.policy.questions.q.identity-basis.o.law': 'When the law requires it (legal duty, item 2)',
  'kasl.policy.questions.q.identity-basis.o.law.help':
    'Choose this when the law requires a check such as an age check. The integrated guide of the Personal Information Protection Commission has a similar example.',
  'kasl.policy.questions.q.identity-basis.o.legitimate-interest':
    'To prevent misuse (legitimate interests, item 6)',
  'kasl.policy.questions.q.identity-basis.o.legitimate-interest.help':
    'Choose this when you verify to prevent abuse such as one person signing up many times. The Personal Information Protection Commission’s integrated guide has a similar example.',
  'kasl.policy.questions.q.identity-basis.o.consent':
    'When members consent to it (consent, item 1)',
  'kasl.policy.questions.q.identity-basis.o.consent.help':
    'Choose this only if members decide whether to verify and your site gets separate consent when they do. The default verification screen does not ask for consent.',
  'kasl.policy.questions.q.identity-basis.o.vital-interest':
    'When life, body or property is in urgent danger (vital interests, item 5)',
  'kasl.policy.questions.q.identity-basis.o.vital-interest.help':
    'This is rare for running a website.',
  'kasl.policy.questions.q.identity-basis.o.public-safety':
    'In an epidemic or disaster emergency (public safety, item 7)',
  'kasl.policy.questions.q.identity-basis.o.public-safety.help':
    'This is rare for running a website.',
  'kasl.policy.questions.q.invite-basis.o.legitimate-interest':
    'When inviting people you already have a relationship with (legitimate interests, item 6)',
  'kasl.policy.questions.q.invite-basis.o.legitimate-interest.help':
    'Choose this when you invite people you already have a relationship with, such as staff or members of the organization.',
  'kasl.policy.questions.q.invite-basis.o.contract':
    'When the person asked to join first (contract, item 4)',
  'kasl.policy.questions.q.invite-basis.o.contract.help':
    'Choose this when the person asked to sign up first.',
  'kasl.policy.questions.q.invite-basis.o.consent':
    'When inviting to promote joining (consent, item 1)',
  'kasl.policy.questions.q.invite-basis.o.consent.help':
    'Choose this when you invite people to promote or solicit membership. The invitation screen does not ask for consent, so you must get it when you collect the email.',
  'kasl.policy.questions.q.invite-basis.o.law':
    'When the law requires accepting them as members (legal duty, item 2)',
  'kasl.policy.questions.q.invite-basis.o.law.help':
    'Choose this when the law requires you to accept that person as a member. This is rare.',
  'kasl.policy.questions.q.invite-basis.o.vital-interest':
    'When life, body or property is in urgent danger (vital interests, item 5)',
  'kasl.policy.questions.q.invite-basis.o.vital-interest.help':
    'This is rare for running a website.',
  'kasl.policy.questions.q.invite-basis.o.public-safety':
    'In an epidemic or disaster emergency (public safety, item 7)',
  'kasl.policy.questions.q.invite-basis.o.public-safety.help':
    'This is rare for running a website.',
  'kasl.policy.questions.q.identity-trustee.o.trustee.help':
    'Choose this when you regard identity verification as entrusted to the company. The example in the privacy policy guidelines also states it as entrusted work.',
  'kasl.policy.questions.q.identity-trustee.o.not-trustee.help':
    'Choose this when the contract says the company processes the data itself as an identity verification agency.',
  'kasl.policy.questions.q.payment-agent-trustee.o.trustee.help':
    'Choose this when the contract or the agency’s notice says that payment processing is entrusted to it.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-trustee.help':
    'Choose this when the contract or the agency’s notice says that it processes payment data on its own responsibility. The privacy policy then does not list the payment agency as a trustee and says that what buyers enter on the payment screen follows the agency’s own privacy policy.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-used.help':
    'Choose this when payments do not go through a payment agency, for example direct bank transfers. The privacy policy then does not list a payment agency as a trustee.',
  'kasl.policy.questions.q.trustees.o.rows.help':
    'For example, a cloud server, database or backup storage with member data, an email or text sender, or a maintenance company. If the server or storage is abroad, also answer the questions about personal information sent abroad in the privacy policy.',
  'kasl.policy.questions.q.trustees.o.none.help':
    'Choose this when no company handles personal information: you run your own server, or a company only provides space and cannot access the data.',
  'kasl.policy.questions.q.ai-training-role.o.entrustment.help':
    'The privacy policy lists the AI company as a trustee in the entrustment section.',
  'kasl.policy.questions.q.ai-training-role.o.third-party.help':
    'The privacy policy lists the AI company as a recipient in the section on provision to third parties, with the legal basis you choose below.',
  'kasl.policy.questions.q.ai-training-role.f.basis':
    'Legal basis for providing it to a third party',
  'kasl.policy.questions.q.ai-training-role.f.basis.o.consent':
    'We get consent from the person entering it (consent, Article 17(1)1 of the Personal Information Protection Act)',
  'kasl.policy.questions.q.ai-training-role.f.basis.o.consent.help':
    'Choose this when the screen with the AI feature asks for separate consent to provide the input to the AI company.',
  'kasl.policy.questions.q.ai-training-role.f.basis.o.other':
    'Another basis (enter the law and article)',
  'kasl.policy.questions.q.ai-training-role.f.basis.other.help':
    'Write the law and article that allow you to provide it to the AI company. Example: Personal Information Protection Act, Article 17(1)2',
  // 칸으로 나누지 않은 질문의 글 칸·목록의 칸(`.f.<칸>…`)과 사유 칸에 무엇을 적는지
  'kasl.policy.questions.q.identity-basis.f.text.help':
    'Write the name and article of the law that applies to this site. Example: Youth Protection Act, Article 16',
  'kasl.policy.questions.q.invite-basis.f.text.help':
    'Write the name and article of the law that applies to this site. Example: XX Act, Article 5(1)',
  'kasl.policy.questions.q.identity-trustee.f.text.help':
    'Write the full name in the contract. Example: XX Verification Co., Ltd.',
  'kasl.policy.questions.q.identity-trustee.providers':
    'Identity verification set now: {providers}. Write the full name in your contract with that company.',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides':
    'Does this site pass the buyer’s name, contact details or the like to the payment agency?',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides.help':
    'If the agency is not a trustee, what this site passes to it about buyers is provision of personal information to a third party. The privacy policy must say who receives what and why, which is why we ask. Check with the developer who built the payment integration.',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides.o.yes':
    'Yes (the payment request includes the buyer’s name, phone number, email or the like)',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides.o.no':
    'No (buyers enter it directly on the agency’s screen)',
  'kasl.policy.questions.q.payment-agent-trustee.f.recipient':
    'Legal name of the payment agency that receives buyers’ information',
  'kasl.policy.questions.q.payment-agent-trustee.f.recipient.help':
    'Write the full name in the contract. Register it under the same name on the recipients screen, and the purpose, items, retention period and basis go into the policy. If there are several agencies, separate them with commas. Example: XX Payments Co., Ltd.',
  'kasl.policy.questions.q.payment-agent-trustee.f.text.help':
    'Write the full name in the contract. If there are several agencies, write all of them, separated by commas. Example: XX Payments Co., Ltd.',
  'kasl.policy.questions.q.trustees.f.rows.c.name.help':
    'Write the full name in the contract. Example: XX Hosting Co., Ltd.',
  'kasl.policy.questions.q.trustees.f.rows.c.task.help':
    'Write the work you entrusted to it. Example: running and maintaining the server',
  'kasl.policy.questions.q.child-trustees.f.rows.c.name.help':
    'Write the company name. If you leave it empty, only the work is shown. Example: XX Hosting',
  'kasl.policy.questions.q.child-trustees.f.rows.c.task.help':
    'Write the work in plain words. Example: looking after the website server',
  // Sentences that fill in the reason field, one for each option
  'kasl.policy.questions.q.identity-basis.o.consent.reason':
    'We decided to process this with the consent of the members who verify their identity.',
  'kasl.policy.questions.q.identity-basis.o.law.reason':
    'We judged that the law stated here requires us to verify identity.',
  'kasl.policy.questions.q.identity-basis.o.contract.reason':
    'We judged that identity verification is needed to provide the service members want to use.',
  'kasl.policy.questions.q.identity-basis.o.vital-interest.reason':
    'We judged that identity verification is needed for the urgent life, physical or property interests of the member or another person.',
  'kasl.policy.questions.q.identity-basis.o.legitimate-interest.reason':
    'We judged that identity verification is needed to prevent abuse such as one person signing up many times and that this interest clearly overrides the rights of the members.',
  'kasl.policy.questions.q.identity-basis.o.public-safety.reason':
    'We judged that identity verification is urgently needed for public safety and well-being.',
  'kasl.policy.questions.q.invite-basis.o.consent.reason':
    'We decided to invite people after getting their consent to use their email.',
  'kasl.policy.questions.q.invite-basis.o.law.reason':
    'We judged that the law stated here requires us to process the email of the people we invite.',
  'kasl.policy.questions.q.invite-basis.o.contract.reason':
    'We judged that the email is needed to proceed with the sign-up the person asked for.',
  'kasl.policy.questions.q.invite-basis.o.vital-interest.reason':
    'We judged that the invitation is needed for the urgent life, physical or property interests of the invited person or another person.',
  'kasl.policy.questions.q.invite-basis.o.legitimate-interest.reason':
    'We judged that the email is needed to tell people we already have a relationship with how to sign up and that this interest clearly overrides the rights of the invited people.',
  'kasl.policy.questions.q.invite-basis.o.public-safety.reason':
    'We judged that the invitation is urgently needed for public safety and well-being.',
  'kasl.policy.questions.q.identity-trustee.o.trustee.reason':
    'We judged that identity verification is entrusted to the company.',
  'kasl.policy.questions.q.identity-trustee.o.not-trustee.reason':
    'We judged that the company processes this itself as an identity verification agency.',
  'kasl.policy.questions.q.payment-agent-trustee.o.trustee.reason':
    'We judged from the contract or the agency’s notice that payment processing is entrusted to it.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-trustee.reason':
    'We judged from the contract or the agency’s notice that it processes payment data on its own responsibility.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-used.reason': 'No payment agency is used.',
  'kasl.policy.questions.q.ai-training-role.o.entrustment.reason':
    'We judged that the provider uses the input only to do work for our site.',
  'kasl.policy.questions.q.ai-training-role.o.third-party.reason':
    'We judged that the provider uses the input for its own benefit, such as improving its products.',
  'kasl.policy.questions.q.identity-basis.reason.help':
    'Write why you chose this basis. Example: only verified members can make a booking',
  'kasl.policy.questions.q.invite-basis.reason.help':
    'Write why you chose this basis. Example: we invite only our own staff',
  'kasl.policy.questions.q.payment-agent-trustee.reason.help':
    'Example: the contract says payment processing is entrusted',
  'kasl.policy.questions.q.identity-trustee.reason.help':
    'Write what you based this on. Example: the contract says identity verification is entrusted',
  'kasl.policy.questions.q.ai-training-role.reason.help':
    "Write what you based this on. Example: the terms say the input is used to improve the provider's products",
  'kasl.policy.questions.q.sensitive-items.f.items': 'Sensitive information revealed',
  'kasl.policy.questions.q.sensitive-items.f.items.help': 'Religion counts as "Thought or belief".',
  'kasl.policy.questions.q.sensitive-items.f.items.o.belief':
    'Thought or belief (including religion)',
  'kasl.policy.questions.q.sensitive-items.f.items.o.union': 'Trade union membership',
  'kasl.policy.questions.q.sensitive-items.f.items.o.party': 'Political party membership',
  'kasl.policy.questions.q.sensitive-items.f.items.o.politics': 'Political views',
  'kasl.policy.questions.q.sensitive-items.f.items.o.health': 'Health',
  'kasl.policy.questions.q.sensitive-items.f.items.o.sex-life': 'Sex life',
  'kasl.policy.questions.q.sensitive-items.f.items.other.help':
    'Write another kind of sensitive information set by law. Example: information on race or ethnicity',
  'kasl.policy.questions.q.other-processing.f.choice':
    'Personal information collected outside the site',
  'kasl.policy.questions.q.other-processing.f.choice.o.none': 'None',
  'kasl.policy.questions.q.other-processing.f.choice.o.rows': 'Yes',
  'kasl.policy.questions.q.other-processing.f.rows':
    'Personal information collected outside the site',
  'kasl.policy.questions.q.other-processing.f.rows.c.purpose': 'Purpose',
  'kasl.policy.questions.q.other-processing.f.rows.c.purpose.help':
    'Write what you do with this personal information. Example: taking and answering event registrations received on paper forms',
  'kasl.policy.questions.q.other-processing.f.rows.c.items': 'Items',
  'kasl.policy.questions.q.other-processing.f.rows.c.items.help':
    'Write every item you collect, separated by commas. Example: name, phone number, organization',
  'kasl.policy.questions.q.other-processing.f.rows.c.basis':
    'Legal basis (Article 15(1) of the Personal Information Protection Act)',
  'kasl.policy.questions.q.other-processing.f.rows.c.law': 'Law and article',
  'kasl.policy.questions.q.other-processing.f.rows.c.law.help':
    'Write the name of the law and the article. Example: Framework Act on National Taxes, Article 85-3',
  'kasl.policy.questions.q.other-processing.f.rows.c.retention': 'Retention period',
  'kasl.policy.questions.q.other-processing.f.rows.c.retention.help':
    'Write when you delete it. Example: 30 days from the end of the event',
  'kasl.policy.questions.q.other-processing.f.rows.o.consent':
    'When you get consent (consent of the data subject, item 1)',
  'kasl.policy.questions.q.other-processing.f.rows.o.consent.help':
    'Choose this only if you really ask for consent on the form. People must be free to refuse. Example: promoting or selling goods or services',
  'kasl.policy.questions.q.other-processing.f.rows.o.law':
    'When the law requires you to keep or process it (legal obligation, item 2)',
  'kasl.policy.questions.q.other-processing.f.rows.o.law.help':
    'Choose this when you can name the law and the article. Example: duties under the Framework Act on National Taxes or the E-Commerce Act',
  'kasl.policy.questions.q.other-processing.f.rows.o.contract':
    'To handle an application or order (concluding and performing a contract, item 4)',
  'kasl.policy.questions.q.other-processing.f.rows.o.contract.help':
    'Choose this when the information is needed to do what the person applied for or ordered. Example: payment and delivery of an order, managing course attendance, renting a facility, a newsletter subscription',
  'kasl.policy.questions.q.other-processing.f.rows.o.vital-interest':
    'When life, body or property is in urgent danger (urgent interest, item 5)',
  'kasl.policy.questions.q.other-processing.f.rows.o.vital-interest.help':
    'This is rare for running a website. Example: rescuing people in distress, contacting people during a fire',
  'kasl.policy.questions.q.other-processing.f.rows.o.legitimate-interest':
    'To prepare for disputes and complaints or prevent misuse (legitimate interest, item 6)',
  'kasl.policy.questions.q.other-processing.f.rows.o.legitimate-interest.help':
    'Allowed only when your organization needs it, the interest clearly overrides the rights of the data subject, and you process no more than needed. Example: billing records, records of repeated complaints, access logs used to detect misuse',
  'kasl.policy.questions.q.other-processing.f.rows.o.public-safety':
    'In an epidemic or disaster emergency (public safety and well-being, item 7)',
  'kasl.policy.questions.q.other-processing.f.rows.o.public-safety.help':
    'This is rare for running a website. It covers only processing urgently needed while an epidemic spreads or a disaster is under way.',
  'kasl.policy.questions.q.subcontract.f.choice':
    'Companies the work was passed on to (sub-trustees)',
  'kasl.policy.questions.q.subcontract.f.choice.o.none': 'No sub-entrustment',
  'kasl.policy.questions.q.subcontract.f.choice.o.rows': 'Yes',
  'kasl.policy.questions.q.subcontract.f.choice.o.rows.help':
    'Choose this if any company you entrusted passed the work on. You can use both lists below; fill in at least one.',
  'kasl.policy.questions.q.subcontract.f.rows': 'Sub-trustee entered here',
  'kasl.policy.questions.q.subcontract.f.rows.help':
    'Only for companies without such a page. Ask the company whether it has passed the work on.',
  'kasl.policy.questions.q.subcontract.f.rows.c.trustee': 'Trustee name',
  'kasl.policy.questions.q.subcontract.f.rows.c.trustee.help':
    'Choose the company from the trustees question that passed the work on. Example: XX Hosting Co., Ltd.',
  'kasl.policy.questions.q.subcontract.f.rows.c.subcontractor': 'Sub-trustee name',
  'kasl.policy.questions.q.subcontract.f.rows.c.subcontractor.help':
    'Write the company it entrusted the work to again. Example: XX Cloud Co., Ltd.',
  'kasl.policy.questions.q.subcontract.f.rows.c.task': 'Sub-entrusted work',
  'kasl.policy.questions.q.subcontract.f.rows.c.task.help':
    'Write the work entrusted again. Example: running the server facility',
  'kasl.policy.questions.q.subcontract.f.links': 'Page listing sub-trustees',
  'kasl.policy.questions.q.subcontract.f.links.help':
    'Recommended. Write the address of the privacy policy or the sub-trustee list of the company. You do not have to edit the policy when the list changes.',
  'kasl.policy.questions.q.subcontract.f.links.c.trustee': 'Trustee name',
  'kasl.policy.questions.q.subcontract.f.links.c.trustee.help':
    'Choose the company from the trustees question that published the page. Example: XX Hosting Co., Ltd.',
  'kasl.policy.questions.q.subcontract.f.links.c.url': 'Page address',
  'kasl.policy.questions.q.subcontract.f.links.c.url.help':
    'Write the address of the page that lists the sub-trustees. Example: https://example.com/subprocessors',
  'kasl.policy.questions.q.overseas-other.f.rows.o.consent':
    'Separate consent of the data subject (1)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.consent.help':
    'Choose this when you got separate consent to the transfer abroad from members or visitors.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.law': 'Special provision of a law or treaty (2)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.law.help':
    'Choose this when a law or treaty has a special provision on transfers abroad.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.contract':
    'Entrustment or storage for concluding or performing a contract (3)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.contract.help':
    'Choose this when you need a service of a company abroad to serve visitors or members. If the privacy policy discloses the transfer, you do not need separate consent from members.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.certification':
    'Privacy certification of the recipient (4)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.certification.help':
    'Choose this when the recipient has a certification announced by the Personal Information Protection Commission and has taken the necessary protective measures.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.adequacy':
    'Country or international organization recognized by the Personal Information Protection Commission as equivalent (5)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.adequacy.help':
    'Choose this when the Personal Information Protection Commission has recognized the level of protection of the receiving country.',
  'kasl.policy.questions.q.overseas-backup.f.choice': 'Backups kept abroad',
  'kasl.policy.questions.q.overseas-backup.f.choice.o.none.help':
    'Choose this when backups are kept only in storage in Korea, or when there are no backups.',
  'kasl.policy.questions.q.overseas-backup.f.choice.o.rows.help':
    'Choose this when the backup storage is abroad, or when it cannot be set to keep data in Korea.',
  'kasl.policy.questions.q.overseas-backup.f.rows': 'Company abroad that keeps backups',
  'kasl.policy.questions.q.overseas-backup.f.rows.c.retention.help':
    'Enter how long the recipient keeps the backups. Example: 백업마다 60일, 계약이 끝날 때까지',
  'kasl.policy.questions.q.overseas-backup.f.rows.c.retention-en.help':
    'This site also has English pages. Enter in English what visitors who fill in a form there will read. Example: Up to 60 days per backup',
  'kasl.policy.questions.q.overseas-backup.f.records':
    'Do you also keep access records in storage abroad, outside the server?',
  'kasl.policy.questions.q.overseas-backup.f.records.o.none.help':
    'Choose this when access records are not kept outside the server, or are kept in storage in Korea.',
  'kasl.policy.questions.q.overseas-backup.f.records.o.rows.help':
    'Choose this when access records are kept in storage that is abroad or cannot be set to keep data in Korea.',
  'kasl.policy.questions.q.overseas-backup.f.record-rows':
    'Company abroad that keeps access records',
  'kasl.policy.questions.q.overseas-backup.f.records.help':
    'Some sites keep the records of what administrators did and the server access records in separate storage outside the server, so that they cannot be deleted or changed. It may be different storage from the backups, so it is asked separately. If you do not know, check with the person who manages the server, then choose.',
  'kasl.policy.questions.q.overseas-hosting.f.choice': 'Server or database abroad',
  'kasl.policy.questions.q.overseas-hosting.f.choice.o.none.help':
    'Choose this when the server and the database are both in Korea. This includes services of foreign companies when you only use servers in Korea (for example, the Seoul Region). But choose "Yes" if data is replicated to another country, or if staff of the company abroad can see the stored personal information.',
  'kasl.policy.questions.q.overseas-hosting.f.choice.o.rows.help':
    'Choose this when the server or the database is in another country. Also choose this when data is replicated to another country, or when staff of the company abroad can see the stored personal information.',
  'kasl.policy.questions.q.overseas-hosting.f.rows':
    'Company abroad that hosts the server or the database',
  'kasl.policy.questions.q.overseas-relay.f.choice': 'Traffic relay service of a company abroad',
  'kasl.policy.questions.q.overseas-relay.f.choice.o.none.help':
    'Choose this when you do not use such a service, or when it processes everything in Korea.',
  'kasl.policy.questions.q.overseas-relay.f.choice.o.rows.help':
    'Choose this when a service of a company abroad relays visitor traffic.',
  'kasl.policy.questions.q.overseas-relay.f.rows': 'Company abroad that relays traffic',
  'kasl.policy.questions.q.overseas-mail.f.choice': 'Email service that processes mail abroad',
  'kasl.policy.questions.q.overseas-mail.f.choice.o.none.help':
    'Choose this when mail is sent by a mail server in Korea or a service that processes it in Korea (for example, the Korean Region of a foreign company). Also choose this when the site does not send email.',
  'kasl.policy.questions.q.overseas-mail.f.choice.o.rows.help':
    'Choose this when mail is sent through a service that processes it abroad.',
  'kasl.policy.questions.q.overseas-mail.f.rows': 'Company abroad that sends email',
  'kasl.policy.questions.q.overseas-other.f.choice':
    'Other personal information sent to companies abroad',
  'kasl.policy.questions.q.overseas-other.f.choice.o.none.help':
    'Choose this when no other personal information is sent to companies abroad.',
  'kasl.policy.questions.q.overseas-other.f.choice.o.rows.help':
    'Choose this when other personal information is sent to companies abroad, and then add one row to the table below for each recipient.',
  'kasl.policy.questions.q.overseas-other.f.rows':
    'Company abroad that receives personal information',
  'kasl.policy.questions.overseas.o.none': 'No',
  'kasl.policy.questions.overseas.o.rows': 'Yes',
  'kasl.policy.questions.overseas.o.us': 'United States',
  'kasl.policy.questions.overseas.o.jp': 'Japan',
  'kasl.policy.questions.overseas.o.sg': 'Singapore',
  'kasl.policy.questions.overseas.o.hk': 'Hong Kong',
  'kasl.policy.questions.overseas.o.tw': 'Taiwan',
  'kasl.policy.questions.overseas.o.in': 'India',
  'kasl.policy.questions.overseas.o.id': 'Indonesia',
  'kasl.policy.questions.overseas.o.au': 'Australia',
  'kasl.policy.questions.overseas.o.gb': 'United Kingdom',
  'kasl.policy.questions.overseas.o.ie': 'Ireland',
  'kasl.policy.questions.overseas.o.de': 'Germany',
  'kasl.policy.questions.overseas.o.fr': 'France',
  'kasl.policy.questions.overseas.o.nl': 'Netherlands',
  'kasl.policy.questions.overseas.o.se': 'Sweden',
  'kasl.policy.questions.overseas.o.ca': 'Canada',
  'kasl.policy.questions.overseas.o.br': 'Brazil',
  'kasl.policy.questions.overseas.o.eu': 'Member states of the European Union',
  'kasl.policy.questions.overseas.c.recipient': 'Name of the recipient company',
  'kasl.policy.questions.overseas.c.recipient.help':
    'Enter the company name on the contract or the bill of the service this site uses. Example: XX Cloud, Inc.',
  'kasl.policy.questions.overseas.c.contact': 'Contact of the recipient company',
  'kasl.policy.questions.overseas.c.contact.help':
    'Enter the email or phone number where the company takes privacy inquiries. It is in the privacy policy of the company. Example: privacy@example.com',
  'kasl.policy.questions.overseas.c.country': 'Receiving country',
  'kasl.policy.questions.overseas.c.country.help':
    'Choose the country where the personal information is stored or processed. If there are several or it is not listed, choose "Other (enter it)" and enter them all.',
  'kasl.policy.questions.overseas.c.country-text': 'Receiving country: enter it',
  'kasl.policy.questions.overseas.c.country-text.help':
    'Enter every receiving country. Example: 미국, 일본, 싱가포르',
  'kasl.policy.questions.overseas.c.country-text-en': 'Receiving country (English)',
  'kasl.policy.questions.overseas.c.country-text-en.help':
    'This site also has English pages. Enter in English what visitors who fill in a form there will read. Example: United States, Japan, Singapore',
  'kasl.policy.questions.overseas.c.retention': 'How long the recipient keeps it',
  'kasl.policy.questions.overseas.c.retention.help':
    'Enter how long the recipient keeps the personal information. Example: 받은 날부터 60일, 계약이 끝날 때까지',
  'kasl.policy.questions.overseas.c.retention-en': 'How long the recipient keeps it (English)',
  'kasl.policy.questions.overseas.c.retention-en.help':
    'This site also has English pages. Enter in English what visitors who fill in a form there will read. Example: 60 days from receipt',
  'kasl.policy.questions.overseas.c.items': 'Information sent',
  'kasl.policy.questions.overseas.c.items.help':
    'Enter all the personal information that goes to the recipient, separated by commas. Example: 이메일, 닉네임',
  'kasl.policy.questions.overseas.c.purpose': 'Purpose of use by the recipient',
  'kasl.policy.questions.overseas.c.purpose.help':
    'Enter what the recipient does with the personal information. Example: 설문 응답의 수집과 집계',
  'kasl.policy.questions.overseas.c.purpose-en': 'Purpose of use by the recipient (English)',
  'kasl.policy.questions.overseas.c.purpose-en.help':
    'This site also has English pages. Enter in English what visitors who fill in a form there will read. Example: Collecting and counting survey responses',
  'kasl.policy.questions.overseas.c.when-how': 'When and how it is sent',
  'kasl.policy.questions.overseas.c.when-how.help':
    'Enter when and how the personal information is sent. Example: 설문에 응답할 때마다 네트워크로 전송',
  'kasl.policy.questions.overseas.c.when-how-en': 'When and how it is sent (English)',
  'kasl.policy.questions.overseas.c.when-how-en.help':
    'This site also has English pages. Enter in English what visitors who fill in a form there will read. Example: Sent over the network each time a survey is answered',
  'kasl.policy.questions.overseas.c.refusal': 'How visitors and members can refuse',
  'kasl.policy.questions.overseas.c.refusal.help':
    'Enter how to refuse and what happens then. Example: 보호책임자에게 이메일로 요청합니다. 거부하면 서비스를 이용할 수 없습니다.',
  'kasl.policy.questions.overseas.c.refusal-en': 'How visitors and members can refuse (English)',
  'kasl.policy.questions.overseas.c.refusal-en.help':
    'This site also has English pages. Enter in English what visitors who fill in a form there will read. Example: Ask the privacy officer by email. You then cannot use the service.',
  'kasl.policy.questions.q.overseas-other.f.rows.c.scope': 'Range of the information sent',
  'kasl.policy.questions.q.overseas-other.f.rows.c.scope.help':
    'Choose the closest to the personal information that goes to the recipient. If it includes what visitors enter in forms, those forms tell visitors and ask for consent.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.all': 'All personal information the site stores',
  'kasl.policy.questions.q.overseas-other.f.rows.o.members': 'Member information',
  'kasl.policy.questions.q.overseas-other.f.rows.o.forms': 'Information visitors enter in forms',
  'kasl.policy.questions.q.overseas-other.f.rows.o.visitors': 'Access records of visitors',
  'kasl.policy.questions.q.overseas-other.f.rows.c.basis':
    'Basis of the transfer (Article 28-8(1) of the Personal Information Protection Act)',
  'kasl.policy.questions.q.overseas-other.f.rows.c.refusal.help':
    'Enter how to refuse and the result. If you ask for separate consent, also enter what happens without it. Example: 동의하지 않아도 가입할 수 있고, 설문에만 참여할 수 없습니다.',
  'kasl.policy.questions.auto.title': 'View and edit what is written automatically',
  'kasl.policy.questions.auto.help':
    'The policy and the forms say the following. If it does not match this site, press [Edit] to change it.',
  'kasl.policy.questions.auto.edit': 'Edit',
  'kasl.policy.questions.auto.editOf': '{row}, edit {label}',
  'kasl.policy.questions.auto.reset': 'Use the automatic text',
  'kasl.policy.questions.auto.resetOf': '{row}, use the automatic text for {label}',
  'kasl.policy.questions.contractor':
    'If a company maintains the site for you, list it as a trustee too. For services such as servers, it depends on who made the contract: if the organization that runs this site has its own contract, the service company is a trustee; if the maintenance company uses it under its own contract, it is a sub-trustee.',
  'kasl.policy.questions.examples.hint':
    'If the answer is "{answer}", you can fill in details from examples for: {names}',
  'kasl.policy.questions.examples.open': 'Fill from examples',
  'kasl.policy.questions.examples.openOf': '{list}: fill from examples',
  'kasl.policy.questions.examples.names': 'Examples available for: {names}',
  'kasl.policy.questions.examples.legend': 'Vendor examples',
  'kasl.policy.questions.examples.guide':
    'Select the companies this site uses to add entries filled with what they have published to the table. Each example adds one entry. What you have already entered is not changed.',
  'kasl.policy.questions.examples.guideOne':
    'If this site uses the following company, you can add an entry filled with what it has published to the table. What you have already entered is not changed.',
  'kasl.policy.questions.examples.allEntered':
    'Everything in the examples has already been entered.',
  'kasl.policy.questions.examples.note.trustees':
    'The examples assume that the organization that runs this site has its own contract with the company. Enter services that a company maintaining the site uses under its own contract in the sub-trustee question.',
  'kasl.policy.questions.examples.note.subcontract':
    'The examples are pages where companies under direct contract with the organization that runs this site list their sub-trustees. Enter services that a company maintaining the site uses under its own contract in "Sub-trustee entered here".',
  'kasl.policy.questions.examples.note.overseas':
    'The examples assume that the organization that runs this site has its own contract with the company.',
  'kasl.policy.questions.examples.entered': 'Already entered: {row}',
  'kasl.policy.questions.examples.required': 'Select at least one example to fill in.',
  'kasl.policy.questions.examples.tooMany':
    'This list holds up to {max} rows, so not all selected examples fit. Select fewer examples, or close this dialog and remove rows you do not need.',
  'kasl.policy.questions.examples.choiceRequired': 'Choose a value: {choice}',
  'kasl.policy.questions.examples.choiceEntered':
    'The same content is already entered: {row}. Choose another value: {choice}',
  'kasl.policy.questions.examples.cells': 'These fields will be filled in.',
  'kasl.policy.questions.examples.notes': 'Check or enter these fields to match your organization.',
  'kasl.policy.questions.examples.sources':
    'Checked on {date} in these documents published by the company.',
  'kasl.policy.questions.examples.fill': 'Fill with selected examples',
  'kasl.policy.questions.examples.fillOne': 'Fill with this example',
  'kasl.policy.questions.examples.close': 'Close',
  'kasl.policy.questions.examples.filled': 'Examples used: {count}. Filled: {rows}',
  'kasl.policy.questions.examples.filledBlank':
    'Filled from {count} example(s): {rows}. Some fields still need your input. Press [Edit] in the table to fill them in.',
  'kasl.policy.questions.examples.result': 'Fields to check and sources for the filled examples',
  'kasl.policy.questions.q.child-other-processing.f.choice':
    'Uses of personal information collected outside the site',
  'kasl.policy.questions.q.child-other-processing.f.choice.o.none': 'None',
  'kasl.policy.questions.q.child-other-processing.f.choice.o.rows': 'Yes',
  'kasl.policy.questions.q.child-other-processing.f.rows':
    'Uses of personal information collected outside the site (plain words)',
  'kasl.policy.questions.q.child-other-processing.f.rows.help':
    'Prefilled with the purposes of the privacy policy. Rewrite them in words children can read.',
  'kasl.policy.questions.q.child-other-processing.f.rows.c.purpose': 'Use',
  'kasl.policy.questions.q.child-other-processing.f.rows.c.purpose.help':
    'Write what it is used for in plain words. Example: telling friends about the event',
  'kasl.policy.questions.q.child-overseas-other.f.rows':
    'Information going to other countries (plain words)',
  'kasl.policy.questions.q.child-overseas-other.f.rows.help':
    'Prefilled with the transfers abroad of the privacy policy. Rewrite them in words children can read.',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.country': 'Country',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.country.help':
    'Write the name of the country. Example: United States',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.recipient': 'Recipient',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.recipient.help':
    'Write it so that children know what the place does. Example: a company that stores pictures',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.items': 'Information sent',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.items.help':
    'Write everything that is sent in plain words. Example: nickname, email address',
  'kasl.policy.questions.q.child-admin-ai.f.choice': 'Whether children’s information goes into AI',
  'kasl.policy.questions.q.child-admin-ai.f.choice.o.none': 'It does not',
  'kasl.policy.questions.q.child-admin-ai.f.choice.o.yes': 'It does',
  'kasl.policy.questions.q.child-admin-ai.f.items':
    'Children’s information put into AI (plain words)',
  'kasl.policy.questions.q.child-admin-ai.f.items.help':
    'Write everything put into the AI in plain words. Example: names written in posts',
  // 이용약관
  'kasl.policy.questions.q.terms-automated-signup.o.disallow.help':
    'Select this to accept only people as members. A prohibition goes into the terms and is the ground for suspending or terminating accounts found to be automated programs. Assistive technology such as screen readers, password managers, and translation or writing aids are stated as not prohibited.',
  'kasl.policy.questions.q.terms-automated-signup.o.allow.help':
    'Select this to accept automated programs such as AI agents. The terms state that the person or organization using the program is responsible for the account, that the nickname shows it is an automated program, and that it does not pretend to be a person.',
  'kasl.policy.questions.q.terms-eligibility.f.text': 'Criteria for signing up',
  'kasl.policy.questions.q.terms-eligibility.f.text.help':
    'Goes into the terms as written, in Korean. Example: staff of the member companies of the Demo Foundation',
  'kasl.policy.questions.q.terms-post-kind.f.text': 'Kind of posts',
  'kasl.policy.questions.q.terms-post-kind.f.text.help':
    'Goes into the terms as written, in Korean. Example: reviews and questions',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.choice': 'Withdrawal period',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.choice.o.statutory': '7 days (set by law)',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.choice.o.longer': 'Longer',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.withdrawal-days': 'Withdrawal period (days)',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.withdrawal-days.help':
    'Enter a number of days greater than the 7 days set by law. Example: 14',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice': 'Delivery fee paid with the order',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.refund': 'Refunded to the buyer',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.refund.help':
    'The buyer only pays to send the goods back.',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.keep': 'Not refunded to the buyer',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.keep.help':
    'It goes into the terms in bold. Also show it on the product page so that buyers know before ordering.',
  // 내부 관리계획: 묻지 않으면 계획이 사실과 달라지는 다섯 가지만 묻는다. 나머지는 초안에 미리 적어 두고 편집기에서 고친다
  'kasl.policy.questions.q.plan-solo': 'Does one person run the website?',
  'kasl.policy.questions.q.plan-solo.short': 'Whether one person runs the site',
  'kasl.policy.questions.q.plan-solo.help':
    'Choose "One person runs it" when the representative alone uses all administrator accounts, with no staff.',
  'kasl.policy.questions.q.plan-solo.more':
    'Even then, the duties on the chief privacy officer (the representative, if a small business does not designate one), training and security measures still apply, and the representative is the one to be trained. This only chooses sentences; it does not decide any legal status.',
  'kasl.policy.questions.q.plan-solo.accounts': 'Administrator accounts in use now: {count}.',
  'kasl.policy.questions.q.plan-solo.severalAccounts':
    'There are {count} administrator accounts. Check that one person uses them all.',
  'kasl.policy.questions.q.plan-solo.o.solo': 'One person runs it',
  'kasl.policy.questions.q.plan-solo.o.team': 'Several people run it',
  'kasl.policy.questions.q.plan-agency':
    'Do you outsource server operation or maintenance of the website?',
  'kasl.policy.questions.q.plan-agency.short': 'Whether site operation is outsourced',
  'kasl.policy.questions.q.plan-agency.help':
    'If so, the draft includes what that company must follow: the scope of its rights, server access, records for checks, reporting breaches, and training and supervision. List the company in the trustee question too.',
  'kasl.policy.questions.q.plan-agency.o.agency': 'Yes, it is outsourced',
  'kasl.policy.questions.q.plan-agency.o.none': 'No, we run it ourselves',
  'kasl.policy.questions.q.plan-2': 'Who is the privacy officer?',
  'kasl.policy.questions.q.plan-2.short': 'Basis for designating the privacy officer',
  'kasl.policy.questions.q.plan-2.help':
    'Choose which of these describes the privacy officer entered in the policy contacts. If the representative is the officer, choose one of the two options that start with “The representative”. Either way the representative is the officer; only the basis and the designation procedure written in the draft differ.',
  'kasl.policy.questions.q.plan-2.more':
    'A small business is one under Article 2(1) of the Framework Act on Small Enterprise and Merchants: a small enterprise under the Framework Act on Small and Medium Enterprises with fewer than 5 regular employees (fewer than 10 in mining, manufacturing, construction and transport) (Article 3(1) of its Enforcement Decree). Nonprofit corporations and groups other than social enterprises, cooperatives and the like are not small businesses however few employees they have, so they designate the representative, an executive or another person.',
  'kasl.policy.questions.q.plan-2.o.small-business':
    'The representative (a small business with no separate designation)',
  'kasl.policy.questions.q.plan-2.o.small-business.help':
    'One-person businesses and small businesses with fewer than 5 employees (fewer than 10 in mining, manufacturing, construction or transport) usually choose this. The same goes for sole proprietorships. Even without a separate designation, the representative (the owner of a sole proprietorship) is the officer by law. Most nonprofit corporations and associations are not small businesses, even with few employees.',
  'kasl.policy.questions.q.plan-2.o.representative':
    'The representative (designated as the officer)',
  'kasl.policy.questions.q.plan-2.o.representative.help':
    'Choose this when you are not a small business and have designated the representative (the owner of a sole proprietorship) as the officer. A small business chooses this only when it has a letter of appointment or an internal document that designates the representative.',
  'kasl.policy.questions.q.plan-2.o.executive': 'An executive',
  'kasl.policy.questions.q.plan-2.o.executive.help':
    'Choose this when a director, auditor or other executive is designated. People who carry out company business and executive officers count, even if they are not registered.',
  'kasl.policy.questions.q.plan-2.o.department-head':
    'The head of the department handling personal information (only without executives)',
  'kasl.policy.questions.q.plan-2.o.department-head.help':
    'Only organizations with no executives can choose this. If there are executives, designate the representative or an executive.',
  'kasl.policy.questions.q.plan-7': 'Are backup files encrypted?',
  'kasl.policy.questions.q.plan-7.short': 'Encryption of backup files',
  'kasl.policy.questions.q.plan-7.help':
    "Check with the person who manages the server, then choose. Backups containing users' resident registration numbers, bank account numbers, biometric information or the like must be encrypted.",
  'kasl.policy.questions.q.plan-7.more':
    "The information that must be encrypted is resident registration, passport, driver's license, alien registration, credit card and bank account numbers and biometric information (Article 7(2) of the Standards for Ensuring the Safety of Personal Information). Users are people who use the services of an information and communications service provider (Article 2, item 2 of the same standards).",
  'kasl.policy.questions.q.plan-7.o.server': 'Encrypted before sending',
  'kasl.policy.questions.q.plan-7.o.server.help':
    'Choose this when the server encrypts backup files and then sends them to storage.',
  'kasl.policy.questions.q.plan-7.o.storage': 'The storage service encrypts them',
  'kasl.policy.questions.q.plan-7.o.storage.help':
    'Choose this when files are sent unencrypted but the storage service encrypts them as it stores them.',
  'kasl.policy.questions.q.plan-7.o.plain': 'Not encrypted',
  'kasl.policy.questions.q.plan-11': 'Where is the server machine of the website?',
  'kasl.policy.questions.q.plan-11.short': 'Where the website server is',
  'kasl.policy.questions.q.plan-11.help':
    'If it is inside your organization, entry control is added to the draft.',
  'kasl.policy.questions.q.plan-11.o.cloud': 'A facility of a cloud or data center company',
  'kasl.policy.questions.q.plan-11.o.cloud.help':
    'Choose this when you rent the server from a company. This is the usual case.',
  'kasl.policy.questions.q.plan-11.o.own-room': 'Inside our building (such as a server room)',
  'kasl.policy.questions.q.plan-11.o.own-room.help':
    'Choose this when the server machine is in a building of the organization.',
  // 초안에 미리 적어 둔 운영 방법: 읽기만 하는 목록
  'kasl.policy.questions.duties.title':
    'What your organization commits to when this plan takes effect',
  'kasl.policy.questions.duties.intro':
    'These are the working methods already written in the draft. If they differ from what you do, edit those sentences in the editor after creating the draft.',
  'kasl.policy.questions.duties.training':
    'Train the administrators who handle personal information on the schedule set on the privacy training screen, and record the training there. The schedule is in the list of items already set.',
  'kasl.policy.questions.duties.devices':
    'Keep screen lock, automatic updates and antivirus on for PCs and smartphones that open the admin site.',
  'kasl.policy.questions.duties.server':
    'Confirm with the person who manages the server that antivirus is installed and updated on it.',
  'kasl.policy.questions.duties.download':
    'If you download personal information, save the file with a password and delete it when the work is done.',
  'kasl.policy.questions.duties.paper':
    'If you print personal information or put it on a USB drive, keep it locked and destroy it so it cannot be restored.',
  'kasl.policy.questions.duties.vulnerability':
    'Check the website and server for vulnerabilities at least once a year and keep the results in writing.',
  'kasl.policy.questions.duties.breach':
    'Tell the privacy officer at once if a breach is suspected.',
  'kasl.policy.questions.duties.trustees':
    'Train and check the companies you entrust work to every year and keep the results in writing.',
  'kasl.policy.questions.duties.ownRoom':
    'Lock the room with the server, decide who may enter, and keep an entry record.',
  'kasl.policy.questions.duties.officer':
    'Work with no person named (approving access rights, notifying and reporting breaches, and so on) is written as the job of the privacy officer.',
  'kasl.policy.questions.duties.solo':
    'The law has no wording for one-person operators, so this sentence follows a general reading. Check that it matches how you work.',
};
