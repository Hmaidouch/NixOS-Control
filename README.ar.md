# Linux Remote Control 🐧📱

**🌐 [English](README.md) | العربية**

[![Download APK](https://img.shields.io/badge/Download-APK-green?style=for-the-badge&logo=android)](https://github.com/Hmaidouch/NixOS-Control/releases/latest/download/NixOS-Control-latest.apk)

**Linux Remote Control** لوحة تحكم أندرويد حديثة وأنيقة للتحكم في **أي توزيعة Linux** (NixOS، Ubuntu، Arch، Fedora، Debian، وغيرها) عبر الشبكة المحلية باستخدام SSH.

صُمّم التطبيق في الأصل لـ NixOS، لكنه يعمل مع أي جهاز Linux لديه خادم SSH. لوحة التحكم الأساسية تحتاج فقط إلى SSH؛ أما صفحة الفأرة ولوحة المفاتيح فتحتاج إضافةً إلى أداتين صغيرتين على Wayland (`wlrctl` و`wtype`) على الكمبيوتر، الموضّحتين في [البدء](#-البدء).

---

## لقطات الشاشة :

<div align="center">
  <img width="220" alt="Dashboard" src="screenshots/dashboard.jpg" />
  <img width="220" alt="Mouse &amp; Keyboard" src="screenshots/mouse-keyboard.jpg" />
  <img width="220" alt="Settings - Connection" src="screenshots/settings-connection-v2.jpg" />
  <img width="220" alt="Settings - Buttons" src="screenshots/settings-buttons.jpg" />
</div>

## 🚀 المميزات الرئيسية

### 🛠️ توافق شامل مع توزيعات Linux
- **يعمل مع أي توزيعة:** سواء كانت محطة عمل NixOS قوية، أو حاسوبًا محمولًا Ubuntu، أو خادم Raspberry Pi.
- **لوحة تحكم ديناميكية:** أضف وعدّل واحذف أزرارًا لأي أمر مباشرةً من واجهة التطبيق.
- **شبكة من عمودين:** واجهة مُحسّنة للوصول السريع إلى عدة عناصر تحكم.

### ⚡ تنفيذ ذكي
- **تكامل مع Sudo:** يتعامل تلقائيًا مع الأوامر ذات الصلاحيات عبر تمرير كلمة المرور بشكل آمن إلى `sudo -S`.
- **إجراءات قابلة للتخصيص:** أنشئ أزرارًا لأي شيء: إيقاف التشغيل، التحكم في الصوت، إعادة تشغيل الخدمات، أو سكربتات شل مخصصة.
- **بدون تأخير:** تُنفَّذ الأوامر فورًا عبر شبكة Wi-Fi المحلية.

### 🖱️ الفأرة ولوحة المفاتيح عن بُعد
- **التحكم عبر لوحة اللمس:** افتح صفحة الفأرة من الشريط العلوي (بجوار الإعدادات) واسحب لتحريك مؤشر الكمبيوتر.
- **أزرار الفأرة:** أزرار مخصصة للنقر الأيمن والأيسر؛ انقر على لوحة اللمس للنقر الأيسر، أو بإصبعين للنقر الأيمن.
- **التمرير:** اسحب بإصبعين على لوحة اللمس للتمرير.
- **لوحة مفاتيح عن بُعد:** اضغط زر لوحة المفاتيح للكتابة على الكمبيوتر مباشرةً، بما في ذلك النص العربي، مع مفاتيح خاصة (Tab، Enter، Esc، الأسهم، Home، End، Backspace).
- **بطاقة قفل لوحة المفاتيح:** بطاقة حالة في لوحة التحكم (بجوار بطاقة Firefox) تعرض ما إذا كانت لوحة مفاتيح الكمبيوتر مقفلة، والنقر عليها يبدّل حالة `keyboard-lock.service` عبر `keyboard_toggle`.
- **القيود:** تعمل على مديري نوافذ Wayland الذين يدعمون `wlr-virtual-pointer` و`virtual-keyboard` (niri، Sway، Hyprland، …)؛ ولا يدعم X11. السحب مع الاستمرار بالضغط غير متاح لأن `wlrctl` ينفّذ نقرات كاملة فقط.
- **المتطلبات:** ثبّت `wlrctl` و`wtype` على الكمبيوتر — راجع [الأدوات المطلوبة للفأرة ولوحة المفاتيح](#الأدوات-المطلوبة-للفأرة-ولوحة-المفاتيح). يعرض التطبيق تحذيرًا يحتوي أمر التثبيت الخاص بـ NixOS عند غياب أي من الأداتين.

### 🔒 الأمان والخصوصية
- **بيانات اعتماد مشفّرة:** تُشفَّر كلمات مرور SSH و Sudo أثناء التخزين باستخدام **Android Keystore** عبر `EncryptedSharedPreferences`.
- **الشبكة المحلية فقط:** يتم الاتصال حصريًا عبر شبكتك المحلية. لا سحابة، لا تتبّع، لا إعلانات.
- **تشفير حديث:** دعم كامل لتبادل مفاتيح SSH عالي الأمان (مثل X25519) عبر BouncyCastle.

---

## 📦 البدء

### المتطلبات

| المكوّن | المتطلب |
|---|---|
| الهاتف | Android 7.0 (API 24) أو أحدث |
| الكمبيوتر (لوحة التحكم الأساسية) | خادم SSH يمكن الوصول إليه عبر الشبكة المحلية |
| صفحة الفأرة ولوحة المفاتيح | مدير نوافذ Wayland يدعم `wlr-virtual-pointer` و`virtual-keyboard` (niri، Sway، Hyprland، …) مع تثبيت `wlrctl` و`wtype` على الكمبيوتر |
| بطاقة الصوت | PipeWire / WirePlumber (`wpctl`) على الكمبيوتر |
| بطاقة شبكة Firefox | أدوات `firefox-net-status` و`firefox-net-on` و`firefox-net-off` مع sudo بدون كلمة مرور على الكمبيوتر |
| بطاقة قفل لوحة المفاتيح | سكربت `keyboard_toggle` وخدمة `keyboard-lock.service` وقاعدة polkit تسمح لمستخدم سطح المكتب بإدارة تلك الخدمة |

> خادم SSH فقط هو المطلوب للأزرار المخصصة والصوت. البطاقات الاختيارية تعرض خطأً في التطبيق إذا كانت أدواتها المساعدة مفقودة؛ كما تعرض صفحة الفأرة ولوحة المفاتيح بطاقة تحذير بأمر التثبيت الدقيق.

### 1. تجهيز جهاز Linux

ثبّت وشغّل خادم SSH:

**لـ Ubuntu/Debian:**
```bash
sudo apt update && sudo apt install openssh-server
```

**لـ Arch Linux:**
```bash
sudo pacman -S openssh && sudo systemctl enable --now sshd
```

**لـ NixOS:**
أضف هذا إلى ملف `configuration.nix`:
```nix
services.openssh.enable = true;
networking.firewall.allowedTCPPorts = [ 22 ];
```

#### الأدوات المطلوبة للفأرة ولوحة المفاتيح

ترسل صفحة الفأرة ولوحة المفاتيح الإدخال عبر بروتوكولات Wayland للإدخال الافتراضي باستخدام أداتين من سطر الأوامر:

- **`wlrctl`** — تحريك المؤشر والنقر والتمرير (`wlr-virtual-pointer-unstable-v1`).
- **`wtype`** — كتابة النصوص (بما في ذلك العربية/Unicode) والمفاتيح الخاصة (`virtual-keyboard-unstable-v1`).

ثبّت كلتيهما على الكمبيوتر.

**على NixOS**، أضفهما إلى حزم النظام ثم أعد البناء:

```nix
environment.systemPackages = with pkgs; [
  wlrctl
  wtype
];
```

```bash
sudo nixos-rebuild switch --flake .#<host>
```

**على التوزيعات الأخرى**، ثبّت `wlrctl` و`wtype` من مدير الحزم (أو ابنِهما من المصدر). يدعم كلا البروتوكولين مديرو نوافذ wlroots مثل niri و Sway و Hyprland؛ ولا يدعم جلسات X11.

ملاحظات مهمة:

- **نفس المستخدم:** يجب أن يكون مستخدم SSH المُعدّ في التطبيق هو نفسه مستخدم جلسة Wayland الرسومية، لأنه يحتاج إلى الوصول إلى مقبس Wayland ضمن `/run/user/<uid>`. يضبط التطبيق `XDG_RUNTIME_DIR` ويكتشف `WAYLAND_DISPLAY` تلقائيًا؛ لا حاجة إلى إعداد إضافي للجلسة.
- **التحقق عبر SSH** (باسم المستخدم المُعدّ في التطبيق):
  ```bash
  command -v wlrctl wtype
  ```
  يجب أن يظهر مسار كلتا الأداتين. كما تتحقق صفحة الفأرة ولوحة المفاتيح في التطبيق من هذه الأدوات وتعرض تحذيرًا إذا كانت مفقودة.
- **بطاقة قفل لوحة المفاتيح:** يستدعي التطبيق `keyboard_toggle status` و`keyboard_toggle toggle`، ويجب أن يكون السكربت في مسار PATH الخاص بالمستخدم (`/etc/profiles/per-user/<user>/bin` أو `~/.nix-profile/bin`) ومسموحًا له تشغيل/إيقاف `keyboard-lock.service` عبر polkit بدون كلمة مرور.
- **بطاقة شبكة Firefox:** يشغّل التطبيق `firefox-net-status` و`firefox-net-on` و`firefox-net-off` عبر `sudo`، لذا يجب تثبيت هذه الأدوات والسماح بها في sudoers.

### 2. إعداد التطبيق

1. نزّل وثبّت [أحدث إصدار APK](https://github.com/Hmaidouch/NixOS-Control/releases/latest/download/NixOS-Control-latest.apk).
2. اضغط على أيقونة **الإعدادات (⚙️)**.
3. أدخل عنوان IP لكمبيوترك (أو اسم المضيف `.local`)، والمنفذ (الافتراضي `22`)، واسم المستخدم، وكلمة المرور — أو فعّل **Use SSH Key** واختر مفتاحًا خاصًا (مع عبارة مرور اختيارية).
4. أدخل **كلمة مرور Sudo** (تُستخدم للإجراءات التي تحتاج sudo مثل إيقاف التشغيل وشبكة Firefox).
5. اضغط **Save Connection**. يتصل التطبيق تلقائيًا عند استخدام أي عنصر تحكم؛ وتظهر الحالة أعلى لوحة التحكم.
6. (اختياري) غيّر لغة التطبيق (System default / English / العربية) من الإعدادات.

---

## 🖥️ البناء والنشر محليًا (بدون Android Studio)

يمكنك بناء APK موقّع ونشره على GitHub Releases بالكامل من الطرفية.

### الإعداد لمرة واحدة

1. **مفتاح التوقيع** — ضع ملف `release.keystore` الموجود لديك في جذر المشروع (نفس المفتاح المستخدم في أسرار GitHub Actions).
2. **بيانات التوقيع** — أنشئ ملف `keystore.properties` (مُستثنى من Git):
   ```bash
   cp keystore.properties.example keystore.properties
   ```
   املأ نفس القيم الموجودة في أسرار GitHub: `RELEASE_KEYSTORE_PASSWORD` و`RELEASE_KEY_ALIAS` و`RELEASE_KEY_PASSWORD`.
3. **رمز GitHub** (مطلوب للنشر فقط) — صدّر رمزًا بصلاحية **Contents: Read and write**:
   ```bash
   export GITHUB_TOKEN=github_pat_...
   ```
4. **JDK 25** — إذا كان Android Studio مثبتًا، يُعاد استخدام JBR 25 المرفق به تلقائيًا (بدون تنزيل). وإلا فإن `nix-shell` يجلب JDK 25 عبر `shell.nix`.

### بناء APK للإصدار

```bash
./scripts/build-release.sh
```

احذف رقم الإصدار لاستخدام الإصدار التالي تلقائيًا بعد آخر وسم محلي (مثلًا بعد `v1.0.30` يُبنى `1.0.31`). يمكنك أيضًا تمريره صراحةً:

```bash
./scripts/build-release.sh 1.0.31
```

تُكتب المخرجات في `build-artifacts/`:

- `NixOS-Control-v1.0.31.apk`
- `NixOS-Control-latest.apk`

### النشر إلى GitHub Releases

```bash
./scripts/publish-release.sh
```

أو مرّر الإصدار صراحةً:

```bash
./scripts/publish-release.sh 1.0.31
```

يتحقق السكربت من أن الـ commit الحالي مدفوع، ثم ينشئ إصدار GitHub (وسم `v1.0.31`) ويرفع كلا ملفي APK. يبقى رابط التنزيل "latest release" في README يعمل لأن `NixOS-Control-latest.apk` يُحدَّث دائمًا.

> **ملاحظة:** استخدم نفس `release.keystore` المستخدم في GitHub Actions حتى تتمكن نسخ APK المبنية محليًا والمبنية عبر CI من تحديث بعضها دون خطأ عدم تطابق التوقيع.

### التثبيت على هاتفك باستخدام Obtainium

لا يستطيع Obtainium قراءة مشاركات SMB أو المسارات المحلية؛ فهو يحتاج إلى رابط HTTP(S) مباشر. تُنسخ مخرجات البناء تلقائيًا إلى `~/Share` عند وجود المجلد. شغّل خادمًا يدعم HTTP Range:

```bash
python3 scripts/serve-share.py ~/Share --port 8000
```

ثم أضف هذا الرابط في Obtainium (استبدل `<PC-IP>` بعنوان IP المحلي لكمبيوترك):

```text
http://<PC-IP>:8000/NixOS-Control-latest.apk
```

> لا تستخدم `python3 -m http.server`: فهو يتجاهل طلبات HTTP `Range`، ويحتاج Obtainium إليها لقراءة إصدار APK، وإلا يعرض الخطأ "Could not determine release version".

على NixOS، يمكن تشغيل الخادم نفسه بشكل دائم كخدمة systemd باسم `share-http` مع فتح المنفذ TCP `8000` في الجدار الناري.

### أدلة مفصّلة

- [LOCAL_BUILD_GUIDE.pdf](LOCAL_BUILD_GUIDE.pdf) — البناء المحلي و`~/Share` وObtainium (بالعربية).
- [GITHUB_ACTIONS_GUIDE.pdf](GITHUB_ACTIONS_GUIDE.pdf) — سير عمل CI/الإصدارات (بالعربية).

---

## 🧪 استكشاف الأخطاء وإصلاحها

| المشكلة | الحل |
|---|---|
| تعرض صفحة الفأرة **"Input tools not installed"** | ثبّت `wlrctl` و`wtype` على الكمبيوتر (راجع أعلاه) ونفّذ `sudo nixos-rebuild switch --flake .#<host>` على NixOS. |
| **"Virtual Pointer interface not found"** أو **"Compositor does not support the virtual keyboard protocol"** | الجلسة تعمل بـ X11 أو مدير النوافذ لا يدعم `wlr-virtual-pointer` / `virtual-keyboard`. استخدم مدير نوافذ Wayland مثل niri أو Sway أو Hyprland. |
| أوامر الفأرة/لوحة المفاتيح لا تفعل شيئًا | تأكد من أن مستخدم SSH هو نفسه المستخدم المسجّل في جلسة سطح المكتب، وأن مقبس `wayland-*` موجود في `/run/user/<uid>`. |
| فشل بطاقة **قفل لوحة المفاتيح** | تحقق من `keyboard_toggle status` عبر SSH؛ وتأكد من وجود السكربت في PATH الخاص بالمستخدم وأن قاعدة polkit تسمح بإدارة `keyboard-lock.service`. |
| فشل بطاقة **شبكة Firefox** | تحقق من `firefox-net-status` ومن قواعد sudo بدون كلمة مرور لـ `firefox-net-on` / `firefox-net-off`. |
| فشل بطاقة الصوت | تأكد من تشغيل PipeWire/WirePlumber وأن `wpctl` متاح على الكمبيوتر. |
| Obtainium: **"Could not determine release version"** | قدّم APK عبر HTTP مع دعم `Range` (`scripts/serve-share.py`)، وليس عبر `python3 -m http.server`. |
| فشل تحديث APK بسبب عدم تطابق التوقيع | يجب استخدام نفس `release.keystore` محليًا وفي GitHub Actions. |
| رفض الاتصال / انتهاء المهلة | تأكد من تشغيل خادم SSH، ومن أن الجدار الناري يسمح بالمنفذ `22`، وأن الهاتف على نفس الشبكة. |

---

## 🛠️ التقنيات المستخدمة
- **اللغة:** Kotlin
- **إطار الواجهة:** Jetpack Compose (Material 3)
- **قاعدة البيانات:** Room Persistence Library
- **الشبكات:** SSHJ + BouncyCastle
- **الأمان:** Jetpack Security (Crypto)
- **المعمارية:** MVVM (Model-View-ViewModel)

---
*Empowering Linux users to control their world, one tap at a time.*
