# Money Diary: steps to Google Play

## A. Build (about 15 minutes of your time)
1. Upload everything in this `BondReminder` folder to your GitHub repo, including `.github`, `app/src/nosms` and `docs`. Replace the old files. Keep `debug.keystore`.
2. Add the two secrets described in `README-KEYS.txt` (from the private key zip). Never upload the key files to the repo.
3. In `docs/privacy-policy.html`, replace `[YOUR NAME AS SHOWN ON GOOGLE PLAY]` and `[YOUR SUPPORT EMAIL]`.
4. GitHub > Settings > Pages > Deploy from a branch > `main`, folder `/docs`. Open the privacy link in `play-store/console-answers.md` and check it loads. (Free Pages needs a public repo. If you host it elsewhere, change `PRIVACY_URL` in `app/build.gradle.kts` too.)
5. GitHub > Actions > "Build Play bundles". Download:
   - `PlayStore-bundles`: `app-sms-release.aab` (upload this) and `app-nosms-release.aab` (fallback)
   - `Test-APK`: install over your current app to test

If the build fails, send the error log.

## B. Test on your phone before uploading
If Android blocks SMS on the test APK: App info > three dots > Allow restricted settings, then Permissions > SMS > Allow.
- [ ] Header is not hidden under the status bar; bottom buttons clear the navigation bar
- [ ] Keyboard does not cover the fields in both diaries
- [ ] Check SMS shows the disclosure first; both "I agree" and "No thanks" work
- [ ] 8 PM reminder arrives
- [ ] App lock, Backup and Restore work
- [ ] Privacy policy link opens

## C. Screenshots (you need at least 2; 4 to 8 is better)
Use a phone without your real data, or back up first. Paste `play-store/sample-data-for-screenshots.json` into **Restore**. Capture: Interest list, Monthly, Charts, Debit Diary. Each side must be 320 to 3840 px and the long side at most twice the short side; tall phone screenshots usually need cropping.
Also provided: `icon-512.png` and `feature-graphic-1024x500.png`.

## D. Play Console
1. Developer account (one-time US$25) and identity verification.
2. Create app: name from `store-listing.md`, App, Free.
3. Main store listing: texts and images.
4. App content: `console-answers.md`.
5. Testing > Closed testing: upload `app-sms-release.aab`, accept Play App Signing, add testers.
6. Complete the SMS declaration and video when the console asks for it.

## E. After closed testing
- A personal account created after 13 November 2023 needs at least 12 testers opted in for 14 days in a row before you can apply for production. Invite 15 or more so dropouts do not reset you.
- Keep notes of tester feedback and fixes; the production application asks about them.

## Things that can block you
- **SMS rejection.** Approval is at Google's discretion. If refused: upload `app-nosms-release.aab` to the same track, remove the SMS declaration, and use the no-SMS listing text. Updates for testers are automatic. Make sure no other active release still has the SMS build.
- **Package name.** If the console says `com.bondreminder` is taken, change `applicationId` in `app/build.gradle.kts` (for example to `com.saravanan.moneydiary`) and rebuild.

## Your existing installed copy
The Play version is signed with a different key, so it cannot install over your APK. In **both** diaries tap Backup and save the text, uninstall, install from Play, then Restore. Settings (name, income, app lock) need to be set again. Testers with the old APK must do the same.
