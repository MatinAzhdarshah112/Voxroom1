import http from 'node:http';
import { AccessToken } from 'livekit-server-sdk';

const PORT = Number(process.env.PORT || 3000);
const LIVEKIT_URL = process.env.LIVEKIT_URL;
const API_KEY = process.env.LIVEKIT_API_KEY;
const API_SECRET = process.env.LIVEKIT_API_SECRET;
const MAX_PARTICIPANTS = Number(process.env.MAX_PARTICIPANTS || 20);

if (!LIVEKIT_URL || !API_KEY || !API_SECRET) {
  console.error('Set LIVEKIT_URL, LIVEKIT_API_KEY and LIVEKIT_API_SECRET');
  process.exit(1);
}

const server = http.createServer(async (req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Content-Type', 'application/json');
  if (req.method !== 'GET' || !req.url?.startsWith('/token')) {
    res.writeHead(404); return res.end(JSON.stringify({ error: 'not found' }));
  }
  const u = new URL(req.url, `http://localhost:${PORT}`);
  const room = (u.searchParams.get('room') || '').trim().slice(0, 64);
  const identity = (u.searchParams.get('identity') || 'Guest').trim().slice(0, 64);
  if (!room || !identity) { res.writeHead(400); return res.end(JSON.stringify({ error: 'room and identity required' })); }
  // Demo endpoint only: add authentication, rate limits and server-side room-capacity enforcement before production.
  const at = new AccessToken(API_KEY, API_SECRET, { identity, ttl: '1h' });
  at.addGrant({ roomJoin: true, room, canPublish: true, canSubscribe: true, canPublishData: true });
  res.writeHead(200); res.end(JSON.stringify({ url: LIVEKIT_URL, token: await at.toJwt(), maxParticipants: MAX_PARTICIPANTS }));
});
server.listen(PORT, () => console.log(`VoxRoom token server listening on ${PORT}`));
