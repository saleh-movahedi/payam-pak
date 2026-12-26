# PayamPak

Android SMS client for fast bulk deletion of read messages. Messages are removed without showing their text in the list; deleted messages stay in a recycle bin for 10 minutes and can be restored.

## Build

Requirements: JDK 17, Android SDK (compileSdk 35).

```bash
./gradlew :app:assembleDebug
```

Release build:

```bash
./gradlew :app:assembleRelease
```

Signing values are read from `keystore.properties` in the project root (gitignored) or from env vars (`PAYAMPAK_STORE_FILE`, `PAYAMPAK_STORE_PASSWORD`, `PAYAMPAK_KEY_ALIAS`, `PAYAMPAK_KEY_PASSWORD`). Create `keystore.properties`:

```properties
storeFile=keystore/REMOVED_SIGNING_SECRET.jks
storePassword=your-password
keyAlias=payampak
keyPassword=your-password
```

Without a keystore file and passwords, the release build falls back to debug signing, so anyone can build the project.

## download-site

Static download page plus APK files in `download-site/`. Deploy the folder to any static host (Cloudflare Pages, GitHub Pages, etc.). `index.html` points at the latest APK (`PayamPak-1.17.apk`).

## Version history

Growth of the app across releases:

- **1.17** — نمایش تاریخچه پیام‌ها در صفحه مخاطب؛ جست‌وجوی مخاطب و ارسال پیامک؛ نمایش تاریخچه هنگام ارسال به مخاطب
- **1.16** — کشیدن پیام به راست برای حذف و به چپ برای آرشیو؛ افزودن بخش آرشیو
- **1.15** — رفع نمایش نشدن آیکون‌های منو در حالت شب
- **1.14** — جایگزینی اموجی‌های گزینه‌های منو با آیکون‌های خطی ساده در سبک One UI سامسونگ
- **1.13** — افزودن اموجی مرتبط به سه گزینه منوی برنامه: صندوق بازیافت، حذف همه پیام‌ها و درباره نرم‌افزار
- **1.12** — نمایش محتوای پیام در صندوق بازیافت با یک لمس، بدون نیاز به بازیابی
- **1.11** — افزودن صندوق بازیافت: پیام‌های حذف‌شده تا ۱۰ دقیقه قابل بازیابی هستند و بعد از آن خودکار پاک می‌شوند؛ دکمه «همین الان پاک کن» در فهرست صندوق بازیافت؛ تغییر مکان نمایش منوی سه‌خط به سمت چپ‌ترین قسمت برنامه؛ افزودن گزینه «حذف همه پیام‌ها» به منوی برنامه
- **1.10** — با لمس عدد خط‌دار، همان عدد انتخاب می‌شود و کپی با منوی خود اندروید انجام می‌شود؛ حذف منوی کپی سفارشی و نماد ⮺
- **1.9** — خط زیر عددها فقط برای عددهای بیشتر از چهار رقم نمایش داده می‌شود؛ منوی کپی روی خود عدد باز می‌شود؛ افزودن نماد ⮺ به منوی کپی
- **1.8** — نمایش تغییرات نسخه جدید در اولین باز شدن برنامه پس از نصب آپدیت؛ افزودن منوی سه‌خط و صفحه «درباره نرم‌افزار» با گزارش تغییرات هر نسخه
- **1.7** — امکان انتخاب بخشی از متن پیام در حباب محتوا؛ خط زیر عددها و کپی عدد با یک کلیک از روی متن پیام
- **1.6** — جدا شدن تاریخ و شماره فرستنده در حباب محتوا؛ نمایش تاریخ به شکل عددی و از چپ به راست: سال، ماه، روز، ساعت، دقیقه، ثانیه
- **1.5** — با کلیک روی اعلان پیام جدید، برنامه باز می‌شود و حباب محتوای کامل پیام نمایش داده می‌شود؛ نمایش پیام «پیام پیدا نشد» وقتی پیام حذف شده باشد
- **1.4** — نمایش متن پیام جدید در اعلان
- **1.3** — افزودن دکمه حذف در حباب محتوای پیام، در کنار دکمه انصراف
- **1.2** — بهبود پایداری حذف و بازگردانی پیام؛ اصلاح نمایش وضعیت پیام‌ها پس از حذف
- **1.1** — اصلاح حذف واقعی پیام از صندوق ورودی؛ مدیریت پیام‌های خوانده‌شده و حذف‌شده؛ لغو اعلان‌های قدیمی پس از حذف پیام
- **1.0** — نسخه اولیه؛ نمایش فهرست پیام‌ها فقط با شماره فرستنده؛ حذف سریع پیام از فهرست، با امکان بازگردانی؛ دکمه حذف روی اعلان پیامک جدید

## Notes

- Signing keystore (`keystore/`) and `keystore.properties` are gitignored; keep them safe and never commit them.
- `sites.manifest.json` describes the download-site deployment.
