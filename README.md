# TS AutoPay (connected to szn-gfx)
1. Firebase Console > Realtime Database > Rules: keep a copy of the old rules, then paste database.rules.json.
2. Database > Data: add admins/<UID of your admin.html login> = true.
3. Upload the auto pay admin index.html to Netlify. Add methods (name, number, SMS sender ID) and create a licence key.
4. Build the APK (Android Studio, or push to GitHub and use the Actions tab), then activate with the licence key + admin email/password.
5. Test: place an order on the website, pay the exact amount, submit the TrxID. It should change to Processing.
