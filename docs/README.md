# DS GAME STORE

Static, responsive app catalogue for DS GAME – RMD.

## Deploy with Cloudflare Pages (free tier)
1. In Cloudflare Dashboard, open **Workers & Pages → Create → Pages → Connect to Git**.
2. Connect GitHub account and select `DS-GAME-STICK-DIAGNOSTIC`.
3. Set **Root directory** to `docs`.
4. Framework preset: **None**. Build command: leave empty. Build output directory: `.`.
5. Deploy. Cloudflare will provide a `.pages.dev` address.

This site currently lives in the `docs/` folder of the DS GAME Stick Diagnostic repository because a separate new repository cannot be provisioned from the connected GitHub actions in this session. It does not change the Android app source.

## Release checklist before enabling downloads
- Build the final signed APK from the Android project.
- Test install and all core features on physical Android devices and controllers.
- Publish a GitHub Release in this repository and attach the APK.
- Update the catalogue card with the exact release URL and verified version/file size.
- Do not advertise debug APKs as stable releases.

## Download statistics
The counter reads public GitHub Release asset `download_count` values from the GitHub API. It counts release asset downloads, not unique people or website visits. It remains empty/zero until a release with assets exists. GitHub API rate limits apply.

## Website analytics and advertising
- Add Cloudflare Web Analytics using the site's own token after deployment.
- AdSense: apply after the site has substantial original content, privacy/contact pages, and policy compliance. Replace the ad placeholder only with the official AdSense code after approval.
- Do not place ads beside or disguise them as download buttons.
- AdMob is separate: it must be integrated into the Android app source using the official SDK, test ad units during development, consent/privacy handling, and policy review. This website does not inject AdMob into an APK.

## Privacy
Before adding analytics, ads, accounts, or user submissions, publish a privacy policy that accurately describes collected data, cookies, third-party providers, and contact details. Do not publish a placeholder email as if it were real.
