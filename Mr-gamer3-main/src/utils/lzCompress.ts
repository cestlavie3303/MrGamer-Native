/**
 * Compact encoding for QR sync data.
 * UTF-8 string ↔ Base64 using TextEncoder/TextDecoder.
 * Much more efficient for Arabic text than encodeURIComponent + btoa.
 */

/**
 * Encode a UTF-8 string to a URI-safe Base64 string.
 */
export function encodeToBase64(input: string): string {
  const bytes = new TextEncoder().encode(input);
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  // Convert standard base64 to URI-safe variant (+ → -, / → $, strip =)
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "$").replace(/=+$/, "");
}

/**
 * Decode a URI-safe Base64 string back to UTF-8.
 */
export function decodeFromBase64(encoded: string): string {
  // Restore standard base64
  let std = encoded.replace(/-/g, "+").replace(/\$/g, "/");
  // Add padding
  while (std.length % 4 !== 0) {
    std += "=";
  }
  const binary = atob(std);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return new TextDecoder().decode(bytes);
}
