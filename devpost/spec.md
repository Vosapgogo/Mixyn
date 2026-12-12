---
doc: spec
status: approved
---

# Mixyn — Technical Spec

Implements `prd.md` (approved). Scope: `scope.md > The POC Boundary`.

## How This Works, In Plain Language

Mixyn has three pieces that run on your laptop, plus one AI service in the cloud:

- **The Android app** (Java, XML layouts) is what you see and tap: the welcome screen, your wardrobe, the outfit canvas. It doesn't do any AI itself and holds no secrets. It remembers only *who you are* (your user id and a session token) so it can skip the welcome screen next time.
- **The Spring Boot backend** is the brain. The app sends it requests ("here's a photo," "give me an outfit"), and it does the work: cleans the photo, asks the AI what the item is, saves everything, and answers.
- **PostgreSQL** is the backend's spreadsheet: one table for users, one for clothing items, one for saved outfits. The item photos themselves are files in a folder; the database just remembers where each file is.
- **rembg** is a small open-source tool in its own Docker container. The backend hands it a photo and gets back the same photo with the background cut out.
- **Google Gemini** (cloud API) does two "understanding" jobs: it looks at a cleaned photo and says "this is a Sweater, a Top, colors Burgundy and Cream", and it acts as the stylist: given a text list of your items and an optional hint, it picks one top, bottom and shoes plus optional layers (outerwear, a piece under the top, a bag, accessories). The same stylist answers the Stylist chat.
- **Open-Meteo** (free, no key) finds the city at sign-up and gives the weather there, which the canvas shows and the stylist dresses for.

The key rule: **the backend never trusts the AI blindly.** When Gemini picks an outfit, the backend checks that every item id it returned really exists in *your* wardrobe and sits in the right category. That check is what turns the PRD's "the AI never places an item you don't own" from a hope into a guarantee.

Why this shape: it is the same stack as your long-term app (Android + Spring Boot + Postgres + Docker), which you chose on purpose so this project strengthens those skills. Everything else is kept as simple as possible: a single request per upload (no background jobs), images on disk instead of cloud storage, and real email + password accounts with a simple session token instead of a full Spring Security/JWT setup.

## The Core Journey Through the System
PRD ref: `prd.md > The Core Journey`.

1. **Open the app** → `SplashActivity` checks `SessionStore` (SharedPreferences) for a saved user id + token and confirms it with `GET /api/me`.
   - Found → go to `MainActivity` (wardrobe). *(Returning user, PRD step 12.)*
   - Not found → `WelcomeActivity`.
2. **Create Account** → `AuthActivity` sends `POST /api/auth/register {name, email, password, city, adult}` → backend checks the age confirmation, hashes the password with BCrypt, inserts a row into `users`, creates a session token → returns `{user: {id, name, email, city}, token}` → app saves id + token in `SessionStore`, shows the welcome message, then opens `MainActivity`.
   **Log In** → `POST /api/auth/login {email, password}` → same result on success; "Email or password is incorrect" otherwise.
   **Log out** → Profile → `POST /api/auth/logout` → token deleted, `SessionStore` cleared → `WelcomeActivity`. *(PRD step 13.)*
