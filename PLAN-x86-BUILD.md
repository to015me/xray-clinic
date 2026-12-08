# خطة: إكمال بناء نسخة Setup-x86 (وx64)

## الهدف
إنتاج نسختين من Setup لخادم XrayClinic (x64 وx86) عبر `CreateSetup.bat` باستخدام jpackage (JRE مدمج مستقل).

## الحالة
- JDK 17 32-bit مثبّت وفاعل في: `C:\Program Files (x86)\Java\jdk-17.0.17+10`
  - `java.exe` ✓ , `jpackage.exe` ✓
- JDK 21 64-bit موجود في: `C:\Program Files\Java\jdk-21` (java.exe وjpackage.exe ✓)
- `CreateSetup.bat` حُدّث: `JAVA_HOME_X86=C:\Program Files (x86)\Java\jdk-17.0.17+10` (السطر 13)
- `installer-server.iss` يدعم `#define Arch` (x64/x86)
- نسخة `dist\XrayClinicServer-Setup-x64.exe` (65MB) موجودة مسبقًا

## خطوات التنفيذ
1. [x] تثبيت JDK 17 x86 وفك ضغطه في `C:\Program Files (x86)\Java\jdk-17.0.17+10`
2. [x] تحديث `JAVA_HOME_X86` في `CreateSetup.bat`
3. [x] التحقق من مسارات JDK x64/x86
4. [ ] تشغيل `CreateSetup.bat` (يبني Maven ثم jpackage app-image + ISCC installer للنسختين)
5. [ ] التحقق من المخرجات:
   - `XrayClinicServer\dist\jpackage-x86\XrayClinicServer\XrayClinicServer.exe`
   - `XrayClinicServer\dist\XrayClinicServer-Setup-x86.exe`
   - `XrayClinicServer\dist\XrayClinicServer-Setup-x64.exe`
6. [ ] فحص JRE المدمج في app-image x86 هو نسخة 32-bit

## ملاحظات
- `jpackage` يبني EXE من معمارية JDK المستخدم فقط، لذا نحتاج JDK x86 منفصل (والذي ثُبّت الآن).
- قاعدة البيانات تُحفظ في `%APPDATA%\XrayClinic\clinic.db` (لا تعتمد على موقع EXE).
