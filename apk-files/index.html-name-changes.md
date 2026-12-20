# index.html — app-name changes (5 lines)

`index.html` is the delivered `NuvioLite.html` copied into `app/src/main/assets/`. You do **not** need to
rewrite the whole 65 KB file — change these five lines only, then save it as `index.html`.

### 1. Page title (line 7)

Before:
```html
<title>NuvioLite — প্লাগইন হোম</title>
```
After:
```html
<title>Nuvio Manager</title>
```

### 2. Top-bar brand (line 203)

Before:
```html
  <div class="brand"><span class="dot"></span>NuvioLite</div>
```
After:
```html
  <div class="brand"><span class="dot"></span>Nuvio Manager</div>
```

### 3. Script header comment (line 223)

Before:
```js
   NuvioLite — single-file plugin/extensions front-end
```
After:
```js
   Nuvio Manager — single-file plugin/extensions front-end
```

### 4. About card in Settings (line 978)

Before:
```js
    '<div class="card"><h3>সম্পর্কে</h3><p class="desc">NuvioLite — একটাই HTML ফাইল। কোনো সার্ভার নেই, সব ডেটা আপনার ব্রাউজারেই থাকে।</p>' +
```
After:
```js
    '<div class="card"><h3>সম্পর্কে</h3><p class="desc">Nuvio Manager — একটাই HTML ফাইল। কোনো সার্ভার নেই, সব ডেটা আপনার ব্রাউজারেই থাকে।</p>' +
```

### 5. Build stamp (near the top of the script)

Before:
```js
const BUILD = "v1.0.1 · 2026-12-20";
```
After:
```js
const BUILD = "v1.1.0 · 2026-12-20";
```

The stamp is the quickest way to prove the APK is packaging the right file: open Settings → About, it must
read `Build: v1.1.0 · 2026-12-20`.

**Width check:** `Nuvio Manager` is longer than `NuvioLite`. At 360 dp the top bar still fits
(brand ≈ 115 px + region chip ≈ 50 px + Test All ≈ 95 px), but if you shorten anything, shorten the chip
text (`ভারত`), not the brand.