3. **Empty wardrobe** → `ClothesFragment` calls `GET /api/users/{id}/items` → empty list → shows the empty-closet illustration and **+ Add clothes**.
4. **Add clothes** → central **+** opens `AddMenuSheet` → Add clothes → `AddSourceSheet` (Camera or Gallery) → the phone's camera (`TakePicture`, shots kept in `cache/shots` and shared through a `FileProvider`) or the Android photo picker → `AddItemActivity` shows the processing state and sends `POST /api/users/{id}/items` (multipart photo).
   Backend, in one request:
   a. `CutoutService` has `RembgClient` send the photo to the rembg container → a transparent PNG (repaired with a second model's mask when the first was unsure about much of the piece).
   b. `ImageStorage` crops it to the piece and scales it to at most 1024 px.
   c. `TaggingService` sends it to Gemini → `{subject, type, category, colors, …}` JSON (see Tagging Service); a photo that isn't one piece is refused here.
   d. `ImageStorage` saves the PNG as `{uuid}.png`, and `ItemService` saves an `items` row → returns the item JSON.
   The app then shows "Background removed · 1/1 completed" and **View item**.
5. **Item card** → `ItemDetailActivity` loads the image from `GET /images/{file}` and shows category and color. Edits are sent with `PATCH /api/items/{itemId}`.
6. **Create outfit** → `OutfitCanvasActivity` loads all items once, groups them by category, and **picks a random outfit on the phone** (no server call needed). Each slot is a horizontal `ViewPager2`: swiping changes only that slot.
7. **Generate with AI** → `POST /api/users/{id}/outfits/generate {hint}` → `StylistService` builds a text list of the user's items, asks Gemini for JSON ids, **validates** them, fills gaps, and returns `{top, bottom, shoes, outerwear, hintMatched, message}` → the app scrolls each slot to the returned item and shows a toast if `hintMatched` is false.
8. **Next → Save** → the canvas draws the outfit into a PNG and opens `OutfitActivity` ("Your fit for today") → **Save** sends `POST /api/users/{id}/outfits` (multipart: the picture + which item is worn where) → rows in `outfits` and `outfit_pieces` → `OutfitsFragment` lists them via `GET /api/users/{id}/outfits`. **Wear it today** sends the same request with today's date, which also adds a row to `outfit_wears`; `CalendarFragment` reads the month via `GET /api/users/{id}/calendar`.

```
 Android app ──HTTP (10.0.2.2:8080)──▶ Spring Boot ──▶ PostgreSQL (users, items, outfits)
                                          │  ├──▶ /data/images (PNG files, Docker volume)
                                          │  ├──▶ rembg container (background removal)
                                          │  └──▶ Gemini API (tagging + stylist, HTTPS, API key)
```

## Stack

| Layer | Choice | Why (learner decision unless marked) | Docs |
|---|---|---|---|
| Android app | **Java + XML layouts**, Android Studio, minSdk 26, compileSdk 37, **targetSdk 36** (Android 17 blocks apps targeting 37 from reaching the laptop backend without a runtime permission) | Same as the learner's current project. | https://developer.android.com/guide |
| Android libs | Retrofit 2 + Gson (HTTP), Glide (images), Material Components (BottomSheet, TabLayout, MaterialButton; the bottom bar is our own `MixynBottomBar`), ViewPager2 (per-slot swipe), Photo Picker (`ActivityResultContracts.PickVisualMedia`, no storage permission) | *Derived:* standard, well-documented Java-friendly choices. | https://square.github.io/retrofit/ · https://bumptech.github.io/glide/ · https://developer.android.com/training/data-storage/shared/photopicker |
| Backend | **Spring Boot 4.1.1**, Java 21, Gradle | Learner's long-term stack. *Derived:* Gradle to match Android; Maven is fine if the learner prefers. | https://docs.spring.io/spring-boot/ |
| Backend libs | Spring Web, Spring Data JPA, PostgreSQL driver, Validation | *Derived:* the minimal Spring set for REST + DB. | https://spring.io/guides/gs/accessing-data-jpa |
| Database | **PostgreSQL 16** in Docker | Learner's choice, same as the long-term app. | https://www.postgresql.org/docs/16/ |
| Background removal | **rembg** in Docker, from our own image (`rembg/Dockerfile`: rembg + `pillow-heif`, models u2net and isnet-general-use baked in) | Learner's choice: free, local, no key, no limits. The published `danielgatis/rembg` image has no arm64 build. | https://github.com/danielgatis/rembg |
| Tagging + stylist | **Google Gemini API**, an ordered list of current **Flash** models (`GEMINI_MODEL`), via the **Google Gen AI Java SDK** (`com.google.genai:google-genai` 1.74.0) | Learner's choice (asked for Gemini 1.5 Flash, which was retired; see below). | https://ai.google.dev/gemini-api/docs · https://github.com/googleapis/java-genai |
| Orchestration | **Docker Compose** | Learner's choice. | https://docs.docker.com/compose/ |

**Verified during the build** (these were open questions at the start):
- **Gemini models.** The 1.5 family is retired. `GEMINI_MODEL` lists current models, best first: `gemini-3.6-flash,gemini-3.5-flash,gemini-3.5-flash-lite,gemini-3.1-flash-lite` (see Tagging Service for how they are raced).
- **Gemini free tier** (https://ai.google.dev/gemini-api/docs/rate-limits): per-minute and daily limits per model; about 30 test uploads used up a day of `gemini-3.5-flash`, and single models are sometimes overloaded (`503`). An upload or a Generate is one request, or two or three on a slow hour, when a second model is asked as well.
- **Google Gen AI Java SDK** 1.74.0: `Client.builder().apiKey(…)`, `client.models.generateContent(model, content, config)`, an image as `Part.fromBytes(bytes, "image/jpeg")`, JSON through `responseMimeType("application/json")` plus `responseSchema(…)`.
- **rembg HTTP server:** `rembg s --host 0.0.0.0 --port 7000` in the container, `POST /api/remove` with the multipart field `file` and `model=u2net` (or `om=true` for just the mask).
- ~~Spring Boot 3.x~~ → start.spring.io offers only 4.x; **4.1.1** chosen by the learner.

## Where It Runs and How Someone Tries It

Everything runs locally. No deployment (optional for the hackathon, not chosen).

**Requirements:** Docker Desktop, JDK 21, Android Studio with an emulator (API 26+), and a Gemini API key from https://aistudio.google.com/apikey.

**Setup:**
1. `cp .env.example .env` and put your key in `GEMINI_API_KEY=` (the `.env` file is git-ignored; never commit it).
2. `docker compose up --build` starts `db` (Postgres, port 5432), `rembg` (host port 7010, because macOS uses 7000 for AirPlay) and `backend` (port 8080).
   *During development:* `docker compose up -d db rembg` plus `./gradlew bootRun` in `backend/` gives faster restarts. The two ways share the database but keep the pictures in different places (the `images` volume or `backend/data/images`), so one setup sticks to one of them. `README.md` has the full steps.
3. Check that it's up: `curl http://localhost:8080/api/health` → `{"status":"ok"}`.
4. Open `android/` in Android Studio, start an emulator, and press Run. The app calls `http://10.0.2.2:8080`, which is the emulator's name for your laptop.

**First-run note:** the models (~170 MB each) are downloaded once, when the rembg image is built, so the first `docker compose up --build` takes several minutes. After every start, rembg loads its model on the first request, so the first upload is a few seconds slower: do one warm-up upload before recording.

**Demo recording:** use the emulator's screen recorder (or macOS screen recording). Follow `scope.md > What "Working" Looks Like`: create an account, upload a few items (have 2+ tops, 2+ bottoms, 1–2 shoes and an outerwear photo ready in the emulator gallery, e.g. by dragging files onto the emulator), swipe on the canvas, Generate with and without a hint, then Save.

**Submission:** a public GitHub repo (without `.env`, `learner-profile.md` or uploaded images) plus the demo video. Handled in `6-ship`.

## Look and Feel
Carries forward `prd.md > Look and Feel`. **Source of truth: the learner's screen design (`Mixyn App Screens.pdf`, kept outside the repo)**, supplied at the start of the build; it replaces the original sketch below where they differ.

As built:
- **Colors** (`res/values/colors.xml`): `olive #5B5A2C` (filled buttons, central +, current tab, splash), `ink #1C1A17` (text), `ink_muted #77746E`, `background` / `surface #FFFFFF`, `soft #F5F5F2` (fields, soft buttons), `line #E8E7E3`, `error #4F0005` (Pantone 4975C "Red Inferno": wrong-input border + message, and Log out). The theme turns off Material's elevation tint, so sheets and menus stay white.
- **Type:** *Instrument Serif* for the logo and titles, *Inter* (sans-serif) for everything else; both OFL, bundled in `res/font/`.
- **Rules (learner request):** all texts in `strings.xml`, all colors in `colors.xml`, one spacing scale in `dimens.xml` (4/8/12/16/24/32/48 dp), styles in `styles.xml`. Reusable components: `MixynBottomBar`, `MixynLogoHeader` (title + profile avatar), `MixynAvatar` (photo or person icon), `MixynBackHeader` (← + title + subtitle), `MixynTextField` (label + field + show/hide password + error), and one button base with color variants (Primary / Outline / Dark / Soft).
- **Portrait only:** every screen stays upright (`android:screenOrientation="portrait"` in the manifest). Turning the phone would rebuild the screen and lose the look on the canvas, a stylist answer on its way or an upload in progress; saving all of that across a rotation isn't worth it for the PoC.
- **Removed from the design for the PoC:** Continue with Apple/Google, Forgot password, Terms checkbox. The **Collections** tab was removed from Home (planned for later).

Original sketch (superseded where the design differs):

- **Colors** (`res/values/colors.xml`):
  `sand_bg #F3EEE6` (window background) · `card_white #FFFFFF` (cards, canvas) · `ink #2B2926` (text, primary buttons, central +) · `ink_muted #7A736B` (secondary text, disabled tabs) · `line #E3DBD0` (dividers, placeholder outlines).
  No brand accent: color comes from the clothes.
- **Type:** a serif for the logo and screen titles (e.g. *Cormorant Garamond* or *Playfair Display*) and a sans-serif for everything else (e.g. *Inter*, or the system default if time is short), bundled in `res/font/`.
- **Style:** generous whitespace, 16dp side margins, rounded white cards (12dp radius, 1dp `line` stroke, no heavy shadows), black pill-shaped primary buttons, a large black circular central **+**.
- **Empty closet:** one simple vector drawable (`empty_closet.xml`) of an open wardrobe with three hangers and two drawers, in `line`/`ink_muted` strokes.
- **Canvas:** a white card; slot images use `fitCenter` on white so the cutouts stand out; outerwear is drawn overlapping the top slot.
- **Disabled "coming soon" tabs:** icon + label in `ink_muted`; tapping shows a small "Coming soon" toast.
- **Copy tone:** warm and short. Use the PRD strings as written ("Your closet is empty", "Add your first piece…", "We couldn't find anything burgundy. Here is another stylish option!").

## Components

### Backend

#### Auth and Users API
`AuthController` + `AuthService` + `User` and `Session` entities. Real email + password accounts.
- `POST /api/auth/register` `{name, email, password, city, country, latitude, longitude, adult}` → `201 {user, token}`. Anyone may sign up; a missing 18+ confirmation is `400`, and one network address gets 5 new accounts a day (`429`). Email is trimmed, lower-cased and must be unique → `409 {"error":"email_taken"}` (the app suggests Log In). Password min 8 characters and at most 72 bytes (BCrypt reads no more; a Cyrillic letter is two bytes) → `400`. The city must come from the autocomplete (coordinates required). The password is stored only as a **BCrypt hash** (`spring-security-crypto`'s `BCryptPasswordEncoder`; no full Spring Security).
- `POST /api/auth/login` `{email, password}` → `200 {user, token}` or `401 {"error":"invalid_credentials"}` (same response for unknown email and wrong password).
- `POST /api/auth/logout` → deletes the current token → `204`.
- **Against guessing** (`AttemptLimiter`, in memory): 5 wrong passwords for one account, or 20 wrong passwords or codes from one address, within 15 minutes → `429 too_many_attempts`. Behind a proxy the address comes from `X-Forwarded-For` (`forward-headers-strategy: native`).
- **AI per user** (`AiBudget`, in memory): `MIXYN_AI_DAILY_LIMIT` requests a day (default 40); over it the app behaves as when Gemini is unavailable.
- `GET /api/me` → `200 {id, name, email, city, country, latitude, longitude, username, avatarUrl}` or `401`. Used on splash to confirm the stored session still works.
- **Profile** (`ProfileController` + `ProfileService`): `PUT /api/me` `{name, username?, city, country, latitude, longitude}` → the user (a username is trimmed, loses a leading "@", is lower-cased, must match `[a-z0-9._]{3,30}` → `400 invalid_username`, and be nobody else's → `409 username_taken`); `PUT /api/me/password` `{currentPassword, newPassword (≥8)}` → `204`, `403 wrong_password`, and every other session of the user ends; `POST /api/me/avatar` (multipart `photo`) → the middle square of the photo, ≤512 px, replaces the old file (`ImageStorage.squareAvatar`); `DELETE /api/me` → `204`, and the calendar, the outfits and clothes with their pictures, the photo, the sessions and the user are gone. `ProfileServiceTest` covers these rules.
- `GET /api/cities?q=Lvi` (public) → up to 8 `{name, region, country, latitude, longitude}`. `CityService` proxies the free **Open-Meteo Geocoding API** (no key), keeps only populated places, removes duplicates, and searches in Ukrainian when the query is Cyrillic. Failure → `502 city_search_failed`.
- **Token:** a random 32-byte value (Base64URL) stored in `sessions`; the app sends it as `Authorization: Bearer <token>`.
- **Ownership:** `AuthInterceptor` resolves the token to a user on every `/api/**` call except register/login/health (`401` if missing/unknown). For `/api/users/{userId}/**` the path id must equal the token's user, and item/outfit ids are checked against that user → otherwise `403`/`404`. This is what makes "each user sees only their own clothes" a guarantee, not a UI convention.
PRD ref: `prd.md > Account and Session`.

#### Items API
`ItemController` + `ItemService`.
- `POST /api/users/{userId}/items` (multipart field `photo`, JPEG/PNG/HEIC up to 10 MB) → `201 Item`. Steps: rembg → store PNG → tag → save. See `prd.md > Adding Clothes`, `prd.md > AI Item Details`.
- **Faces** (`FaceHider`, on the phone): every wardrobe upload goes through `PhotoFiles.readClothesAsJpeg`, which finds faces with the bundled ML Kit model and covers them with a mosaic before sending; if that fails, the photo is not sent.
- **Group photo:** `POST /api/me/friends/groups/{id}/photo` (multipart `photo`, owner only), cut square like a profile photo; `friend_groups.avatar_file` (migration V10). Deleted with the group or the account.
- **One photo with several pieces:** the single upload answers `400 several_pieces` (a person or several items; `not_single_item` now means no clothing), and the app sends the same photo through an import.
- **Several photos at once** (`ImportService`, `ImportController`): `POST /api/users/{userId}/imports` → `201 {id, total, processed, drafts, problems}`; `POST /api/imports/{id}/photos` (multipart `photo`, up to 20 per import) → `202`, queued; `GET /api/imports/{id}` → progress, the drafts found (`{id, imageUrl, typeLabel, partial}`) and one reason per skipped photo; `POST /api/imports/{id}/accept {draftIds}` → the new items (`409 still_processing` while photos wait); `DELETE /api/imports/{id}` → `204`. One worker thread takes the queued photos one at a time (`ItemService.prepareAll`). A photo the tagging calls one piece goes the single-upload way. A photo of several pieces (a flat lay, a saved outfit picture) or of a person wearing an outfit is split: `PieceFinder` asks Gemini once for every piece with its box, type, colors and whether it is partly hidden (`covered`), with up to 60 s per model because this answer takes 10-40 s; two shoes of one type side by side are joined into a pair. On a photo of a person only what that person wears or carries is kept (`worn`, and mostly inside the person's box): boots on the floor or a skirt on a hook are left out; on a photo without a person every piece is kept. A partly hidden worn piece lying mostly inside a visible one cut with the same clothing mask (a T-shirt under a cardigan) is dropped, because its picture would repeat the other piece. Each box is cut out on its own (`CutoutService.cutPiece`): worn tops and bottoms with rembg's clothing model `u2net_cloth_seg` (no face or body), everything else by background removal on the box, minus what the clothing model calls clothes (no trouser hems on shoes); everything outside the box and every blob under 30% of the largest is cleared. A partly hidden piece whose box is under 2% of the photo is dropped as a scrap; other partly hidden pieces come back as drafts with `partial: true`. When the AI can't look at a photo it is refused ("Try it again later") rather than saved untagged. No second Gemini model is raced a second Gemini model (`GeminiJson.generate(..., hedge=false)`) to save quota; queued photos are picked up again after a restart. Someone else's import is `404`.
- `GET /api/users/{userId}/items` → `200 [Item]`, newest first.
- `PATCH /api/items/{itemId}` `{type?, colors?, name?, tags?, seasons?}` → `200 Item`. This is how the user corrects AI results. Only present fields change; every value must come from its fixed list (`type` from `ItemType`, up to 3 `colors` from `ItemColor`, the 8 tags, the 5 seasons) or the request is `400 validation_failed`. Another user's item is `404`.
- `POST /api/items/{itemId}/photo` `{rotation: 0|90|180|270, mirror, scale: 50..150}` → `200 Item` ("Edit photo" → Done). The picture is mirrored, then turned, and saved under a new file name; `scale` is only stored and applied by the app when drawing.
- `GET /api/items/{itemId}/use` → `{outfits, wornOn: ["2026-10-12", …]}`: how many saved outfits have the item and the calendar days whose outfit had it (earlier versions included). The confirmation of **Remove from wardrobe** says so ("It's in 2 saved outfits. You wore it on 3 days, the last time on 21 October.") and that those outfits' pictures will still show the piece, as a record of what was worn, while it leaves their lists of pieces.
- `DELETE /api/items/{itemId}` → `204`. Removes the item and its picture for good (the card's **Remove from wardrobe** row, after a confirmation). Someone else's item is `404`, like the other item calls.
- `GET /api/item-types?q=` → `[{code, label, category}]` (29 types, names containing `q`, prefix matches first) and `GET /api/item-colors` → `[{code, label, hex}]` (18 colors). These fixed lists live in the backend enums `ItemType` and `ItemColor`; the AI's JSON schema and the app's pickers both use them, so nobody can invent a value.
- `Item` JSON: `{id, imageUrl, type, typeLabel, category, colors[{code,label,hex}], colorName, colorHex, scale, name, tags[], seasons[], createdAt}`, where `imageUrl` = `/images/{file}` and `colorName`/`colorHex` repeat the first color.

#### Image Storage
`ImageStorage` writes PNGs to `${IMAGE_DIR}` (`/data/images`, a Docker volume) as `{uuid}.png`. `WebConfig` serves them at `GET /images/**`.

#### Background Removal Client
`RembgClient` uses Spring `RestClient` to send the photo to `${REMBG_URL}` and returns the PNG bytes. Timeout 60 s (the first request after a start loads the model, and a repair asks for a second mask).
PRD ref: `prd.md > Adding Clothes`.

#### Backups
The wardrobe is the only part of Mixyn that git doesn't hold: the database lives in the `pgdata` Docker volume and the item pictures in `backend/data/images`. `scripts/backup.sh [folder]` writes both into one dated archive (`pg_dump --clean --if-exists` plus the pictures), by default into "Mixyn backups" in iCloud Drive, and keeps the newest five. `scripts/restore.sh <archive>` puts them back after a typed confirmation: the database is replaced, pictures are only added. `.env` is deliberately not in the archive.

`scripts/schedule-backup.sh` installs a launchd job (`com.mixyn.backup`, daily at 20:00, log in `~/Library/Logs/mixyn-backup.log`). macOS lets such a job write into iCloud Drive but not list it, so `backup.sh` records the archives it made in `~/Library/Application Support/Mixyn/backups.list` and removes old ones from that list.

#### Cutout Service
`CutoutService` turns a photo into a cutout. Normally that is rembg's own u2net cutout. It then measures how much of the piece the model was unsure about (mask values between 20 and 235, as a share of everything above 20). Under 45% the cutout is used as it is. Above that it is **repaired**: rembg is asked for the mask only (`om=true`) of a second model, `isnet-general-use`; the larger value per pixel is kept; `solidify` stretches the mask (≤ 20 → 0, ≥ 60 → 255, a soft ramp between) and clears every separate blob that is under 2% of the largest one or faint on average; and the cutout is rebuilt from the photo's own RGB with that mask as alpha, because rembg darkens the areas it is unsure about. If Java can't decode the photo (HEIC from another client) or the mask doesn't fit it, the first cutout stands. Both models are baked into the rembg image.

#### Tagging Service
`TaggingService` makes one Gemini call (through `GeminiJson`) with the cutout on a white background plus a short prompt. JSON output is constrained to:
```json
{ "subject": "SINGLE_ITEM|PERSON|MULTIPLE_ITEMS|NOT_CLOTHING", "onBody": false, "box": [0, 0, 1000, 1000], "front": "OPEN|CLOSED", "opening": [380, 620, 470, 530],
  "type": "BLAZER", "category": "TOP|BOTTOM|SHOES|OUTERWEAR|BAG|ACCESSORY", "colors": ["KHAKI", "BROWN"] }
```
- **Single-item check:** if `subject` is not `SINGLE_ITEM`, nothing is saved and the upload returns `400 {"error":"not_single_item"}` with a message for that case (person / several items / not clothing). `SINGLE_ITEM` means one piece is the clear subject of the photo: on its own, one of a pair, with a small detail that belongs to it (a shirt with its tie), or worn / held by a person. For the last case the answer also carries `onBody` and `box` ([ymin, xmin, ymax, xmax], 0–1000), and the stored cutout is cut down to that box. `PERSON` is a whole outfit with no single subject; `MULTIPLE_ITEMS` is pieces that belong in a wardrobe separately.
- **AI unavailable:** if every model fails or times out, the item is **still saved** with `category = null` and no single-item check; the item card shows "Choose a category". Items without a category don't appear on the canvas until one is set.
- **Reliability (`GeminiJson`):** `GEMINI_MODEL` is an ordered list, the stronger flash models first (`gemini-3.6-flash,gemini-3.5-flash,gemini-3.5-flash-lite,gemini-3.1-flash-lite`). The models are **raced**, not tried one after the other: the first is asked; if it hasn't answered after 5 s (10 s for requests with thinking) or has failed (free-tier `503 high demand`, `429 quota`), the next is asked as well, and the first valid answer wins. Each request has 12 s and no SDK retries, all of them 20 s together; a model that failed or was outrun is tried last for ten minutes. Tagging asks for no thinking (about 3 s instead of 8–9 s); the stylist and the chat think. Every answer is validated before use.
- The AI does **not** rotate photos (tried, then removed at the learner's request: it missed some cases); rotation is a user action on the item card.
PRD ref: `prd.md > AI Item Details`, `prd.md > Adding Clothes`.

#### Stylist Service
`StylistService.generate(userId, hint)`:
1. Load the user's categorized items and build a compact text list: `id | category | type | colors | name | tags | seasons`.
2. Make one Gemini call with that list plus the hint (or "no hint"). JSON output:
   ```json
   { "topId": 12, "bottomId": 7, "shoesId": 3, "outerwearId": null, "underId": 9, "bagId": 21, "accessoryIds": [30, 31], "hintMatched": true }
   ```
3. **Validate:** each id must belong to this user *and* be in the right category. Any invalid or missing slot is filled with a random item from that category; if the category is empty, the slot is `null` and the app shows the placeholder.
4. If `hintMatched` is false and a hint was given, `message` = "We couldn't find anything {hint}. Here is another stylish option!"
5. Return `{top, bottom, shoes, outerwear, under, bag, accessories, hintMatched, message, source}` with full `Item` objects; `source` is `AI`, or `RANDOM` when no model answered. Steps 3–4 are the pure function `StylistService.buildLook`, covered by `StylistServiceTest` (8 cases). Outerwear is kept only when the model picked a valid one; it is never added at random.
Outerwear, a bag and up to four accessories (one per type) are optional layers: the prompt tells the stylist it *may* add them, and an invalid pick is dropped, never replaced at random (this extends the PRD's assumption in `prd.md > Open Questions`, which covered outerwear only).
PRD ref: `prd.md > AI Stylist`.

#### Stylist Chat Service
`StylistChatService` behind `POST /api/users/{userId}/stylist/chat` `{message (≤500), history: [{role: user|stylist, text, looks: [LookIds], itemIds}] (≤12)}` → `{reply, offTopic, looks: [GenerateResponse] (≤3), items: [Item] (≤12)}`. Stateless like the one-click stylist: the phone sends the chat so far. One Gemini call (thinking on, the same model race) with a JSON schema `{offTopic, reply, looks[], itemIds[]}`; the prompt lists the wardrobe with a **worn** column (`worn`: times and last day, from `outfit_wears` and the pieces of the outfit as it was worn) and says what the stylist does: outfits (as many as asked, at most 3), pieces to show, describing the user's style, tips to improve it with what they own, and nothing else. `interpret` is the trust boundary: every look goes through `StylistService.buildLook` (own items, right places, complete; a dress needs no bottoms), pieces must be the user's own (once each), and an off-topic answer carries no looks or pieces. No answer from Gemini → "The stylist is taking a break." `StylistChatServiceTest` covers it.

#### Weather
`WeatherService.forUser(userId)` reads the user's saved coordinates and asks the free **Open-Meteo forecast API** (no key) for the current temperature, "feels like" and weather code, then maps them to `{temperature, feel: freezing|cold|cool|mild|warm|hot, sky, city}`. Cached 15 minutes per place (the coordinates), not per user, so after Change city the new city's weather shows at once; the city's name always comes from the profile. Any failure means "no weather". `GET /api/me/weather` → that object or `502 weather_unavailable`. The stylist adds one line about the weather to its prompt when it is available. The weather page needs more, from the same answer (one call asks for the weather now, every hour and 7 days, in the place's own time zone): `WeatherService.outlookForUser` → `GET /api/me/weather/forecast` → `{city, temperature, feel, sky, day, wind (km/h), humidity, high, low, rainChance (%, the hours still to come today), windMax, uvIndex, hours: 24 × {time, temperature, sky, day, rainChance} from the current hour, days: 7 × {date, high, low, sky, rainChance}}` or `502 weather_unavailable`.

#### Outfits API
`OutfitController`.
- `POST /api/users/{userId}/outfits/generate` `{hint? (≤500 chars), history?: [{hint, look:{topId,bottomId,shoesId,outerwearId}}] (≤6), current?: {…ids}}` → stylist result (above). The backend keeps no conversation state: the app sends the session's memory each time, and it is only context for the model — the answer is validated the same way.
- `POST /api/users/{userId}/outfits` — multipart with two parts: `picture` (the look as a PNG with a see-through background) and `outfit` (JSON `{look: {topId, bottomId, shoesId, outerwearId, underId, bagId, accessoryIds}, tags?, seasons?, wornOn?}`) → `201 Outfit`. `OutfitService.checkLook` is the trust boundary: every id must be an item of this user's wardrobe, wearable in the place it is given (`Slot.accepts`), and worn only once; the top, bottom and shoes are required (a `DRESS` top makes the bottom optional: `Item.replacesBottom`), the layers optional → otherwise `400 validation_failed` (a missing base piece is named: "Add shoes to complete the look."). The picture is cropped and scaled like an item photo (`ImageStorage.cropToItem`). With `wornOn` (the phone's today) the outfit is also put on that day, in the same transaction.
- `GET /api/users/{userId}/outfits` → `200 [Outfit]`, newest first: `{id, imageUrl, pieces: [{slot, item}], tags, seasons, createdAt, lastWornOn}`.
- `PATCH /api/outfits/{outfitId}` `{tags?, seasons?}` → `200 Outfit`; `DELETE /api/outfits/{outfitId}` → `204` (the outfit, its picture and its calendar days). Someone else's outfit is `404`.
- `PUT /api/outfits/{outfitId}` — the same two parts as saving (without `wornOn`) → `200 Outfit`: "Update" after Edit. Before a worn outfit gets its new look, its days move to a copy of it as it was (`outfits.replaced_by` = the outfit now, the old picture); copies are left out of the list and the duplicate check, can't be changed (`409 old_version`) and go when the outfit is deleted. `wornDays` counts an outfit's days with those of its copies.
- Saving or updating into an outfit that exists with the same pieces in the same places → `409 duplicate_outfit` with `outfitId`.
- `PATCH /api/items/{id}` with a new type calls `OutfitService.fitTypeChange` first: in a current outfit where the piece can't be worn in its place (`Slot.accepts(ItemType)`), it moves to its new type's place; if that place is taken (for accessories: by one of the same type) → `409 type_conflict` naming the outfit and the piece, with `outfitId`, and nothing changes.
- `PUT /api/users/{userId}/calendar/{date}` `{outfitId}` → `200 {date, outfit}`: "Wear it today" on a saved outfit. One outfit per day (a unique constraint; a later one replaces it); a date after tomorrow by the server's clock is refused.
- `GET /api/users/{userId}/calendar?from=&to=` → `200 [{date, outfit}]`, only the days something was worn.
- Removing an item (`DELETE /api/items/{id}`) takes it out of the saved outfits that had it (`OutfitService.forgetItem`, same transaction); the outfits stay, with their picture as it was saved. The card of an earlier version (from the calendar) checks its pieces against the wardrobe after a piece's card, so a removed piece leaves its list too.
- The outfit's categories and seasons come from the same fixed lists as an item's (`Labels`).
PRD ref: `prd.md > Saving Outfits`.

#### Errors and Health
`ApiExceptionHandler` maps errors to `{"error": code, "message": text}`: `401 unauthorized`/`invalid_credentials`, `403 forbidden`, `404 not_found`, `409 email_taken`, `400 invalid_image`, `502 background_removal_failed`. `GET /api/health` → `{"status":"ok"}`.

### Android App

#### Session Store
`SessionStore` wraps SharedPreferences and holds `userId`, `userName` and the session `token` (never the password). `ApiClient` adds the token as a Bearer header; a `401` clears the session and returns to Welcome.
PRD ref: `prd.md > Account and Session`.

#### API Client
`ApiClient` (Retrofit, base URL `http://10.0.2.2:8080/`, 90 s read timeout for uploads) + a `MixynApi` interface + DTOs. Cleartext HTTP to `10.0.2.2` is allowed only in debug builds (`src/debug/res/xml/network_security_config.xml`); a release build is HTTPS only and takes its server address from `-PserverUrl`.

#### Splash, Welcome and Auth Screens
`SplashActivity` (spaced "MIXYN" and a tagline on olive, ~1 s, then routes on the session) → `WelcomeActivity` (three tilted snapshots drawn as vectors, tagline, title, description, Create account / I already have an account) → `AuthActivity` (one layout in two modes: create = name + email + password + city; log in = email + password; friendly inline errors for wrong credentials and an already-used email, with a "Log In instead" link). After creating, `AccountCreatedActivity` shows a full "Account created" screen (design page 4a: arch art, "Welcome to Mixyn, {name}.", Snap / Mix / Relax, **Let's go** and **I'll look around first**) and then opens Main; from slice 2, **Let's go** opens Add clothes.
PRD ref: `prd.md > Account and Session`, `prd.md > Screens and Layout`.

#### Main Screen and Navigation
`MainActivity` has the `MixynBottomBar` with Home, Calendar, a central **+**, Friends and Stylist. Home hosts `WardrobeFragment` with a `TabLayout`: **Clothes** (`ClothesFragment`, a grid or the empty state) and **Outfits** (`OutfitsFragment`, a two-column grid of the saved outfits' pictures or the empty state). **Calendar** opens `CalendarFragment`. **Friends** opens `FriendsFragment` (an empty state until friends are built). **Stylist** opens the Stylist chat. The header avatar opens `ProfileActivity`, which hosts `ProfileFragment` (design page 19): the photo, name, @username · city, three tiles (pieces, outfits saved, days worn: the sum of the outfits' `wornDays`), the closet's palette (up to 8 colors, each as wide as the number of pieces with it, clipped to a rounded bar) and the 3 tags used most (pills outlined in the tag's color); then **City for weather** (`CityWeatherActivity`, a scrolling page after the learner's reference screenshot, in Mixyn's palette: an olive card with the city, the date, a picture of the weather (sun, moon, cloud, partly cloudy, fog, rain, snow, storm — vector drawables), the temperature in big serif numbers, the sky and how it feels, and wind / humidity / chance of rain; a **For today** card of tips from `WeatherAdvice` — what to wear for the feel, then an umbrella or a raincoat when rain is likely (≥ 50% in an hour still to come today, with that hour; a raincoat rather than an umbrella in wind ≥ 30 km/h), a small umbrella from 30%, otherwise "no rain expected", and snow, storms, wind, UV ≥ 6, a swing of 8° or more, a hot day ≥ 28° — rules on the phone, no AI call; **Today**: 24 hour capsules, the current one in olive; **Next 7 days**; **Change city** opens `CitySheet` with `CityPicker`), **Log out** and **Delete account** — both confirmed in a dialog and followed by `GoodbyeActivity` ("You're logged out" / "Your account is deleted", Back to start → Welcome). The pencil opens `EditProfileActivity`: photo (picked from the gallery, read by `PhotoFiles` and saved at once), name, username, city (`CityPicker`, the sign-up dropdown as a component) and a new password with the current one; checked on the phone first like sign-up, and the backend's `username_taken` / `invalid_username` / `wrong_password` land under their fields. Streaks, the morning reminder and who sees my fits are later. **+** opens `AddMenuSheet` (a BottomSheet) with Add clothes and Create outfit.
- **Search and filters** sit under Home's tabs: an always-open search field and a **Filters** button that opens the shown tab's `FilterSheet` and carries a dot while a filter is on. `WardrobeFragment` keeps one `WardrobeFilter` per tab (the tab fragments are made anew on every switch) and tells the shown tab to redraw. Filtering is done **on the phone**: both lists are already loaded in full with everything the rules need, so there is no request and no backend change.
- `WardrobeFilter` rules. A piece: color, type, tags, season — one hit inside a group is enough, every group with a choice must fit. An outfit: every chosen color and every chosen kind of piece must be among its clothes; one of the chosen categories and seasons is enough. "All" seasons fits any season. Search matches the piece's name (`ItemNames`) or type; an outfit matches when one of its pieces does. The sheet offers only the colors and types the loaded clothes actually have.
PRD ref: `prd.md > Adding Clothes`, `prd.md > Screens and Layout`, `prd.md > Search and Filters`.

#### Add Item Flow
`AddItemActivity` launches the Photo Picker (up to 20). One photo goes the single-upload way: shrunk to max 1600 px JPEG on the phone, then the processing screen. Several go to `ImportActivity` (the same dark screen: the photo being worked on, "N of M photos done" on a filling bar, Cancel throws the batch out), which starts an import, uploads the photos one after another and polls every 1.5 s; the picker's read access is handed on with the photos as ClipData. Then `ImportReviewActivity`: "N pieces found", a two-column grid (`DraftsAdapter`, `item_import_draft`) with olive ticks, "May be incomplete" under a partly hidden piece plus one line above the grid suggesting to photograph such a piece on its own (only when there is one), skipped photos with their reasons, and **Add N pieces**. The canvas, which asks for one missing piece, still takes one photo only.
PRD ref: `prd.md > Adding Clothes`, `prd.md > States and Boundaries`.

#### Item Detail
`ItemDetailActivity` (design pages 9–11): back arrow, the photo, the name ("Add a name…" + pencil → dialog) and an **Edit** pill, then a card with four rows — type + category, tags, colors (dots + names), season — and the bottom bar. Every change is sent at once and the card is redrawn from the answer.
- **Edit** opens `EditPhotoSheet`: Size slider with −/+ (50–150%), Left 90° / Right 90° / Mirror, Reset, Done. Changes are previewed live on the photo (dashed frame) and saved only on Done.
- Choices use one reusable `OptionsSheet`: a searchable list for types (type "bl" → Blouse, Blazer), multi-select chips for tags, colors (max 3) and seasons.
PRD ref: `prd.md > AI Item Details`.

#### Outfit Canvas
`OutfitCanvasActivity`: the pieces stand like a silhouette on the sand background — top, bottom, shoes — each slot a horizontal `ViewPager2` over that category's items, with the previous/next piece peeking in from the sides, faded and smaller. Over them lie optional **layers**, each its own pager, hidden until put on: outerwear, a bag, and accessories. Items without a category are not shown. (The layout started from design page 14; the layers and the bottom panel are the learner's later design.)
- Header: back, a weather chip ("13° · cool", from `GET /api/me/weather`; hidden if unavailable; when the screen is too narrow for its whole text it shows just "-2°", so **Next** is never cut off) and **Next**, which takes the look to its card (see Outfit Card). For that the canvas draws its slots and layers into a bitmap with a see-through background (`drawOutfit`: the neighbors peeking in from the sides are hidden for the drawing) and `OutfitPicture` cuts it down to the outfit and writes a PNG into the cache folder. The pieces are loaded with `disallowHardwareConfig()`, because such a drawing needs bitmaps in ordinary memory.
- Bottom panel: four equal tiles — **Under layer**, **Outerwear**, **Bag**, **Accessories**. A tile puts its layer on and enters *focus*: the slots and the other layers are faded and stop reacting, swipes change only that layer, and the panel shows **Remove** / **Done**. Accessories first opens a multi-choice sheet of the accessory types the closet has.
- Outerwear shares one frame with the top and the bottom and is drawn as its left half (`PieceImageView.drawLeftHalf`). `PieceImageView` finds a jacket's shoulders from its outline: on each side, going down from the neck to where that side reaches furthest out, the corner furthest outside the straight line between the two. `hangOver` puts them at one size and place for every jacket over every top, all in shares of the body frame's width: the shoulders 76% of it apart, 8% below the top's upper edge (where a T-shirt's and a dress's are) and 5% left of the middle — so swiping neither jackets nor tops changes its size or place, and its sleeve covers a T-shirt's spread sleeve; its length follows from its photo, never past the end of the body frame. The outerwear pager and `canvas_slots` don't clip, so a wide coat or a raised collar can reach past its page and into the head room, and the pager is faded without a layer of its own size (`forceHasOverlappingRendering(false)`), which would cut the collar off again. Shoes are drawn at 70% so they sit below the trousers.
- **Under layer**: a fourth tile puts a thin top (`T_SHIRT`, `SHIRT`, `LONG_SLEEVE`, `TANK_TOP`; `underLayer: true` in the item) behind the top, chosen in focus like the other layers (the top stays fully visible meanwhile). The top and bottom live in one `ConstraintLayout` frame so the layer can be drawn between them: bottom → under layer → top → outerwear; without an under layer the bottom is lifted back over the top's hem. `PieceImageView.drawBehind` takes the rectangle the top's image covers and draws the under piece at the top's width in two halves — the collar half a little above the top, the hem half a little below it, meeting behind the top's middle — clipped to a middle strip. The layer never offers the piece that is the top.
- **Worn in one place**: the top slot offers every top except the ones on as the under layer or the outerwear right now, and those layers offer everything except the top.
- **Open-front pieces**: an item may carry `opening` — `[neckLeft, neckRight, hemLeft, hemRight]` in thousandths of the picture's width, from the tagging call (`front: OPEN`). `PieceImageView` can leave that wedge out of its drawing (`clipOutPath`): the top does so while an under layer is on, outerwear always. A piece that is see-through between its fronts is detected from its pixels instead. The item card's **Open front / Closed front** row (tops and outerwear only) sends `PATCH /api/items/{id} {openFront}`: false clears `opening`, true keeps a measured opening or sets a typical one. Under an open top the under piece is drawn whole, clipped to the top's own outline (first to last pixel of every row) so it shows through the opening but never beside the shoulders.
- A type can have a second slot (`alsoCategory`): a `CARDIGAN` is a top that can also be the outerwear. The outerwear layer offers every outerwear-capable piece except the one that is the top right now, and comes off if its piece becomes the top; the stylist validates the same rule.
- Accessories are placed by `AccessorySpot` (head, neck, waist, by the shoulder, by the hand; the head ends where the top begins and follows its shoulder line, so a hat never hides the collar; a hat stands on that line, always `canvas_hat_width` wide, `PieceImageView.standOn`; the outfit starts `canvas_head_room` below the header to leave it room); types that share a spot share one pager, so an outfit shows one of them. The bag hangs beside the bottom.
- **Ask AI** is a round button at the side of the canvas. It opens `AskAiSheet`: a multi-line request (a word, an occasion or a full description) and **Generate look**. The canvas keeps the session's conversation (each request + the look it produced, max 6) and sends it, with the outfit currently on screen (layers included), in every request; from the second request the sheet shows "Last request…" and **Start over**. The result moves each slot to the chosen piece, puts the chosen layers on and the others off, and shows the stylist's message, if any, as a toast.
- **New look and empty slots**: a new look (not Edit, not the stylist) starts on a random piece in each of the top, bottom and shoes; layers off. A base slot with no pieces hides its pager and shows `SlotPlaceholderView` (dashed outline, small +, "Add shoes to complete the look"), which opens `AddItemActivity` for a result like the dialog below; it is left out of the outfit's picture. **Next** first checks that the top, bottom and shoes are on; if not, a dialog names what is missing and offers **Add to wardrobe**.
- **Filter**: the header's filter button opens `FilterSheet` with `CanvasFilter.groups`: a section per category the closet has (Tops, Bottoms, Shoes, Outerwear, Bags, Accessories), each with its own Type and Color group. `showWardrobe` splits the loaded wardrobe into the carousels and runs each through `CanvasFilter.narrow(category, …)` (one of that category's chosen types and one of its chosen colors, where any are chosen); the under layer isn't filtered. A slot or layer it empties is remembered in `filteredOut`: the slot's `SlotPlaceholderView` shows "No shoes match your filter" without the + and opens the filter, a layer tile shows a toast, and Next offers **Clear filter**. The filter is cleared when the stylist's look or a newly added piece would be hidden by it. It lives only while the canvas is open.
- **Dress**: a `DRESS` in the top slot is hung like a long coat (`PieceImageView.hangLong`: from the top of its slot, as large as fits in the whole body frame; the top pager doesn't clip it). `offerBottoms` then gives the bottom slot an empty first page (`SlotPagerAdapter` `emptyFirst`) and moves to it; swiping on shows bottoms, drawn behind the dress (`layBottom`). Back to another top, the bottom it had before returns. The random start, the stylist (`buildLook` never adds a random bottom to a dress; the prompt says a dress replaces the bottom) and Edit leave it empty.
- Missing pieces: when a tile is tapped and the closet has nothing for that layer, a dialog says so and offers **Add to wardrobe** (opens `AddItemActivity` for a result: as soon as the piece is added the screen closes, the canvas reloads the wardrobe, keeps the outfit, names what the piece was recognized as and puts it on in focus) or **Skip**.
- Weather tip: tapping the weather chip, or Next for the first time, opens `WeatherTipSheet` when the weather calls for pieces the closet has and the outfit lacks — a jacket (the outerwear layer), beanie, scarf and gloves when it feels cool, cold or freezing; a cap, hat or headscarf when hot (or warm and sunny). Each piece is a card (design page 15), ticked to begin with; the user unticks what they don't want. **Add to the outfit** puts the ticked pieces on and enters focus on those layers; **Not now** continues. If the closet has none of them, the chip opens the missing-pieces dialog instead; Next just goes on.
- Still to come: a random starting look and empty-category placeholders (slice 5).
PRD ref: `prd.md > Outfit Canvas and Carousel`, `prd.md > AI Stylist`, `prd.md > Saving Outfits`.

#### Stylist Chat
`StylistChatActivity`, opened by **Stylist** in the bottom bar (`MixynBottomBar.Tab.STYLIST`): a back header with "New chat", the messages (`ChatAdapter`: the user's on the right on `bg_chat_user`, the stylist's on the left on `bg_card_white`, and "Putting it together…" while waiting), and a field with a round send button. Before the first message it shows what the stylist can do and six suggestion chips. A stylist answer shows its outfits as cards side by side (`item_chat_look`: top, bottom and shoes stacked, the layers as small pictures; a dress takes the bottom's room) and its pieces as pictures. A card opens the outfit on the canvas as a new look (`OutfitCanvasActivity.wear`, then Next → Save as usual); a picture opens the item card. The chat (`ChatMessage`) lives in memory while the app runs and belongs to one account; each message is sent with the last 12 messages (failed requests left out). Saved chat history and photo try-on are later.

#### Outfit Card
`OutfitActivity` (design page 17, with the learner's rows instead of the name chips): back and share ("coming soon"), a serif title, a subtitle, the look on a white 4:5 card with the "mixyn" mark, then — like the item card — a card with one row per piece (thumbnail, name from `ItemNames`, place), and a card with the colors (dots + names, every color of the pieces once), the category and the seasons (both chosen in `OptionsSheet`).
- **From the canvas** ("Your fit for today", today's date · weather): nothing is stored yet; the chosen category and seasons live on the screen. **Save** uploads the picture with the pieces and opens Home on the Outfits tab; **Wear it today** does the same with `wornOn` and opens the Calendar.
- **Edit** (a saved outfit) opens `OutfitCanvasActivity.edit`: after the wardrobe loads, `wearSaved` puts the outfit on without animation; a piece the slots don't offer any more is left out, and an empty top/bottom/shoes slot shows a piece from the closet — both with a note. Next then opens the card as "Your changes" with **Save as new** and **Update**. A day of the calendar that holds an earlier version opens it as "As you wore it": read-only, with **See it now**. A refused save or update is told apart: `duplicate_outfit` (dialog, **Open it**), `not_found` while updating (dialog, **Save as new**).
- Every piece in the list opens its item card; coming back, the card loads its pieces again (a saved outfit from `GET …/outfits`, a new look from the wardrobe, dropping a piece that was removed).
- **A saved outfit** ("Your outfit", "Saved 12 October · last worn…"), opened from the Outfits tab or a calendar day: changes are sent with `PATCH` and the card is redrawn from the answer; **Wear it today** sends `PUT …/calendar/{today}` and then reads "Worn today"; **Delete outfit** asks "Delete this outfit?" and then sends `DELETE`.
PRD ref: `prd.md > Saving Outfits`.

#### Calendar
`CalendarFragment` (design page 18, without streaks, weather and OutfitCHECK badges): the month title with arrows (never past the current month), M–S letters, and a seven-column grid (`CalendarAdapter`) whose weeks share the screen height. A day with an outfit shows its picture and opens its card; today has an olive frame; the first and last week are filled up with the neighboring months' days, on a light grey, without outfits and not tappable. The calendar icon in the header (or the month's name) opens `MonthPickerSheet`: a year with arrows and its twelve months, future months disabled. The month is drawn at once and the outfits are filled in when `GET …/calendar` answers; it reloads whenever the tab comes back into view.
PRD ref: `prd.md > Saving Outfits`.

## Data Model

PostgreSQL. Since 2026-12-08 the schema is managed by **Flyway** (`backend/src/main/resources/db/migration`, `V1__schema.sql` is the schema as JPA had built it; an existing database is baselined at version 1). Hibernate only validates (`ddl-auto=validate`). A schema change is a new `V{n}__….sql` file.

**users**: `id bigserial PK`, `name varchar(50)`, `email varchar(254) unique` (stored lower-case), `password_hash varchar(72)` (BCrypt), `city varchar(80)`, `country varchar(80)`, `latitude`, `longitude` (for the weather), `username varchar null` (unique when set), `avatar_file varchar null` (the profile photo), `created_at timestamptz`.

**sessions**: `token varchar(64) PK`, `user_id → users.id`, `created_at timestamptz`, `last_used_at timestamptz` (updated at most once a day). A session unused for 90 days stops working.

**items**: `id bigserial PK`, `user_id → users.id`, `image_file varchar` (e.g. `3f2a….png`), `type varchar null` (an `ItemType` code), `category varchar null` (TOP, BOTTOM, SHOES, OUTERWEAR, BAG, ACCESSORY; follows the type), `colors varchar null` (up to 3 `ItemColor` codes, comma-separated; `color_name` is a legacy fallback), `scale int null` (display size %, default 100), `name varchar null`, `tags varchar null` (comma-separated), `season varchar null`, `opening varchar null` (where an open-front piece opens, four numbers), `created_at timestamptz`.

**outfits**: `id bigserial PK`, `user_id → users.id`, `image_file varchar` (the picture of the look), `tags varchar null` (the outfit's categories, comma-separated), `season varchar null`, `created_at timestamptz`.

**outfit_pieces** (the pieces of an outfit, one row each): `outfit_id → outfits.id`, `position int` (the order on the card), `slot varchar` (TOP, BOTTOM, SHOES, OUTERWEAR, UNDER, BAG, ACCESSORY), `item_id → items.id`. A table of its own instead of one column per place, because an outfit has any number of accessories and "which outfits have this item?" becomes one query.

Also on **outfits**: `replaced_by bigint null` — set on an earlier version kept for the calendar (see Outfits API).

**outfit_wears** (the calendar): `id bigserial PK`, `user_id → users.id`, `outfit_id → outfits.id`, `worn_on date`, unique (`user_id`, `worn_on`) — one outfit per day.

**imports** (a batch of photos): `id`, `user_id`, `created_at`. **import_photos**: `id`, `import_id → imports.id`, `data bytea` (the upload, cleared once processed), `status` (QUEUED / DONE / FAILED), `error_message`. **import_drafts**: `id`, `import_id`, `image_file`, `type`, `category`, `colors`, `opening`, `partial` (partly hidden in its photo) — a found piece, not yet an item. A user has at most one import; starting another, or deleting the account, throws the old one out with its pictures.

| Data | Lives in | Updated by | After closing and reopening |
|---|---|---|---|
| Who you are | SharedPreferences (`userId`, `userName`, `token`) | Create Account / Log In; cleared by Log out | Still there, so Welcome is skipped |
| Your account (name, email, password hash, city) | Postgres `users` | `POST /api/auth/register` | Persists (Docker volume `pgdata`) |
| Active sessions | Postgres `sessions` | Log In / Register / Log out | Persist until Log out |
| Item photos | `/data/images` (Docker volume `images`) | Upload | Persist |
| Item details | Postgres `items` | Upload (AI), `PATCH` (user) | Persist |
| Current canvas selection | Memory in `OutfitCanvasActivity` | Swipes, Generate | Gone; a fresh random outfit next time (by design) |
| The look on its way to being saved | A PNG in the app's cache folder + memory in `OutfitActivity` | Next on the canvas | Gone |
| Saved outfits | Postgres `outfits` + `outfit_pieces`; pictures with the item photos | Save, Wear it today; `PATCH`, `DELETE` | Persist |
| Outfit calendar | Postgres `outfit_wears` | Wear it today | Persist |
| Hint text | Memory only | Typing | Gone |

## File Structure

```
Mixyn/
├── docker-compose.yml          # db (postgres:16), rembg, backend; volumes pgdata + images
├── .env.example                # GEMINI_API_KEY=, GEMINI_MODEL=, DB creds (no secrets)
├── .gitignore                  # already ignores .env, learner-profile.md; add build dirs, images
├── README.md                   # what Mixyn is, setup + run steps, demo link
├── backend/
│   ├── Dockerfile              # multi-stage Gradle build → JRE 21 image
│   ├── build.gradle / settings.gradle
│   └── src/
│       ├── main/java/com/mixyn/
│       │   ├── MixynApplication.java
│       │   ├── config/         # WebConfig (serves /images/**), GeminiConfig (client bean), CORS off
│       │   ├── common/         # ApiExceptionHandler, HealthController
│       │   ├── user/           # User, Session, repositories, AuthController, AuthService, AuthInterceptor, UserDtos
│       │   ├── item/           # Item, Category, ItemRepository, ItemService, ItemController, ItemDtos
│       │   ├── outfit/         # Outfit, Slot, Wear, repositories, OutfitService, OutfitController, StylistService, OutfitDtos
│       │   ├── ai/             # RembgClient, TaggingService, GeminiJson helpers, prompts
│       │   └── storage/        # ImageStorage
│       ├── main/resources/application.yml   # reads env: DB_*, REMBG_URL, GEMINI_*, IMAGE_DIR
│       └── test/java/com/mixyn/
│           └── outfit/         # StylistServiceTest, OutfitServiceTest: foreign ids, wrong place, the same piece twice
├── android/
│   ├── build.gradle / settings.gradle
│   └── app/src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/mixyn/app/
│       │   ├── api/            # ApiClient, MixynApi, dto/ (User, Item, Outfit, GenerateResult…)
│       │   ├── session/        # SessionStore
│       │   └── ui/
│       │       ├── splash/     # SplashActivity
│       │       ├── welcome/    # WelcomeActivity
│       │       ├── auth/       # AuthActivity
│       │       ├── main/       # MainActivity, WardrobeFragment, ClothesFragment, OutfitsFragment, CalendarFragment, FriendsFragment, ProfileFragment, AddMenuSheet, adapters
│       │       ├── additem/    # AddItemActivity
│       │       ├── item/       # ItemDetailActivity
│       │       ├── canvas/     # OutfitCanvasActivity, SlotPagerAdapter, PlaceholderView
│       │       └── outfit/     # OutfitActivity (the outfit card), OutfitPicture
│       └── res/
│           ├── layout/         # one XML per screen/fragment/row
│           ├── values/         # colors.xml, themes.xml, strings.xml, dimens.xml
│           ├── font/           # serif + sans font files
│           ├── drawable/       # empty_closet.xml, ic_* icons, bg shapes
│           ├── menu/           # bottom_nav.xml
│           └── xml/            # network_security_config.xml
└── devpost/                    # planning docs (learner-profile.md is git-ignored)
```

## External Services and Dependencies

### Google Gemini API
- **Auth:** API key from Google AI Studio, in `.env` as `GEMINI_API_KEY`, read only by the backend.
- **Models:** `GEMINI_MODEL` env var, an ordered list of current Flash models (https://ai.google.dev/gemini-api/docs/models), raced as described under Tagging Service.
- **Calls** (via the Google Gen AI Java SDK `client.models.generateContent`, with JSON output via a response MIME type of `application/json` plus a response schema):
  - *Tagging:* input = the cutout on white as a JPEG + text prompt; output = `{subject, onBody, box, front, opening, type, category, colors}`.
  - *Stylist:* input = text only (item list, weather, hint, earlier requests); output = `{topId, bottomId, shoesId, outerwearId, underId, bagId, accessoryIds, hintMatched}`.
  - *Stylist chat:* input = text only (item list with how often each was worn, weather, the chat so far); output = `{offTopic, reply, looks[], itemIds[]}`.
- **Cost / limits:** a free tier with per-minute and per-day limits per model (https://ai.google.dev/gemini-api/docs/rate-limits). A demo session makes roughly 10–30 requests; on a slow hour one action can cost two or three.
- **Docs:** https://ai.google.dev/gemini-api/docs/structured-output · https://ai.google.dev/gemini-api/docs/image-understanding

### rembg
- **Container:** built from `rembg/Dockerfile` and run in server mode (`rembg s --host 0.0.0.0 --port 7000`); the backend reaches it at `http://rembg:7000` inside Compose, and the host at port 7010.
- **Call:** `POST /api/remove` with the multipart field `file` → `image/png` bytes.
- **As verified:** built from `rembg/Dockerfile` (no arm64 build of the published image); `POST /api/remove`, multipart field `file`, plus `model=u2net`; host port **7010** (macOS uses 7000); reads JPEG, PNG and HEIC (via `pillow-heif`); ~2 s per small image once warm, ~0.8 GB memory.
- **Cost:** free, local, no key. The u2net and isnet-general-use models are baked into the image (about 2 GB in all), so there is no download on the first upload.
- **Docs:** https://github.com/danielgatis/rembg#usage-as-a-server

### Open-Meteo Geocoding (city autocomplete)
- `GET https://geocoding-api.open-meteo.com/v1/search?name=…&count=15&language=en|uk`, called only by the backend. Free, no key. The same provider supplies the weather (`https://api.open-meteo.com/v1/forecast`, see Weather).
- Both clients give up after 4 s: the stylist asks for the weather before every look, so a hanging request must not hang the look.
- Results need ≥ 3 characters; very short queries return nothing.

### PostgreSQL
- The `postgres:16` image, with credentials from `.env` (`POSTGRES_DB=mixyn`, `POSTGRES_USER`, `POSTGRES_PASSWORD`; local-only values).

## Important Failure Modes

- **rembg fails, or the photo is unreadable** → backend `502`/`400`, nothing saved → the processing screen shows "We couldn't process this photo" + **Try again** (`prd.md > States and Boundaries`).
- **Gemini tagging fails** (network, rate limit, bad JSON) → the item is saved with a blank category/color → the card asks the user to choose. The upload never fails because of tagging.
- **Gemini stylist fails or returns invalid ids** → the backend fills the affected slots with random valid items; if the whole call failed, `message` = "The stylist is taking a break — here's a random look instead." The canvas is never left blank. *(Assumption: the PRD didn't specify the total-failure case; this follows its "never a blank canvas" rule.)*
- **Backend not running or unreachable from the emulator** → the Android app shows "Can't reach Mixyn — is the server running?" instead of crashing. (Common cause: using `localhost` instead of `10.0.2.2`, or the missing network security config.)
- **Slow first upload** (rembg loads its model after a start) → the processing state covers it; the 90 s client timeout leaves room. Do a warm-up upload before recording.
- **Open-Meteo slow or down** → after 4 s the backend goes on without weather: the canvas hides its weather chip, the stylist works without the weather line, and city search answers `502 city_search_failed`.

## Reaching It From Outside (2026-12-08, plan phase 2)

The Docker services listen on `127.0.0.1` only. Friends reach the backend through Tailscale Funnel: an HTTPS address that forwards to port 8080 (`tailscale funnel --bg 8080`; off with `tailscale funnel --https=443 off`). Funnel replaces `X-Forwarded-For` with the caller's real address, so the attempt limit can't be dodged by faking it. The server is reachable only while the Mac is awake and Docker is running. The release APK (`-PserverUrl=<that address>`) is signed with the build computer's debug key. The Docker backend uses the same `backend/data/images` folder as a local run. Backups: `scripts/backup.sh` (database and pictures), not yet scheduled.

## What Was Simplified and Why

- **Real accounts, simple sessions:** email + BCrypt-hashed password (learner decision in `prd.md > Product Decisions`), with an opaque random token in a `sessions` table checked by one interceptor, instead of full Spring Security, JWT, token expiry, password reset or email verification.
- **Images on a local disk volume** instead of cloud object storage. The same "path in the DB, file elsewhere" pattern moves to S3 or GCS later.
- **One synchronous upload request** instead of a job queue. The fuller version would process asynchronously and let the app poll or receive a push.
- **Random outfit picked on the phone**, not on the server: there's no AI involved, so there's no reason to add a round trip.
- **JPA auto-created tables** during the PoC; Flyway replaced it on 2026-12-08.
- **Stylist sees text, not photos**: cheaper and faster, and category + color + name + tags are enough for a hint like "burgundy". Sending images to the stylist is a later enhancement.
- **Basic Android layouts** with the Japandi identity applied through the theme (learner decision: time goes to the backend).
- **Everything local, no deployment**: the hackathon needs a video and a repo, not a live URL.

## Decisions and Open Issues

**Learner decisions:**
- **Native Android (Java + XML) + Spring Boot + PostgreSQL + Docker**, "same as my long-term app" over the fastest path, because the goal is strengthening this exact stack. Accepted tradeoff: Gradle, emulator and Spring setup eat into the 2–4 hours, so the Android UI stays basic.
- **rembg in Docker** for background removal: free, local, no limits. Accepted tradeoff: a large image (the models are baked in) and slower processing on a laptop.
- **Google Gemini** for tagging and the stylist, instead of the Claude option discussed. The requested 1.5 Flash (retired) is replaced by a list of current Flash models.
- **Accepted wiring:** one synchronous upload request; images on disk with paths in Postgres; email + password accounts (BCrypt) with a session token stored in SharedPreferences; everything runs locally and the demo is recorded from the emulator.

**Implementation details derived by the agent** (changeable): opaque DB-stored session tokens + `AuthInterceptor` rather than Spring Security/JWT; Gradle for the backend; Retrofit/Glide/ViewPager2; the REST paths above; the random outfit on the device; "tagging failure still saves the item"; the stylist total-failure message; allowing null slots when saving.

**Learning focus (from `learner-profile.md > Desired Learning Outcome`: "seamlessly integrating AI features"):** the concept worked through here is **how to make an AI feature reliable in a backend**. The model's answer is treated as *untrusted input*: it's constrained to a JSON schema, then validated against the database (ownership + category) with a deterministic fallback. Evidence in the build: `StylistServiceTest` covers a foreign id, a wrong-category id and an empty category, and a manual check shows a hint with no match still producing a full look. The learner didn't name a specific personal uncertainty during this interview.

**To verify early in the build** — done; the answers are under Stack ("Verified during the build"): the Gemini models and free-tier limits, the Java SDK calls, the rembg server, and Spring Boot 4.1.1 (3.x is no longer offered).

**Carried from `prd.md > Open Questions`:**
- Outerwear in AI looks → optional, the stylist may add one (resolved above).
- Log In restores that account's wardrobe → yes (`POST /api/auth/login` with email + password).
- Home tab = wardrobe → yes (`WardrobeFragment`).

## Friends (built 2026-12-08)

- `friendships` (`user_low`, `user_high`, `requester_id`, `accepted`): one row per pair, removed with either account. `users.friend_code`: 10 characters without 0/O/1/I/L, made on first use.
- `GET /api/me/friends` → `{code, friends, requests}`; a person is only `{id, name, username, avatarUrl}`. `POST …/requests {code}` asks (or accepts, if they had asked); `POST …/invites {code}` makes friends right away; `POST …/{id}/accept` (only the one asked); `DELETE …/{id}` declines or removes.
- Invitation link: `<server>/i/<code>` is a public page with an "Open in Mixyn" button (`mixyn://invite/<code>`). `InviteLinkActivity` keeps the code; `MainActivity` adds the friend once someone is logged in. The link needs the app installed first.

## Groups and OutfitCHECK (built 2026-12-08)

- A group is the user's own list of friends for sending (`V7__friend_groups.sql`): `POST/PUT/DELETE /api/me/friends/groups[/{id}]`; `GET /api/me/friends` also returns `groups`.
- OutfitCHECK (`com.mixyn.check`, `V8`, `V9`): photos are private files in `backend/data/checks`, not under `/images/**`, saved without EXIF. Gemini sees only the face-covered copy the phone sends to `POST /api/me/checks/{id}/recognize`, together with 256px pictures of the wardrobe (`ai/PieceMatcher`, one request, on a background thread). The result is `recognition` (PENDING, DONE, PARTIAL, FAILED) and `outfit_check_pieces` (`V11`); the app asks again every 3 s while pending, and `PUT …/{id}/pieces` replaces the list with the user's ticks. The cut-out uses rembg `u2net_human_seg`.
- `POST/GET /api/me/checks`, `GET /api/me/checks/received`, `GET/PATCH/DELETE /api/me/checks/{id}`, `POST …/{id}/send`, `PUT /api/checks/{id}/rating`, `GET /api/checks/{id}/photo` (author and recipients who are still friends), `GET /api/checks/{id}/cutout` (author only).
- At most 20 a day; a friend rates once and may change once; only the author sees who gave what; a past month is frozen (Kyiv time). The server still accepts a caption; the app no longer asks for one.

## Monthly recap (built 2026-12-10)

- `GET /api/me/recap[?month=YYYY-MM]` → `{month, people: [{person, me, stars}], photos: [{checkId, person, me, stars}]}`, three of each at most. Without `month`: the last finished month by Kyiv time; an unfinished one is refused. Computed on request, no new table (`RecapService`).
- A photo scores the sum of its stars; a day the average of that day's sent photos (one kept only for the calendar does not count); a month the sum of its days. Photos listed are the user's own or sent to them, with at least one star.
- The app shows the photos as they were sent, background and all.

## After the PoC: Friends

The next step (learner decision; see `scope.md > Next Step` and `prd.md > Possible Later Enhancements`), not built in the PoC. Private and friends-only:
- **Friends:** a `friendships` table (requester, addressee, status: pending / accepted / declined); a friend is added by their exact email, and the other side accepts or declines. Added 2026-12-08: also by an invitation link; whoever signs up through it gets the sender as a friend right away.
- **Sharing:** a `shared_outfits` table (outfit, from, to, shared at); the Share button on the outfit card sends a saved outfit to friends, and the Friends tab lists what friends sent. The rules to test: never to yourself, only to accepted friends, only your own outfits.
- **Ratings:** a score per friend per shared outfit (`outfit_ratings`).
- **The month's best:** the top 3 outfits of the month by their scores, and the friend whose outfits collected the most points — the most stylish of the month — both read from the month's ratings, among friends only.

## Clothes from a video (built 2026-12-12)

`AddItemActivity` picks `ImageAndVideo`; a single video opens `VideoFramesActivity`. `VideoFrames` splits the video (at most 60 s) into up to 12 stretches, keeps the sharpest of three moments in each (variance of the Laplacian), drops stills that look like an earlier one (16x16 difference) and writes them to `cache/frames`. The ticked ones go to `ImportActivity`, so faces are covered as on any photo. No backend change.

## App Links (built 2026-12-12)

`AppLinksController` serves `/.well-known/assetlinks.json` with `mixyn.app-cert-sha256` (env `APP_CERT_SHA256`, the debug key of the computer that builds the APK). The manifest has an `autoVerify` filter for `https://<host of serverUrl>/i/`; `InviteLinkActivity` takes the code from the path, as with `mixyn://invite/CODE`.
