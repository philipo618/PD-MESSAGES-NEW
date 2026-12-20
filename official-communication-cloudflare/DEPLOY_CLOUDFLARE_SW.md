# Mwongozo wa Kuweka Tovuti ya Matangazo — Cloudflare Workers + D1 (Bure)

Toleo hili la **PD MESSAGES OFFICIAL** limetengenezwa maalum kufanya kazi kwenye **Cloudflare Workers + D1**:
- **Bure kabisa** (hakuna kadi ya benki inayohitajika).
- **Database haiozi wala kuisha baada ya siku 30** (tofauti na Render Free Postgres).
- **Haikai usingizini (No Sleep)** — inajibu muda wote 24/7.
- **Picha ya profile ya Admin** inahifadhiwa moja kwa moja ndani ya D1 (hauhuitaji Cloudflare R2 wala kadi ya benki).
- **Inalingana 100% na app ya PD MESSAGES** — hakuna mabadiliko yoyote yanayohitajika kwenye Android app.

> **Muhimu kuhusu usalama:** Usiandike nenosiri (password) lako halisi ndani ya `wrangler.toml`, GitHub, au ndani ya app ya Android. Tumia `wrangler secret put` pekee.

---

## Mahitaji ya Mwanzo
1. Akaunti ya bure ya Cloudflare: fungua [dash.cloudflare.com](https://dash.cloudflare.com) (bila kadi ya benki).
2. Kompyuta yenye **Node.js 20+** (kama unatumia Windows/Mac/Linux).

---

## Hatua kwa Hatua (Rahisi Sana)

### 1. Ingia kwenye folda la Cloudflare
Fungua Terminal / Command Prompt ndani ya mradi huu, kisha:
```bash
cd official-communication-cloudflare
```

### 2. Ingia kwenye akaunti yako ya Cloudflare
```bash
npx wrangler login
```
Itafungua kivinjari (browser) — bonyeza **Allow** ili kuunganisha akaunti yako.

### 3. Tengeneza Database ya Bure (D1)
```bash
npx wrangler d1 create pd-messages-official
```
Baada ya amri hii kumaliza, utaona mstari unaofanana na:
```toml
database_id = "12345678-abcd-ef01-2345-6789abcdef01"
```
Nakili hiyo `database_id`, fungua faili **`wrangler.toml`**, kisha badilisha mstari:
```toml
database_id = "REPLACE_WITH_YOUR_D1_DATABASE_ID"
```
na uweke `database_id` yako halisi, kisha hifadhi (Save).

### 4. Weka Majedwali ya Database
```bash
npm run db:init
```
*(Hata ukisahau hatua hii, Worker itajitengenezea majedwali yenyewe mara ya kwanza inapofunguliwa.)*

### 5. Tengeneza Nenosiri (Password Hash) ya Admin
Chagua password yako ngumu (angalau herufi 8), kisha endesha:
```bash
npm run hash-password -- "PASSWORD_YAKO_NGUMU"
```
Utapata mstari mrefu unaoanza na `pbkdf2-sha256:100000:...`. Nakili mstari wote huo.

### 6. Hifadhi Password kwa Usalama kwenye Cloudflare Secret
```bash
npx wrangler secret put ADMIN_PASSWORD_HASH
```
Ikikuuliza thamani (value), bandika (paste) ule mstari wa `pbkdf2-sha256:...` na ubonyeze Enter.

### 7. Pakia Tovuti na API Hewani (Deploy)
```bash
npm run deploy
```
Baada ya sekunde chache, utapewa **URL yako ya bure ya HTTPS**, kwa mfano:
```
https://pd-messages-official.<jina-lako>.workers.dev
```

---

## Jinsi ya Kuitumia Baada ya Deploy

1. **Tovuti ya Admin (kutuma matangazo & kubadili picha ya profile):**
   - Fungua ile URL kwenye simu au kompyuta yako: `https://pd-messages-official.<jina-lako>.workers.dev`
   - Ingiza password yako ulioiweka kwenye Hatua ya 5.
   - Unaweza kubadili **jina la channel** na **picha ya profile** (PNG/JPEG/WebP, max 512 KB), kuandika tangazo, ku-preview, na kubonyeza **Publish**.

2. **Kuunganisha na App ya PD MESSAGES:**
   - Fungua **PD MESSAGES** kwenye simu.
   - Nenda **Settings → Admin Center**.
   - Weka **URL hiyo hiyo ya HTTPS** (`https://pd-messages-official.<jina-lako>.workers.dev`) na ubonyeze Save.
   - Tangazo litakapotumwa, **chat ya Official** itatokea moja kwa moja kwenye Inbox kama meseji za kawaida (na mtumiaji anaweza kuifuta akipenda).

---

## Vidokezo vya Haraka
- **Kubadilisha password baadaye:**
  - Ikiwa uliweka `ADMIN_PASSWORD_HASH` kama Cloudflare Secret, badilisha password kwa kutengeneza hash mpya (`npm run hash-password -- "PASSWORD_MPYA"`) kisha kuweka tena `npx wrangler secret put ADMIN_PASSWORD_HASH` (fomu ya **Change Password** kwenye tovuti itakukumbusha jambo hili badala ya kubadili na kurudisha password ya zamani kimyakimya).
  - Ikiwa hukuseti `ADMIN_PASSWORD_HASH` (ulitumia bootstrap ya kwanza), unaweza kubadili password moja kwa moja kupitia **Change Password** kwenye tovuti ya Admin.
- **Je, ninaweza kutumia Cloudflare bila Terminal?**
  - Kwa sasa tovuti hii ina faili za HTML/CSS/JS na Worker SQL pamoja; njia ya uhakika na fupi zaidi ni amri 5 za `wrangler` hapo juu (zinaweza pia kuendeshwa kutoka **Cloudflare Git Integration** ukiziweka kwenye repo na Root Directory `official-communication-cloudflare`).
- **Kujaribu majaribio ya kiotomatiki (Tests):**
  ```bash
  npm test
  ```
