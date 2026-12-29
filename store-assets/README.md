# NeerMinder Store Assets Pipeline (App Store & Google Play)

Automated, repeatable pipeline for capturing real device screenshots, framing them inside official Apple device bezels via HTML/CSS + Headless Chrome, and publishing directly to App Store Connect.

## Quick Workflow (Whenever the UI Updates)

```bash
# 1. Build Simulator app, seed realistic 14-day demo data, and capture crisp raw PNGs
bash store-assets/capture.sh

# 2. (Optional) Drop a real iPhone Home Screen screenshot showing NeerMinder widgets at:
#    store-assets/raw/iphone/widgets_homescreen.png

# 3. Render pixel-exact App Store branded screenshots using real iPhone 16 Pro Max, iPad Pro 13", & Apple Watch S11 bezels:
#    - iPhone 6.7"/6.9" (1290x2796)  -> store-assets/rendered/iphone_69/
#    - iPad Pro 13"     (2048x2732)  -> store-assets/rendered/ipad_13/
#    - Apple Watch      (410x502)    -> store-assets/rendered/watch_ultra/
#    - IAP Review shot  (1290x2796)  -> store-assets/rendered/iap_review_tipjar.png
node store-assets/render.mjs

# 4. Upload SEO metadata, screenshots, IAP review screenshots & attach latest build to App Store Connect
ASC_KEY_ID=YOUR_KEY_ID ASC_ISSUER_ID=YOUR_ISSUER_ID node store-assets/upload_asc.mjs
```
