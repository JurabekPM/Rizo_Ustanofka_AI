# Rizo Ustanofka AI ish qoidalari

Vazifani boshlashdan oldin [loyiha qaydini](docs/PROJECT_CONTEXT.md) o‘qing. Saqlangan tovarlarning formati, telefon sinovi va GitHub ulanishining joriy holati shu yerda yoziladi.

## Git va GitHub

- Ishchi nusxa Codex’dagi `Rizo Ustanofka AI` papkasida. Avval `git status --short --branch` va `git log -1 --oneline` orqali holatni tekshiring. Lokal o‘zgarishlar bilan to‘qnashuv bo‘lsa, ularni saqlab, vazifani alohida ishchi nusxada bajaring.
- Rizo’ning `origin` repozitoriysi ulangach, har bir vazifa uchun `git fetch origin master` bajarib, `origin/master`dan `codex/<vazifa>` branchini oching. Bitta branch va PR bitta vazifaga tegishli bo‘lsin.
- Maket so‘ralsa, variantlarni avval ko‘rsating. Tanlangan variantni alohida vazifada Compose’ga joriy qiling.
- Commitdan avval `git diff` va `git diff --cached --check`ni ko‘ring. Vazifaga tegishli fayllarni commit qiling. Kalit, `server/.env`, mahalliy sozlama, yozib olingan audio, tovarlar bazasi, log va tarqatiladigan buildlar ishchi kompyuter yoki telefonda saqlanadi.
- `codex/…` branchdan `master`ga draft PR oching. O‘zgarish, o‘tgan test va qolgan tekshiruvlarni PRda yozing. CI tekshiruvlarini ko‘ring. Merge topshirig‘i berilganda PRni tayyor holatga o‘tkazing va GitHub orqali merge qiling.
- PR merge bo‘lgach, Android Studio’dagi `master` nusxasida lokal o‘zgarishlarni tekshiring. `git fetch origin master`, `git merge --ff-only origin/master` va `git log -1 --oneline` orqali sinxronlang. Studio nusxasidagi mahalliy sozlamalarni asrang.

## Android arxitekturasi

- `:app` ichida qatlamlarni paketlar bilan ajrating. Tovar va ovoz oqimlari uchun `domain` modellari, qoidalar va repository shartnomalarini saqlaydi. `data` ushbu shartnomalarni amalga oshiradi. `presentation` ViewModel, ekran holati, Compose, ruxsatlar va Android navigatsiyasini boshqaradi.
- OkHttp, JSON fayllari, Excel yozish, `MediaRecorder` va VoiceLab javob formatini ma’lumot yoki platforma qatlamida saqlang. ViewModelga kerakli bog‘liqlikni konstruktor orqali bering. Umumiy kodni boshqa joyda ham qo‘llanishi asoslanganda `core`ga ajrating.
- Compose holatni o‘qiydi va voqealarni ViewModelga beradi. Ekranga tegishli animatsiya progressi va scroll UI’da, saqlanadigan tovarlar repository’da turadi. Xabarlarni `strings.xml`da yozing. Kod, son va o‘lchovlarda ma’noli belgilarni saqlang.
- Avvalgi `products.json`, ilova identifikatori va Excel eksporti bilan moslikni tekshiring. Refaktorni tegishli vazifa doirasida kichik bosqichlarda qiling. Takrorlangan mantiqni bir joyga yig‘ing va izohda qaror sababini yozing.

## Rizo Server arxitekturasi

- `server/domain` transkripsiya amallari, so‘rov identifikatorlari va audio hajmi qoidalarini saqlaydi. `server/data` VoiceLab’ga murojaat qiladi va uning javobini `domain` ishlatadigan formatga o‘giradi.
- `server/presentation` HTTP marshrutlari, yuklama formati, ruxsat berilgan mijozlar va HTTP javoblarini boshqaradi. `server/server.mjs` qatlamlarni ulaydi va serverni ishga tushiradi. Server HTTP shartnomasi o‘zgarsa, Android mijozini ham tekshiring.

## Tekshiruv

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintRelease
node --test server/server.test.mjs
git diff --cached --check
```

Ovoz va UI o‘zgarishlarini ulangan Samsung’da tekshiring. Emulyator ishlatmang. Ta’sirlangan joylarda och va to‘q mavzu, yozishni bosib turish va qo‘yib yuborish, ro‘yxatni surish, matnni tahrirlash yoki saqlash hamda Excel eksportini tekshiring. Haqiqiy qurilma sinovi va tekshirilmagan holatlarni [loyiha qaydiga](docs/PROJECT_CONTEXT.md) yozing.
