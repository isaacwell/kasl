/** 제공 기록·대장 화면의 문구. 법적 근거의 호 이름(`kasl.privacyProvisions.basis.*`)도 여기 둔다 */
export const enPrivacyProvisions = {
  'kasl.privacyProvisions.title': 'Disclosure ledger',
  'kasl.privacyProvisions.new': 'Record a disclosure',
  'kasl.privacyProvisions.ledgerSubject': 'Ledger records',
  'kasl.privacyProvisions.detail.title': 'Disclosure record',
  'kasl.privacyProvisions.duty':
    'When a data subject asks for access you must tell them about provisions to third parties. Recording each provision here lets you answer.',
  'kasl.privacyProvisions.duty.basis.article': 'Article 41 (1) item 4',
  'kasl.privacyProvisions.duty.basis.summary':
    'A data subject may ask to see how their personal information was provided to third parties. Even without a ledger you must be able to answer who received what.',
  'kasl.privacyProvisions.retention':
    'Provision records are destroyed automatically {years} years after the provision date. Your organization chose this period when the site was built, and it is stated in the privacy policy.',
  'kasl.privacyProvisions.retention.more':
    'The period is set in the system settings and cannot be changed on this screen. To change it, ask the site developer and update the privacy policy as well.',
  'kasl.privacyProvisions.list.help':
    'Record requests from investigative agencies (warrants and voluntary submissions) and uses or provisions for other purposes under the law in one ledger. Also record refusals and requests for a warrant. Material handed over from a legal hold also appears here.',
  'kasl.privacyProvisions.list.caption': 'Disclosure ledger',
  'kasl.privacyProvisions.list.summary': '{total} records',
  'kasl.privacyProvisions.list.empty': 'No disclosures have been recorded yet.',
  'kasl.privacyProvisions.column.name': 'Record',
  'kasl.privacyProvisions.column.kind': 'Type and outcome',
  'kasl.privacyProvisions.column.hold': 'Legal hold',
  'kasl.privacyProvisions.name': 'Disclosure record {id}',
  'kasl.privacyProvisions.none': 'None',
  'kasl.privacyProvisions.hold.name': 'Hold {id}',

  'kasl.privacyProvisions.useType.PURPOSE_OUT_USE': 'Use for another purpose',
  'kasl.privacyProvisions.useType.PURPOSE_OUT_USE.help':
    'Used inside the organization for a purpose other than the one it was collected for (including use by another department).',
  'kasl.privacyProvisions.useType.THIRD_PARTY': 'Provision to a third party',
  'kasl.privacyProvisions.useType.THIRD_PARTY.help': 'Given to someone outside the organization.',
  'kasl.privacyProvisions.status.PROVIDED': 'Provided (used)',
  'kasl.privacyProvisions.status.WARRANT_REQUESTED': 'Asked for a warrant',
  'kasl.privacyProvisions.status.REFUSED': 'Refused',
  'kasl.privacyProvisions.requestType.NONE': 'Not a request from an investigative agency',
  'kasl.privacyProvisions.requestType.NONE.help':
    'Used or provided for another purpose at the request of another body or for an internal need.',
  'kasl.privacyProvisions.requestType.WARRANT': 'Warrant',
  'kasl.privacyProvisions.requestType.WARRANT.help':
    'A request based on a search and seizure warrant or another court order.',
  'kasl.privacyProvisions.requestType.VOLUNTARY': 'Voluntary submission',
  'kasl.privacyProvisions.requestType.VOLUNTARY.help':
    'An investigative agency asked for data without a warrant. You may provide it only with a ground under Article 18(2) of the Personal Information Protection Act and the provision that supports it.',
  'kasl.privacyProvisions.voluntary.title': 'Voluntary submission needs a legal ground',
  'kasl.privacyProvisions.voluntary.privateNoI7':
    'Article 18(2) item 7 of the Personal Information Protection Act (criminal investigation) applies only to public institutions, so this site cannot rely on it. Even if the request cites item 7, you need another ground, such as a special provision of another law (item 2); if there is none, ask for a warrant or refuse.',

  'kasl.privacyProvisions.choice.required': 'Choose one.',
  'kasl.privacyProvisions.field.useType': 'Use or provision',
  'kasl.privacyProvisions.field.useType.help':
    'The ledger records uses for another purpose and provisions to third parties separately.',
  'kasl.privacyProvisions.ledgerBasis.article': 'Article 41 (1), Article 15',
  'kasl.privacyProvisions.ledgerBasis.summary':
    'Recorded so the site can answer a request to see to whom personal information was provided (Article 41 (1) item 4 of the Enforcement Decree of the Personal Information Protection Act). The items follow the ledger public institutions keep for use or provision for another purpose (Article 15 of the same Decree: the using or receiving body, the purpose, the legal basis, the items, the date, cycle or period, the form, and any limits or safeguards requested), without the name of the personal information file. This site is not subject to the duty in Article 15.',
  'kasl.privacyProvisions.field.requestType': 'Type of request',
  'kasl.privacyProvisions.field.requestType.help':
    'For a request from an investigative agency, the available legal ground and who notifies the data subject depend on whether it is a warrant or a voluntary submission.',
  'kasl.privacyProvisions.field.requestedOn': 'Date the request was received',
  'kasl.privacyProvisions.field.requestedOn.invalid':
    'The date the request was received must be today or earlier.',
  'kasl.privacyProvisions.field.requester': 'Requested by',
  'kasl.privacyProvisions.field.requester.help':
    'Enter the investigative agency and department that made the request.',
  'kasl.privacyProvisions.field.status': 'Outcome',
  'kasl.privacyProvisions.field.status.help': 'Record what you decided for each request.',
  'kasl.privacyProvisions.field.status.help.more':
    'Refusals and requests for a warrant must also be recorded so they can be checked later. A warrant is asked for only when an investigative agency made the request without one (voluntary submission).',
  'kasl.privacyProvisions.field.status.help.more.other':
    'Refusals must also be recorded so they can be checked later.',
  'kasl.privacyProvisions.field.recipientOrg': 'Using department or recipient',
  'kasl.privacyProvisions.field.recipientOrg.help':
    'The department that used the data for another purpose, or the body it was provided to. The ledger must include it.',
  'kasl.privacyProvisions.field.recipientOrg.required':
    'Enter the using department or the recipient.',
  'kasl.privacyProvisions.field.recipientContact': "Recipient's contact person",
  'kasl.privacyProvisions.field.recipientContact.help':
    "Enter the contact person's department, name and phone number.",
  'kasl.privacyProvisions.field.purpose': 'Purpose',
  'kasl.privacyProvisions.field.purpose.help':
    'Why the data was used or provided. The ledger must include it. Example: investigation of the case named in the request',
  'kasl.privacyProvisions.field.purpose.required': 'Enter the purpose of the use or provision.',
  'kasl.privacyProvisions.field.legalBasis': 'Legal ground',
  'kasl.privacyProvisions.field.legalBasis.help':
    'Personal information may be used or provided for another purpose only in the cases in Article 18(2) of the Personal Information Protection Act. Items 5 to 9 apply only to public institutions, so they are not listed (item 4 has been repealed). Even if a request cites an item that is not listed, use or provide the data only when a listed item actually applies.',
  'kasl.privacyProvisions.field.legalBasis.help.basis.article': 'Article 18 (2)',
  'kasl.privacyProvisions.field.legalBasis.help.basis.summary':
    'Personal information may be used or provided for another purpose only in the listed cases, such as separate consent or a special provision of another law. Items 5 to 9 are limited to public institutions.',
  'kasl.privacyProvisions.field.legalBasis.warrant':
    'For a warrant, the ground is the warrant. If it is not a warrant, change the type of request and choose an item of Article 18(2) of the Personal Information Protection Act.',
  'kasl.privacyProvisions.field.legalBasis.required':
    'Choose the legal ground (an item of Article 18(2) of the Personal Information Protection Act). Without a ground, data may not be used or provided for another purpose.',
  'kasl.privacyProvisions.basis.WARRANT': 'Warrant',
  'kasl.privacyProvisions.basis.none': 'Not applicable (not provided)',
  'kasl.privacyProvisions.basis.notProvided':
    'No legal basis is selected because nothing was provided. If the request cites a basis, enter it with the purpose.',
  'kasl.privacyProvisions.basis.A17_1_1':
    'Personal Information Protection Act, Article 17(1) item 1 (consent of the data subject)',
  'kasl.privacyProvisions.basis.A17_1_2':
    'Personal Information Protection Act, Article 17(1) item 2 (Article 15(1) item {n})',
  'kasl.privacyProvisions.basis.A17_4':
    'Personal Information Protection Act, Article 17(4) (provision reasonably related to the original purpose)',
  'kasl.privacyProvisions.basis.A18_2': 'Personal Information Protection Act, Article 18(2) {item}',
  'kasl.privacyProvisions.basis.contract':
    'Information collected to perform a contract cannot be provided on this basis. Obtain the data subject’s consent instead.',
  'kasl.privacyProvisions.basisItem.A18_2.1': 'item 1 (separate consent)',
  'kasl.privacyProvisions.basisItem.A18_2.2': 'item 2 (special provision of another law)',
  'kasl.privacyProvisions.basisItem.A18_2.3': 'item 3 (urgent interest of life, body or property)',
  'kasl.privacyProvisions.basisItem.A18_2.5':
    'item 5 (official duties, deliberated by the Personal Information Protection Commission)',
  'kasl.privacyProvisions.basisItem.A18_2.6':
    'item 6 (performing a treaty or international agreement)',
  'kasl.privacyProvisions.basisItem.A18_2.7': 'item 7 (criminal investigation and prosecution)',
  'kasl.privacyProvisions.basisItem.A18_2.8': 'item 8 (court proceedings)',
  'kasl.privacyProvisions.basisItem.A18_2.9': 'item 9 (executing a sentence or protective measure)',
  'kasl.privacyProvisions.basisItem.A18_2.10': 'item 10 (public health and public safety)',
  'kasl.privacyProvisions.basisItem.A17_1_2.2':
    'Article 15(1) item 2 (special provision of law, legal obligation)',
  'kasl.privacyProvisions.basisItem.A17_1_2.3':
    'Article 15(1) item 3 (official duties of a public institution)',
  'kasl.privacyProvisions.basisItem.A17_1_2.4':
    'Article 15(1) item 4 (entering into or performing a contract)',
  'kasl.privacyProvisions.basisItem.A17_1_2.5':
    'Article 15(1) item 5 (urgent interest of life, body or property)',
  'kasl.privacyProvisions.basisItem.A17_1_2.6':
    'Article 15(1) item 6 (legitimate interest of the controller)',
  'kasl.privacyProvisions.basisItem.A17_1_2.7':
    'Article 15(1) item 7 (public health and public safety)',
  'kasl.privacyProvisions.judgement.relevance': 'Relation to the original purpose',
  'kasl.privacyProvisions.judgement.relevance.help':
    'Enter how this provision relates to the purpose the information was first collected for. If provision is ongoing, it goes as is into the privacy policy draft. Example: needed to run the event people applied for together with a partner',
  'kasl.privacyProvisions.judgement.predictability': 'Predictability',
  'kasl.privacyProvisions.judgement.predictability.help':
    'Enter why data subjects could expect this provision, given how the information was collected or usual practice. If provision is ongoing, it goes as is into the privacy policy draft. Example: the application page names the co-host',
  'kasl.privacyProvisions.judgement.harm': 'Harm to the data subject',
  'kasl.privacyProvisions.judgement.harm.help':
    'Enter why this provision does not unfairly harm the data subject’s interests. If provision is ongoing, it goes as is into the privacy policy draft. Example: agreed to use it only for event notices and not pass it on',
  'kasl.privacyProvisions.judgement.safeguards': 'Safeguards',
  'kasl.privacyProvisions.judgement.safeguards.help':
    'Enter the safeguards used when providing, such as pseudonymisation or encryption. If provision is ongoing, it goes as is into the privacy policy draft. Example: the file is encrypted and the password is sent separately',
  'kasl.privacyProvisions.judgement.legitimateInterest': 'Legitimate interest',
  'kasl.privacyProvisions.judgement.legitimateInterest.help':
    'Enter the interest pursued and why it clearly overrides the data subject’s rights without going beyond a reasonable scope. Example: essential to stop repeated fraudulent applications, and only the items used for checking are provided',

  'kasl.privacyProvisions.tab.label': 'Disclosure ledger screens',
  'kasl.privacyProvisions.tab.records': 'Disclosure records',
  'kasl.privacyProvisions.tab.recipients': 'Recipient list',
  'kasl.privacyProvisions.field.entry': 'What are you recording?',
  'kasl.privacyProvisions.field.entry.help':
    'Choose the kind of disclosure. The fields and bases differ by kind.',
  'kasl.privacyProvisions.field.entry.help.more':
    'Regular provision to a set recipient within the original purpose is registered in the recipient list first, and only its rounds are recorded here. Other uses or provisions beyond the purpose are recorded as other.',
  'kasl.privacyProvisions.entry.REQUEST': 'Request from an investigative agency',
  'kasl.privacyProvisions.entry.REQUEST.help':
    'A warrant or voluntary-submission request that you met, refused, or answered by asking for a warrant.',
  'kasl.privacyProvisions.entry.RECIPIENT': 'Provision to a listed recipient',
  'kasl.privacyProvisions.entry.RECIPIENT.help':
    'One round of provision to a recipient in the recipient list. The recipient, purpose, items and basis come from the list.',
  'kasl.privacyProvisions.entry.OTHER': 'Other use or provision beyond the purpose',
  'kasl.privacyProvisions.entry.OTHER.help':
    'Use or third-party provision beyond the purpose, not at an investigator’s request. The basis is an item of Article 18(2) of the Personal Information Protection Act.',
  'kasl.privacyProvisions.field.legalBasis.help.more':
    'Third-party provision within the original purpose is not a provision beyond the purpose. Register it in the recipient list and record its rounds.',
  'kasl.privacyProvisions.field.recipientId': 'Recipient list entry',
  'kasl.privacyProvisions.field.recipientId.help':
    'Choose the active entry you provided to this time. Ended entries are not shown.',
  'kasl.privacyProvisions.field.recipientId.choose': 'Select',
  'kasl.privacyProvisions.field.recipientId.option': '{name}: {purpose}',
  'kasl.privacyProvisions.field.recipientId.required': 'Choose an entry of the recipient list.',
  'kasl.privacyProvisions.field.providedOn.period':
    'The date must fall between the entry’s start and end dates.',
  'kasl.privacyProvisions.field.providedOn.round.help':
    'Enter the date of this round. It cannot be before the entry’s start date.',
  'kasl.privacyProvisions.field.safeguards': 'Safeguards agreed with the recipient',
  'kasl.privacyProvisions.field.safeguards.help':
    'Enter any safeguards separately agreed with the recipient for this round. Leave it empty if none.',
  'kasl.privacyProvisions.round.recipientsFailed':
    'Could not load the recipient list. Please try again later.',
  'kasl.privacyProvisions.round.empty.title': 'No active recipients',
  'kasl.privacyProvisions.round.empty.body':
    'To record a round, register the recipient in the recipient list first.',
  'kasl.privacyProvisions.round.period': 'This entry was provided from {from} to {to}.',
  'kasl.privacyProvisions.round.summary': 'From the recipient list (revision {revision})',
  'kasl.privacyProvisions.round.copied': 'Copied from the recipient list (revision {revision})',
  'kasl.privacyProvisions.round.continuous':
    'This entry is provided on an ongoing basis. Access answers show the period from the list, so record a round only when you need to.',
  'kasl.privacyProvisions.round.recipientGone': 'The recipient list entry could not be found.',
  'kasl.privacyProvisions.round.recipientLink': 'View the recipient list entry',
  'kasl.privacyProvisions.scope.rule.unlisted':
    'This entry provides people outside the site’s records, so only the original-list method can be used.',
  'kasl.privacyProvisions.scope.rule.consent':
    'This entry relies on member consent, so only {kind} who consented on the date provided are included. The original-list method cannot be used.',
  'kasl.privacyProvisions.scope.rule.kind': 'This entry provides {kind} only.',
  'kasl.privacyProvisions.field.legalBasisNote': 'Provision relied on',
  'kasl.privacyProvisions.field.legalBasisNote.help':
    'Enter the law and article relied on. Required for a voluntary submission, or when the basis is a special provision of another law.',
  'kasl.privacyProvisions.field.legalBasisNote.required':
    'Enter the provision relied on. It is required for a voluntary submission, or when the basis is a special provision of another law.',
  'kasl.privacyProvisions.field.items': 'Items and scope',
  'kasl.privacyProvisions.field.items.help':
    'Which personal information was used or provided, and how much. The ledger records only the items and scope, so do not enter the personal information itself. Example: name and email of 3 members who joined in January 2026',
  'kasl.privacyProvisions.field.items.required': 'Enter the items and scope.',
  'kasl.privacyProvisions.field.providedOn': 'Date provided (used)',
  'kasl.privacyProvisions.field.providedOn.help':
    'The date kept in the ledger. Enter the day the data was actually provided or used.',
  'kasl.privacyProvisions.field.providedOn.required':
    'Enter the date provided (used). It must be today or earlier.',
  'kasl.privacyProvisions.field.periodNote': 'Frequency and period',
  'kasl.privacyProvisions.field.periodNote.help':
    'If provided several times or regularly, enter the frequency and period.',
  'kasl.privacyProvisions.field.form': 'Form of provision',
  'kasl.privacyProvisions.field.form.help': 'Document, file, viewing on site and so on.',
  'kasl.privacyProvisions.field.limitationRequest': 'Restrictions and safeguards requested',
  'kasl.privacyProvisions.field.limitationRequest.help':
    'When providing to a third party you must ask the recipient in writing to limit the purpose and method of use or to take the necessary safeguards. Enter what you asked and how. Example: asked by official letter to use it only for the stated purpose and destroy it afterwards',
  'kasl.privacyProvisions.field.limitationRequest.help.basis.article': 'Article 18 (5)',
  'kasl.privacyProvisions.field.limitationRequest.help.basis.summary':
    'When providing personal information to a third party for another purpose, the controller must ask the recipient to limit the purpose and method of use or to prepare the necessary safeguards.',
  'kasl.privacyProvisions.field.limitationRequest.warrant':
    'A provision under a warrant was not your decision, so this is optional. Enter it if you asked for anything. Example: asked to destroy it once the investigation ends',
  'kasl.privacyProvisions.field.limitationRequest.required':
    'Enter the restrictions or safeguards you asked the recipient to take (Article 18(5) of the Personal Information Protection Act).',
  'kasl.privacyProvisions.field.visibility': 'In the data subject’s access response',
  'kasl.privacyProvisions.field.visibility.help':
    'Choose whether this provision appears under "provisions to third parties" when the data subject asks for access. The law sets no rule for this, so you decide. Write down your reason for later reference.',
  'kasl.privacyProvisions.field.visibility.help.more':
    'The law does not say whether a provision to an investigative agency may be left out. In cases about telecom operators, courts held a refusal unlawful where no rule required secrecy, and allowed it where such a rule existed.',
  'kasl.privacyProvisions.field.hiddenBasis': 'Legal ground for hiding',
  'kasl.privacyProvisions.field.hiddenBasis.help':
    'Enter the law and article that require secrecy. Hiding without a ground may infringe the right of access. Example: ○○ Act, Article ○ (○) (duty of secrecy)',
  'kasl.privacyProvisions.field.hiddenBasis.required': 'Enter the legal ground for hiding.',
  'kasl.privacyProvisions.field.choiceReason': 'Reason for the choice',
  'kasl.privacyProvisions.field.choiceReason.required':
    'Enter why you chose this. It is kept in the audit log.',

  'kasl.privacyProvisions.new.help':
    'Record each request when you handle it. Fields marked "(required)" cannot be left empty: they are needed to answer an access request from a data subject or to check that the provision was lawful. Each field explains why it is asked.',
  'kasl.privacyProvisions.save.new': 'Add to the ledger',
  'kasl.privacyProvisions.save.edit': 'Save changes',
  'kasl.privacyProvisions.saved.new': 'Disclosure record {id} was added to the ledger.',
  'kasl.privacyProvisions.saved.edit': 'Disclosure record {id} was updated.',
  'kasl.privacyProvisions.notFound.title': 'Disclosure record not found',
  'kasl.privacyProvisions.notFound.body': 'Check the address or choose it again from the ledger.',
  'kasl.privacyProvisions.detail.created': 'Recorded by {name} at {at}.',
  'kasl.privacyProvisions.detail.updated': 'Last changed by {name} at {at}.',
  'kasl.privacyProvisions.record.title': 'Ledger entry',
  'kasl.privacyProvisions.edit.action': 'Edit',
  'kasl.privacyProvisions.edit.page': 'Edit provision record {id}',
  'kasl.privacyProvisions.edit.document': 'Edit provision record',
  'kasl.privacyProvisions.hold.title': 'This record is linked to a legal hold',
  'kasl.privacyProvisions.hold.body':
    'Material handed over under legal hold {id}. While the hold is active this record is not destroyed.',
  'kasl.privacyProvisions.hold.link': 'Go to legal holds',

  'kasl.privacyProvisions.export.help':
    'Records entered in the period go into a CSV file with the columns of the ledger form. For data subjects, only the method and count of each group are included. You can download up to one year at a time. The download is kept in the audit log with your reason.',
  'kasl.privacyProvisions.export.action': 'Download the ledger',
  'kasl.privacyProvisions.column.subjects': 'Data subjects',
  'kasl.privacyProvisions.field.reason': 'Reason for the change',
  'kasl.privacyProvisions.field.reason.help':
    'Enter what you change and why. It is kept in the audit log.',
  'kasl.privacyProvisions.field.reason.required':
    'Enter the reason for the change. It is kept in the audit log.',

  'kasl.privacyProvisions.scope.title': 'Data subjects',
  'kasl.privacyProvisions.scope.help':
    'Record the data subjects of this provision in groups. When a data subject requests access, this record answers the third-party provision status.',
  'kasl.privacyProvisions.scope.help.more':
    'Use separate groups for different kinds (members, form submitters) or different ways of choosing. For people this site has no record of (paper lists, other systems), record where the original list is kept instead of names or contacts. Entrustment to a trustee is not third-party provision and is not recorded here.',
  'kasl.privacyProvisions.scope.detail.help':
    'When a data subject on this list requests access, this provision is shown to them. People whose source record was destroyed leave the list; only the count remains.',
  'kasl.privacyProvisions.scope.none': 'No groups are recorded.',
  'kasl.privacyProvisions.scope.required': 'Add at least one group of data subjects.',
  'kasl.privacyProvisions.scope.limit': 'You can add up to {max} groups.',
  'kasl.privacyProvisions.scope.add': 'Add a group',
  'kasl.privacyProvisions.scope.name': 'Group {n}',
  'kasl.privacyProvisions.scope.heading': 'Group {n}: {method}',
  'kasl.privacyProvisions.scope.remove': 'Remove group {n}',
  'kasl.privacyProvisions.scope.method': 'How to choose',
  'kasl.privacyProvisions.scope.method.PICKED': 'Chosen people',
  'kasl.privacyProvisions.scope.method.PICKED.help':
    'Some specific people were provided. Find and choose them.',
  'kasl.privacyProvisions.scope.method.GROUP': 'Group',
  'kasl.privacyProvisions.scope.method.GROUP.help':
    'Everyone, or everyone matching conditions, was provided. The list as of a date is saved and does not change later.',
  'kasl.privacyProvisions.scope.method.UNLISTED': 'People not recorded on this site',
  'kasl.privacyProvisions.scope.method.UNLISTED.help':
    'People this site has no record of, such as a paper list or another system.',
  'kasl.privacyProvisions.scope.kind': 'Kind of data subject',
  'kasl.privacyProvisions.scope.kind.help':
    'Choose which records the data subjects come from, such as members or form submissions.',
  'kasl.privacyProvisions.scope.kind.choose': 'Select',
  'kasl.privacyProvisions.scope.kind.required': 'Choose the kind of data subject.',
  'kasl.privacyProvisions.scope.picked': 'People whose data was provided',
  'kasl.privacyProvisions.scope.picked.help':
    'Find and choose the people in {kind} whose data was provided.',
  'kasl.privacyProvisions.scope.picked.required':
    'Choose at least one person whose data was provided.',
  'kasl.privacyProvisions.scope.condition': 'Conditions',
  'kasl.privacyProvisions.scope.confirm': 'The data of these {count} people was provided',
  'kasl.privacyProvisions.scope.confirm.help':
    '{summary}. Check that the count is right. The confirmed list is fixed.',
  'kasl.privacyProvisions.scope.confirm.required':
    'Preview the count and confirm that the data of those people was provided.',
  'kasl.privacyProvisions.scope.countChanged':
    'The list changed after you confirmed it. Preview the count again and confirm.',
  'kasl.privacyProvisions.scope.group.fixed':
    'The conditions and list of a group are not changed here. If they are wrong, rebuild the list under Data subjects above.',
  'kasl.privacyProvisions.scope.description': 'Who they are',
  'kasl.privacyProvisions.scope.description.help':
    'Enter a description of these people. Do not enter names or contacts.',
  'kasl.privacyProvisions.scope.description.required': 'Enter who they are.',
  'kasl.privacyProvisions.scope.sourceLocation': 'Where the original list is',
  'kasl.privacyProvisions.scope.sourceLocation.help':
    'Enter where the original list is kept. When a data subject asks for access, check this original for that person.',
  'kasl.privacyProvisions.scope.sourceLocation.required':
    'Enter where the original list is. You check it when you answer an access request.',
  'kasl.privacyProvisions.scope.approxCount': 'Approximate number',
  'kasl.privacyProvisions.scope.approxCount.help': 'Enter a number if you know it.',
  'kasl.privacyProvisions.scope.approxCount.invalid': 'Enter the approximate number as 0 or more.',
  'kasl.privacyProvisions.scope.people': 'People',
  'kasl.privacyProvisions.scope.count': '{atRecord} when recorded · {now} now',
  'kasl.privacyProvisions.scope.count.gone': ' ({gone} destroyed)',
  'kasl.privacyProvisions.scope.count.approx': 'about {count}',
  'kasl.privacyProvisions.scope.count.unknown': 'number not recorded',
  'kasl.privacyProvisions.scope.line.PICKED': '{kind}: {count}',
  'kasl.privacyProvisions.scope.line.GROUP': '{summary}: {count}',
  'kasl.privacyProvisions.scope.line.UNLISTED': 'People not recorded on this site',

  'kasl.privacyProvisions.rebuild.action': 'Rebuild the list of group {n}',
  'kasl.privacyProvisions.rebuild.title': 'Rebuild the list',
  'kasl.privacyProvisions.rebuild.help':
    'If the current list ({summary}) is wrong, rebuild it with the same or new conditions and a new date. The old and new counts are kept in the audit log.',
  'kasl.privacyProvisions.rebuild.reason.help':
    'Enter why you rebuild it. It is kept in the audit log.',
  'kasl.privacyProvisions.rebuild.submit': 'Rebuild the list',
  'kasl.privacyProvisions.rebuild.noKind':
    'This kind of data subject is not available now, so the list cannot be rebuilt.',
  'kasl.privacyProvisions.rebuild.done': 'Rebuilt the list. It has {count} people now.',

  'kasl.privacyProvisions.series.title': 'Rounds of a regular provision',
  'kasl.privacyProvisions.series.help':
    'Record each round of a regular provision separately. Each round has its own people, and when a data subject asks for access, only the rounds that person is in are shown.',
  'kasl.privacyProvisions.series.list': 'Rounds of this provision',
  'kasl.privacyProvisions.series.item': 'Provision record {id} ({on})',
  'kasl.privacyProvisions.series.current': '(this record)',
  'kasl.privacyProvisions.next.action': 'Record the next round from this record',
  'kasl.privacyProvisions.next.title': 'Recording the next round of provision record {id}',
  'kasl.privacyProvisions.next.body':
    'The recipient, purpose, basis, items, requested limits and groups were copied. Enter the new date provided and the list date of each group, and confirm the counts again.',

  'kasl.provisionRecipients.title': 'Recipient list',
  'kasl.provisionRecipients.new': 'Register a recipient',
  'kasl.provisionRecipients.description':
    'Register here when you provide personal information to a set recipient repeatedly. Entries are used for ledger rounds, member consent items and access answers.',
  'kasl.provisionRecipients.description.more':
    'Requests from investigative agencies and one-off uses or provisions beyond the purpose are recorded directly as disclosure records, not here.',
  'kasl.provisionRecipients.description.basis.article': 'Article 17(1)',
  'kasl.provisionRecipients.description.basis.summary':
    'Personal information may be provided to a third party with the data subject’s consent, or within the purpose for which it was collected under a special provision of law and similar grounds.',
  'kasl.provisionRecipients.list.caption': 'Recipient list',
  'kasl.provisionRecipients.list.summary': '{total} in total',
  'kasl.provisionRecipients.list.empty': 'No recipients registered yet.',
  'kasl.provisionRecipients.column.period': 'Period',
  'kasl.provisionRecipients.column.rounds': 'Ledger rounds',
  'kasl.provisionRecipients.column.revision': 'Revision',
  'kasl.provisionRecipients.period.active': 'Since {from}',
  'kasl.provisionRecipients.period.ended': '{from} to {to} (ended)',
  'kasl.provisionRecipients.rounds': '{count}',
  'kasl.provisionRecipients.revision': 'Revision {revision}',

  'kasl.provisionRecipients.field.thirdParty.short': 'Third-party check',
  'kasl.provisionRecipients.field.thirdParty':
    'I confirmed the recipient is a third party, not a processor',
  'kasl.provisionRecipients.field.thirdParty.help':
    'A body that processes information on your behalf is a processor; list it under outsourcing in the privacy policy instead. Confirm the recipient is a third party.',
  'kasl.provisionRecipients.field.thirdParty.help.more':
    'The Supreme Court held that outsourcing is a transfer for the outsourcer’s own work and interest (2016Do13263). A transfer for the recipient’s own work and interest is a third-party provision.',
  'kasl.provisionRecipients.field.thirdParty.help.basis.article': 'Article 7(2)',
  'kasl.provisionRecipients.field.thirdParty.help.basis.summary':
    'A third party under Article 17 of the Personal Information Protection Act is anyone other than the data subject and the controller, excluding the data subject’s agent and processors.',
  'kasl.provisionRecipients.field.thirdParty.required':
    'Confirm that the recipient is a third party, not a processor.',
  'kasl.provisionRecipients.field.name': 'Recipient',
  'kasl.provisionRecipients.field.name.help':
    'Enter the name of the receiving organisation or company.',
  'kasl.provisionRecipients.field.name.help.more':
    'Use the formal name so data subjects can recognise it. Register each recipient separately.',
  'kasl.provisionRecipients.field.name.required': 'Enter the recipient.',
  'kasl.provisionRecipients.field.contact': 'Recipient contact',
  'kasl.provisionRecipients.field.contact.help':
    'Enter a department, phone number or email data subjects can contact. Required when provision relies on consent.',
  'kasl.provisionRecipients.field.contact.required': 'Enter the recipient contact.',
  'kasl.provisionRecipients.field.purpose': 'Recipient’s purpose',
  'kasl.provisionRecipients.field.purpose.help':
    'Enter what the recipient uses the information for. It goes as is into the privacy policy draft and, when provided on member consent, into the consent notice. Example: checking participants and sending the schedule of a jointly held event',
  'kasl.provisionRecipients.field.purpose.required': 'Enter the recipient’s purpose.',
  'kasl.provisionRecipients.field.items': 'Items provided',
  'kasl.provisionRecipients.field.items.help':
    'Enter the name of every item provided, without shortening the list to "etc." It goes as is into the privacy policy draft and, when provided on member consent, into the consent notice. Example: name, phone number, email',
  'kasl.provisionRecipients.field.items.required': 'Enter the items provided.',
  'kasl.provisionRecipients.field.recipientRetention': 'Retention by the recipient',
  'kasl.provisionRecipients.field.recipientRetention.help':
    'Enter how long the recipient keeps and uses the information. Required when provision relies on consent. It goes as is into the privacy policy draft and the member consent notice. Example: until 3 months after the event ends',
  'kasl.provisionRecipients.field.recipientRetention.required':
    'Enter the retention by the recipient.',
  'kasl.provisionRecipients.field.basisArticle': 'Basis of provision',
  'kasl.provisionRecipients.field.basisArticle.help':
    'Choose the article of the Personal Information Protection Act this provision relies on. It cannot be changed after registration.',
  'kasl.provisionRecipients.field.basisArticle.help.more':
    'Provision within the original purpose relies on Article 17 of the Personal Information Protection Act; provision beyond it on Article 18(2) of the same Act. Requests from investigative agencies go to disclosure records, not here.',
  'kasl.provisionRecipients.field.basisArticle.help.basis.article': 'Articles 17(1), 17(4), 18(2)',
  'kasl.provisionRecipients.field.basisArticle.help.basis.summary':
    'Provision is allowed with consent or within the purpose of collection under a special provision of law and similar grounds, and without consent within a scope reasonably related to the original purpose. Provision beyond the purpose is allowed only in the cases of Article 18(2).',
  'kasl.provisionRecipients.article.A17_1_1': 'Article 17(1) item 1: consent of the data subject',
  'kasl.provisionRecipients.article.A17_1_1.help':
    'Provide after informing of the recipient, purpose, items, period, and the right to refuse and its disadvantage, and obtaining consent.',
  'kasl.provisionRecipients.article.A17_1_2':
    'Article 17(1) item 2: within the purpose of collection',
  'kasl.provisionRecipients.article.A17_1_2.help':
    'Provide information collected without consent, such as under a special provision of law, within that purpose.',
  'kasl.provisionRecipients.article.A17_4':
    'Article 17(4): provision reasonably related to the original purpose',
  'kasl.provisionRecipients.article.A17_4.help':
    'This is without consent, so enter your judgement on the four considerations.',
  'kasl.provisionRecipients.article.A18_2': 'Article 18(2): provision beyond the purpose',
  'kasl.provisionRecipients.article.A18_2.help':
    'Repeated provision to a set recipient beyond the original purpose. Choose the applicable item.',
  'kasl.provisionRecipients.fixed.help':
    'This cannot be changed after registration. To change it, end this entry and register a new one.',
  'kasl.provisionRecipients.field.consentSource': 'Where consent is obtained',
  'kasl.provisionRecipients.field.consentSource.help':
    'Choose where data subjects give their consent.',
  'kasl.provisionRecipients.consentSource.MEMBER_ITEM':
    'Consent items at sign-up and in My information',
  'kasl.provisionRecipients.consentSource.MEMBER_ITEM.help':
    'Saving creates a member consent item. It appears from the next sign-up, and existing members can consent in My information.',
  'kasl.provisionRecipients.consentSource.MEMBER_ITEM.unavailable':
    'This site does not use member accounts, so this cannot be chosen.',
  'kasl.provisionRecipients.consentSource.OUTSIDE': 'Elsewhere (paper, another system, etc.)',
  'kasl.provisionRecipients.consentSource.OUTSIDE.help':
    'Consent obtained outside this site. Enter where it was obtained and where the record is kept.',
  'kasl.provisionRecipients.field.consentOutsideNote': 'Where consent was obtained and recorded',
  'kasl.provisionRecipients.field.consentOutsideNote.help':
    'Enter the form or system name and where consent records are kept. When a data subject asks for access, check these records to see whether that person consented.',
  'kasl.provisionRecipients.field.consentOutsideNote.required':
    'Enter where consent was obtained and where the record is kept.',
  'kasl.provisionRecipients.field.refusal': 'Disadvantage of refusing consent',
  'kasl.provisionRecipients.field.refusal.help':
    'Data subjects must be told they may refuse and of any disadvantage. Choose whether there is a disadvantage.',
  'kasl.provisionRecipients.field.refusal.help.basis.article': 'Article 17(2) item 5',
  'kasl.provisionRecipients.field.refusal.help.basis.summary':
    'When obtaining consent, inform of the right to refuse and, if any, the disadvantage of refusing.',
  'kasl.provisionRecipients.refusal.NONE': 'No disadvantage for refusing',
  'kasl.provisionRecipients.refusal.EXISTS': 'There is a disadvantage for refusing',
  'kasl.provisionRecipients.field.refusalDisadvantage': 'The disadvantage',
  'kasl.provisionRecipients.field.refusalDisadvantage.help':
    'Enter only what data subjects cannot use if they do not consent. When provided on member consent, it is shown as is in the consent notice. Example: cannot apply for jointly held events',
  'kasl.provisionRecipients.field.refusalDisadvantage.required': 'Enter the disadvantage.',
  'kasl.provisionRecipients.contract':
    'Information collected to perform a contract cannot be provided to a third party on this basis, so that item cannot be chosen. Obtain the data subject’s consent instead.',
  'kasl.provisionRecipients.field.basisItem.A17_1_2':
    'Basis on which the information was collected',
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help':
    'Only information collected under the items of the Personal Information Protection Act below can be provided on this basis, within that purpose. Choose the applicable item. Item 3 (official duties of a public institution) applies only to public institutions, so it is not listed.',
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help.basis.article': 'Article 17(1) item 2',
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help.basis.summary':
    'Information collected under Article 15(1) items 2, 3 and 5 to 7 may be provided within the purpose of collection.',
  'kasl.provisionRecipients.field.basisItem.A18_2': 'Item for provision beyond the purpose',
  'kasl.provisionRecipients.field.basisItem.A18_2.help':
    'Choose the applicable item. Items 5 to 9 apply only to public institutions, so they are not listed.',
  'kasl.provisionRecipients.field.basisItem.A18_2.help.basis.article': 'Article 18(2)',
  'kasl.provisionRecipients.field.basisItem.A18_2.help.basis.summary':
    'Unless it may unfairly harm the interests of the data subject or a third party, information may be provided beyond the purpose in each listed case. Items 5 to 9 are limited to public institutions.',
  'kasl.provisionRecipients.field.basisItem.required': 'Choose the applicable item.',
  'kasl.provisionRecipients.separateConsent.subject': 'Separate consent',
  'kasl.provisionRecipients.separateConsent':
    'Consent to provision beyond the purpose must be obtained apart from other consents, and the data subject must be told of the recipient, purpose, items, period, and the right to refuse and its disadvantage.',
  'kasl.provisionRecipients.separateConsent.basis.article': 'Article 18(3)',
  'kasl.provisionRecipients.separateConsent.basis.summary':
    'When obtaining separate consent, inform of the recipient, purpose, items, retention period, and the right to refuse and its disadvantage.',
  'kasl.provisionRecipients.field.legalBasisNote.help':
    'Enter the name of the law and the article and paragraph relied on. It goes as is into the basis in the privacy policy draft. Example: ○○ Act, Article ○ (○)',
  'kasl.provisionRecipients.judgement.subject': 'Judgement record',
  'kasl.provisionRecipients.judgement.A17_4.help':
    'Provision without consent must consider the four points below. Enter how you judged each.',
  'kasl.provisionRecipients.judgement.A17_4.basis.article': 'Article 14-2(1)',
  'kasl.provisionRecipients.judgement.A17_4.basis.summary':
    'Consider relation to the original purpose, predictability, whether it unfairly harms the data subject, and safeguards such as pseudonymisation or encryption.',
  'kasl.provisionRecipients.judgement.legitimate.help':
    'This information was collected for a legitimate interest. Enter why that interest clearly overrides the data subject’s rights.',
  'kasl.provisionRecipients.judgement.legitimate.basis.article': 'Article 15(1) item 6',
  'kasl.provisionRecipients.judgement.legitimate.basis.summary':
    'Where necessary for the controller’s legitimate interest and clearly overriding the data subject’s rights, closely related to that interest and within a reasonable scope.',
  'kasl.provisionRecipients.judgement.required': 'Enter {field}.',
  'kasl.provisionRecipients.continuousCheck.subject': 'Ongoing provision',
  'kasl.provisionRecipients.continuousCheck':
    'If provision without consent continues, publish the judgement criteria in the privacy policy, and the privacy officer must check that provision follows them.',
  'kasl.provisionRecipients.continuousCheck.basis.article': 'Article 14-2(2)',
  'kasl.provisionRecipients.continuousCheck.basis.summary':
    'Where additional provision occurs continuously, publish the criteria for the considerations in the privacy policy and have the privacy officer check compliance with them.',
  'kasl.provisionRecipients.field.basisReason': 'Reason for this basis',
  'kasl.provisionRecipients.field.basisReason.help':
    'No legal standard sets this, so you decide. Enter why this provision fits the basis you chose. Example: separate consent for this provision was obtained at sign-up',
  'kasl.provisionRecipients.field.deliveryReason.help':
    'No legal standard sets this, so you decide. Enter why it is provided that way. Example: the list is sent once for each event',
  'kasl.provisionRecipients.field.basisReason.help.more':
    'Recording why this provision falls under the basis helps you explain it when a data subject asks for access or when your organization runs its checks.',
  'kasl.provisionRecipients.field.basisReason.required': 'Enter the reason for this basis.',
  'kasl.provisionRecipients.field.subjectType': 'Kind of people whose data is provided',
  'kasl.provisionRecipients.field.subjectType.help':
    'Choose whose records are provided. Ledger rounds can include only this kind of people.',
  'kasl.provisionRecipients.field.subjectType.consent':
    'To use member consent items, choose a kind that can have member consent items.',
  'kasl.provisionRecipients.subjectType.UNLISTED': 'People outside the site’s records',
  'kasl.provisionRecipients.subjectType.UNLISTED.help':
    'People with no record on this site. Rounds record only where the original list is kept.',
  'kasl.provisionRecipients.field.delivery': 'How it is provided',
  'kasl.provisionRecipients.field.delivery.help':
    'Choose whether you provide in rounds or continuously over a period.',
  'kasl.provisionRecipients.field.delivery.help.more':
    'Ongoing provision appears in access answers as a period, and ledger rounds are recorded only when needed. No legal standard sets this, so enter a reason.',
  'kasl.provisionRecipients.delivery.PER_ROUND': 'In rounds',
  'kasl.provisionRecipients.delivery.PER_ROUND.help':
    'Record a ledger round each time; access answers show each round.',
  'kasl.provisionRecipients.delivery.CONTINUOUS': 'Ongoing',
  'kasl.provisionRecipients.delivery.CONTINUOUS.help':
    'Provided continuously over a period, such as a system link. Access answers show the period.',
  'kasl.provisionRecipients.field.deliveryReason': 'Reason for how it is provided',
  'kasl.provisionRecipients.field.deliveryReason.required':
    'Enter the reason for how it is provided.',
  'kasl.provisionRecipients.field.overseas': 'Provision abroad',
  'kasl.provisionRecipients.field.overseas.help':
    'If the recipient is abroad or views the information from abroad, it is a transfer abroad. Choose whether this applies.',
  'kasl.provisionRecipients.field.overseas.help.basis.article': 'Article 28-8(1)',
  'kasl.provisionRecipients.field.overseas.help.basis.summary':
    'Providing personal information abroad (including being viewed from abroad) requires one of the listed grounds, such as separate consent to the transfer.',
  'kasl.provisionRecipients.overseas.NO': 'Not provided abroad',
  'kasl.provisionRecipients.overseas.YES': 'Provided abroad',
  'kasl.provisionRecipients.field.visibility.help':
    'Choose whether this provision is shown when the person requests access. If hidden, enter the basis.',
  'kasl.provisionRecipients.field.startedOn': 'Start date',
  'kasl.provisionRecipients.field.startedOn.help':
    'Enter the first date of provision. Ledger rounds can be recorded from this date.',
  'kasl.provisionRecipients.field.startedOn.required': 'Enter the start date.',
  'kasl.provisionRecipients.field.reason.help':
    'Enter why you are changing it. The revision goes up, and rounds already recorded keep their revision.',
  'kasl.provisionRecipients.save.new': 'Register',
  'kasl.provisionRecipients.save.edit': 'Save changes',
  'kasl.provisionRecipients.saved.new': 'Registered {name} in the recipient list.',
  'kasl.provisionRecipients.saved.edit': 'Updated {name}.',
  'kasl.provisionRecipients.notFound.title': 'Recipient not found',
  'kasl.provisionRecipients.notFound.body': 'The address is wrong. Choose again from the list.',
  'kasl.provisionRecipients.detail.title': 'Recipient',
  'kasl.provisionRecipients.detail.meta':
    'Revision {revision}, {rounds} ledger rounds. Registered by {name} at {at}.',
  'kasl.provisionRecipients.policy.title': 'Reflect this in the privacy policy',
  'kasl.provisionRecipients.policy.body':
    'Third-party provision must be described in the privacy policy. Reflect what you registered or changed.',
  'kasl.provisionRecipients.policy.memberConsent':
    'The consent item appears from the next sign-up. Existing members can consent in My information.',
  'kasl.provisionRecipients.policy.link': 'Go to the privacy policy drafting assistant',
  'kasl.provisionRecipients.ended.title': 'This entry has ended',
  'kasl.provisionRecipients.ended.body': 'Ended on {on}. Reason: {reason}',
  'kasl.provisionRecipients.ended.summary': 'Registered details',
  'kasl.provisionRecipients.edit.title': 'Edit',
  'kasl.provisionRecipients.edit.page': 'Edit {name}',
  'kasl.provisionRecipients.edit.document': 'Edit recipient',
  'kasl.provisionRecipients.edit.help':
    'The article, where consent is obtained and the kind of people cannot be changed. To change them, end this entry and register a new one.',
  'kasl.provisionRecipients.end.title': 'End',
  'kasl.provisionRecipients.end.help':
    'When you no longer provide, enter the end date and reason. Ended entries are kept and appear in access answers as a period.',
  'kasl.provisionRecipients.end.action': 'End this entry',
  'kasl.provisionRecipients.end.dialog':
    'Stop providing to {name}? An ended entry cannot be reopened.',
  'kasl.provisionRecipients.end.endedOn': 'End date',
  'kasl.provisionRecipients.end.endedOn.help': 'Enter the last date of provision.',
  'kasl.provisionRecipients.end.endedOn.invalid':
    'The end date must be on or after the start date and no later than today.',
  'kasl.provisionRecipients.end.reason': 'Reason for ending',
  'kasl.provisionRecipients.end.reason.help': 'Enter why it ends, such as the end of a contract.',
  'kasl.provisionRecipients.end.reason.required': 'Enter the reason for ending.',
  'kasl.provisionRecipients.end.done': 'Ended {name}.',

  'kasl.noticeReview.title': 'Third-party provision to check for the notice',
  'kasl.noticeReview.help':
    'Third-party provision recorded from {from} to {to} and recipients provided continuously in that period. For each candidate that may be left out, choose whether it is included and enter a reason.',
  'kasl.noticeReview.help.more':
    'The law does not settle every case of leaving out provision to investigators or under legal obligations. Decide yourself and record the reason.',
  'kasl.noticeReview.help.basis.article': 'Article 15-3(2) and (3)',
  'kasl.noticeReview.help.basis.summary':
    'Data subjects whose information was provided under a special provision of law or legal obligation are excluded from the notice, and information provided under the Protection of Communications Secrets Act and similar is excluded from it.',
  'kasl.noticeReview.caption': 'Third-party provision in the notice period',
  'kasl.noticeReview.summary': '{count} groups',
  'kasl.noticeReview.empty': 'No third-party provision was recorded in this period.',
  'kasl.noticeReview.column.recipients': 'Recipients',
  'kasl.noticeReview.column.count': 'Records',
  'kasl.noticeReview.column.candidate': 'May be left out',
  'kasl.noticeReview.continuous': 'Ongoing',
  'kasl.noticeReview.count': '{count}',
  'kasl.noticeReview.candidate.none': 'No',
  'kasl.noticeReview.candidate.INVESTIGATION': 'Candidate: provided to investigators',
  'kasl.noticeReview.candidate.INVESTIGATION.help':
    'Provided to investigators. Provision under the Protection of Communications Secrets Act and similar may be left out.',
  'kasl.noticeReview.candidate.LEGAL_DUTY': 'Candidate: legal obligation',
  'kasl.noticeReview.candidate.LEGAL_DUTY.help':
    'Provided under a special provision of law or legal obligation. Those data subjects may be left out of the notice.',
  'kasl.noticeReview.group.name': '{basis}: {recipients}',
  'kasl.noticeReview.checks.legend': 'Whether candidates are in the notice',
  'kasl.noticeReview.checks.help':
    'For each candidate, choose whether it is in this notice and enter a reason.',
  'kasl.noticeReview.checks.choose': 'Choose whether it is in the notice.',
  'kasl.noticeReview.checks.in': 'Included in the notice',
  'kasl.noticeReview.checks.out': 'Not included in the notice',
  'kasl.noticeReview.checks.reason': 'Reason for {name}',
  'kasl.noticeReview.checks.reason.help':
    'Enter why it is in or out. It is kept with the notice record.',
  'kasl.noticeReview.checks.reason.required': 'Enter a reason.',
  'kasl.noticeReview.checks.required':
    'For every candidate, choose whether it is in the notice and enter a reason.',
};
