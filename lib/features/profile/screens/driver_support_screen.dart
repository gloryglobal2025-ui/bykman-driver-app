import 'package:flutter/material.dart';
import 'package:get/get.dart';
import 'package:ride_sharing_user_app/data/api_checker.dart';
import 'package:ride_sharing_user_app/data/api_client.dart';
import 'package:ride_sharing_user_app/helper/display_helper.dart';

class DriverSupportScreen extends StatefulWidget {
  const DriverSupportScreen({super.key});

  @override
  State<DriverSupportScreen> createState() => _DriverSupportScreenState();
}

class _DriverSupportScreenState extends State<DriverSupportScreen> {
  static const _base = '/api/driver/support';
  final _api = Get.find<ApiClient>();
  Map<String, dynamic>? _summary;
  Map<String, dynamic>? _history;
  Map<String, dynamic>? _requests;
  bool _loading = true;
  bool _busy = false;
  bool _acknowledged = false;
  String? _error;

  static int _integer(dynamic value) => int.tryParse('$value') ?? 0;
  static bool _yes(dynamic value) => value == true || value == 1 || value == '1';
  static String _money(dynamic value) {
    final minor = _integer(value);
    return 'GHS ${minor ~/ 100}.${(minor.abs() % 100).toString().padLeft(2, '0')}';
  }

  Map<String, dynamic> get _settings =>
      Map<String, dynamic>.from(_summary?['settings'] ?? {});

  @override
  void initState() {
    super.initState();
    _load();
  }

  bool _success(Response response) {
    if (response.statusCode == 200 || response.statusCode == 201) return true;
    if (response.statusCode == 401) {
      ApiChecker.checkApi(response);
    } else {
      final body = response.body;
      final message = body is Map ? body['message'] : null;
      showCustomSnackBar(message?.toString() ?? response.statusText ?? 'Unable to contact support service.');
    }
    return false;
  }

