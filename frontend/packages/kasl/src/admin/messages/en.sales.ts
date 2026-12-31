import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koSales } from './ko.sales.ts';

export const enSales: Dictionary<typeof koSales> = {
  'kasl.businessInfo.title': 'Business information',
  'kasl.businessInfo.description':
    'A site that sells goods or paid services must show the information below so that visitors can identify the seller. Once saved, it appears at the bottom of every public page.',
  'kasl.businessInfo.description.basis.article':
    'Articles 10(1), 13(1) and 45(4)2; Enforcement Decree, Article 11-4',
  'kasl.businessInfo.description.basis.summary':
    'The operator of a cyber mall must show the trade name and representative, business address, phone number and email address, business registration number, terms of use and hosting service provider so that consumers can easily recognize them. Failing to do so can lead to an administrative fine of up to KRW 10 million.',
  'kasl.businessInfo.state.missing':
    'Some of the information to show visitors has not been entered. Fill in all the fields below and save.',
  'kasl.businessInfo.state.notReported':
    'The business information is being shown. The mail-order business report is still outstanding. After reporting, select "Reported" under "Mail-order business report" below and enter the report number.',
  'kasl.businessInfo.state.complete':
    'All business information has been entered and is shown at the bottom of every public page.',
  'kasl.businessInfo.section.seller': 'Seller',
  'kasl.businessInfo.sellerName': 'Trade name',
  'kasl.businessInfo.sellerName.none': 'Not set yet',
  'kasl.businessInfo.sellerName.help':
    'The name of the personal information controller in the privacy policy is shown as it is. If it differs from the trade name on the business registration certificate, change it on the screen below.',
  'kasl.businessInfo.sellerName.link': 'Change the controller name',
  'kasl.businessInfo.field.representative': 'Representative',
  'kasl.businessInfo.field.representative.help':
    'See the representative on the business registration certificate.',
  'kasl.businessInfo.field.address': 'Business address',
  'kasl.businessInfo.field.address.help':
    'See the place of business on the business registration certificate. If there are several, enter the one responsible for sales on this site.',
  'kasl.businessInfo.field.complaintAddress': 'Address for consumer complaints',
  'kasl.businessInfo.field.complaintAddress.help':
    'Enter it if buyers send returns or complaints to a place other than the business address. If left empty, only the business address is shown.',
  'kasl.businessInfo.field.phone': 'Phone number',
  'kasl.businessInfo.field.phone.help':
    'The number buyers call with questions. The contact form on the site may also show it as another way to reach you. Ask the department that handles customer questions. For example, 02-0000-0000',
  'kasl.businessInfo.field.email': 'Email address',
  'kasl.businessInfo.field.email.help':
    'The address buyers write to with questions. The contact form on the site may also show it as another way to reach you. Ask the department that handles customer questions. For example, help@example.org',
  'kasl.businessInfo.field.registrationNumber': 'Business registration number',
  'kasl.businessInfo.field.registrationNumber.help':
    'The 10-digit number on the business registration certificate. A link to the Fair Trade Commission page for this number is shown with it so that visitors can check the seller.',
  'kasl.businessInfo.field.hostingProvider': 'Hosting service provider',
  'kasl.businessInfo.field.hostingProvider.help':
    'The company that rents out the server or that was given the building of the site and the management of its server. The developer of this site entered the first value. Ask the developer or see the hosting contract to check whether it has changed.',
  'kasl.businessInfo.section.report': 'Mail-order business report',
  'kasl.businessInfo.field.mailOrderReport': 'Has the seller reported its mail-order business?',
  'kasl.businessInfo.field.mailOrderReport.lead':
    'A business that sells online must report its mail-order business and show visitors the report number and the agency that received it. Check the report certificate or the application history on Government24.',
  'kasl.businessInfo.field.mailOrderReport.basis.article': 'Articles 12(1) and 13(1)3',
  'kasl.businessInfo.field.mailOrderReport.basis.summary':
    'A mail-order business must report its trade name, address, phone number, email address, internet domain name and so on to the Fair Trade Commission or the local government, and must make the report number and the agency known when advertising. No report is needed if there were fewer than 50 mail-order transactions in the previous year or if the seller is a simplified taxpayer (Article 2 of the notice on exemption from the mail-order business report).',
  'kasl.businessInfo.report.REPORTED': 'Reported',
  'kasl.businessInfo.report.REPORTED.help':
    'The report number and the agency that received the report are shown to visitors.',
  'kasl.businessInfo.report.EXEMPT': 'Exempt from reporting',
  'kasl.businessInfo.report.EXEMPT.help':
    'No report is needed if there were fewer than 50 mail-order transactions in the previous year or if the seller is a simplified taxpayer under the Value-Added Tax Act. Check the number of transactions in the orders of this site and the tax type on the business registration certificate. Visitors see "Exempt from reporting".',
  'kasl.businessInfo.report.NOT_YET': 'Not reported yet',
  'kasl.businessInfo.report.NOT_YET.help':
    'The other information is saved and shown. Report to the local government of the place of business or on Government24, then enter the report number. It stays on the dashboard of super administrators as a task until then.',
  'kasl.businessInfo.field.mailOrderNumber': 'Mail-order business report number',
  'kasl.businessInfo.field.mailOrderNumber.help':
    'Enter the number on the report certificate as it is written.',
  'kasl.businessInfo.field.mailOrderAgency': 'Agency that received the report',
  'kasl.businessInfo.field.mailOrderAgency.help': 'The agency that issued the report certificate.',
  'kasl.businessInfo.report.change':
    'If anything in the mail-order business report (trade name, address, phone number, email address, internet domain and so on) changes, report the change to the same agency within {days} days (Enforcement Decree of the E-Commerce Act, Article 16(1)).',
  'kasl.businessInfo.section.safety': 'Purchase safety service',
  'kasl.businessInfo.field.purchaseSafety': 'Has the seller joined a purchase safety service?',
  'kasl.businessInfo.field.purchaseSafety.lead':
    'A seller that is paid before sending the goods must let buyers use an escrow service or consumer damage compensation insurance if they want to. Check the contract or the management screen of the payment agency, or the certificate of the purchase safety service.',
  'kasl.businessInfo.field.purchaseSafety.basis.article': 'Articles 24(2), 24(3) and 13(2)10',
  'kasl.businessInfo.field.purchaseSafety.basis.summary':
    'If a consumer chooses to use a purchase safety service, a seller that is paid in advance must conclude the contract. It does not apply to payments by credit card, or to goods supplied by transmission or whose delivery cannot be confirmed.',
  'kasl.businessInfo.safety.DEPOSIT': 'Joined an escrow service',
  'kasl.businessInfo.safety.DEPOSIT.help':
    'A third party holds the payment of the buyer and passes it to the seller after the goods arrive.',
  'kasl.businessInfo.safety.INSURANCE':
    'Joined consumer damage compensation insurance or a mutual aid association',
  'kasl.businessInfo.safety.INSURANCE.help':
    'An insurance company, a bank or a mutual aid association compensates buyers who do not receive the goods.',
  'kasl.businessInfo.safety.NOT_APPLICABLE': 'Not required to join',
  'kasl.businessInfo.safety.NOT_APPLICABLE.help':
    'The seller is paid only by credit card. A seller that also accepts bank transfers is required to join. Nothing about the purchase safety service is shown to visitors.',
  'kasl.businessInfo.field.purchaseSafetyProvider': 'Provider of the purchase safety service',
  'kasl.businessInfo.field.purchaseSafetyProvider.help':
    'The name of the provider on the certificate or the contract.',
  'kasl.businessInfo.field.purchaseSafetyRegistration':
    'Electronic finance registration number of the provider',
  'kasl.businessInfo.field.purchaseSafetyRegistration.help':
    'The registration number of the provider of the escrow service. See the certificate or the website of the provider.',
  'kasl.businessInfo.field.purchaseSafetyUrl': 'Web address for checking the service',
  'kasl.businessInfo.field.purchaseSafetyUrl.help':
    'The page where buyers can check that the seller has joined. Ask the provider for it. For example, https://example.org/escrow',
  'kasl.businessInfo.save': 'Save',

  'kasl.tradeRecords.title': 'Separated trade records',
  'kasl.tradeRecords.description':
    'Trade records of buyers who have withdrawn, and of completed trades by buyers who ordered without an account. They are kept apart from other information for the period set by law. Open them only when a buyer asks for their own trade records or when handling a dispute with a buyer.',
  'kasl.tradeRecords.description.basis.article':
    'Article 6, and Article 6 of its Enforcement Decree',
  'kasl.tradeRecords.description.basis.summary':
    'Sellers must keep records of labeling and advertising, contracts, payment and supply, and consumer complaints for set periods, and let consumers view their own trade records. Information that identifies the parties (name, address, email address and so on) may be kept with the trade records even if the consumer withdraws consent. Records kept only because the law requires it are kept apart from other personal information under Article 21(3) of the Personal Information Protection Act.',
  'kasl.tradeRecords.search.label': 'Find by buyer or trade number',
  'kasl.tradeRecords.search.help':
    'Enter part of the name, email address or phone number of the buyer, or of the order number. Use what the buyer gave with the request.',
  'kasl.tradeRecords.search.tooShort': 'Enter at least {min} characters to search.',
  'kasl.tradeRecords.result.title': 'Trade records found',
  'kasl.tradeRecords.list.caption': 'List of trade records found',
  'kasl.tradeRecords.list.summary': '{total} in total, the most recently separated first.',
  'kasl.tradeRecords.list.empty':
    'No trade records found. Records of buyers who have not withdrawn are on the screen for managing orders, and records past the retention period have been destroyed.',
  'kasl.tradeRecords.field.reference': 'Trade number',
  'kasl.tradeRecords.field.name': 'Buyer name',
  'kasl.tradeRecords.field.email': 'Buyer email address',
  'kasl.tradeRecords.field.phone': 'Buyer phone number',
  'kasl.tradeRecords.field.address': 'Buyer address',
  'kasl.tradeRecords.field.kinds': 'Kind of record',
  'kasl.tradeRecords.field.completedOn': 'Trade completed on',
  'kasl.tradeRecords.field.separatedOn': 'Separated on',
  'kasl.tradeRecords.field.bases': 'Retention period and basis',
  'kasl.tradeRecords.field.expiresOn': 'Destruction due',
  'kasl.tradeRecords.notCollected': 'No value kept',
  'kasl.tradeRecords.noName': 'Not collected',
  'kasl.tradeRecords.related.title': 'Other records with the same trade number',
  'kasl.tradeRecords.related.description':
    'Records created later for the same trade, such as a withdrawal or complaint handled after the first record was separated. Open a record to check that the buyer is the same.',
  'kasl.tradeRecords.related.open': 'Open {kinds} (completed {date})',
  'kasl.tradeRecords.open': 'Open record',
  'kasl.tradeRecords.detail.title': 'Contents of the trade record',
  'kasl.tradeRecords.close': 'Close',
  'kasl.tradeRecords.expiry':
    'The system destroys this record automatically on the due date. It cannot be edited or deleted on this screen. If it must be kept longer because of a dispute or an investigation, register a legal hold before the due date.',
  'kasl.tradeRecords.hold.link': 'Register a legal hold for this record',
  'kasl.tradeRecords.held':
    'A legal hold is registered, so this record is not destroyed even after the due date. The system destroys it automatically when the hold ends.',
};
