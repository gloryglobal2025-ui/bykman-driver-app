import 'dart:async';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class ByKmanOverlaySetting extends StatefulWidget {
  const ByKmanOverlaySetting({super.key});

  @override
  State<ByKmanOverlaySetting> createState() => _ByKmanOverlaySettingState();
}

class _ByKmanOverlaySettingState extends State<ByKmanOverlaySetting>
    with WidgetsBindingObserver {
  static const _channel = MethodChannel('bykman/overlay');
  bool _running = false;
  bool _permission = false;
  bool _busy = false;
  String? _error;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android) return;
    WidgetsBinding.instance.addObserver(this);
    _refresh();
    _timer = Timer.periodic(const Duration(seconds: 2), (_) => _refresh());
  }

  Future<void> _refresh() async {
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android ||
        WidgetsBinding.instance.lifecycleState != AppLifecycleState.resumed) {
      return;
    }
    try {
      final status = await _channel.invokeMapMethod<String, dynamic>('status');
      if (mounted && status != null) {
        setState(() {
          _running = status['running'] == true;
          _permission = status['permission'] == true;
          _error = status['error'] as String?;
        });
      }
    } on PlatformException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } on MissingPluginException {
      if (mounted) {
        setState(() => _error = 'Floating button is unavailable in this build.');
      }
    }
  }

  Future<void> _change(bool enable) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await _refresh();
      if (!mounted) return;
      if (enable) {
        final confirmed = await showDialog<bool>(
          context: context,
          builder: (context) => AlertDialog(
            title: const Text('Display over other apps'),
            content: const Text(
                'Allow ByKman Driver to show a movable logo over other apps. '
                'It does not read their content or change your driver availability. '
                'A persistent notification provides a Stop action. Tap the logo to return, or close it to stop. '
                'After granting permission, return here and turn the button on again.'),
            actions: [
              TextButton(
                  onPressed: () => Navigator.pop(context, false),
                  child: const Text('Cancel')),
              TextButton(
                  onPressed: () => Navigator.pop(context, true),
                  child: Text(_permission ? 'Turn on' : 'Open Android settings')),
            ],
          ),
        );
        if (confirmed != true || !mounted) return;
        if (!_permission) {
          await _channel.invokeMethod<void>('permission');
          return;
        }
      }
      if (mounted) {
        await _channel.invokeMethod<void>(enable ? 'enable' : 'disable');
        await Future<void>.delayed(const Duration(milliseconds: 350));
        await _refresh();
      }
    } on PlatformException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
            content:
                Text(e.message ?? 'Could not change the floating button.')));
      }
    } on MissingPluginException {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
            content: Text('Floating button is unavailable in this build.')));
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _refresh();
  }

  @override
  void dispose() {
    _timer?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android) {
      return const SizedBox.shrink();
    }
    return SwitchListTile(
      title: const Text('ByKman floating button'),
      subtitle: Text(_error ??
          (_permission
              ? 'Drag to move, tap to return. Close or turn off to stop.'
              : 'Requires display-over-apps permission. Off by default.')),
      value: _running,
      onChanged: _busy ? null : _change,
    );
  }
}
