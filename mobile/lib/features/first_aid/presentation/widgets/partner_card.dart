import 'package:flutter/material.dart';
import 'package:intl/intl.dart' show DateFormat;
import 'package:url_launcher/url_launcher.dart';

import '../../../../core/l10n/l10n_x.dart';
import '../../../../core/theme/app_palette.dart';
import '../../../../core/widgets/app_card.dart';
import '../../domain/first_aid.dart';

class PartnerCard extends StatelessWidget {
  const PartnerCard({required this.partner, super.key});

  final FirstAidPartner partner;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final p = context.palette;
    final locale = Localizations.localeOf(context).languageCode;
    final endsOn = partner.offerEndsOn;
    final phone = partner.phone;

    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          CentreHeader(
            name: partner.name.resolve(locale),
            city: partner.city.resolve(locale),
            logo: partner.logo == null ? null : Image.memory(partner.logo!, fit: BoxFit.contain),
          ),
          const SizedBox(height: 12),
          Text(
            partner.description.resolve(locale),
            style: TextStyle(fontSize: 14, height: 1.45, color: p.textMuted),
          ),
          if (partner.offer case final offer?) ...[
            const SizedBox(height: 12),
            OfferLabel(
              text: offer.resolve(locale),
              note: endsOn == null ? null : l10n.firstAidOfferEnds(DateFormat.yMMMMd(locale).format(endsOn)),
            ),
          ],
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            children: [
              for (final (icon, label, address) in [
                (Icons.language_rounded, l10n.firstAidWebsite, partner.website),
                (Icons.phone_outlined, phone ?? '', phone == null ? null : Uri(scheme: 'tel', path: phone.replaceAll(' ', ''))),
                (Icons.chat_outlined, l10n.firstAidWhatsapp, partner.whatsapp),
              ])
                if (address != null)
                  TextButton.icon(
                    onPressed: () => launchUrl(address, mode: LaunchMode.externalApplication),
                    icon: Icon(icon, size: 18),
                    label: Text(label, textDirection: address.scheme == 'tel' ? TextDirection.ltr : null),
                  ),
            ],
          ),
        ],
      ),
    );
  }
}

/// A centre's logo, name and city.
class CentreHeader extends StatelessWidget {
  const CentreHeader({required this.name, required this.city, super.key, this.logo});

  final String name;
  final String city;
  final Widget? logo;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Row(
      children: [
        Container(
          width: 52,
          height: 52,
          clipBehavior: Clip.antiAlias,
          decoration: BoxDecoration(color: p.surfaceAlt, borderRadius: BorderRadius.circular(12)),
          child: logo ?? Icon(Icons.school_outlined, color: p.primary),
        ),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(name, style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: p.text)),
              Text(city, style: TextStyle(fontSize: 13, color: p.textMuted)),
            ],
          ),
        ),
      ],
    );
  }
}

/// What NAJDA users get at a centre.
class OfferLabel extends StatelessWidget {
  const OfferLabel({required this.text, super.key, this.note});

  final String text;
  final String? note;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: p.success.withValues(alpha: 0.1),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        children: [
          Icon(Icons.local_offer_outlined, size: 18, color: p.success),
          const SizedBox(width: 8),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(text, style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, color: p.text)),
                if (note case final note?) Text(note, style: TextStyle(fontSize: 12, color: p.textMuted)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
