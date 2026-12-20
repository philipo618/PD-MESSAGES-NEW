// Generates a PBKDF2-SHA256 hash compatible with Cloudflare Workers Web Crypto API.
// Usage: npm run hash-password -- "YOUR_STRONG_PASSWORD"
import { hashPassword } from "../src/worker.js";

const password = process.argv[2] || "";
if (password.length < 8) {
  console.error("Error: Please provide a password of at least 8 characters.");
  console.error('Usage: npm run hash-password -- "YOUR_STRONG_PASSWORD"');
  process.exit(1);
}

const hash = await hashPassword(password);
console.log("\nCopy this secret value and save it as ADMIN_PASSWORD_HASH in Cloudflare:\n");
console.log(hash);
console.log("\nCommand:");
console.log("  npx wrangler secret put ADMIN_PASSWORD_HASH\n");
