# AppTal AI pentru Android – cum faci APK-ul (gratuit, prin GitHub)

## 1. Pune cheile (o singură dată)
Deschide `www/config.js` cu Notepad și pune aceleași chei ca în `app.pyw`:
`FIREBASE_API_KEY`, `FIREBASE_DB_URL`, `GROQ_API_KEY`. Salvează.

## 2. Urcă fișierele pe GitHub
1. Fă-ți cont gratuit pe https://github.com (Sign up).
2. Apasă **+** (sus dreapta) → **New repository** → nume: `apptal-ai` → alege **Private** (important: cheile tale sunt în fișiere) → **Create repository**.
3. Pe pagina nouă apasă linkul **uploading an existing file**.
4. Deschide folderul `apptal-android` pe calculator, selectează TOT ce e înăuntru (inclusiv folderul `.github`) și trage-l în pagina GitHub.
5. Jos apasă **Commit changes**.

## 3. Ia APK-ul
1. Sus apasă tab-ul **Actions**. Vezi „Construiește APK” care rulează (cerculeț galben).
2. Așteaptă 5–8 minute până devine bifă verde ✅.
3. Dă click pe el → jos, la **Artifacts**, apasă **AppTalAI-APK** → se descarcă un .zip cu `AppTalAI.apk` înăuntru.

## 4. Instalează pe telefon
1. Trimite `AppTalAI.apk` pe telefon (cablu, Google Drive sau WhatsApp către tine).
2. Deschide-l pe telefon → permite „Instalare din surse necunoscute” când te întreabă → **Instalează**.

## Când schimbi ceva
Urci din nou fișierul modificat pe GitHub (Add file → Upload files) → GitHub face singur un APK nou în Actions.

## Dacă nu apare nimic în Actions
Folderul `.github` nu s-a urcat. Pe GitHub: **Add file → Create new file**, scrie numele
`.github/workflows/construieste-apk.yml`, lipește conținutul fișierului cu același nume din folder și apasă **Commit changes**.

## ✉️ Emailuri pe telefon
☰ → ⚙️ Setări → **Conturi de email** → alegi tipul, scrii adresa și parola → „Testează și adaugă contul”.
- **Gmail / Yahoo / iCloud / Zoho**: parolă de aplicație (link direct în aplicație).
- **Email de firmă** (nume@firma.ro): parola contului + serverul (de obicei mail.firma.ro). Porturile le încearcă aplicația singură.
- **Outlook / Hotmail / Microsoft 365**: apeși „Conectează-te cu Microsoft”, copiezi codul, îl pui pe pagina Microsoft. Trebuie `MS_CLIENT_ID` în `www/config.js` (vezi mai jos).
- Comutatorul **„Anunță-mă când primesc mailuri noi”** pornește/oprește notificările. Ele vin și când aplicația e închisă (Android verifică cam o dată la 15 minute).

## 🔑 MS_CLIENT_ID (doar pentru Outlook / Hotmail / Microsoft 365)
1. https://portal.azure.com → caută **App registrations** → **New registration**.
2. Nume: AppTal AI. La „Supported account types” alege **„Accounts in any organizational directory and personal Microsoft accounts”**. Register.
3. Copiază **Application (client) ID** → pune-l în `www/config.js` la `MS_CLIENT_ID` (și în app.pyw, dacă vrei și pe laptop).
4. Meniul **Authentication** → jos, **Allow public client flows** = **Yes** → Save.
5. **API permissions** → Add → Microsoft Graph → Delegated: `Mail.ReadWrite`, `Mail.Send`, `User.Read`, `offline_access`.
