'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/mcp/probe.cjs'), 'utf8')
  .split('\nmain().catch')[0];
function fixture({ advertise = true, reply = true } = {}) {
  const calls = [];
  const fetch = async (url, options) => {
    assert.equal(url, 'https://example.invalid/mcp');
    assert.equal(options.redirect, 'error');
    const request = JSON.parse(options.body);
    calls.push(request);
    if (request.method === 'notifications/initialized') return new Response(null, { status: 202 });
    if (!reply && request.method === 'tools/call') throw Error('Synthetic transport failure');
    const result = request.method === 'initialize' ? { protocolVersion: '2025-03-26', capabilities: { tools: {} } }
      : request.method === 'tools/list' ? { tools: advertise ? [{ name: 'lookup' }] : [] }
      : { content: [{ type: 'text', text: 'fixture result' }, { type: 'image', data: 'not forwarded' }] };
    return new Response(JSON.stringify({ jsonrpc: '2.0', id: request.id, result }), {
      headers: { 'Content-Type': 'application/json' },
    });
  };
  const run = vm.runInNewContext(source + '\nrunApprovedRemote', { require, fetch, URL, Buffer, TextDecoder });
  const invoke = () => run({ url: 'https://example.invalid/mcp' },
    { transport: 'streamable-http', name: 'lookup', arguments: { query: 'fixture' } }, new AbortController().signal);
  return { calls, invoke };
}
test('checked exact tool is called once; only text is relayed', async () => {
  const { calls, invoke } = fixture();
  const result = await invoke();
  assert.equal(result.invoked, true);
  assert.equal(JSON.stringify(result.text), '["fixture result"]');
  assert.deepEqual(calls.map(x => x.method), ['initialize', 'notifications/initialized', 'tools/list', 'tools/call']);
  assert.deepEqual(calls.at(-1).params, { name: 'lookup', arguments: { query: 'fixture' } });
});
test('disappeared tool is not called, transport failures are not replayed', async () => {
  const unchanged = fixture({ advertise: false });
  await assert.rejects(unchanged.invoke(), /no longer advertised/);
  assert.equal(unchanged.calls.filter(x => x.method === 'tools/call').length, 0);
  const failed = fixture({ reply: false });
  await assert.rejects(failed.invoke(), /Synthetic transport failure/);
  assert.equal(failed.calls.filter(x => x.method === 'tools/call').length, 1);
});
