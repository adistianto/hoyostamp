# What's next

## Promo codes

**Goal:** the player never misses a code, and never retypes one that is already used.

What makes this different from check-in:

- **Codes come from the community.** HoYoverse has no official list to read, so the app would trust a third-party one.
- **Redeeming needs a stronger pass** (`cookie_token_v2`), which HoyoStamp deliberately throws away today. It also needs the player's UID and server.
- **Redemption is slow and picky.** Codes need several seconds between them, and can ask for a CAPTCHA or a minimum level.

### Step 1: one-tap codes (recommended first)

1. Once a day, a separate background job reads the code list.
2. It ignores codes this phone has already shown.
3. One notification says "3 new codes for Star Rail".
4. Tapping a code opens the game's official gift page with the code filled in. The player taps Redeem.

No stronger pass, nothing redeemed behind the player's back, and a bad list can do little harm.

### Step 2: automatic codes, off by default

1. The player turns on **Redeem codes for me**. The app explains why it needs a new login, and only then keeps the stronger pass.
2. The job looks up the UID and server for each game, then tries each new code with a pause between them.
3. Every final answer is remembered: redeemed, already used, or expired. "Level too low" and network errors are tried again later.
4. A CAPTCHA stops the run and falls back to step 1 for the remaining codes.
5. Results appear with the daily reward notification: "Primogem ×20, and 1 code redeemed".

It must stay a **separate job from check-in**, so that a broken code list can never cost anyone a daily reward.

Open questions: which code list is reliable and allows this use, how long the stronger pass lasts, and whether Honkai Impact 3rd has web redemption.

## Widget

A first widget ships today. Next: a small one-stamp size, and each game's own colours and stamp shape.

## Ideas

- Seasonal stamp ink, such as cherry blossom in April. Small surprises only: the app must stay quick to open and close
- Indonesian and other translations
- Reminder when today's chance is nearly over and a game still needs you
- More than one HoYoLAB account
- F-Droid or Play Store listing. Play may object to the name or purpose, so read its impersonation and intellectual property rules first.
