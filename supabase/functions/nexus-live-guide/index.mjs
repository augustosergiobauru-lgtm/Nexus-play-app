const headers = { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' };
const reply = (status, value) => new Response(JSON.stringify(value), { status, headers });
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function title(value) {
  if (typeof value !== 'string') return '';
  if (value.length >= 8 && value.length % 4 === 0 && /^[A-Za-z0-9+/]+={0,2}$/.test(value)) {
    try {
      const bytes = Uint8Array.from(atob(value), c => c.charCodeAt(0));
      const decoded = new TextDecoder('utf-8', { fatal: true }).decode(bytes);
      if (decoded && !/[\x00-\x08\x0e-\x1f]/.test(decoded)) return decoded;
    } catch { /* Some panels send plain text. */ }
  }
  return value;
}

function programmes(response, now) {
  const rows = Array.isArray(response?.epg_listings) ? response.epg_listings : [];
  return rows.map(row => {
    const start = Number(row.start_timestamp);
    const end = Number(row.stop_timestamp);
    return { start, end, title: title(row.title).slice(0, 180), archive: row.has_archive === 1 || row.has_archive === '1' || row.has_archive === true };
  }).filter(row => Number.isSafeInteger(row.start) && Number.isSafeInteger(row.end) && row.end > row.start && row.title && row.end > now - 7 * 86400 && row.start < now + 86400);
}

function publicHost(address) {
  if (address.includes(':')) return !/^(::|fc|fd|fe80|ff)/i.test(address) && !address.includes('.');
  return !/^(0\.|10\.|127\.|169\.254\.|172\.(1[6-9]|2\d|3[01])\.|192\.168\.|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.|22[4-9]\.|23\d\.|24\d\.|25[0-5]\.)/.test(address);
}

async function provider(url, action, streamId) {
  const endpoint = new URL('player_api.php', url.base);
  endpoint.search = new URLSearchParams({ username: url.username, password: url.password, action, stream_id: streamId }).toString();
  const response = await fetch(endpoint, { redirect: 'manual', signal: AbortSignal.timeout(12000) });
  if (!response.ok) throw Error('PROVIDER_UNAVAILABLE');
  const body = await response.text();
  if (body.length > 2_000_000) throw Error('GUIDE_TOO_LARGE');
  return JSON.parse(body);
}

export async function handle(request) {
  if (request.method !== 'POST') return reply(405, { error: 'POST_REQUIRED' });
  const root = Deno.env.get('SUPABASE_URL');
  const adminKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY');
  const anonKey = Deno.env.get('SUPABASE_ANON_KEY');
  const bearer = request.headers.get('Authorization');
  if (!root || !adminKey || !anonKey || !bearer?.startsWith('Bearer ')) return reply(401, { error: 'AUTH_REQUIRED' });
  if (Number(request.headers.get('content-length') || 0) > 2048) return reply(413, { error: 'REQUEST_TOO_LARGE' });
  try {
    const raw = await request.text();
    if (raw.length > 2048) return reply(413, { error: 'REQUEST_TOO_LARGE' });
    const body = JSON.parse(raw);
    if (!uuid.test(body.channel_id) || !['guide', 'replay'].includes(body.action) || typeof body.device_identifier !== 'string' || body.device_identifier.length > 200) return reply(400, { error: 'INVALID_REQUEST' });

    // The existing playback RPC checks the account, subscription, device and channel on every request.
    const permitted = await fetch(root + '/rest/v1/rpc/resolve_nexus_playback', {
      method: 'POST', headers: { apikey: anonKey, Authorization: bearer, 'Content-Type': 'application/json' },
      body: JSON.stringify({ p_channel_id: body.channel_id, p_device_identifier: body.device_identifier }),
      signal: AbortSignal.timeout(10000),
    });
    if (!permitted.ok) return reply(403, { error: 'PLAYBACK_DENIED' });
    const authorized = await permitted.json();
    if (!Array.isArray(authorized) || authorized.length !== 1) return reply(403, { error: 'PLAYBACK_DENIED' });

    async function admin(path) {
      const response = await fetch(root + path, { headers: { apikey: adminKey, Authorization: 'Bearer ' + adminKey }, signal: AbortSignal.timeout(10000) });
      if (!response.ok) throw Error('CATALOG_UNAVAILABLE');
      return response.json();
    }
    const channels = await admin('/rest/v1/channels?select=playlist_id,stream_url,content_kind&id=eq.' + body.channel_id);
    const channel = channels[0];
    if (channel?.content_kind !== 'live' || channel.stream_url !== authorized[0].access_url) return reply(404, { error: 'CHANNEL_UNAVAILABLE' });
    const playlists = await admin('/rest/v1/playlists?select=source_url,status&id=eq.' + channel.playlist_id);
    if (playlists[0]?.status !== 'active') return reply(404, { error: 'CHANNEL_UNAVAILABLE' });
    const configs = await admin('/rest/v1/m3u_xtream_sources?select=source_url,username,password&playlist_id=eq.' + channel.playlist_id);
    const source = new URL(playlists[0].source_url);
    const config = configs[0];
    if (config && config.source_url !== playlists[0].source_url) return reply(409, { error: 'SOURCE_CHANGED' });
    if (!config && !source.pathname.endsWith('/get.php')) return reply(200, { programmes: [] });
    const username = config?.username ?? source.searchParams.get('username');
    const password = config?.password ?? source.searchParams.get('password');
    if (!username || !password || !['http:', 'https:'].includes(source.protocol)) return reply(200, { programmes: [] });
    const stream = new URL(channel.stream_url);
    const parts = stream.pathname.split('/').filter(Boolean).map(decodeURIComponent);
    const streamId = parts[3]?.split('.')[0];
    if (!['http:', 'https:'].includes(stream.protocol) || parts[0] !== 'live' || parts[1] !== username || parts[2] !== password || !/^\d+$/.test(streamId || '')) return reply(200, { programmes: [] });
    const now = Math.floor(Date.now() / 1000);
    let saved = [];
    let short = [];
    let credentials;
    // Some M3U providers serve the playlist and the actual stream from different hosts.
    // Both candidates come from the already authorized catalog, never from request input.
    for (const origin of [...new Set([stream.origin, source.origin])]) {
      const host = new URL(origin).hostname;
      const addresses = [...await Deno.resolveDns(host, 'A').catch(() => []), ...await Deno.resolveDns(host, 'AAAA').catch(() => [])];
      if (!addresses.length || !addresses.every(publicHost)) continue;
      const candidate = { base: origin + '/', username, password };
      try { saved = programmes(await provider(candidate, 'get_simple_data_table', streamId), now); } catch { saved = []; }
      if (body.action === 'guide') {
        try { short = programmes(await provider(candidate, 'get_short_epg', streamId), now); } catch { short = []; }
      }
      if (saved.length || short.length) { credentials = candidate; break; }
    }
    if (body.action === 'guide') {
      const all = [...saved, ...short].filter((row, i, rows) => rows.findIndex(other => other.start === row.start) === i).sort((a, b) => a.start - b.start);
      return reply(200, { programmes: all });
    }
    const start = body.start;
    const duration = body.duration;
    if (!Number.isSafeInteger(start) || !Number.isSafeInteger(duration) || duration < 1 || duration > 360 || start > now || start < now - 7 * 86400) return reply(400, { error: 'REPLAY_OUT_OF_RANGE' });
    const entry = saved.find(row => row.start === start && row.archive && row.end <= now && Math.ceil((row.end - row.start) / 60) === duration);
    if (!entry || !credentials) return reply(404, { error: 'REPLAY_UNAVAILABLE' });
    const iso = new Date(start * 1000).toISOString();
    const date = iso.slice(0, 10) + ':' + iso.slice(11, 13) + '-' + iso.slice(14, 16);
    const replay = new URL(`timeshift/${encodeURIComponent(username)}/${encodeURIComponent(password)}/${duration}/${date}/${streamId}.ts`, credentials.base);
    return reply(200, { url: replay.href });
  } catch {
    return reply(502, { error: 'GUIDE_UNAVAILABLE' });
  }
}

Deno.serve(handle);
