/**
 * Cloudflare Worker: FamilyCart Instant FCM Push Dispatcher
 *
 * Environment secret required (synced automatically by GitHub Actions or wrangler secret put):
 *   FIREBASE_SERVICE_ACCOUNT - Full JSON contents of a Firebase Service Account key.
 *
 * Free tier friendly: uses zero npm dependencies and native Web Crypto (RS256)
 * to mint short-lived Google OAuth2 access tokens for Firestore REST + FCM HTTP v1 API.
 */

const GOOGLE_TOKEN_URL = 'https://oauth2.googleapis.com/token';
const OAUTH_SCOPE = [
  'https://www.googleapis.com/auth/datastore',
  'https://www.googleapis.com/auth/firebase.messaging',
].join(' ');

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type',
};

let cachedAccessToken = null;
let cachedTokenExpiresAt = 0;
let cachedTokenClientEmail = '';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      'Content-Type': 'application/json',
      ...CORS_HEADERS,
    },
  });
}

function base64UrlEncode(input) {
  const bytes = typeof input === 'string' ? new TextEncoder().encode(input) : new Uint8Array(input);
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function pemToArrayBuffer(pem) {
  const cleaned = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, '')
    .replace(/-----END PRIVATE KEY-----/g, '')
    .replace(/\s+/g, '');
  const binary = atob(cleaned);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

async function getGoogleAccessToken(serviceAccount) {
  const nowSec = Math.floor(Date.now() / 1000);
  if (
    cachedAccessToken &&
    cachedTokenClientEmail === serviceAccount.client_email &&
    nowSec < cachedTokenExpiresAt - 60
  ) {
    return cachedAccessToken;
  }

  const header = { alg: 'RS256', typ: 'JWT' };
  const payload = {
    iss: serviceAccount.client_email,
    scope: OAUTH_SCOPE,
    aud: GOOGLE_TOKEN_URL,
    iat: nowSec,
    exp: nowSec + 3600,
  };

  const signingInput = `${base64UrlEncode(JSON.stringify(header))}.${base64UrlEncode(
    JSON.stringify(payload)
  )}`;

  const cryptoKey = await crypto.subtle.importKey(
    'pkcs8',
    pemToArrayBuffer(serviceAccount.private_key),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign']
  );

  const signature = await crypto.subtle.sign(
    'RSASSA-PKCS1-v1_5',
    cryptoKey,
    new TextEncoder().encode(signingInput)
  );

  const assertion = `${signingInput}.${base64UrlEncode(signature)}`;

  const tokenRes = await fetch(GOOGLE_TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion,
    }),
  });

  if (!tokenRes.ok) {
    const errText = await tokenRes.text();
    throw new Error(`OAuth2 token exchange failed (${tokenRes.status}): ${errText}`);
  }

  const tokenData = await tokenRes.json();
  cachedAccessToken = tokenData.access_token;
  cachedTokenExpiresAt = nowSec + (Number(tokenData.expires_in) || 3600);
  cachedTokenClientEmail = serviceAccount.client_email;
  return cachedAccessToken;
}

async function fetchGroupDevices(projectId, groupId, accessToken) {
  const url = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
    projectId
  )}/databases/(default)/documents/family_groups/${encodeURIComponent(groupId)}/devices?pageSize=200`;

  const res = await fetch(url, {
    headers: { Authorization: `Bearer ${accessToken}` },
  });

  if (res.status === 404) {
    return [];
  }

  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Firestore device read failed (${res.status}): ${errText}`);
  }

  const data = await res.json();
  const docs = Array.isArray(data.documents) ? data.documents : [];

  return docs
    .map((doc) => {
      const fields = doc.fields || {};
      const token = fields.token?.stringValue || '';
      const enabled =
        fields.enabled && typeof fields.enabled.booleanValue === 'boolean'
          ? fields.enabled.booleanValue
          : true;
      return {
        name: doc.name,
        token: token.trim(),
        enabled,
      };
    })
    .filter((d) => d.token.length > 0 && d.enabled);
}

async function deleteFirestoreDocument(documentName, accessToken) {
  if (!documentName) return;
  const url = `https://firestore.googleapis.com/v1/${documentName}`;
  await fetch(url, {
    method: 'DELETE',
    headers: { Authorization: `Bearer ${accessToken}` },
  }).catch(() => {});
}

