# Atti Cafe Attendance App

Shop phone-la staff attendance. Peru tap → selfie → time → Google Sheet. Full free.

## ✅ Step 1 — APK build (GitHub, computer thevai illa)

- [ ] github.com-la free account create pannu
- [ ] Indha folder-la irukra ellaa files-um oru pudhu repo-la podu (*atti-attendance*)
- [ ] Repo-la **Actions** tab → "Build APK" green ✓ aagura varaikkum wait pannu (~5 min)
- [ ] Andha run-ah open panni keela **AttiAttendance-APK** download pannu → zip-kulla APK irukkum

## ✅ Step 2 — Google Sheet setup (~10 min)

- [ ] sheets.new open panni pudhu Sheet create pannu → name: *Atti Attendance*
- [ ] **Extensions → Apps Script**
- [ ] Ullae irukradha ellaam delete panni, `google-sheet-script/Code.gs` full-ah paste pannu
- [ ] Mela `SECRET_KEY = 'change-this-secret'` → un sondha secret word-ah maathu (eg: `atti-9x7k2`)
- [ ] Save 💾 → mela dropdown-la **setup** select → **Run** → Google permission kekkum → Allow
  *"Google hasn't verified this app" vandhaa: Advanced → Go to project → Allow. Idhu un sondha script, safe.*
- [ ] **Deploy → New deployment** → ⚙️ type: **Web app**
  - Execute as: **Me**
  - Who has access: **Anyone**
- [ ] Deploy → varra **Web app URL**-ah copy pannu (`https://script.google.com/macros/s/.../exec`)

## ✅ Step 3 — Shop phone setup

- [ ] APK install pannu (*"Install unknown apps" allow pannanum*)
- [ ] Settings → Date & time → **Automatic** ON
- [ ] App open → Camera permission **Allow**
- [ ] Mela right corner 🔒-ah **long press** → PIN **1234**
- [ ] Google Sheet link-la URL + secret word paste → **Save link** → **Sync now**
- [ ] **PIN-ah udane maathu**

## ✅ Step 4 — Lock (staff veliya poga koodaadhu)

**Easy way — App Pinning (computer thevai illa):**
- [ ] Settings → Security → Advanced → **App pinning** ON + "Ask for PIN before unpinning" ON
- [ ] App open → Recent apps button → app icon tap → **Pin**
- [ ] Unpin panna: Back + Recent rendum press panni hold → phone PIN

**Strong way — Device Owner (optional, computer + USB cable venum, one time):**
- [ ] Phone factory reset → Google account add pannaama setup mudi
- [ ] Developer options → USB debugging ON → APK install
- [ ] Computer-la: `adb shell dpm set-device-owner com.atticafe.attendance/.AdminReceiver`
- [ ] Appo app thaanaa lock aagidum: status bar, time change, factory reset ellaam block

## 📊 Sheet-la enna varum

**Punches tab:** Name, IN/OUT, phone time, **Google server time** (yaaraalayum maatha mudiyaadhu), photo link, warning.
Warning irundhaa row red-aa theriyum.

**Summary tab:** Sheet menu **Attendance → Refresh summary** → per day first IN, last OUT, hours, LATE, EARLY.
Shift time maathanum-na script-la `SHIFTS` section-la maathu.

## ⚠️ Warnings meaning

| Warning | Meaning |
|---|---|
| AUTO TIME OFF | Phone automatic time off pannirukaanga |
| TIME CHANGED | Phone clock-ah yaaro maathirukaanga |
| PHONE TIME AHEAD OF GOOGLE | Phone time Google time-ah vida munnaadi |
| NO PHOTO | Camera work aagala / block pannirukaanga |

*Gap (min) column: net illaama late-ah sync aanadhaala gap irukkalaam. Adhu normal. Aana warning-oda gap irundhaa check pannu.*

## 🔧 Script update pannaa

Code.gs maathina appuram: **Deploy → Manage deployments → ✏️ → Version: New version → Deploy**. URL maaraadhu.
