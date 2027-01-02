import 'dart:convert';

import 'package:flutter/foundation.dart';

import '../../guidance/domain/guidance.dart' show LocalizedText;

/// An awareness video. YouTube stores and plays it; we only hold the link.
@immutable
class FirstAidVideo {
  const FirstAidVideo({
    required this.youtubeId,
    required this.language,
    required this.title,
    required this.source,
  });

  factory FirstAidVideo.fromJson(Map<String, dynamic> json) => FirstAidVideo(
    youtubeId: json['youtubeId'] as String,
    language: json['language'] as String,
    title: LocalizedText.fromJson(json['title']),
    source: json['source'] as String,
  );

  final String youtubeId;

  /// The language spoken in the video (`en`, `ar`).
  final String language;
  final LocalizedText title;

  /// Who published it, shown as the credit.
  final String source;

  Uri get thumbnail => Uri.https('i.ytimg.com', '/vi/$youtubeId/hqdefault.jpg');
  Uri get page => Uri.https('www.youtube.com', '/watch', {'v': youtubeId});
}

/// A training centre advertising its courses. Booking and payment stay with the centre.
@immutable
class FirstAidPartner {
  const FirstAidPartner({
    required this.name,
    required this.logo,
    required this.description,
    required this.city,
    required this.offer,
    required this.offerEndsOn,
    required this.website,
    required this.phone,
    required this.whatsapp,
  });

  factory FirstAidPartner.fromJson(Map<String, dynamic> json) {
    final logo = json['logo'] as String?;
    final endsOn = json['offerEndsOn'] as String?;
    final website = json['website'] as String?;
    final whatsapp = json['whatsapp'] as String?;
    return FirstAidPartner(
      name: LocalizedText.fromJson(json['name']),
      logo: logo == null ? null : base64Decode(logo.substring(logo.indexOf(',') + 1)),
      description: LocalizedText.fromJson(json['description']),
      city: LocalizedText.fromJson(json['city']),
      offer: LocalizedText.tryFromJson(json['offer']),
      offerEndsOn: endsOn == null ? null : DateTime.parse(endsOn),
      website: website == null ? null : Uri.parse(website),
      phone: json['phone'] as String?,
      whatsapp: whatsapp == null ? null : Uri.https('wa.me', '/${whatsapp.replaceAll('+', '')}'),
    );
  }

  final LocalizedText name;
  final Uint8List? logo;
  final LocalizedText description;
  final LocalizedText city;
  final LocalizedText? offer;

  /// The last day of the offer.
  final DateTime? offerEndsOn;
  final Uri? website;
  final String? phone;
  final Uri? whatsapp;
}

/// What the backend publishes (`GET /api/first-aid`), edited by admins in the dashboard.
@immutable
class FirstAidContent {
  const FirstAidContent({required this.videos, required this.partners});

  factory FirstAidContent.fromJson(Map<String, dynamic> response) {
    final content = response['content'] as Map<String, dynamic>;
    return FirstAidContent(
      videos: [
        for (final video in content['videos'] as List<dynamic>)
          FirstAidVideo.fromJson(video as Map<String, dynamic>),
      ],
      partners: [
        for (final partner in content['partners'] as List<dynamic>)
          FirstAidPartner.fromJson(partner as Map<String, dynamic>),
      ],
    );
  }

  final List<FirstAidVideo> videos;
  final List<FirstAidPartner> partners;
}
