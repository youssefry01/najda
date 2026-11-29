import 'package:flutter/material.dart';

import '../../../../core/l10n/l10n_x.dart';
import '../../../../core/theme/app_palette.dart';
import '../../domain/incident.dart';

/// Shown to responders on an incident that hardware raised: which unit, how it was triggered and what its sensors
/// read, so a crew can judge what it is driving to. Nobody phoned this in, and the person the incident is filed
/// under is only the site's responsible contact, so this replaces the "reported for someone else" notice.
class DeviceIncidentCard extends StatelessWidget {
  const DeviceIncidentCard({required this.device, super.key});

  final DeviceIncidentInfo device;

  String _trigger(BuildContext context) {
    final l10n = context.l10n;
    switch (device.triggerType) {
      case DeviceTriggerType.button:
        return l10n.deviceTriggerButton;
      case DeviceTriggerType.autoFire:
        return l10n.deviceTriggerAutoFire;
      case DeviceTriggerType.panelAlarm:
        return l10n.deviceTriggerPanelAlarm;
      case null:
        return l10n.deviceIncidentBadge;
    }
  }

  String _reading(BuildContext context, String key, Object value) {
    final l10n = context.l10n;
    if (key == 'tempC' && value is num) return l10n.deviceReadingTemperature(value.toStringAsFixed(1));
    if (key == 'smoke') return l10n.deviceReadingSmoke(value.toString());
    if (key == 'flame') return value == true ? l10n.deviceReadingFlameDetected : l10n.deviceReadingFlameNone;
    return l10n.deviceReadingOther(key, value.toString());
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final p = context.palette;
    final readings = device.readings.entries.toList();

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
          Icon(Icons.sensors, size: 20, color: p.primary),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(l10n.deviceIncidentBadge, style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: p.text)),
                const SizedBox(height: 2),
                Text(l10n.deviceIncidentNote, style: TextStyle(fontSize: 12, color: p.textMuted)),
                const SizedBox(height: 8),
                Text(l10n.deviceIncidentUnit, style: TextStyle(fontSize: 12, color: p.textSubtle)),
                Text(device.label, style: TextStyle(fontSize: 14, color: p.text)),
                const SizedBox(height: 6),
                Text(l10n.deviceIncidentTrigger, style: TextStyle(fontSize: 12, color: p.textSubtle)),
                Text(_trigger(context), style: TextStyle(fontSize: 14, color: p.text)),
                const SizedBox(height: 6),
                Text(l10n.deviceReadingsTitle, style: TextStyle(fontSize: 12, color: p.textSubtle)),
                if (readings.isEmpty)
                  Text(l10n.deviceReadingsNone, style: TextStyle(fontSize: 13, fontStyle: FontStyle.italic, color: p.textMuted))
                else
                  for (final reading in readings)
                    Text(_reading(context, reading.key, reading.value), style: TextStyle(fontSize: 14, color: p.text)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}