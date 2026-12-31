<img src="docs/images/icon.png" width="96" alt="HoyoStamp icon: a golden seal with a check and a gem">

# HoyoStamp: automatic HoYoLAB daily check-in for Android

**Log in once. Get your HoYoLAB daily check-in rewards every day, without opening anything.**

HoyoStamp is a free, open-source Android app for players of **Genshin Impact**, **Honkai: Star Rail**, **Zenless Zone Zero**,
**Honkai Impact 3rd**, **Tears of Themis** and **Petit Planet**. No ads, no tracking, no account with us.

![HoyoStamp showing an animated world for each game, today's stamp, and the monthly stamp card](docs/images/worlds.png)

> HoyoStamp is made by a fan. It is not made by, connected to, or approved by HoYoverse.
> HoYoLAB may not allow automatic check-ins, so please use it at your own risk.

## Get started

You need a phone or tablet with Android 10 or newer, and your HoYoLAB email and password.

1. On your phone, open the [latest release](https://github.com/adistianto/hoyostamp/releases/latest) and tap the file ending in **.apk**.
2. Open the downloaded file. Android will ask if you want to allow installing from your browser. This is normal for apps outside the Play Store.
3. Open HoyoStamp and tap **Log in to HoYoLAB**. If HoYoLAB asks which games you like, pick any. It makes no difference here.
4. On the **You're in!** screen, tap both buttons. They stop Android from putting the app to sleep, for all your games. Skipped it? Tap **⋮**, then **Finish setup**.

That's it. You can close the app and forget about it.

## What it does

- **Checks in for you** every day. If your phone was off or offline, it catches up when it can.
- **Skips games you don't play**, and picks up new ones when you start them.
- **Tells you if something is wrong**, for example when HoYoLAB asks you to log in again.
- **Tells you what you got**, if you like. Turn on **Reward notifications** in the menu (⋮).
- **Puts your games in your order.** Tap **⋮**, then **Your games**. Drag a game to move it, or switch it off to hide it and stop its check-ins.
- **Tells you when a new version is out.** You decide when to get it.
- **Fills a stamp card.** Tap today's stamp to turn it over and see your month, like a Japanese stamp card (スタンプカード). Never miss a day and see what happens. Bored? Give the stamp a spin.
- **Shows today's rewards on your home screen** with a widget.
- **Fits your screen**, from small cover screens to foldables, tablets and laptops.

![HoyoStamp on an open foldable, a half-folded flip phone and a small cover screen](docs/images/foldables.png)

## Questions

**Is my password safe?**
You type it on HoYoLAB's own website, shown inside the app. HoyoStamp never sees it or saves it.

**What does it save?**
Only the "stay logged in" pass that HoYoLAB gives your phone, your HoYoLAB name, your settings and today's results. The pass is locked with your phone's built-in
encryption, stays on your phone, and is only ever sent to HoYoLAB. Once a day the app also asks GitHub for the newest version number, without sending anything about you.

**Can I use Google sign-in?**
No. Google blocks its sign-in inside apps like this. If you normally use Google, set a password for your account on HoYoLAB first.

**It says HoYoLAB wants to check that I'm human.**
That happens now and then. Tap **Check in by hand**, check in once on HoYoLAB's page, then tap **Done**.

**It stopped working after a while.**
Open the app and follow anything it asks. Some phones close background apps aggressively. [Don't kill my app](https://dontkillmyapp.com)
has simple steps for each brand.

**Could my account be banned?**
We don't know of a rule that settles this, and can't promise anything. HoyoStamp only does the daily check-in. It never touches your games.

**I already checked in by myself today. Is that a problem?**
Not at all. HoyoStamp notices and shows today as already claimed.

**How do I update?**
When the menu (⋮) has a dot, tap **Get version …**, download the file ending in **.apk** and open it. You stay logged in. On version 1.0, open the [latest release](https://github.com/adistianto/hoyostamp/releases/latest) yourself once.

**Which account is it using?**
Tap **⋮**. Your HoYoLAB name is at the top.

**Can I pause it, or stop it?**
Tap **⋮**, then **Pause all check-ins**. It pauses every game, and the scene goes to sleep. For just one game, use **Your games**. Tap **Resume all check-ins** whenever you like. To stop for good, tap **Log out** or uninstall the app.

**Why doesn't the stamp card show weekdays?**
HoYoLAB counts how many days you've claimed this month, not which ones. The card works the same way, so slot 12 is your 12th reward.

Something else? [Ask here](https://github.com/adistianto/hoyostamp/issues). Any question is welcome. Please don't post passwords or cookies.

## For developers

See [how it's built](docs/DEVELOPMENT.md) and [what's next](docs/ROADMAP.md). Translations are very welcome: copy
`app/src/main/res/values/strings.xml` into a folder for your language, such as `values-id`, and translate the text.

## Credits

All scenes are original drawings made in code. The heading font is [Google Sans Flex](docs/licenses/GoogleSansFlex-OFL.txt), trimmed
to the letters we need. Game names belong to HoYoverse / COGNOSPHERE. Code is under the [MIT License](LICENSE).