  Future<void> _load() async {
    if (mounted) setState(() { _loading = true; _error = null; });
    try {
      final response = await _api.getData('$_base/summary');
      if (!_success(response)) throw const FormatException('Support summary unavailable.');
      final summary = Map<String, dynamic>.from(response.body['data']);
      if (summary['currency'] != 'GHS' || _integer(summary['minor_unit']) != 100) {
        throw const FormatException('Unsupported support currency.');
      }
      if (!mounted) return;
      setState(() { _summary = summary; _acknowledged = false; _history = null; _requests = null; });
      await _page(false, 1);
      if (mounted) await _page(true, 1);
    } catch (_) {
      if (mounted) setState(() { _summary = null; _error = 'Driver support could not be loaded. Please retry.'; });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _page(bool requests, int page) async {
    final response = await _api.getData('$_base/${requests ? 'requests' : 'history'}?page=$page');
    if (!_success(response) || !mounted) return;
    final data = Map<String, dynamic>.from(response.body['data']);
    setState(() {
      if (requests) { _requests = data; } else { _history = data; }
    });
  }

  Future<void> _paginate(bool requests, int page) async {
    setState(() => _busy = true);
    try {
      await _page(requests, page);
    } catch (_) {
      showCustomSnackBar('Unable to load records. Please retry.');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _consent(bool accepted) async {
    final confirmed = await showDialog<bool>(context: context, builder: (context) => AlertDialog(
      title: Text(accepted ? 'Accept voluntary contributions?' : 'Revoke consent?'),
      content: Text(accepted
          ? 'I have read the displayed terms and voluntarily agree to the stated contributions. Approval does not pay money and insurance is not guaranteed.'
          : 'Stop future contributions under this consent. Existing funded and owed records remain.'),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancel')),
        TextButton(onPressed: () => Navigator.pop(context, true), child: Text(accepted ? 'Accept terms' : 'Revoke consent')),
      ],
    ));
    if (confirmed != true || !mounted) return;
    setState(() => _busy = true);
    try {
      final response = await _api.postData('$_base/consent', {
        'version': _integer(_settings['version']), 'accepted': accepted,
      });
      final success = _success(response);
      if (success) showCustomSnackBar(accepted ? 'Consent accepted.' : 'Consent revoked.', isError: false);
      if (success || response.statusCode == 409) await _load();
    } catch (_) {
      showCustomSnackBar('Consent result unavailable. Refresh before trying again.');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _request(String kind) async {
    final available = _integer(_summary?['available_savings_minor']);
    final body = await Navigator.of(context).push<Map<String, dynamic>>(MaterialPageRoute(
      builder: (_) => _SupportRequestScreen(kind: kind, availableMinor: available),
    ));
    if (body == null || !mounted) return;
    setState(() => _busy = true);
    try {
      final response = await _api.postData('$_base/requests', body);
      if (_success(response)) {
        showCustomSnackBar('Submitted for manual review. No payout has occurred.', isError: false);
        await _load();
      } else {
        if (response.statusCode == 0 || response.statusCode == 1) {
          showCustomSnackBar('Submission result unknown. Refresh request status before submitting again.');
        }
        await _load();
      }
    } catch (_) {
      showCustomSnackBar('Submission result unknown. Refresh request status before submitting again.');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Widget _section(String title, List<Widget> children) => Card(
    child: Padding(padding: const EdgeInsets.all(16), child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [Text(title, style: Theme.of(context).textTheme.titleLarge), const SizedBox(height: 12), ...children],
    )),
  );

  Widget _records(bool requests) {
    final page = requests ? _requests : _history;
    final rows = page?['data'] as List? ?? [];
    return _section(requests ? 'Request status' : 'Contribution history', [
      if (page == null) ...[
        const Text('Records could not be loaded.'),
        TextButton(onPressed: _busy ? null : () => _paginate(requests, 1), child: const Text('Retry records')),
      ] else if (rows.isEmpty) const Text('No records yet.'),
      for (final row in rows) Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: SelectableText(requests
            ? '${row['kind']} - ${_money(row['amount_minor'])}\nStatus: ${row['status']} (review only, not payment)\n${row['created_at']}\nReason: ${row['reason']}\nDecision: ${row['decision_reason'] ?? 'Awaiting review'}'
            : 'Trip: ${row['trip_id']}\n${row['created_at']} - ${row['payment_method']} - ${row['funding_status']}\nNet earnings: ${_money(row['net_minor'])}\nSavings: ${_money(row['savings_minor'])}\nAssistance: ${_money(row['assistance_minor'])}\nInsurance: ${_money(row['insurance_minor'])}\nProvider recorded: ${row['insurance_provider'] ?? 'None'}'),
      ),
      if (page != null) Wrap(spacing: 12, crossAxisAlignment: WrapCrossAlignment.center, children: [
        TextButton(onPressed: !_busy && _integer(page['current_page']) > 1
            ? () => _paginate(requests, _integer(page['current_page']) - 1) : null, child: const Text('Previous')),
        Text('Page ${page['current_page']} of ${page['last_page']}'),
        TextButton(onPressed: !_busy && _integer(page['current_page']) < _integer(page['last_page'])
            ? () => _paginate(requests, _integer(page['current_page']) + 1) : null, child: const Text('Next')),
      ]),
    ]);
  }

  @override
  Widget build(BuildContext context) {
    final settings = _settings;
    final consent = _summary?['consent'];
    final accepted = consent is Map && _yes(consent['accepted']);
    final current = accepted && _integer(consent['version']) == _integer(settings['version']);
    final enabled = _yes(settings['enabled']);
    final insurance = _yes(settings['insurance_enabled']) && '${settings['insurance_provider'] ?? ''}'.trim().isNotEmpty;
    final rates = _summary?['rates_basis_points'] as Map? ?? {};
    return Scaffold(
      appBar: AppBar(title: const Text('Driver support'), actions: [
        IconButton(tooltip: 'Refresh support balances and status', onPressed: _busy || _loading ? null : _load, icon: const Icon(Icons.refresh)),
      ]),
      body: _loading ? const Center(child: CircularProgressIndicator()) : _summary == null
          ? Center(child: Padding(padding: const EdgeInsets.all(24), child: Column(mainAxisSize: MainAxisSize.min, children: [
              Text(_error ?? 'Support unavailable.'),
              TextButton(onPressed: _load, child: const Text('Retry')),
            ])))
          : RefreshIndicator(onRefresh: () async { if (!_busy) await _load(); }, child: ListView(
              physics: const AlwaysScrollableScrollPhysics(), padding: const EdgeInsets.all(16), children: [
                if (_busy) const LinearProgressIndicator(),
                _section('Voluntary support in Ghana', [
                  Text(enabled ? 'Programme enabled. ${current ? 'Current consent accepted.' : 'No current consent; collection is inactive.'}' : 'Programme disabled. No new contributions are collected.'),
                  const SizedBox(height: 8),
                  const Text('Approvals are manual review decisions only. They do not pay money. Payouts are not enabled. Insurance contributions do not guarantee a policy, cover or claim payment.'),
                  const Text('Cash contributions owed are not funded or available to withdraw. Amounts are in GHS; 100 pesewas = GHS 1.00.'),
                ]),
                _section('Balances and contribution rates', [
                  for (final kind in ['savings', 'assistance', 'insurance']) Padding(
                    padding: const EdgeInsets.only(bottom: 12),
                    child: Text('${kind.capitalizeFirst}: ${(_integer(rates[kind]) / 100).toStringAsFixed(2)}% of net driver earnings${kind == 'insurance' ? (insurance ? '' : ' (collection disabled)') : ''}\nFunded: ${_money(_summary!['funded'][ '${kind}_minor'])}\nOwed, not funded: ${_money(_summary!['owed']['${kind}_minor'])}'),
                  ),
                  Text('Reserved savings (pending + approved): ${_money(_summary!['reserved_savings_minor'])}'),
                  Text('Available funded savings to request: ${_money(_summary!['available_savings_minor'])}'),
                  Text('Insurance provider: ${insurance ? settings['insurance_provider'] : 'Not active'}'),
                ]),
                _section('Terms and consent', [
                  Text('Terms version ${settings['version'] ?? 'unavailable'}'),
                  SelectableText('${settings['terms'] ?? 'Terms unavailable; acceptance disabled.'}'),
                  const SizedBox(height: 12),
                  Text(current ? 'Accepted current terms.' : accepted ? 'Previous consent is outdated. Read and accept the new terms to resume collection.' : 'Consent not accepted or revoked.'),
                  if (!current) CheckboxListTile(
                    contentPadding: EdgeInsets.zero, value: _acknowledged,
                    title: const Text('I have read these terms and voluntarily agree to the contributions.'),
                    onChanged: _busy || !enabled || settings['terms'] == null ? null : (value) => setState(() => _acknowledged = value ?? false),
                  ),
                  if (!current) ElevatedButton(onPressed: !_busy && enabled && _acknowledged && _integer(settings['version']) > 0
                      ? () => _consent(true) : null, child: const Text('Accept current terms')),
                  if (accepted) OutlinedButton(onPressed: _busy ? null : () => _consent(false), child: const Text('Revoke consent')),
                ]),
                _section('Submit for manual review', [
                  const Text('Requests do not trigger payouts. Assistance is discretionary, not an entitlement to the assistance ledger balance. Savings requests reserve funded savings.'),
                  ElevatedButton(onPressed: _busy ? null : () => _request('assistance'), child: const Text('Request assistance')),
                  OutlinedButton(onPressed: !_busy && _integer(_summary!['available_savings_minor']) > 0
                      ? () => _request('savings') : null, child: const Text('Request funded savings')),
                ]),
                _records(true), _records(false),
              ],
            )),
    );
  }
}

class _SupportRequestScreen extends StatefulWidget {
  final String kind;
  final int availableMinor;
  const _SupportRequestScreen({required this.kind, required this.availableMinor});

  @override
  State<_SupportRequestScreen> createState() => _SupportRequestScreenState();
}

class _SupportRequestScreenState extends State<_SupportRequestScreen> {
  final _form = GlobalKey<FormState>();
  final _amount = TextEditingController();
  final _reason = TextEditingController();
  bool _acknowledged = false;

  int? _minor(String text) {
    final value = text.trim();
    if (!RegExp(r'^\d{1,7}(\.\d{1,2})?$').hasMatch(value)) return null;
    final parts = value.split('.');
    return int.parse(parts[0]) * 100 + (parts.length == 2 ? int.parse(parts[1].padRight(2, '0')) : 0);
  }

  @override
  void dispose() {
    _amount.dispose(); _reason.dispose(); super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text('Request ${widget.kind}')),
    body: Form(key: _form, child: ListView(padding: const EdgeInsets.all(24), children: [
      const Text('Manual review only. Submission or approval does not pay money. No insurance coverage is guaranteed.'),
      if (widget.kind == 'savings') Text('Available funded savings: ${_DriverSupportScreenState._money(widget.availableMinor)}'),
      const SizedBox(height: 16),
      TextFormField(controller: _amount, keyboardType: const TextInputType.numberWithOptions(decimal: true),
        decoration: const InputDecoration(labelText: 'Amount (GHS)', helperText: 'Up to 2 decimal places; minimum GHS 0.01.'),
        validator: (value) {
          final minor = _minor(value ?? '');
          if (minor == null || minor < 1 || minor > 100000000) return 'Enter GHS 0.01 to 1,000,000.00 using a decimal point.';
          if (widget.kind == 'savings' && minor > widget.availableMinor) return 'Amount exceeds available funded savings.';
          return null;
        },
      ),
      const SizedBox(height: 16),
      TextFormField(controller: _reason, minLines: 3, maxLines: 8, maxLength: 3000,
        decoration: const InputDecoration(labelText: 'Reason for request'),
        validator: (value) => (value ?? '').trim().length < 10 ? 'Provide a reason of at least 10 characters.' : null,
      ),
      CheckboxListTile(contentPadding: EdgeInsets.zero, value: _acknowledged,
        title: const Text('I understand this is a request for review, not a payout.'),
        onChanged: (value) => setState(() => _acknowledged = value ?? false)),
      ElevatedButton(onPressed: !_acknowledged ? null : () {
        if (_form.currentState!.validate()) Navigator.pop(context, <String, dynamic>{
          'kind': widget.kind, 'amount_minor': _minor(_amount.text)!, 'reason': _reason.text.trim(),
        });
      }, child: const Text('Submit for review')),
    ])),
  );
}
