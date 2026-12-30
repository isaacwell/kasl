/** 정보주체 요구 기록 화면의 문구 */
export const enPrivacyRequests = {
  'kasl.privacyRequests.return.body':
    'You are handling data subject request {id}. After handling it, go back to the request and record the action.',
  'kasl.privacyRequests.return.link': 'Back to data subject request {id}',
  'kasl.privacyRequests.title': 'Data subject requests',
  'kasl.privacyRequests.new': 'Record a request',
  'kasl.privacyRequests.detail.title': 'Data subject request',
  'kasl.privacyRequests.description':
    'Records requests to view, correct, delete and so on that data subjects (the members or visitors the personal data is about) made by phone, email, visit and other ways. The requester must be told the result within 10 days of receipt. Do not record withdrawals or consent withdrawals that members made themselves in My information.',
  'kasl.privacyRequests.description.basis.article':
    'Article 41 (4), Article 43 (3), Article 44 (2)',
  'kasl.privacyRequests.description.basis.summary':
    'Access must be given within 10 days of the request; for correction, deletion and suspension requests the action taken, or the reason for not following it and how to object, must be notified within 10 days.',
  'kasl.privacyRequests.retention':
    'Records of completed requests are destroyed automatically after {years} years. Your organization chose this period when the site was built, and it is stated in the privacy policy.',
  'kasl.privacyRequests.retention.more':
    'The period is set in the system settings and cannot be changed on this screen. To change it, ask the site developer and update the privacy policy as well.',
  'kasl.privacyRequests.filter': 'Show',
  'kasl.privacyRequests.filter.form': 'Data subject request filter',
  'kasl.privacyRequests.filter.all': 'All requests',
  'kasl.privacyRequests.filter.open': 'Requests in progress',
  'kasl.privacyRequests.filter.closed': 'Closed requests',
  'kasl.privacyRequests.list.caption': 'Data subject requests',
  'kasl.privacyRequests.list.summary': '{total} in total',
  'kasl.privacyRequests.list.empty': 'No requests recorded.',
  'kasl.privacyRequests.list.empty.first':
    'No requests recorded yet. When a person asks to view, correct or delete their data, record it with Record a request.',
  'kasl.privacyRequests.rowName': 'Request received {date} (#{id})',
  'kasl.privacyRequests.cancel': 'Cancel',
  'kasl.privacyRequests.none': 'None',

  'kasl.privacyRequests.deadline.left': 'Due {date} ({days} days left)',
  'kasl.privacyRequests.deadline.today': 'Due {date} (today)',
  'kasl.privacyRequests.deadline.overdue': 'Due {date} ({days} days overdue)',
  'kasl.privacyRequests.deadline.closed': 'Due {date}',
  'kasl.privacyRequests.deadline.deferred':
    'Deferred: allow access without delay once the reason ends (Article 35(3) of the Personal Information Protection Act)',

  'kasl.privacyRequests.state.OPEN': 'In progress',
  'kasl.privacyRequests.state.DUE_SOON': 'Due soon',
  'kasl.privacyRequests.state.OVERDUE': 'Overdue',
  'kasl.privacyRequests.state.DEFERRED': 'Deferred',
  'kasl.privacyRequests.state.CLOSED': 'Closed',

  'kasl.privacyRequests.kind.ACCESS': 'Access',
  'kasl.privacyRequests.kind.ACCESS.option': 'Access (Article 35)',
  'kasl.privacyRequests.kind.CORRECTION': 'Correction',
  'kasl.privacyRequests.kind.CORRECTION.option': 'Correction (Article 36)',
  'kasl.privacyRequests.kind.DELETION': 'Deletion',
  'kasl.privacyRequests.kind.DELETION.option': 'Deletion (Article 36)',
  'kasl.privacyRequests.kind.SUSPENSION': 'Suspension of processing',
  'kasl.privacyRequests.kind.SUSPENSION.option': 'Suspension of processing (Article 37)',
  'kasl.privacyRequests.kind.CONSENT_WITHDRAWAL': 'Withdrawal of consent',
  'kasl.privacyRequests.kind.CONSENT_WITHDRAWAL.option': 'Withdrawal of consent (Article 37)',
  'kasl.privacyRequests.kind.OTHER': 'Other request',
  'kasl.privacyRequests.kind.OTHER.option': 'Other request',

  'kasl.privacyRequests.channel.ONLINE': 'Website',
  'kasl.privacyRequests.channel.EMAIL': 'Email',
  'kasl.privacyRequests.channel.PHONE': 'Phone',
  'kasl.privacyRequests.channel.LETTER': 'In writing (post or fax)',
  'kasl.privacyRequests.channel.VISIT': 'In person',
  'kasl.privacyRequests.channel.OTHER': 'Other channel',
  'kasl.privacyRequests.channel.UNRECORDED': 'Not recorded (entered on the legal hold screen)',

  'kasl.privacyRequests.relation.SELF': 'The data subject',
  'kasl.privacyRequests.relation.LEGAL_REPRESENTATIVE':
    'Legal representative of a child under 14 (Article 38(2) of the Personal Information Protection Act)',
  'kasl.privacyRequests.relation.OTHER_LEGAL_REPRESENTATIVE':
    'Other legal representative (such as an adult guardian, Article 45(1)1 of the Enforcement Decree of the Personal Information Protection Act)',
  'kasl.privacyRequests.relation.DELEGATE':
    'Authorized agent (Article 38(1) of the Personal Information Protection Act)',

  'kasl.privacyRequests.outcome.DONE': 'Done as requested',
  'kasl.privacyRequests.outcome.PARTIAL': 'Partly restricted (access)',
  'kasl.privacyRequests.outcome.REFUSED': 'Refused',
  'kasl.privacyRequests.outcome.NO_DATA': 'No information processed',
  'kasl.privacyRequests.outcome.WITHDRAWN': 'Withdrawn by the requester',
  'kasl.privacyRequests.outcome.UNVERIFIED':
    'Not handled because the requester (or representative) could not be verified',
  'kasl.privacyRequests.outcome.PARTIAL.blocked':
    'Partial restriction is only for access requests.',
  'kasl.privacyRequests.outcome.NO_DATA.blocked':
    'Not available for a request linked to a legal hold. Information kept by a hold is still processed information.',

  'kasl.privacyRequests.outcome.NO_DATA.check':
    'Even if no member, form submission or guest comment is found, reports and agency requests (such as copyright takedowns) may still hold the name and contact details of this person. Those records are not searched automatically. If this site receives reports or agency requests, check those pages yourself before choosing this. If a report was sent to a review agency, include that provision in the answer.',
  'kasl.privacyRequests.basis.A35_4_1': 'Article 35(4)1: access is prohibited or restricted by law',
  'kasl.privacyRequests.basis.A35_4_2':
    "Article 35(4)2: risk of harm to another person's life or body, or of unfair infringement of another person's property or other interests",
  'kasl.privacyRequests.basis.A35_4_3':
    "Article 35(4)3: serious hindrance to a public institution's taxation, grading, examination, compensation or audit work",
  'kasl.privacyRequests.basis.A36_1':
    'Article 36(1) proviso: other laws name the information as subject to collection, so deletion cannot be requested',
  'kasl.privacyRequests.basis.A37_2_1':
    'Article 37(2)1: required by a special provision of law or unavoidable to comply with a legal obligation',
  'kasl.privacyRequests.basis.A37_2_2':
    "Article 37(2)2: risk of harm to another person's life or body, or of unfair infringement of another person's property or other interests",
  'kasl.privacyRequests.basis.A37_2_3':
    'Article 37(2)3: a public institution could not perform duties set by other laws',
  'kasl.privacyRequests.basis.A37_2_4':
    'Article 37(2)4: the contract could not be performed, such as the promised service, and the data subject has not clearly stated an intention to terminate it',
  'kasl.privacyRequests.basis.OTHER_LAW':
    'Other legal basis (write the article in the explanation)',

  'kasl.privacyRequests.field.receivedOn': 'Received on',
  'kasl.privacyRequests.field.receivedOn.help':
    'The {days}-day deadline counts from the day the request was received. Even if you record it late, enter the actual day received.',
  'kasl.privacyRequests.field.channel': 'Received through',
  'kasl.privacyRequests.field.channel.help':
    'Requests must also be accepted through the same channels used for collection. Requests sent through the request page on the website arrive here automatically.',
  'kasl.privacyRequests.field.channel.help.more': 'Used to review handling by channel.',
  'kasl.privacyRequests.field.channel.help.basis.article': 'Article 41 (2) item 2',
  'kasl.privacyRequests.field.channel.help.basis.summary':
    'Unless there is a justifiable reason, access requests must be accepted at least through the same channel or method used to collect the data.',
  'kasl.privacyRequests.field.kinds': 'Kind of request',
  'kasl.privacyRequests.field.kinds.help':
    'Each kind has its own result notice and its own grounds for refusal. The articles in parentheses are those of the Personal Information Protection Act. Choose "Other request" for portability requests or requests about automated decisions.',
  'kasl.privacyRequests.field.kinds.help.more':
    'Portability requests are governed by Article 35-2 of the Personal Information Protection Act and requests about automated decisions by Article 37-2.',
  'kasl.privacyRequests.field.relation': 'Requested by',
  'kasl.privacyRequests.field.relation.help':
    'An agent needs a power of attorney. For a child under 14, the legal representative may make the request. For an agent, also record the document received.',
  'kasl.privacyRequests.field.relation.help.more':
    'The legal representative of a child under 14 may make the request under Article 38 (2) of the Personal Information Protection Act.',
  'kasl.privacyRequests.field.relation.help.basis.article': 'Article 45 (2)',
  'kasl.privacyRequests.field.relation.help.basis.summary':
    'An agent acting for a data subject must submit the power of attorney in the form set by the Personal Information Protection Commission.',
  'kasl.privacyRequests.field.requestDetail': 'What was requested',
  'kasl.privacyRequests.field.requestDetail.help':
    'Write only what was requested; do not write raw personal information such as resident registration or account numbers.',
  'kasl.privacyRequests.field.requestDetail.help.more':
    'A record for checking later what was handled. It stays in the processing history.',
  'kasl.privacyRequests.field.identityCheck': 'How identity was verified',
  'kasl.privacyRequests.field.identityCheck.help':
    'Identity must be verified so that no one else’s personal information is released by mistake. If an ID or certificate was used, enter only that fact, and do not enter the numbers on it such as a resident registration number, or names and contact details. Example: received a reply to a check sent to the registered email',
  'kasl.privacyRequests.field.identityCheck.help.more':
    'Do not ask for documents that were not collected in the first place (Standard Personal Information Protection Guidelines, Article 34). This record stays in the processing history.',
  'kasl.privacyRequests.field.identityCheck.help.basis.article': 'Article 46 (1)',
  'kasl.privacyRequests.field.identityCheck.help.basis.summary':
    'On receiving a request for access, correction, deletion, transmission or suspension, a request to refuse or explain an automated decision, and the like, the controller must verify that the requester is the data subject or a lawful agent.',
  'kasl.privacyRequests.field.identityCheck.intakeHelp':
    'Fill in if you verified identity when receiving the request. It must be recorded before deciding. If an ID or certificate was used, enter only that fact, and do not enter the numbers on it such as a resident registration number, or names and contact details. Example: received a reply to a check sent to the registered email',
  'kasl.privacyRequests.field.identityCheck.intakeHelp.more':
    'This record stays in the processing history.',
  'kasl.privacyRequests.field.representativeProof': 'Document received',
  'kasl.privacyRequests.field.representativeProof.help':
    'Choose the kind of document that proved the agency. It must be chosen before deciding. Do not enter the document contents or numbers.',
  'kasl.privacyRequests.field.representativeProof.help.more':
    "Only the kind of document is kept. The agent's personal information is used only to verify the agency (Standard Personal Information Protection Guidelines, Article 11 (5)).",
  'kasl.privacyRequests.field.representativeProof.help.basis.article': 'Article 45 (2)',
  'kasl.privacyRequests.field.representativeProof.help.basis.summary':
    'An agent acting for a data subject must submit the power of attorney in the form set by the Personal Information Protection Commission.',
  'kasl.privacyRequests.field.representativeProof.intakeHelp':
    'Choose it if you received it with the request. It must be chosen before deciding. Do not enter the document contents or numbers.',
  'kasl.privacyRequests.field.representativeProof.intakeHelp.more':
    'Only the kind of document is kept (Standard Personal Information Protection Guidelines, Article 11 (5)).',
  'kasl.privacyRequests.field.identityCheck.decidedHelp':
    'The result has been decided, so this cannot be left empty. Change the wording if needed. If an ID or certificate was used, enter only that fact, and do not enter the numbers on it such as a resident registration number, or names and contact details. Example: received a reply to a check sent to the registered email',
  'kasl.privacyRequests.field.identityCheck.decidedHelp.more':
    'It is the record the decision relied on.',
  'kasl.privacyRequests.field.identityCheck.withdrawnHelp':
    'Optional when the result is "Withdrawn by the requester". Left empty, it is shown as "Withdrawn before verification". If an ID or certificate was used, enter only that fact, and do not enter the numbers on it such as a resident registration number, or names and contact details.',
  'kasl.privacyRequests.field.identityCheck.withdrawnHelp.more':
    'Leave it empty if the request was withdrawn before identity was verified. No personal information was released, so there is nothing for the record to show, and documents that were not received are not asked for (Standard Personal Information Protection Guidelines, Article 34).',
  'kasl.privacyRequests.field.representativeProof.decidedHelp':
    'The result has been decided, so this cannot be left empty. Record only which document was used, not its contents or numbers.',
  'kasl.privacyRequests.field.representativeProof.decidedHelp.more':
    'It is the record the decision relied on.',
  'kasl.privacyRequests.field.representativeProof.withdrawnHelp':
    'Optional when the result is "Withdrawn by the requester".',
  'kasl.privacyRequests.field.representativeProof.withdrawnHelp.more':
    'Choose "Not confirmed" if the request was withdrawn before any document was submitted. If a document was received, choose its kind.',
  'kasl.privacyRequests.field.representativeProofNote': 'How it was confirmed',
  'kasl.privacyRequests.field.representativeProofNote.help':
    'Describe in 200 characters how the authority was confirmed. If an ID or certificate was used, enter only that fact, and do not enter the numbers on it such as a resident registration number, or names and contact details.',
  'kasl.privacyRequests.proof.legend': "Legal representative's document",
  'kasl.privacyRequests.proof.POWER_OF_ATTORNEY':
    'Power of attorney (Form 11 of the Notice on Methods of Processing Personal Information)',
  'kasl.privacyRequests.proof.LEGAL_REPRESENTATION_DOCUMENT':
    'Document proving legal representation (family relation certificate, guardianship registration certificate, etc.)',
  'kasl.privacyRequests.proof.OTHER': 'Other method (describe it)',
  'kasl.privacyRequests.proof.none': 'Not confirmed yet',
  'kasl.privacyRequests.proof.none.withdrawn': 'Not confirmed (withdrawn before confirmation)',
  'kasl.privacyRequests.proof.delegateHelp':
    "An authorized agent must submit the data subject's power of attorney. Only the kind of document is recorded.",
  'kasl.privacyRequests.proof.gap.title': "Choose the legal representative's document case by case",
  'kasl.privacyRequests.proof.gap.body':
    "Read literally, Article 45(2) of the Enforcement Decree of the Personal Information Protection Act requires a legal representative to submit the data subject's power of attorney too. But a legal representative has authority by law, and the signature of the data subject on the form can be hard to obtain, for example from a young child. There is no case law or official interpretation on this, so the site does not decide it in advance. Choose and record which document was used for this request.",
  'kasl.privacyRequests.subjectRefs.find': 'Find in members, form submissions and comments',
  'kasl.privacyRequests.subjectRefs.find.help':
    "After confirming identity, link this person's member account, form submissions or guest comments to see the records together. Reports and agency requests are not searched here, so check those pages separately.",
  'kasl.privacyRequests.field.subjectRefs': 'Records of the data subject',
  'kasl.privacyRequests.field.subjectRefs.help':
    'Find and choose the member, form submissions and guest comments of the data subject. Choose at most one member.',
  'kasl.privacyRequests.field.subjectRefs.help.more':
    'For an access request, the third-party provision status linked to these records is shown on this page. If the person submitted several times, choose them all. Search by part of a nickname, or by a full name, email address or phone number; results show only part of the email. Names and contact details left in reports or agency requests (such as copyright takedowns) are not found here, so check those pages separately. Leave it empty if nothing is found.',
  'kasl.privacyRequests.provisions.title': 'Third-party provision status',
  'kasl.privacyRequests.provisions.help':
    'What to tell in the access response. Only provisions linked to the chosen records that are set to be shown to the data subject appear.',
  'kasl.privacyRequests.provisions.source':
    'Nothing is entered on this screen. What the super administrator recorded about this data subject in the disclosure ledger appears here automatically.',
  'kasl.privacyRequests.provisions.source.link': 'Go to the disclosure ledger',
  'kasl.privacyRequests.provisions.unlinked':
    'No record of the data subject is linked to this request, so provisions about this data subject cannot be found. If this site has records of the data subject, link them in "Records of the data subject" above.',
  'kasl.privacyRequests.provisions.thirdParty': 'Provided to third parties',
  'kasl.privacyRequests.provisions.thirdParty.none':
    'There is no record of a third-party provision to tell this data subject. If a provision was made but not recorded, the super administrator must record it in the disclosure ledger first.',
  'kasl.privacyRequests.provisions.additionalUses':
    'Purposes of collection and use: additional purposes',
  'kasl.privacyRequests.provisions.additionalUses.none': 'No additional use to tell.',
  'kasl.privacyRequests.provisions.item':
    '{on}: {items} provided to {recipient} (purpose: {purpose}; {basis})',
  'kasl.privacyRequests.provisions.use':
    '{on}: {items} used by {recipient} for {purpose} ({basis})',
  'kasl.privacyRequests.unlisted.title': 'Provisions to check in the original list',
  'kasl.privacyRequests.unlisted.help':
    'Provisions to people this site has no record of. Check the original list for this data subject and record the result when you decide.',
  'kasl.privacyRequests.unlisted.name': 'Provision to {recipient} ({on})',
  'kasl.privacyRequests.unlisted.source': 'Who: {description}. Original list: {location}',
  'kasl.privacyRequests.unlisted.unchecked': 'Not checked in the original list yet.',
  'kasl.privacyRequests.unlisted.checked.in': 'In the original list (checked by {name} at {at})',
  'kasl.privacyRequests.unlisted.checked.out':
    'Not in the original list (checked by {name} at {at})',
  'kasl.privacyRequests.unlisted.legend': 'Check in the original list',
  'kasl.privacyRequests.unlisted.decide.help':
    'For each provision, look for this data subject in the original list and choose the result. If found, tell that provision in the access response too.',
  'kasl.privacyRequests.unlisted.in': 'In the original list',
  'kasl.privacyRequests.unlisted.out': 'Not in the original list',
  'kasl.privacyRequests.unlisted.choose': 'Choose the result of checking the original list.',
  'kasl.privacyRequests.unlisted.required':
    'Choose the result for each provision to check in the original list.',
  'kasl.privacyRequests.continuous.title': 'Ongoing provision',
  'kasl.privacyRequests.continuous.help':
    'Ongoing entries of the recipient list that include this data subject. The access answer shows the period.',
  'kasl.privacyRequests.continuous.item':
    '{period}: {items} to {recipient} for {purpose} ({basis})',
  'kasl.privacyRequests.continuous.since': 'since {from}',
  'kasl.privacyRequests.continuous.between': '{from} to {to}',
  'kasl.privacyRequests.continuous.consent.now': 'consented on {from}',
  'kasl.privacyRequests.continuous.consent.between': 'consented on {from}, withdrawn on {to}',
  'kasl.privacyRequests.outsideContinuous.title': 'Ongoing provision to check at the source',
  'kasl.privacyRequests.outsideContinuous.help':
    'Ongoing entries with consent obtained outside the site or covering people outside the site’s records. Check whether this data subject is in the source and record the result when deciding.',
  'kasl.privacyRequests.outsideContinuous.source.unlisted':
    'Provides people outside the site’s records. Check the recipient list record and the original list.',
  'kasl.privacyRequests.outsideContinuous.source.consent': 'Consent records kept at: {location}',
  'kasl.privacyRequests.outsideContinuous.legend': 'Source check for ongoing provision',
  'kasl.privacyRequests.outsideContinuous.decide.help':
    'For each entry, look for this data subject at the source and choose the result. If found, that provision is included in the access answer.',
  'kasl.privacyRequests.outsideContinuous.name': 'Ongoing provision to {recipient}',
  'kasl.privacyRequests.outsideContinuous.required':
    'Choose the result for each ongoing provision to check at the source.',
  'kasl.privacyRequests.requester.legend': 'Where to send the result',
  'kasl.privacyRequests.requester.help':
    'Used only to send the result. The name and contact are erased once the result is sent.',
  'kasl.privacyRequests.field.requesterName': 'Name',
  'kasl.privacyRequests.field.requesterContact': 'Contact',
  'kasl.privacyRequests.field.requesterContact.help':
    'Enter the one email address, phone number or postal address where the requester asked to receive the result.',
  'kasl.privacyRequests.field.dueOn': 'Deadline',
  'kasl.privacyRequests.field.state': 'Status',
  'kasl.privacyRequests.field.createdBy': 'Recorded by',
  'kasl.privacyRequests.field.updatedBy': 'Last changed by',
  'kasl.privacyRequests.field.outcome': 'Result',
  'kasl.privacyRequests.field.outcome.help':
    'A refusal or partial restriction must be sent to the requester with its grounds and how to object.',
  'kasl.privacyRequests.field.outcome.help.more': 'Each result is communicated differently.',
  'kasl.privacyRequests.field.refusalBasis': 'Grounds for refusal or restriction',
  'kasl.privacyRequests.field.refusalBasis.help':
    'The requester must be told the reason and how to object. The articles are those of the Personal Information Protection Act.',
  'kasl.privacyRequests.field.refusalBasis.help.notListed.A35_4_3':
    'Article 35(4)3 of the Personal Information Protection Act (work of public institutions) applies only to public institutions, so it is not listed.',
  'kasl.privacyRequests.field.refusalBasis.help.notListed.A37_2_3':
    'Article 37(2)3 of the Personal Information Protection Act (official duties of a public institution) applies only to public institutions, so it is not listed.',
  'kasl.privacyRequests.field.refusalBasis.help.more':
    'Only grounds that apply to this kind of request are shown. Article 35 (4) (access) and Article 37 (4) (suspension) of the Personal Information Protection Act require the reason to be given.',
  'kasl.privacyRequests.field.refusalBasis.help.basis.article': 'Article 42 (2)',
  'kasl.privacyRequests.field.refusalBasis.help.basis.summary':
    'To defer or refuse access, the reason and how to object must be sent to the data subject within 10 days of receiving the request.',
  'kasl.privacyRequests.field.refusalNote': 'Explanation of the grounds',
  'kasl.privacyRequests.field.refusalNote.help':
    'Enter why it was refused or restricted, in words the data subject can understand. Required with "Other legal basis": enter the article and why. Example: another person’s contact details appear in it, so access was given without that part',
  'kasl.privacyRequests.field.objectionMethod': 'How to object',
  'kasl.privacyRequests.field.objectionMethod.help':
    'People who disagree must be told how to object. Write the department, contact and method.',
  'kasl.privacyRequests.field.objectionMethod.help.basis.article': 'Article 38 (5)',
  'kasl.privacyRequests.field.objectionMethod.help.basis.summary':
    'The controller must set up and explain a procedure for data subjects to object to a refusal or other action on their request.',
  'kasl.privacyRequests.field.actionNote': 'Action taken',
  'kasl.privacyRequests.field.actionNote.help':
    'What was done for the request (deleted form submission numbers, corrected items, etc.). This record stays in the processing history, so do not write raw personal information.',
  'kasl.privacyRequests.field.actionNote.replacing':
    'Text you change or remove is not kept anywhere, so add to it instead of deleting what should stay.',
  'kasl.privacyRequests.field.withdrawalNote': 'How and why it was withdrawn',
  'kasl.privacyRequests.field.withdrawalNote.help':
    'When and through which channel (phone, email, visit, etc.) the request was withdrawn, and why. Do not write raw personal information.',
  'kasl.privacyRequests.field.withdrawalNote.help.more':
    'The request can be closed without verifying identity, so this is always kept to show later whether someone else withdrew it pretending to be the person.',
  'kasl.privacyRequests.withdrawnBeforeCheck': 'Withdrawn before verification',
  'kasl.privacyRequests.field.notifiedOn': 'Result sent on',
  'kasl.privacyRequests.field.notifiedOn.help':
    'Handling ends when the result is sent to the requester. This day shows whether it was sent within the deadline.',
  'kasl.privacyRequests.field.noticeMethod': 'Sent by',
  'kasl.privacyRequests.field.noticeMethod.help':
    'The record that the result was sent (email, post, phone, etc.).',
  'kasl.privacyRequests.field.closedAt': 'Closed at',
  'kasl.privacyRequests.field.deferredReason': 'Reason for deferral',
  'kasl.privacyRequests.field.deferredReason.help':
    'Enter why access cannot be given in time and when it will be. If access is deferred, the data subject must be told why. Example: finding the paper files takes time; access will be given by (date)',
  'kasl.privacyRequests.field.deferredReason.help.basis.article': 'Article 35 (3)',
  'kasl.privacyRequests.field.deferredReason.help.basis.summary':
    'If there is a justifiable reason access cannot be given within the period, the controller may defer it after giving the reason, and must give access without delay once the reason ends.',
  'kasl.privacyRequests.field.deferredNotifiedOn': 'Deferral sent on',
  'kasl.privacyRequests.field.deferredNotifiedOn.help':
    'The requester must be told of the deferral and its reason within 10 days of receiving the request.',
  'kasl.privacyRequests.field.deferredNotifiedOn.help.basis.article': 'Article 42 (2)',
  'kasl.privacyRequests.field.deferredNotifiedOn.help.basis.summary':
    'To defer or refuse access, the reason and how to object must be sent to the data subject within 10 days of receiving the request.',

  'kasl.privacyRequests.error.receivedOn': 'Enter the day received. It must be today or earlier.',
  'kasl.privacyRequests.error.channel': 'Choose the channel.',
  'kasl.privacyRequests.error.kinds': 'Choose at least one kind of request.',
  'kasl.privacyRequests.error.relation':
    'Choose whether the data subject or an agent made the request.',
  'kasl.privacyRequests.error.requestDetail': 'Enter what was requested.',
  'kasl.privacyRequests.error.identityCheck':
    'Enter how identity (or the agent) was verified. It must be recorded before deciding.',
  'kasl.privacyRequests.error.representativeProof':
    'Choose the document that showed the authority to act. It must be chosen before deciding.',
  'kasl.privacyRequests.error.identityCheck.decided':
    'The result has been decided, so how identity was verified cannot be left empty. Change the wording if needed.',
  'kasl.privacyRequests.error.representativeProof.decided':
    'The result has been decided, so the document received cannot be left empty. Choose its kind.',
  'kasl.privacyRequests.error.withdrawalNote':
    'Enter how and why the request was withdrawn. It is required because the request is closed without verification.',
  'kasl.privacyRequests.error.representativeProofNote': 'Describe how the authority was confirmed.',
  'kasl.privacyRequests.error.outcome': 'Choose the result.',
  'kasl.privacyRequests.error.refusalBasis': 'Choose the grounds for refusal or restriction.',
  'kasl.privacyRequests.error.refusalNote':
    'Enter the explanation of the grounds (article and why).',
  'kasl.privacyRequests.error.objectionMethod': 'Enter how to object.',
  'kasl.privacyRequests.error.notifiedOn':
    'Enter the day the result was sent. It must be between the day received and today.',
  'kasl.privacyRequests.error.noticeMethod': 'Enter how the result was sent.',
  'kasl.privacyRequests.error.deferredReason': 'Enter the reason for deferral.',
  'kasl.privacyRequests.error.deferredNotifiedOn':
    'Enter the day the deferral was sent. It must be between the day received and today.',

  'kasl.privacyRequests.new.description':
    'Record requests for access, correction, deletion, suspension or withdrawal of consent received by phone, email, in writing or in person. Do not record withdrawals that members made themselves in My information.',
  'kasl.privacyRequests.new.submit': 'Record',
  'kasl.privacyRequests.new.done': 'The request has been recorded.',
  'kasl.privacyRequests.notFound.title': 'Request not found',
  'kasl.privacyRequests.notFound.body': 'It was deleted or the address is wrong.',
  'kasl.privacyRequests.detail.heading': 'Request received {date} (#{id})',
  'kasl.privacyRequests.steps': 'Steps',
  'kasl.privacyRequests.step.received': 'Receipt',
  'kasl.privacyRequests.step.identity': 'Identity verification',
  'kasl.privacyRequests.step.decision': 'Decision',
  'kasl.privacyRequests.step.notice': 'Result notice',
  'kasl.privacyRequests.step.done': 'done',
  'kasl.privacyRequests.step.current': 'next',
  'kasl.privacyRequests.step.later': 'not yet',
  'kasl.privacyRequests.superAdminRequired':
    'A super administrator must review this before the decision.',
  'kasl.privacyRequests.superAdminRequired.badge': 'Super administrator review',
  'kasl.privacyRequests.holdLinked': 'Hold #{id}',
  'kasl.privacyRequests.hold.title': 'This request is linked to legal hold #{id}',
  'kasl.privacyRequests.hold.body':
    'Only super administrators decide and send the result. Staff do not see the hold; they only see that a super administrator must review it. Information kept by a hold is still processed information, so "No information processed" cannot be the answer.',
  'kasl.privacyRequests.hold.link': 'Legal holds',
  'kasl.privacyRequests.contact.erased': 'Erased when the result was sent',
  'kasl.privacyRequests.contact.erase':
    "Once the result is recorded, the requester's name and contact are erased.",
  'kasl.privacyRequests.edit.action': 'Edit receipt',
  'kasl.privacyRequests.edit.submit': 'Save changes',
  'kasl.privacyRequests.edit.done': 'The receipt has been changed.',
  'kasl.privacyRequests.defer.title': 'Access deferral',
  'kasl.privacyRequests.defer.action': 'Defer access',
  'kasl.privacyRequests.defer.description':
    'Record this when access is postponed because there are grounds to restrict or refuse it. After deferral there is no date deadline; allow access without delay once the reason ends.',
  'kasl.privacyRequests.defer.description.basis.article': 'Article 35 (3), latter part',
  'kasl.privacyRequests.defer.description.basis.summary':
    'If there are grounds to restrict or refuse access, access may be postponed after telling the data subject why, and must be given without delay once those grounds end.',
  'kasl.privacyRequests.defer.submit': 'Record deferral',
  'kasl.privacyRequests.defer.done': 'The access deferral has been recorded.',
  'kasl.privacyRequests.decision.title': 'Identity verification and decision',
  'kasl.privacyRequests.decision.submit': 'Record decision',
  'kasl.privacyRequests.decision.done': 'The decision has been recorded.',
  'kasl.privacyRequests.decision.again': 'Change decision',
  'kasl.privacyRequests.decision.pending': 'Not decided yet.',
  'kasl.privacyRequests.refusal.legend': 'Refusal or partial restriction',
  'kasl.privacyRequests.notice.title': 'Result notice',
  'kasl.privacyRequests.notice.afterDecision':
    'Record the day the result was sent after deciding the result.',
  'kasl.privacyRequests.notice.pending': 'The result has not been sent yet.',
  'kasl.privacyRequests.notice.submit': 'Record notice',
  'kasl.privacyRequests.notice.done': 'The result notice has been recorded and the request closed.',
  'kasl.privacyRequests.notice.confirm.title': 'Record the result notice and close?',
  'kasl.privacyRequests.notice.confirm.erase':
    "After closing, this request cannot be changed and the requester's name and contact are erased. This cannot be undone.",
  'kasl.privacyRequests.notice.confirm.action': 'Record and close',
  'kasl.privacyRequests.basis.WITHDRAWN_KEPT':
    'Decided not to delete posts left by a withdrawn member (the reason is in the explanation)',
  // 탈퇴한 회원이 남긴 글의 삭제 요구
  'kasl.privacyRequests.field.withdrawnContent': 'Deletion of posts left by a withdrawn member',
  'kasl.privacyRequests.field.withdrawnContent.help':
    'Choose this when someone who kept their posts on leaving asks for them to be deleted. The request must include "Deletion" and must not choose a requesting member.',
  'kasl.privacyRequests.field.withdrawnContent.help.more':
    'Kept posts no longer record who wrote them, so nothing on record confirms the requester wrote them. You will choose what to do and pick the posts when deciding. The person has already left, so they cannot be found as a member.',
  'kasl.privacyRequests.error.withdrawnContent':
    'A request about posts left by a withdrawn member must include "Deletion" and must not choose a requesting member.',
  'kasl.privacyRequests.withdrawn.yes': 'Yes',
  'kasl.privacyRequests.withdrawn.intro':
    'Posts kept on leaving no longer record who wrote them, so nothing on record confirms the requester wrote them (keeping such a link would be retention without a legal basis, so it is not kept). Look at the posts and what the requester gave you, then choose below. Your choice and reason go into the audit log and this record.',
  'kasl.privacyRequests.field.withdrawnChoice': 'Action',
  'kasl.privacyRequests.field.withdrawnChoice.help':
    'The law sets no rule for this, so you decide. Write down your reason for later reference.',
  'kasl.privacyRequests.field.withdrawnChoice.help.more':
    'The law does not cover deletion requests for posts kept after leaving, so the site does not decide for you. Read what each choice means before choosing. The outcome is "Done as requested" for both delete choices and "Refused" for "Do not delete", where the reason you enter is recorded as the explanation. Identifiable content is deleted without delay under Article 36 (2) of the Personal Information Protection Act; if you do not delete, tell the requester within 10 days under Article 36 (4) of the Act and Article 43 (3) of its Enforcement Decree.',
  'kasl.privacyRequests.withdrawnChoice.IDENTIFIABLE':
    'Delete: the posts contain details that identify the requester',
  'kasl.privacyRequests.withdrawnChoice.IDENTIFIABLE.help':
    "If a post contains the requester's name, contact details, photo or similar, it is their personal information. Treat it as a deletion request under Article 36 of the Personal Information Protection Act and delete it without delay.",
  'kasl.privacyRequests.withdrawnChoice.UNVERIFIED':
    'Delete although authorship cannot be confirmed',
  'kasl.privacyRequests.withdrawnChoice.UNVERIFIED.help':
    "You cannot confirm the requester wrote the posts but accept the request. This could be used to remove someone else's posts, so explain in the reason why deleting is acceptable.",
  'kasl.privacyRequests.withdrawnChoice.KEEP': 'Do not delete',
  'kasl.privacyRequests.withdrawnChoice.KEEP.help':
    'If you do not delete, tell the requester so, with the reason and how to object, within 10 days of receiving the request.',
  'kasl.privacyRequests.withdrawnChoice.REQUEST_WITHDRAWN': 'The requester withdrew the request',
  'kasl.privacyRequests.field.withdrawnReason': 'Basis and reason',
  'kasl.privacyRequests.field.withdrawnReason.help': 'Write what you based the decision on.',
  'kasl.privacyRequests.field.withdrawnReason.help.more':
    "For example: the post contains the requester's real name and phone number; the requester gave the exact date and content. It is used when reviewing the decision later and when telling the requester the result.",
  'kasl.privacyRequests.contents.legend': 'Posts to delete',
  'kasl.privacyRequests.contents.help':
    'Enter the address of a post the requester pointed to and look it up. Only posts by withdrawn members are found. You can add up to {limit} at a time.',
  'kasl.privacyRequests.contents.keepHelp':
    'Adding posts you will not delete records which posts the request was about. This is not required.',
  'kasl.privacyRequests.contents.address': 'Post address',
  'kasl.privacyRequests.contents.address.help':
    'Paste the post’s address from the site. For a comment, include "#comment-number" at the end.',
  'kasl.privacyRequests.contents.find': 'Look up',
  'kasl.privacyRequests.contents.notFound':
    'No post by a withdrawn member was found at that address. Members who are still here can delete their own posts, and posts by guests or administrators are not deleted through this request.',
  'kasl.privacyRequests.contents.duplicate': 'This post is already on the list.',
  'kasl.privacyRequests.contents.limit': 'You can add up to {limit} at a time.',
  'kasl.privacyRequests.contents.empty': 'No posts added yet.',
  'kasl.privacyRequests.contents.caption': 'Posts added',
  'kasl.privacyRequests.contents.col.kind': 'Type',
  'kasl.privacyRequests.contents.col.title': 'Title or text',
  'kasl.privacyRequests.contents.col.writtenAt': 'Written',
  'kasl.privacyRequests.contents.col.state': 'Can be deleted',
  'kasl.privacyRequests.contents.col.result': 'Result',
  'kasl.privacyRequests.contents.remove': 'Remove {title}',
  'kasl.privacyRequests.contents.erased': 'Already deleted',
  'kasl.privacyRequests.contents.FREE': 'Can be deleted',
  'kasl.privacyRequests.contents.REASON_REQUIRED':
    'Covered by a hold whose basis is "Other". To delete it, give a reason for overriding the hold',
  'kasl.privacyRequests.contents.noPermission':
    'You cannot delete this post because you lack delete permission for its menu',
  'kasl.privacyRequests.contents.result.ERASED': 'Deleted',
  'kasl.privacyRequests.contents.result.HELD':
    'Content locked because of an open report (deleted when the report is closed)',
  'kasl.privacyRequests.contents.result.KEPT': 'Not deleted',
  'kasl.privacyRequests.field.holdReason': 'Reason for deleting posts under a hold',
  'kasl.privacyRequests.field.holdReason.help':
    'Write why you delete them anyway. It goes into the audit log.',
  'kasl.privacyRequests.field.holdReason.help.more':
    'A hold was placed because the posts may matter in a dispute or investigation.',
  'kasl.privacyRequests.withdrawn.reportNote':
    'Posts with an open report look deleted, but their content is kept until the report is closed.',
  'kasl.privacyRequests.withdrawn.confirm.title': 'Delete the posts and record the decision?',
  'kasl.privacyRequests.withdrawn.confirm.body':
    'This deletes {count} posts. Deleted posts cannot be restored and the action for this request cannot be changed.',
  'kasl.privacyRequests.withdrawn.confirm.action': 'Delete and record',
  'kasl.privacyRequests.error.withdrawnChoice': 'Choose an action.',
  'kasl.privacyRequests.error.withdrawnReason': 'Enter the basis and reason.',
  'kasl.privacyRequests.error.contents': 'Add at least one post to delete.',
  'kasl.privacyRequests.error.contentsBlocked':
    'Some posts cannot be deleted. Remove them or choose "Do not delete".',
  'kasl.privacyRequests.error.holdReason': 'Enter the reason for deleting posts under a hold.',
  // Online requests and "not a request"
  'kasl.privacyRequests.online.unverified': 'Received online, identity not yet confirmed',
  'kasl.privacyRequests.online.body':
    'A visitor sent this through the request page on the website. Contact them to confirm their identity (or authority, for a representative) and record how in "Decision" below. If they can never be verified, use [Close as unverified]. If it is not a request, such as an advertisement, a prank or empty content, remove it with [Not a request].',
  'kasl.privacyRequests.dismiss.action': 'Not a request',
  'kasl.privacyRequests.dismiss.description':
    'Only remove submissions that are not personal data requests, such as advertisements, pranks or empty content. This cannot be undone and only the reason is kept. Do not remove a request here just because identity could not be confirmed; tell the requester and then close it with [Close as unverified].',
  'kasl.privacyRequests.dismiss.submit': 'Remove',
  'kasl.privacyRequests.dismiss.done': 'Removed the submission that was not a request.',
  'kasl.privacyRequests.field.dismissReason': 'Why it is not a request',
  'kasl.privacyRequests.field.dismissReason.help':
    'For example: a product advertisement, the same letters repeated with no content',
  'kasl.privacyRequests.error.dismissReason':
    'Enter why it is not a request, within 500 characters.',
  // Closing a request whose requester could not be verified
  'kasl.privacyRequests.unverified.action': 'Close as unverified',
  'kasl.privacyRequests.unverified.step': 'Not verified',
  'kasl.privacyRequests.unverified.offer.title':
    'Could the requester (or representative) never be verified?',
  'kasl.privacyRequests.unverified.offer.body':
    'If you asked for verification and got no answer, the material could not confirm them, or it did not match, close the request as "Not handled because the requester (or representative) could not be verified" instead of refusing it. The same applies when a representative did not provide a power of attorney. If the same person asks again after verification, accept it as a new request.',
  'kasl.privacyRequests.unverified.form.title': 'Close as unverified',
  'kasl.privacyRequests.unverified.form.description':
    'A request can only be handled after confirming the requester is the data subject or a legitimate representative. Record the verification requests and why they failed, tell the requester that, how to ask again and how to object, and then close. This is not a refusal, so no refusal ground is chosen.',
  'kasl.privacyRequests.unverified.form.description.basis.article':
    'Article 46 (1), Article 45 (2)',
  'kasl.privacyRequests.unverified.form.description.basis.summary':
    "On receiving a request for access, correction, deletion, suspension and the like, check whether the requester is the data subject or a legitimate representative. A representative must submit the data subject's power of attorney.",
  'kasl.privacyRequests.unverified.documents.title.short': 'Documents not received',
  'kasl.privacyRequests.unverified.documents.title':
    'Documents you did not collect are not a reason to close',
  'kasl.privacyRequests.unverified.documents.body':
    'You cannot close a request because the requester did not send documents you did not collect in the first place (such as a copy of an ID card). Ask for verification in a way that is the same as or easier than how the data was collected.',
  'kasl.privacyRequests.unverified.documents.basis.article': 'Article 34 (1), (2)',
  'kasl.privacyRequests.unverified.documents.basis.summary':
    'Requests must not require supporting documents or extra steps that were not required at collection, including when confirming the requester or representative.',
  'kasl.privacyRequests.unverified.documents.more':
    'This follows the principle of collecting no more than needed (Personal Information Protection Act Article 16 (1)) and not processing resident registration numbers without a legal basis (Article 24-2 (1)). For example, a member who signed up by email is verified by a reply from that email address.',
  'kasl.privacyRequests.unverified.field.acknowledged':
    'I have read the notice above. This request is not being closed because documents not collected at sign-up were missing.',
  'kasl.privacyRequests.unverified.timing.left':
    'Legal deadline: 10 days from receipt, {date} ({days} days left)',
  'kasl.privacyRequests.unverified.timing.overdue':
    'Legal deadline: 10 days from receipt, {date} ({days} days overdue)',
  'kasl.privacyRequests.unverified.timing.elapsed':
    '{first} days since the first verification request, {last} days since the last.',
  'kasl.privacyRequests.unverified.timing.noWait':
    'The law does not say how many times or how long to wait. The person in charge decides when to close and records why below.',
  'kasl.privacyRequests.unverified.timing.defer':
    'For an access request, if there is a legitimate reason verification cannot finish by the deadline, you can tell the requester about a postponement before closing.',
  'kasl.privacyRequests.unverified.field.requests': 'Verification requests',
  'kasl.privacyRequests.unverified.field.requests.help':
    'Record when, through which channel and which verification you asked for. Do not record copies or numbers of documents, or contact details.',
  'kasl.privacyRequests.unverified.request.legend': 'Verification request {number}',
  'kasl.privacyRequests.unverified.field.requestedOn': 'Date of verification request {number}',
  'kasl.privacyRequests.unverified.field.channel': 'Channel of verification request {number}',
  'kasl.privacyRequests.unverified.field.method': 'Verification asked for in request {number}',
  'kasl.privacyRequests.unverified.field.method.help':
    'Enter how you asked them to verify. It goes into the notice as is, so do not enter ID or certificate numbers such as a resident registration number, or names and contact details. For example: asked for a reply from the sign-up email, called the number given in the inquiry to confirm its content',
  'kasl.privacyRequests.unverified.request.add': 'Add a verification request',
  'kasl.privacyRequests.unverified.request.remove': 'Remove verification request {number}',
  'kasl.privacyRequests.unverified.request.text': '{date} {channel}: {method}',
  'kasl.privacyRequests.unverified.channel.choose': 'Choose',
  'kasl.privacyRequests.unverified.channel.PHONE': 'Phone',
  'kasl.privacyRequests.unverified.channel.TEXT_MESSAGE': 'Text message',
  'kasl.privacyRequests.unverified.channel.EMAIL': 'Email',
  'kasl.privacyRequests.unverified.channel.LETTER': 'Post',
  'kasl.privacyRequests.unverified.channel.VISIT': 'Asked to visit',
  'kasl.privacyRequests.unverified.channel.OTHER': 'Other channel',
  'kasl.privacyRequests.unverified.field.reason': 'Why verification failed',
  'kasl.privacyRequests.unverified.field.reason.help':
    'Kept in the record only, not in the notice. Putting it in the notice could hint whether any data exists.',
  'kasl.privacyRequests.unverified.reason.NO_RESPONSE': 'No response',
  'kasl.privacyRequests.unverified.reason.NO_RESPONSE.help':
    'You asked for verification but got no answer.',
  'kasl.privacyRequests.unverified.reason.INSUFFICIENT': 'Insufficient material',
  'kasl.privacyRequests.unverified.reason.INSUFFICIENT.help':
    'The material provided could not confirm them. This includes a representative who did not provide a power of attorney.',
  'kasl.privacyRequests.unverified.reason.MISMATCH': 'Mismatch',
  'kasl.privacyRequests.unverified.reason.MISMATCH.help':
    'The material provided did not match the data being processed.',
  'kasl.privacyRequests.unverified.field.basis': 'Basis',
  'kasl.privacyRequests.unverified.basis.self':
    'Enforcement Decree of the Personal Information Protection Act Article 46 (1)',
  'kasl.privacyRequests.unverified.basis.representative':
    'Enforcement Decree of the Personal Information Protection Act Article 46 (1), Article 45 (2)',
  'kasl.privacyRequests.unverified.basis.help':
    'The basis is fixed and not chosen. For a representative, the duty to submit a power of attorney (Article 45 (2) of the Enforcement Decree of the Personal Information Protection Act) is added.',
  'kasl.privacyRequests.unverified.field.objectionMethod.help':
    'Goes into the notice. Enter the department, contact and how to object.',
  'kasl.privacyRequests.unverified.field.closingNote': 'Why close now',
  'kasl.privacyRequests.unverified.field.closingNote.help':
    'The law sets no waiting period, so record your judgement. For example: no answer to two verification requests by the deadline. Do not enter personal data.',
  'kasl.privacyRequests.unverified.field.notifiedOn.help':
    'The day you sent the notice. Between the last verification request and today.',
  'kasl.privacyRequests.unverified.notice.heading': 'Notice to send to the requester',
  'kasl.privacyRequests.unverified.notice.help':
    'Send the text below to the contact the requester gave, then record when and how. You may send it electronically, such as by email. Do not include whether any data exists or any personal data.',
  'kasl.privacyRequests.unverified.notice.help.basis.article': 'Article 48 (1)',
  'kasl.privacyRequests.unverified.notice.help.basis.summary':
    'Requests and the notices answering them may be handled electronically.',
  'kasl.privacyRequests.unverified.notice.contact': 'Send to: {contact}',
  'kasl.privacyRequests.unverified.notice.text': 'Notice',
  'kasl.privacyRequests.unverified.notice.text.help':
    'Made from what you entered. Copy and send it, adjusting the wording if needed.',
  'kasl.privacyRequests.unverified.notice.blank': '○○',
  'kasl.privacyRequests.unverified.notice.title': 'Result of your personal data request',
  'kasl.privacyRequests.unverified.notice.request.kinds':
    'Request: {kinds} of personal data (received {date})',
  'kasl.privacyRequests.unverified.notice.result':
    'Result: not handled because the requester (or representative) could not be verified',
  'kasl.privacyRequests.unverified.notice.reason.self':
    'Reason: we could not confirm that you are the data subject, so we could not handle the request. We asked for verification as below but it was not confirmed.',
  'kasl.privacyRequests.unverified.notice.reason.representative':
    'Reason: we could not confirm that you are a legitimate representative of the data subject, so we could not handle the request. We asked for verification as below but it was not confirmed.',
  'kasl.privacyRequests.unverified.notice.request': '- {date} {channel}: {method}',
  'kasl.privacyRequests.unverified.notice.again':
    'You can ask again at any time after verifying as above.',
  'kasl.privacyRequests.unverified.notice.objection': 'How to object: {method}',
  'kasl.privacyRequests.unverified.notice.basis': 'Basis: {basis}',
  'kasl.privacyRequests.unverified.notice.kind.ACCESS': 'access',
  'kasl.privacyRequests.unverified.notice.kind.CORRECTION': 'correction',
  'kasl.privacyRequests.unverified.notice.kind.DELETION': 'deletion',
  'kasl.privacyRequests.unverified.notice.kind.SUSPENSION': 'suspension',
  'kasl.privacyRequests.unverified.notice.kind.CONSENT_WITHDRAWAL': 'withdrawal of consent',
  'kasl.privacyRequests.unverified.notice.kind.OTHER': 'other handling',
  'kasl.privacyRequests.unverified.submit': 'Close as unverified',
  'kasl.privacyRequests.unverified.confirm.title': 'Close as unverified',
  'kasl.privacyRequests.unverified.confirm.body':
    'This closes the request as "Not handled because the requester (or representative) could not be verified" and deletes the requester\'s name and contact. Close it after sending the notice.',
  'kasl.privacyRequests.unverified.confirm.action': 'Record and close',
  'kasl.privacyRequests.unverified.done':
    'Recorded as not handled because unverified and closed the request.',
  'kasl.privacyRequests.unverified.error.acknowledged': 'Read the notice and tick the box.',
  'kasl.privacyRequests.unverified.error.requestedOn':
    'Enter the date of the verification request, between the day the request was received and today.',
  'kasl.privacyRequests.unverified.error.channel':
    'Choose the channel used to ask for verification.',
  'kasl.privacyRequests.unverified.error.method': 'Enter the verification you asked for.',
  'kasl.privacyRequests.unverified.error.reason': 'Choose why verification failed.',
  'kasl.privacyRequests.unverified.error.closingNote': 'Enter why you are closing now.',
  'kasl.privacyRequests.unverified.error.notifiedOn':
    'Enter the day you sent the notice, between the last verification request and today.',
};
