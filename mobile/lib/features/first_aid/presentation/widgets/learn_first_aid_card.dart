import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/l10n/l10n_x.dart';
import '../../../../core/router/app_router.dart';
import '../../../../core/theme/app_palette.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../incident/application/active_incident_provider.dart';

/// The way in from the home screen. Gone while the person has an active report: nothing competes with an emergency.
class LearnFirstAidCard extends ConsumerWidget {
  const LearnFirstAidCard({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (ref.watch(activeIncidentProvider) != null) return const SizedBox.shrink();
    final l10n = context.l10n;
    final p = context.palette;

    return Padding(
      padding: const EdgeInsets.only(top: 24),
      child: AppCard(
        onTap: () => context.push(Routes.firstAid),
        child: Row(
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: p.primary.withValues(alpha: 0.1),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Icon(Icons.volunteer_activism_outlined, color: p.primary),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    l10n.firstAidTitle,
                    style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: p.text),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    l10n.firstAidCardBody,
                    style: TextStyle(fontSize: 13, height: 1.35, color: p.textMuted),
                  ),
                ],
              ),
            ),
            Icon(Icons.chevron_right_rounded, color: p.textMuted),
          ],
        ),
      ),
    );
  }
}
