// Supabase Edge Function: telegram-error-report
// Receives redacted opt-in diagnostic reports from Movie Hub clients and forwards them
// to the official Telegram group via Bot API sendMessage without ever embedding the bot token in the APK.
//
// Required server secrets (set via Supabase CLI or Dashboard -> Edge Functions -> Secrets):
//   supabase secrets set TELEGRAM_BOT_TOKEN=<your_bot_token> TELEGRAM_CHAT_ID=<your_group_or_channel_chat_id>
// Deploy:
//   supabase functions deploy telegram-error-report --no-verify-jwt

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

interface ErrorReportPayload {
  errorType: string;
  mediaTitle?: string;
  mediaId?: string;
  provider?: string;
  errorCode?: string;
  network?: string;
  appVersion?: string;
  androidVersion?: string;
  timeIso?: string;
  failureDetails?: string;
  formattedMessage?: string;
  groupedCount?: number;
}

function redactSecrets(input: string): string {
  return input
    .replace(/Bearer\s+[A-Za-z0-9._-]+/gi, "Bearer [REDACTED]")
    .replace(/(api[_-]?key|apikey|token|password|secret|authorization|cookie)=([^&\s]+)/gi, "$1=[REDACTED]")
    .replace(/bot\d{6,12}:[A-Za-z0-9_-]{20,}/gi, "bot[REDACTED]")
    .replace(/eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}/g, "[JWT_REDACTED]")
    .slice(0, 1500);
}

serve(async (req: Request): Promise<Response> => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { "Content-Type": "application/json" },
    });
  }

  const botToken = Deno.env.get("TELEGRAM_BOT_TOKEN");
  const chatId = Deno.env.get("TELEGRAM_CHAT_ID");
  if (!botToken || !chatId) {
    return new Response(
      JSON.stringify({
        error: "Server configuration missing: TELEGRAM_BOT_TOKEN or TELEGRAM_CHAT_ID is not set",
      }),
      { status: 503, headers: { "Content-Type": "application/json" } },
    );
  }

  let body: ErrorReportPayload;
  try {
    body = await req.json();
  } catch {
    return new Response(JSON.stringify({ error: "Invalid JSON payload" }), {
      status: 400,
      headers: { "Content-Type": "application/json" },
    });
  }

  if (!body || typeof body.errorType !== "string" || body.errorType.trim().length === 0) {
    return new Response(JSON.stringify({ error: "Missing errorType" }), {
      status: 400,
      headers: { "Content-Type": "application/json" },
    });
  }

  const lines = [
    "MOVIE HUB — ERROR REPORT",
    "",
    `Error Type: ${redactSecrets(body.errorType)}`,
    `Media: ${redactSecrets(body.mediaTitle || "N/A")}`,
    `Media ID: ${redactSecrets(body.mediaId || "N/A")}`,
    `Provider: ${redactSecrets(body.provider || "N/A")}`,
    `Error Code: ${redactSecrets(body.errorCode || "UNKNOWN")}`,
    `Network: ${redactSecrets(body.network || "Unknown")}`,
    `App Version: ${redactSecrets(body.appVersion || "Unknown")}`,
    `Android Version: ${redactSecrets(body.androidVersion || "Unknown")}`,
    `Time: ${redactSecrets(body.timeIso || new Date().toISOString())}`,
    `Failure Details: ${redactSecrets(body.failureDetails || "No details provided")}`,
  ];
  if (body.groupedCount && body.groupedCount > 1) {
    lines.push(`Occurrences: ${body.groupedCount}`);
  }

  const messageText = lines.join("\n").slice(0, 3900);

  try {
    const tgResp = await fetch(`https://api.telegram.org/bot${botToken}/sendMessage`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        chat_id: chatId,
        text: messageText,
        disable_web_page_preview: true,
      }),
    });

    if (!tgResp.ok) {
      const errBody = await tgResp.text().catch(() => "");
      return new Response(
        JSON.stringify({ error: "Telegram API error", status: tgResp.status, details: errBody.slice(0, 200) }),
        { status: 502, headers: { "Content-Type": "application/json" } },
      );
    }

    return new Response(JSON.stringify({ ok: true }), {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(
      JSON.stringify({ error: "Failed to reach Telegram API", message: String(err).slice(0, 200) }),
      { status: 502, headers: { "Content-Type": "application/json" } },
    );
  }
});