async function sendFcmDataMessage(projectId, device, payloadData, accessToken) {
  const url = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/messages:send`;

  const res = await fetch(url, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      message: {
        token: device.token,
        data: payloadData,
        android: {
          priority: 'HIGH',
          ttl: '86400s',
        },
      },
    }),
  });

  if (res.ok) {
    return { ok: true, unregistered: false };
  }

  const text = await res.text();
  const isUnregistered =
    res.status === 404 ||
    text.includes('UNREGISTERED') ||
    text.includes('Requested entity was not found');

  return { ok: false, unregistered: isUnregistered, status: res.status, error: text };
}

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (request.method === 'GET') {
      return jsonResponse({
        ok: true,
        service: 'familycart-push-worker',
        configured: Boolean(env.FIREBASE_SERVICE_ACCOUNT),
      });
    }

    if (request.method !== 'POST') {
      return jsonResponse({ ok: false, error: 'Method not allowed' }, 405);
    }

    if (!env.FIREBASE_SERVICE_ACCOUNT) {
      return jsonResponse(
        {
          ok: false,
          error: 'FIREBASE_SERVICE_ACCOUNT secret is not configured on this Worker.',
        },
        500
      );
    }

    let serviceAccount;
    try {
      serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
    } catch {
      return jsonResponse({ ok: false, error: 'Invalid FIREBASE_SERVICE_ACCOUNT JSON.' }, 500);
    }

    if (!serviceAccount?.project_id || !serviceAccount?.client_email || !serviceAccount?.private_key) {
      return jsonResponse(
        { ok: false, error: 'FIREBASE_SERVICE_ACCOUNT is missing required fields.' },
        500
      );
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return jsonResponse({ ok: false, error: 'Invalid JSON request body' }, 400);
    }

    const groupId = String(body.groupId || '').trim();
    const rawItems = Array.isArray(body.items) ? body.items : null;
    const itemTitle = String(body.itemTitle || '').trim();
    const requestedProjectId = String(body.projectId || '').trim();

    if (!groupId || (!itemTitle && (!rawItems || rawItems.length === 0))) {
      return jsonResponse({ ok: false, error: 'groupId and itemTitle or items are required' }, 400);
    }

    if (requestedProjectId && requestedProjectId !== serviceAccount.project_id) {
      return jsonResponse({ ok: false, error: 'Firebase projectId mismatch' }, 403);
    }

    try {
      const accessToken = await getGoogleAccessToken(serviceAccount);
      const devices = await fetchGroupDevices(serviceAccount.project_id, groupId, accessToken);
      const excludeToken = String(body.excludeToken || '').trim();
      const targetDevices = devices.filter((d) => !excludeToken || d.token !== excludeToken);

      if (targetDevices.length === 0) {
        return jsonResponse({
          ok: true,
          sent: 0,
          totalDevices: devices.length,
          cleanedUp: 0,
        });
      }

      const normalizedBatch = rawItems
        ? rawItems
            .map((entry) => ({
              id: String(entry?.itemId || entry?.id || '').trim(),
              title: String(entry?.itemTitle || entry?.title || '').trim(),
              categoryId: String(entry?.categoryId || '').trim(),
              note: String(entry?.note || '').trim(),
              quantity: Math.max(1, Number(entry?.quantity) || 1),
              unit: String(entry?.unit || 'pcs').trim() || 'pcs',
              urgent: Boolean(entry?.urgent),
              addedBy: String(entry?.addedBy || '').trim(),
            }))
            .filter((entry) => entry.title.length > 0)
        : [];

      let payloadData;
      if (normalizedBatch.length > 1) {
        // Keep data payload safely inside FCM's 4KB data limit
        const compactItems = [];
        let serialized = '[]';
        for (const item of normalizedBatch.slice(0, 25)) {
          const candidate = {
            id: item.id,
            title: item.title.slice(0, 60),
            categoryId: item.categoryId,
            quantity: item.quantity,
            unit: item.unit,
            urgent: item.urgent,
            note: item.note.slice(0, 40),
          };
          const nextArr = [...compactItems, candidate];
          const nextJson = JSON.stringify(nextArr);
          if (nextJson.length > 3200) break;
          compactItems.push(candidate);
          serialized = nextJson;
        }
        payloadData = {
          type: 'new_items_batch',
          groupId,
          count: String(normalizedBatch.length),
          itemsJson: serialized,
        };
      } else {
        const single = normalizedBatch[0] || {
          id: String(body.itemId || ''),
          title: itemTitle,
          categoryId: String(body.categoryId || ''),
          note: String(body.note || ''),
          quantity: Number(body.quantity ?? 1) || 1,
          unit: String(body.unit || 'pcs'),
          urgent: Boolean(body.urgent),
          addedBy: String(body.addedBy || ''),
        };
        payloadData = {
          type: 'new_item',
          groupId,
          itemId: single.id,
          itemTitle: single.title,
          categoryId: single.categoryId,
          note: single.note,
          quantity: String(single.quantity),
          unit: single.unit,
          urgent: single.urgent ? 'true' : 'false',
          addedBy: single.addedBy,
        };
      }

      const results = await Promise.all(
        targetDevices.map(async (device) => {
          const outcome = await sendFcmDataMessage(
            serviceAccount.project_id,
            device,
            payloadData,
            accessToken
          );
          if (outcome.unregistered) {
            await deleteFirestoreDocument(device.name, accessToken);
          }
          return outcome;
        })
      );

      const sent = results.filter((r) => r.ok).length;
      const cleanedUp = results.filter((r) => r.unregistered).length;

      return jsonResponse({
        ok: true,
        sent,
        totalDevices: devices.length,
        cleanedUp,
      });
    } catch (err) {
      return jsonResponse(
        {
          ok: false,
          error: err instanceof Error ? err.message : String(err),
        },
        500
      );
    }
  },
};
