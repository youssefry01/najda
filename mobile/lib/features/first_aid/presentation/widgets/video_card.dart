import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';
import 'package:youtube_player_iframe/youtube_player_iframe.dart';

import '../../../../core/l10n/l10n_x.dart';
import '../../../../core/network/api_client.dart' show appConfigProvider;
import '../../../../core/theme/app_palette.dart';
import '../../../../core/widgets/app_button.dart';
import '../../domain/first_aid.dart';

/// YouTube's picture of the video. Nothing else of YouTube is loaded until the person presses play.
class VideoCard extends StatelessWidget {
  const VideoCard({required this.video, super.key});

  final FirstAidVideo video;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final p = context.palette;
    final title = video.title.resolve(Localizations.localeOf(context).languageCode);

    return Material(
      color: p.surface,
      clipBehavior: Clip.antiAlias,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(color: p.border),
      ),
      child: Semantics(
        button: true,
        label: l10n.firstAidPlay(title),
        child: InkWell(
          onTap: () => showModalBottomSheet<void>(
            context: context,
            isScrollControlled: true,
            useSafeArea: true,
            builder: (_) => _PlayerSheet(video: video, title: title),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              AspectRatio(
                aspectRatio: 16 / 9,
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    ColoredBox(color: p.surfaceAlt),
                    Image.network(
                      video.thumbnail.toString(),
                      fit: BoxFit.cover,
                      excludeFromSemantics: true,
                      errorBuilder: (_, _, _) => const SizedBox.shrink(),
                    ),
                    Center(
                      child: Container(
                        width: 56,
                        height: 56,
                        decoration: BoxDecoration(color: p.primary, shape: BoxShape.circle),
                        child: Icon(Icons.play_arrow_rounded, size: 34, color: p.onPrimary),
                      ),
                    ),
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: p.text),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      '${video.language == 'ar' ? l10n.firstAidVideoArabic : l10n.firstAidVideoEnglish} · ${video.source}',
                      style: TextStyle(fontSize: 12, color: p.textMuted),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PlayerSheet extends ConsumerStatefulWidget {
  const _PlayerSheet({required this.video, required this.title});

  final FirstAidVideo video;
  final String title;

  @override
  ConsumerState<_PlayerSheet> createState() => _PlayerSheetState();
}

class _PlayerSheetState extends ConsumerState<_PlayerSheet> {
  late final _controller = YoutubePlayerController.fromVideoId(
    videoId: widget.video.youtubeId,
    autoPlay: true,
    params: YoutubePlayerParams(
      // YouTube refuses to play for an app that does not say who it is.
      origin: ref.read(appConfigProvider).webAppUrl,
      strictRelatedVideos: true,
    ),
  );

  @override
  void dispose() {
    _controller.close();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return ColoredBox(
      color: p.background,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          YoutubePlayer(controller: _controller, autoFullScreen: false),
          Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  widget.title,
                  style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: p.text),
                ),
                const SizedBox(height: 4),
                Text(widget.video.source, style: TextStyle(fontSize: 13, color: p.textMuted)),
                const SizedBox(height: 16),
                AppButton(
                  label: context.l10n.firstAidOpenYoutube,
                  variant: AppButtonVariant.secondary,
                  onPressed: () => launchUrl(widget.video.page, mode: LaunchMode.externalApplication),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
