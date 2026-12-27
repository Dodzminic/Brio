/** The page behind an invite link: the code, and a button that opens the app. No scripts, and no names or songs. */
export function invitePage(code: string, origin: string, found: boolean): Response {
  const link = `bitchord://party/${code}?server=${encodeURIComponent(origin)}`;
  const body = found
    ? `<h1>Join the party</h1><p class="code">${code}</p><a class="open" href="${link}">Open in the app</a>
       <p>Nothing happened? In ReChord or Brio, open Listen Together, enter this server address and type the code.</p>
       <p class="server">${origin}</p>`
    : '<h1>This party has ended</h1><p>Ask your friend for a new invite.</p>';
  return new Response(
    `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex"><title>Listen Together</title><style>
:root{color-scheme:dark}body{margin:0;min-height:100vh;display:grid;place-items:center;background:#101012;color:#f2f2f3;font:17px/1.5 system-ui,sans-serif}
main{max-width:22rem;padding:2rem;text-align:center}h1{font-size:1.5rem;margin:0 0 1rem}p{color:#b4b4b9}
.code{font:600 2.4rem/1.2 ui-monospace,monospace;letter-spacing:.18em;margin:1rem 0 1.5rem;padding-left:.18em;color:#fff}
.open{display:block;padding:.9rem;border-radius:999px;background:#f2f2f3;color:#101012;text-decoration:none;font-weight:600}
.open:focus-visible{outline:3px solid #8ab4ff;outline-offset:3px}.server{font-size:.85rem;word-break:break-all;user-select:all}
</style></head><body><main>${body}</main></body></html>`,
    {
      status: found ? 200 : 404,
      headers: {
        'content-type': 'text/html; charset=utf-8',
        'content-security-policy': "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
        'referrer-policy': 'no-referrer',
        'x-content-type-options': 'nosniff',
        'cache-control': 'no-store',
      },
    },
  );
}
