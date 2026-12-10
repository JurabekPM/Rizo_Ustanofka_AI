# Rizo Ustanofka AI

Android prototipida tovar nomini ayting, chiqqan matnni tekshirib saqlang va ro‘yxatni Excelga chiqaring. Qo‘lda kiritish, tahrirlash va Excel eksporti telefonda ishlaydi. Ovozdan matnga o‘tish VoiceLab’ning onlayn STT xizmati orqali bajariladi.

GitHub va kod yozish tartibi [AGENTS.md](AGENTS.md)da. Arxitektura, ulanish va tekshiruv holati [loyiha qaydida](docs/PROJECT_CONTEXT.md).

## Haqiqiy telefonda ovozli sinov

1. VoiceLab hisobidan `stt:write` va `stt:read` huquqli API kaliti oling. `server/.env.example` faylidan `server/.env` nusxasini yarating va kalitni `VOICELAB_API_KEY` qatoriga yozing. Kalit faqat kompyuterda saqlanadi.
2. Loyiha papkasida Node.js 22 yoki keyingi versiya yordamida serverni ishga tushiring.

   ```powershell
   node --env-file=server/.env server/server.mjs
   ```

3. USB debugging yoqilgan telefonni kompyuterga ulang. Android SDK’dagi `adb` yordamida ulanishni yo‘naltiring.

   ```powershell
   adb reverse tcp:8787 tcp:8787
   ```

4. Android Studio’da `app` konfiguratsiyasini ulangan telefonga ishga tushiring. **Bosib turing** kapsulasini ushlab, masalan, «Nasos ikki yuz defis ikki» deb ayting. Tugmani qo‘yib yuboring. Tovar nomini tasdiqlagach, **Excelga** tugmasidan foydalaning.

Kompyuter VoiceLab’ga internet orqali ulanadi. Mikrofon yozuvi VoiceLab’ga yuboriladi. Lokal ulanish `127.0.0.1:8787` manzilida ochiladi. Aloqa uzilsa, yozuv ochiq sessiyada saqlanib turadi va **Qayta yuborish** tugmasi chiqadi.

VoiceLab onlayn taklifida Sado ASR v2’ni ko‘rsatadi. API model versiyasini tanlash uchun parametr bermaydi. Aniq sifatni do‘kon yozuvlari bilan o‘lchash kerak. [VoiceLab](https://voicelab.uz/) · [STT hujjatlari](https://docs.voicelab.uz/api/stt)

## Rizo Server Windows ilovasi

`windows/RizoServer.exe` ni oching, keyin **Ishga tushirish**ni bosing. Server ishlashi davomida oynani ochiq qoldiring. **To‘xtatish** shu oynadan boshlangan serverni to‘xtatadi. `windows/RizoServer.exe` va `windows/RizoServer.exe.config` fayllarini bir papkada, loyiha ichida saqlang. Yuqori DPI ko‘rinishi Windows 10 va 11’da .NET Framework 4.7 yoki yangirog‘i bilan ishlaydi.

Qayta yig‘ish uchun loyiha papkasida `.\windows\build.ps1` ni ishga tushiring.

Server Wi-Fi orqali ochilganda Windows oynasida **Telefonni ulash** bo‘limida QR kod chiqadi. Telefonda **Server sozlamalari → QR kodni skanerlash** ni bosing, kamerani Windows oynasidagi kodga qarating va manzil to‘lgach **Saqlash**ni bosing.

## Bir Wi-Fi tarmog‘ida sinash

Kompyuter va Samsung’ni bir mahalliy tarmoqqa ulang. `server/.env` da kompyuterning IPv4 manzilini `RIZO_LAN_HOST` ga va telefonning IPv4 manzilini `RIZO_LAN_CLIENTS` ga yozing. Bir nechta sinov telefonining manzilini vergul bilan ajrating. Rizo Server Wi-Fi sinovida `8788` portidan foydalanadi.

Android ilovasining mahalliy tarmoq uchun debug variantini yig‘ing. Quyidagi misolda IP manzilni kompyuter manziliga almashtiring.

```powershell
.\gradlew.bat :app:assembleDebug -PrizoLanHost=192.168.1.10
```

APK o‘rnatilgach, ovoz kiritishda Android mahalliy tarmoq va mikrofon ruxsatlarini so‘rashi mumkin. Telefon va kompyuter bir tarmoqda bo‘lsa, sinov USB kabelisiz ishlaydi. Ushbu yig‘ilma mahalliy sinov tarmog‘i uchun.

## Tekshiruv

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
node --test server/server.test.mjs
```
