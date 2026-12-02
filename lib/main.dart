import 'dart:io' show Platform;
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

const _ch = MethodChannel('app_privacy/native');

void main() => runApp(const PrivacyApp());

class PrivacyApp extends StatelessWidget {
  const PrivacyApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
        title: 'App Privacy',
        debugShowCheckedModeBanner: false,
        theme: ThemeData(colorSchemeSeed: const Color(0xFF3D5AFE), useMaterial3: true),
        darkTheme: ThemeData(
            colorSchemeSeed: const Color(0xFF3D5AFE), useMaterial3: true, brightness: Brightness.dark),
        home: Platform.isAndroid ? const HomePage() : const _Unsupported(),
      );
}

class _Unsupported extends StatelessWidget {
  const _Unsupported();

  @override
  Widget build(BuildContext context) => const Scaffold(
        body: Center(
          child: Padding(
            padding: EdgeInsets.all(32),
            child: Text(
              'Blurring other apps works on Android only. iOS does not allow one app to draw over another.',
              textAlign: TextAlign.center,
            ),
          ),
        ),
      );
}

class AppInfo {
  const AppInfo(this.package, this.label);
  final String package;
  final String label;
}

class HomePage extends StatefulWidget {
  const HomePage({super.key});

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> with WidgetsBindingObserver {
  List<AppInfo> _apps = [];
  Set<String> _protected = {};
  double _blur = 40;
  bool _paused = false;
  bool _serviceOn = false;
  bool _loading = true;
  String _query = '';
  final Map<String, Future<Uint8List?>> _icons = {};

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _load();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _refreshService();
  }

  Future<void> _refreshService() async {
    final on = await _ch.invokeMethod<bool>('isServiceOn') ?? false;
    if (mounted && on != _serviceOn) setState(() => _serviceOn = on);
  }

  Future<void> _load() async {
    final list = await _ch.invokeListMethod<Map>('getApps') ?? [];
    final st = await _ch.invokeMapMethod<String, dynamic>('getState') ?? {};
    if (!mounted) return;
    setState(() {
      _apps = [for (final m in list) AppInfo(m['package'] as String, m['label'] as String)];
      _protected = ((st['protected'] as List?) ?? const []).cast<String>().toSet();
      _blur = ((st['blur'] as num?) ?? 40).toDouble();
      _paused = (st['paused'] as bool?) ?? false;
      _serviceOn = (st['serviceOn'] as bool?) ?? false;
      _loading = false;
    });
  }

  Future<void> _toggleApp(String pkg, bool on) async {
    setState(() => on ? _protected.add(pkg) : _protected.remove(pkg));
    await _ch.invokeMethod('setProtected', _protected.toList());
  }

  Future<Uint8List?> _icon(String pkg) =>
      _icons.putIfAbsent(pkg, () => _ch.invokeMethod<Uint8List>('getIcon', pkg));

  @override
  Widget build(BuildContext context) {
    final q = _query.trim().toLowerCase();
    final shown = _apps
        .where((a) => q.isEmpty || a.label.toLowerCase().contains(q) || a.package.contains(q))
        .toList()
      ..sort((a, b) {
        final pa = _protected.contains(a.package), pb = _protected.contains(b.package);
        if (pa != pb) return pa ? -1 : 1;
        return a.label.toLowerCase().compareTo(b.label.toLowerCase());
      });

    return Scaffold(
      appBar: AppBar(title: const Text('App Privacy')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : Column(
              children: [
                if (!_serviceOn)
                  _SetupCard(onOpen: () => _ch.invokeMethod('openAccessibilitySettings')),
                SwitchListTile(
                  title: const Text('Protection'),
                  subtitle: Text(_paused ? 'Paused. Nothing is blurred.' : 'On for the apps you pick below'),
                  value: !_paused,
                  onChanged: (v) async {
                    setState(() => _paused = !v);
                    await _ch.invokeMethod('setPaused', !v);
                  },
                ),
                ListTile(
                  title: const Text('Blur strength'),
                  subtitle: Slider(
                    min: 10,
                    max: 100,
                    divisions: 18,
                    label: '${_blur.round()}',
                    value: _blur,
                    onChanged: (v) => setState(() => _blur = v),
                    onChangeEnd: (v) => _ch.invokeMethod('setBlur', v.round()),
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
                  child: TextField(
                    decoration: const InputDecoration(
                      prefixIcon: Icon(Icons.search),
                      hintText: 'Search apps',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                    onChanged: (v) => setState(() => _query = v),
                  ),
                ),
                Expanded(
                  child: ListView.builder(
                    itemCount: shown.length,
                    itemBuilder: (context, i) {
                      final a = shown[i];
                      final on = _protected.contains(a.package);
                      return ListTile(
                        leading: SizedBox(
                          width: 40,
                          height: 40,
                          child: FutureBuilder<Uint8List?>(
                            future: _icon(a.package),
                            builder: (_, snap) => snap.data == null
                                ? const Icon(Icons.apps)
                                : Image.memory(snap.data!, gaplessPlayback: true),
                          ),
                        ),
                        title: Text(a.label),
                        subtitle: Text(on ? 'Blurred when open' : a.package,
                            maxLines: 1, overflow: TextOverflow.ellipsis),
                        trailing: Switch(value: on, onChanged: (v) => _toggleApp(a.package, v)),
                        onTap: () => _toggleApp(a.package, !on),
                      );
                    },
                  ),
                ),
              ],
            ),
    );
  }
}

class _SetupCard extends StatelessWidget {
  const _SetupCard({required this.onOpen});
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Card(
      color: cs.errorContainer,
      margin: const EdgeInsets.all(12),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('One-time setup', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 6),
            const Text(
              'Turn on "App Privacy" in Accessibility settings. This is how the app knows which app is open '
              'so it can blur it. Android shows a warning because this permission can read the screen, '
              'but this app only checks the name of the open app. Nothing is stored or sent anywhere.',
            ),
            const SizedBox(height: 10),
            FilledButton(onPressed: onOpen, child: const Text('Open Accessibility settings')),
          ],
        ),
      ),
    );
  }
}
