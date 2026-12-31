import 'package:flutter/material.dart';

import '../../../../core/l10n/l10n_x.dart';
import '../../../../core/theme/app_palette.dart';

/// Shown to a crew on an incident that came in by phone: the caller has no app, so nobody can answer in the chat and
/// there is no medical profile. Questions go to dispatch.
class PhoneReportCard extends StatelessWidget {
  const PhoneReportCard({required this.takenBy, super.key});

  /// The dispatcher who took the call.
  final String takenBy;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final p = context.palette;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: p.primary.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: p.primary.withValues(alpha: 0.45)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(Icons.phone_in_talk_outlined, size: 20, color: p.primary),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  l10n.phoneReportBadge(takenBy),
                  style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: p.text),
                ),
                const SizedBox(height: 2),
                Text(l10n.phoneReportNote, style: TextStyle(fontSize: 12, color: p.textMuted)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
