import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/l10n/l10n_x.dart';
import '../../../core/theme/app_palette.dart';
import '../../../core/widgets/app_button.dart';
import '../../../core/widgets/app_card.dart';
import '../../../core/widgets/back_header.dart';
import '../../../core/widgets/screen_scaffold.dart';
import '../../../core/widgets/states.dart';
import '../../auth/application/auth_controller.dart';
import '../../auth/domain/role.dart';
import '../application/first_aid_provider.dart';
import '../domain/first_aid.dart';
import 'widgets/partner_card.dart';
import 'widgets/video_card.dart';

/// "Learn first aid": awareness videos, what a course teaches, and the training centres that advertise here.
/// Only the videos and centres come from the server, so the page is useful without a connection too.
class FirstAidScreen extends ConsumerWidget {
  const FirstAidScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final p = context.palette;
    final section = ref.watch(firstAidProvider);
    final content = section.value ?? const FirstAidContent(videos: [], partners: []);
    final isCitizen = ref.watch(currentUserProvider)?.role == Role.citizen;

    return ScreenScaffold(
      scroll: true,
      onRefresh: () => ref.refresh(firstAidProvider.future).then((_) {}, onError: (_) {}),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          BackHeader(title: l10n.firstAidTitle),
          Text(
            l10n.firstAidDescription,
            style: TextStyle(fontSize: 14, height: 1.5, color: p.textMuted),
          ),
          if (section.isLoading && !section.hasValue)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 40),
              child: LoadingView(label: l10n.commonLoading),
            )
          else if (section.hasError && !section.hasValue)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 24),
              child: ErrorView(
                message: l10n.firstAidLoadError,
                retryLabel: l10n.commonRetry,
                onRetry: () => ref.invalidate(firstAidProvider),
              ),
            ),
          if (content.videos.isNotEmpty) ...[
            _Title(l10n.firstAidVideosTitle),
            for (final video in content.videos)
              Padding(padding: const EdgeInsets.only(bottom: 12), child: VideoCard(video: video)),
            Text(
              l10n.firstAidNumberNote,
              style: TextStyle(fontSize: 12, height: 1.45, color: p.textMuted),
            ),
          ],
          _Title(l10n.firstAidTopicsTitle),
          AppCard(
            child: Column(
              children: [
                for (final (icon, title, body) in [
                  (Icons.monitor_heart_outlined, l10n.firstAidTopicCprTitle, l10n.firstAidTopicCprBody),
                  (Icons.air_rounded, l10n.firstAidTopicChokingTitle, l10n.firstAidTopicChokingBody),
                  (Icons.healing_outlined, l10n.firstAidTopicBleedingTitle, l10n.firstAidTopicBleedingBody),
                  (Icons.local_fire_department_outlined, l10n.firstAidTopicBurnsTitle, l10n.firstAidTopicBurnsBody),
                ])
                  _Topic(icon: icon, title: title, body: body),
              ],
            ),
          ),
          _Title(l10n.firstAidPartnersTitle),
          if (content.partners.isNotEmpty) ...[
            for (final partner in content.partners)
              Padding(padding: const EdgeInsets.only(bottom: 12), child: PartnerCard(partner: partner)),
            Padding(
              padding: const EdgeInsets.only(bottom: 16),
              child: Text(
                l10n.firstAidPartnerNote,
                style: TextStyle(fontSize: 12, height: 1.45, color: p.textMuted),
              ),
            ),
          ],
          const _Invitation(),
          if (isCitizen) ...[
            _Title(l10n.firstAidReadyTitle),
            Text(
              l10n.firstAidReadyBody,
              style: TextStyle(fontSize: 14, height: 1.5, color: p.textMuted),
            ),
            const SizedBox(height: 12),
            AppButton(
              label: l10n.firstAidReadyAction,
              onPressed: () => context.push('/citizen/account/become-responder'),
            ),
          ],
          const SizedBox(height: 16),
        ],
      ),
    );
  }
}

class _Title extends StatelessWidget {
  const _Title(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: 28, bottom: 12),
    child: Text(
      text,
      style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: context.palette.text),
    ),
  );
}

class _Topic extends StatelessWidget {
  const _Topic({required this.icon, required this.title, required this.body});

  final IconData icon;
  final String title;
  final String body;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: p.primary),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: p.text)),
                Text(body, style: TextStyle(fontSize: 13, height: 1.4, color: p.textMuted)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// For training centres: what a listing looks like, and how to get one. The sample names no real or invented centre.
class _Invitation extends StatelessWidget {
  const _Invitation();

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final p = context.palette;
    return AppCard(
      color: p.primary.withValues(alpha: 0.06),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            l10n.firstAidInviteTitle,
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: p.text),
          ),
          const SizedBox(height: 6),
          Text(
            l10n.firstAidInviteBody,
            style: TextStyle(fontSize: 14, height: 1.45, color: p.textMuted),
          ),
          const SizedBox(height: 14),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                CentreHeader(name: l10n.firstAidSampleName, city: l10n.firstAidSampleCity),
                const SizedBox(height: 12),
                OfferLabel(text: l10n.firstAidSampleOffer),
              ],
            ),
          ),
          const SizedBox(height: 6),
          Text(
            l10n.firstAidSampleCaption,
            textAlign: TextAlign.center,
            style: TextStyle(fontSize: 12, color: p.textMuted),
          ),
          const SizedBox(height: 12),
          AppButton(
            label: l10n.firstAidInviteAction,
            variant: AppButtonVariant.secondary,
            onPressed: () => context.push('/support'),
          ),
        ],
      ),
    );
  }
}
