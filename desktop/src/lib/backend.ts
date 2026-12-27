import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";

export function isTauriRuntime(): boolean {
  return typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;
}

/**
 * Unified backend transport:
 * - Uses native Rust Tauri `invoke` when running inside the Tauri binary.
 * - Falls back seamlessly to the Vite dev API middleware (`/__spitify_api/*`)
 *   when previewing in a standalone browser window on Windows.
 */
export async function callBackend<T>(cmd: string, args: Record<string, unknown> = {}): Promise<T> {
  if (isTauriRuntime()) {
    return invoke<T>(cmd, args);
  }
  const resp = await fetch(`/__spitify_api/${cmd}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(args),
  });
  const data = await resp.json().catch(() => ({}));
  if (!resp.ok) {
    throw new Error((data as { error?: string }).error || `Backend error HTTP ${resp.status}`);
  }
  return data as T;
}

export function subscribeRemoteCommands(
  handler: (payload: { cmd?: string; positionMs?: number; volume?: number; index?: number; backup?: Record<string, unknown> }) => void,
): () => void {
  if (isTauriRuntime()) {
    let unlisten: (() => void) | null = null;
    void listen<{ cmd?: string; positionMs?: number; volume?: number; index?: number; backup?: Record<string, unknown> }>(
      "desktop-remote-command",
      (ev) => handler(ev.payload ?? {}),
    ).then((fn) => {
      unlisten = fn;
    }).catch(() => {});
    return () => unlisten?.();
  }
  if (typeof EventSource === "undefined") return () => {};
  const es = new EventSource("/__spitify_api/events");
  es.onmessage = (ev) => {
    try {
      handler(JSON.parse(ev.data));
    } catch {}
  };
  return () => es.close();
}

export function openExternalUrl(url: string): void {
  if (isTauriRuntime()) {
    void invoke("open_external_url", { url }).catch(() => {});
  } else {
    window.open(url, "_blank", "noopener,noreferrer");
  }
}
